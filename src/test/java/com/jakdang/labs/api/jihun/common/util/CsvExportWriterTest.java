package com.jakdang.labs.api.jihun.common.util;

import com.jakdang.labs.api.jihun.common.util.CsvExportWriter.Column;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import static org.junit.jupiter.api.Assertions.*;

class CsvExportWriterTest {

    // 배치 공급자: 미리 나눠둔 배치들을 순서대로, 소진되면 빈 리스트.
    private static Supplier<List<String>> batches(List<List<String>> data) {
        AtomicInteger i = new AtomicInteger(0);
        return () -> {
            int idx = i.getAndIncrement();
            return idx < data.size() ? data.get(idx) : List.of();
        };
    }

    @Test
    void writeCsv_hasBomHeaderAndEscapesSpecialChars() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // 컬럼 = (헤더, 값 추출함수) 쌍. 값에 콤마가 있으면 quoting 되어야 함.
        List<Column<String>> columns = List.of(
            new Column<>("a", s -> s.split("\\|", -1)[0]),
            new Column<>("b", s -> s.contains("|") ? s.split("\\|", -1)[1] : "")
        );
        CsvExportWriter.writeCsv(
            out,
            columns,
            batches(List.of(List.of("x|y,z")))   // 2번째 배치는 없음 → 종료
        );
        String csv = out.toString(StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("﻿"), "BOM으로 시작해야 함");
        assertTrue(csv.contains("a,b\r\n"), "헤더 행");
        // "y,z"는 콤마 포함이므로 따옴표로 감싸져야 함
        assertTrue(csv.contains("\"y,z\""), "콤마 포함 값은 quoting: " + csv);
    }

    @Test
    void writeZippedCsv_splitsByMaxRowsIntoSeparateEntries() throws IOException {
        // 5행, maxRowsPerFile=2 → 3개 파일(2,2,1)
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Column<String>> columns = List.of(new Column<>("n", s -> s));
        CsvExportWriter.writeZippedCsv(
            out,
            columns,
            batches(List.of(List.of("1", "2", "3"), List.of("4", "5"))), // 배치가 청크 경계를 가로지름
            2,
            "part"
        );

        Map<String, Integer> dataRowsPerEntry = new LinkedHashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                String content = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                // 헤더 1행 + BOM 제외, 데이터 행 수 = 전체 개행 수 - 1(헤더)
                long lines = content.chars().filter(c -> c == '\n').count();
                dataRowsPerEntry.put(e.getName(), (int) (lines - 1));
            }
        }
        assertEquals(3, dataRowsPerEntry.size(), "3개 엔트리: " + dataRowsPerEntry);
        assertEquals(List.of("part_1.csv", "part_2.csv", "part_3.csv"),
            new ArrayList<>(dataRowsPerEntry.keySet()));
        assertEquals(List.of(2, 2, 1), new ArrayList<>(dataRowsPerEntry.values()));
    }
}
