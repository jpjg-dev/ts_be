package com.jakdang.labs.api.jihun.common.service;

import com.jakdang.labs.api.jihun.common.util.CsvExportWriter;
import com.jakdang.labs.api.jihun.common.util.CsvExportWriter.BatchMetrics;
import com.jakdang.labs.api.jihun.common.util.CsvExportWriter.BatchMetricsListener;
import com.jakdang.labs.api.jihun.common.util.CsvExportWriter.Column;
import com.jakdang.labs.api.jihun.memberaccount.dto.UserCmLogResponseDto;
import com.jakdang.labs.api.jihun.memberaccount.dto.UserCmLogSearchRequestDto;
import com.jakdang.labs.api.jihun.memberaccount.service.UserCmLogService;
import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetDetailsResponseDto;
import com.jakdang.labs.api.jihun.memberassetdetails.service.AjgMemberAssetDetailsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 엑셀(CSV) 다운로드 스트리밍 오케스트레이션.
 * 필터/매핑은 각 도메인 서비스(검색과 동일 로직) 재사용, 쓰기는 CsvExportWriter 재사용.
 * 총건수 > MAX_ROWS_PER_FILE 이면 고정행수 분할 zip, 아니면 단일 csv.
 *
 * 컬럼은 (헤더, 값 추출함수) 쌍 리스트로 한 곳에 정의 → 헤더와 값이 어긋날 수 없다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class ExcelDownloadService {

    public static final int MAX_ROWS_PER_FILE = 1_000_000; // 엑셀 한계 1,048,576 아래
    private static final int EXPORT_BATCH_SIZE = 30000;

    private final AjgMemberAssetDetailsService memberAssetDetailsService;
    private final UserCmLogService userCmLogService;

    // 그리드 field → CSV 컬럼(헤더+값) 단일 소스이자 화이트리스트.
    //  - 동적: 프론트가 field 순서를 보내면 그 선택/순서대로 출력한다.
    //  - 폴백: columns 미지정 시 registry 전체를 삽입 순서대로 출력한다.
    //  - 라벨(헤더)·값 추출은 여기서만 정의한다. field→값 람다는 네트워크로 전송할 수 없어
    //    백엔드 코드로 유지되며, 이 map이 곧 허용 field 화이트리스트(보안) 역할을 한다.
    private static final Map<String, Column<MemberAssetDetailsResponseDto>> ASSET_REGISTRY = new LinkedHashMap<>();
    static {
        ASSET_REGISTRY.put("email",            new Column<>("아이디",     d -> emailId(notBlank(d.getUserEmail()) ? d.getUserEmail() : d.getUserId())));
        ASSET_REGISTRY.put("name",             new Column<>("이름",       MemberAssetDetailsResponseDto::getName));
        ASSET_REGISTRY.put("phone",            new Column<>("전화번호",   MemberAssetDetailsResponseDto::getPhone));
        ASSET_REGISTRY.put("grade",            new Column<>("등급",       MemberAssetDetailsResponseDto::getGrade));
        ASSET_REGISTRY.put("franchiseName",    new Column<>("가맹점 명",  MemberAssetDetailsResponseDto::getFranchiseName));
        ASSET_REGISTRY.put("cmHeld",           new Column<>("보유 TS",    MemberAssetDetailsResponseDto::getCmHeld));
        ASSET_REGISTRY.put("cmpHeld",          new Column<>("보유 CMP",   MemberAssetDetailsResponseDto::getCmpHeld));
        ASSET_REGISTRY.put("cashHeld",         new Column<>("보유 현금",  MemberAssetDetailsResponseDto::getCashHeld));
        ASSET_REGISTRY.put("registrationDate", new Column<>("등록일",     d -> dateOnly(d.getRegistrationDate())));
    }

    private static final Map<String, Column<UserCmLogResponseDto>> ACCOUNT_REGISTRY = new LinkedHashMap<>();
    static {
        ACCOUNT_REGISTRY.put("fromGrade",       new Column<>("FROM 등급",      UserCmLogResponseDto::getEventTriggerUserRole));
        ACCOUNT_REGISTRY.put("fromId",          new Column<>("FROM ID",        d -> emailId(d.getEventTriggerUserEmail())));
        ACCOUNT_REGISTRY.put("toGrade",         new Column<>("TO 등급",        UserCmLogResponseDto::getEventPartyUserRole));
        ACCOUNT_REGISTRY.put("toId",            new Column<>("TO ID",          d -> emailId(d.getEventPartyUserEmail())));
        ACCOUNT_REGISTRY.put("toName",          new Column<>("TO 이름",        UserCmLogResponseDto::getEventPartyUserName));
        ACCOUNT_REGISTRY.put("transactionType", new Column<>("거래 유형",      UserCmLogResponseDto::getTransactionTypeName));
        ACCOUNT_REGISTRY.put("amount",          new Column<>("금액",           UserCmLogResponseDto::getUserCmLogValue));
        ACCOUNT_REGISTRY.put("usedValue",       new Column<>("사용 금액",      UserCmLogResponseDto::getUserCmLogValue));
        ACCOUNT_REGISTRY.put("couponUsedValue", new Column<>("쿠폰 사용 금액", UserCmLogResponseDto::getUserCouponValue));
        ACCOUNT_REGISTRY.put("reason",          new Column<>("사유",           UserCmLogResponseDto::getUserCmLogReason));
        ACCOUNT_REGISTRY.put("occurredDate",    new Column<>("발생일",         d -> dateOnly(d.getUserCmLogCreateTime())));
    }

    /**
     * 프론트가 보낸 field 목록(순서 = 출력 순서)을 registry로 해석해 컬럼 리스트를 만든다.
     * - fields가 없으면 registry 전체를 삽입 순서대로 사용(폴백 = 전체 컬럼 덤프).
     * - 알 수 없는 field는 건너뛴다(스킵된 field는 debug 로그). 그리드의 순번/체크박스 등 비데이터 컬럼이 자연히 제외됨.
     * - 전부 건너뛰어 결과가 비면(헤더 없는 CSV 방지) registry 전체로 폴백.
     */
    <T> List<Column<T>> resolveColumns(List<String> fields, Map<String, Column<T>> registry) {
        if (fields == null || fields.isEmpty()) return new ArrayList<>(registry.values());

        List<Column<T>> resolved = new ArrayList<>(fields.size());
        for (String field : fields) {
            Column<T> col = registry.get(field);
            if (col == null) {
                log.debug("csv_export_column_skip unknownField={}", field);
                continue;
            }
            resolved.add(col);
        }
        return resolved.isEmpty() ? new ArrayList<>(registry.values()) : resolved;
    }

    // ===== 현황 =====

    public boolean needsZipMemberAssetDetails(String userEmail, String userName, String userPhone, Integer userRoleIndex) {
        return memberAssetDetailsService.countForExport(userEmail, userName, userPhone, userRoleIndex) > MAX_ROWS_PER_FILE;
    }

    public void streamMemberAssetDetails(String userEmail, String userName, String userPhone,
            Integer userRoleIndex, List<String> columns, boolean zip, OutputStream out) throws IOException {
        List<Column<MemberAssetDetailsResponseDto>> resolvedColumns = resolveColumns(columns, ASSET_REGISTRY);
        Integer[] cursor = { null }; // 키셋 커서(마지막 user_index), 클로저에서 갱신
        Supplier<List<MemberAssetDetailsResponseDto>> nextBatch = () -> {
            List<MemberAssetDetailsResponseDto> b = memberAssetDetailsService.findForExport(
                userEmail, userName, userPhone, userRoleIndex, cursor[0], EXPORT_BATCH_SIZE);
            if (!b.isEmpty()) cursor[0] = b.get(b.size() - 1).getUserIndex();
            return b;
        };

        BatchMetricsListener metricsLogger = metricsLogger("memberAssetDetails");
        if (zip) CsvExportWriter.writeZippedCsv(out, resolvedColumns, nextBatch, MAX_ROWS_PER_FILE, "member_asset_details", metricsLogger);
        else CsvExportWriter.writeCsv(out, resolvedColumns, nextBatch, metricsLogger);
    }

    // ===== 내역 =====

    public boolean needsZipMemberAccount(UserCmLogSearchRequestDto filter) {
        return userCmLogService.countForExport(cloneFilter(filter)) > MAX_ROWS_PER_FILE;
    }

    public void streamMemberAccount(UserCmLogSearchRequestDto f, List<String> columns, boolean zip, OutputStream out) throws IOException {
        List<Column<UserCmLogResponseDto>> resolvedColumns = resolveColumns(columns, ACCOUNT_REGISTRY);
        Long[] cursor = { null }; // 키셋 커서(마지막 userCmLogIndex)
        Supplier<List<UserCmLogResponseDto>> nextBatch = () -> {
            List<UserCmLogResponseDto> b = userCmLogService.findForExport(
                f.getEventTriggerUserEmail(), f.getEventPartyUserEmail(), f.getEventPartyUserName(),
                f.getUserRoleIndex(), f.getUserRoleIndex2(), f.getUserCmLogValueTypeIndex(),
                f.getUserCmLogCreateTimeStart(), f.getUserCmLogCreateTimeEnd(),
                f.getUserCmLogPaymentIndex(), f.getUserCmLogTransactionTypeIndex(),
                cursor[0], EXPORT_BATCH_SIZE);
            if (!b.isEmpty()) cursor[0] = b.get(b.size() - 1).getUserCmLogIndex();
            return b;
        };

        BatchMetricsListener metricsLogger = metricsLogger("memberAccount");
        if (zip) CsvExportWriter.writeZippedCsv(out, resolvedColumns, nextBatch, MAX_ROWS_PER_FILE, "member_account", metricsLogger);
        else CsvExportWriter.writeCsv(out, resolvedColumns, nextBatch, metricsLogger);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String emailId(String s) {
        if (s == null) return "";
        int i = s.indexOf('@');
        return i >= 0 ? s.substring(0, i) : s;
    }

    private static String dateOnly(Object v) {
        if (v == null) return "";
        String s = String.valueOf(v);
        if (s.length() >= 10 && s.charAt(4) == '-') return s.substring(0, 10);
        return s;
    }

    private BatchMetricsListener metricsLogger(String target) {
        long startNanos = System.nanoTime();
        return metrics -> logBatchMetrics(target, startNanos, metrics);
    }

    private void logBatchMetrics(String target, long startNanos, BatchMetrics metrics) {
        long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;
        log.info(
            "csv_export_batch target={} batchNo={} rows={} fetchMs={} writeMs={} totalRows={} elapsedMs={}",
            target,
            metrics.batchNo(),
            metrics.rows(),
            metrics.fetchMillis(),
            metrics.writeMillis(),
            metrics.totalRows(),
            elapsedMillis
        );
    }

    // countForExport가 page/size를 변경하므로 원본 필터를 오염시키지 않도록 복제
    private UserCmLogSearchRequestDto cloneFilter(UserCmLogSearchRequestDto s) {
        return UserCmLogSearchRequestDto.builder()
            .eventTriggerUserEmail(s.getEventTriggerUserEmail())
            .eventPartyUserEmail(s.getEventPartyUserEmail())
            .eventPartyUserName(s.getEventPartyUserName())
            .userRoleIndex(s.getUserRoleIndex())
            .userRoleIndex2(s.getUserRoleIndex2())
            .userCmLogValueTypeIndex(s.getUserCmLogValueTypeIndex())
            .userCmLogCreateTimeStart(s.getUserCmLogCreateTimeStart())
            .userCmLogCreateTimeEnd(s.getUserCmLogCreateTimeEnd())
            .userCmLogPaymentIndex(s.getUserCmLogPaymentIndex())
            .userCmLogTransactionTypeIndex(s.getUserCmLogTransactionTypeIndex())
            .build();
    }
}
