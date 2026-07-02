package com.jakdang.labs.api.jihun.common.util;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 페이지 단위로 공급되는 행을 CSV로 스트리밍한다.
 * SRP: CSV 쓰기만 안다(DB/페이징/도메인 모름). 커서는 nextBatch 클로저(호출자)가 관리.
 * OCP: 새 export = 컬럼 정의(List&lt;Column&gt;) + nextBatch 람다만 주면 됨(이 클래스 수정 0).
 *
 * 컬럼은 (헤더, 값 추출함수) 쌍으로 묶어 받는다 → 헤더와 값이 물리적으로 붙어 있어
 * 컬럼 추가/삭제/순서변경 시 어긋날(column drift) 수 없다.
 */
public final class CsvExportWriter {

    private static final String BOM = "﻿";
    private static final BatchMetricsListener NOOP_LISTENER = metrics -> {};

    private CsvExportWriter() {}

    /**
     * CSV 한 컬럼 정의: 헤더 텍스트 + 도메인 객체에서 값을 뽑는 함수.
     * @param <T> export 대상 행 타입(DTO)
     */
    public record Column<T>(String header, Function<T, Object> value) {}
    public record BatchMetrics(int batchNo, int rows, long fetchMillis, long writeMillis, long totalRows) {}

    @FunctionalInterface
    public interface BatchMetricsListener {
        void onBatch(BatchMetrics metrics);
    }

    /** 단일 CSV 스트리밍. */
    public static <T> void writeCsv(OutputStream out, List<Column<T>> columns,
            Supplier<List<T>> nextBatch) throws IOException {
        writeCsv(out, columns, nextBatch, NOOP_LISTENER);
    }

    /** 단일 CSV 스트리밍 + 배치별 fetch/write 계측. */
    public static <T> void writeCsv(OutputStream out, List<Column<T>> columns,
            Supplier<List<T>> nextBatch, BatchMetricsListener metricsListener) throws IOException {
        Writer w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        w.write(BOM);
        writeHeader(w, columns);
        List<T> batch;
        int batchNo = 0;
        long totalRows = 0;
        while (true) {
            long fetchStart = System.nanoTime();
            batch = nextBatch.get();
            long fetchMillis = elapsedMillis(fetchStart);
            if (batch.isEmpty()) break;

            long writeStart = System.nanoTime();
            for (T row : batch) writeRow(w, columns, row);
            w.flush(); // 배치마다 흘려보냄 → 메모리 O(배치)
            long writeMillis = elapsedMillis(writeStart);

            totalRows += batch.size();
            metricsListener.onBatch(new BatchMetrics(++batchNo, batch.size(), fetchMillis, writeMillis, totalRows));
        }
        w.flush(); // Writer는 여기서 close하지 않는다(zip/응답 스트림 수명은 호출자 소유)
    }

    /** 고정행수 분할 + zip 스트리밍. 각 엔트리 baseFileName_N.csv (각자 BOM+헤더). */
    public static <T> void writeZippedCsv(OutputStream out, List<Column<T>> columns,
            Supplier<List<T>> nextBatch, int maxRowsPerFile, String baseFileName) throws IOException {
        writeZippedCsv(out, columns, nextBatch, maxRowsPerFile, baseFileName, NOOP_LISTENER);
    }

    /** 고정행수 분할 + zip 스트리밍 + 배치별 fetch/write 계측. */
    public static <T> void writeZippedCsv(OutputStream out, List<Column<T>> columns,
            Supplier<List<T>> nextBatch, int maxRowsPerFile, String baseFileName,
            BatchMetricsListener metricsListener) throws IOException {
        ZipOutputStream zos = new ZipOutputStream(out, StandardCharsets.UTF_8);
        int fileNo = 0;
        int rowsInFile = 0;
        int batchNo = 0;
        long totalRows = 0;
        Writer w = null;
        List<T> batch;
        while (true) {
            long fetchStart = System.nanoTime();
            batch = nextBatch.get();
            long fetchMillis = elapsedMillis(fetchStart);
            if (batch.isEmpty()) break;

            long writeStart = System.nanoTime();
            for (T row : batch) {
                if (w == null || rowsInFile >= maxRowsPerFile) {
                    if (w != null) { w.flush(); zos.closeEntry(); }
                    w = openEntry(zos, columns, baseFileName, ++fileNo);
                    rowsInFile = 0;
                }
                writeRow(w, columns, row);
                rowsInFile++;
            }
            if (w != null) w.flush();
            long writeMillis = elapsedMillis(writeStart);

            totalRows += batch.size();
            metricsListener.onBatch(new BatchMetrics(++batchNo, batch.size(), fetchMillis, writeMillis, totalRows));
        }
        if (w != null) { w.flush(); zos.closeEntry(); }
        else {
            // 데이터가 0건이어도 빈 파일 하나는 남긴다(사용자가 "결과 없음"을 파일로 확인).
            Writer ew = openEntry(zos, columns, baseFileName, 1);
            ew.flush();
            zos.closeEntry();
        }
        zos.finish();
    }

    /** zip 엔트리 하나 열고 BOM+헤더까지 쓴 Writer 반환. */
    private static <T> Writer openEntry(ZipOutputStream zos, List<Column<T>> columns,
            String baseFileName, int fileNo) throws IOException {
        zos.putNextEntry(new ZipEntry(baseFileName + "_" + fileNo + ".csv"));
        Writer w = new BufferedWriter(new OutputStreamWriter(zos, StandardCharsets.UTF_8));
        w.write(BOM);
        writeHeader(w, columns);
        return w;
    }

    private static <T> void writeHeader(Writer w, List<Column<T>> columns) throws IOException {
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) w.write(',');
            w.write(escape(columns.get(i).header()));
        }
        w.write("\r\n");
    }

    private static <T> void writeRow(Writer w, List<Column<T>> columns, T row) throws IOException {
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) w.write(',');
            w.write(escape(columns.get(i).value().apply(row)));
        }
        w.write("\r\n");
    }

    private static String escape(Object value) {
        String s = value == null ? "" : String.valueOf(value);
        if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }

    private static long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
