package com.jakdang.labs.api.jihun.common.service;

import com.jakdang.labs.api.jihun.common.util.CsvExportWriter;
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
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 엑셀(CSV) 다운로드 스트리밍 오케스트레이션.
 * 필터/매핑은 각 도메인 서비스(검색과 동일 로직) 재사용, 쓰기는 CsvExportWriter 재사용.
 * 총건수 > MAX_ROWS_PER_FILE 이면 고정행수 분할 zip, 아니면 단일 csv.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class ExcelDownloadService {

    public static final int MAX_ROWS_PER_FILE = 1_000_000; // 엑셀 한계 1,048,576 아래
    private static final int EXPORT_BATCH_SIZE = 5000;

    private final AjgMemberAssetDetailsService memberAssetDetailsService;
    private final UserCmLogService userCmLogService;

    // ===== 현황 =====

    public boolean needsZipMemberAssetDetails(String userEmail, String userName, String userPhone, Integer userRoleIndex) {
        return memberAssetDetailsService.countForExport(userEmail, userName, userPhone, userRoleIndex) > MAX_ROWS_PER_FILE;
    }

    public void streamMemberAssetDetails(String userEmail, String userName, String userPhone,
            Integer userRoleIndex, boolean zip, OutputStream out) throws IOException {
        List<String> headers = List.of("사용자번호", "사용자ID", "사용자역할", "사용자이름",
            "사용자전화번호", "가맹점명", "TS현재잔액", "CMP현재잔액", "현금현재잔액");

        Integer[] cursor = { null }; // 키셋 커서(마지막 user_index), 클로저에서 갱신
        Supplier<List<MemberAssetDetailsResponseDto>> nextBatch = () -> {
            List<MemberAssetDetailsResponseDto> b = memberAssetDetailsService.findForExport(
                userEmail, userName, userPhone, userRoleIndex, cursor[0], EXPORT_BATCH_SIZE);
            if (!b.isEmpty()) cursor[0] = b.get(b.size() - 1).getUserIndex();
            return b;
        };
        Function<MemberAssetDetailsResponseDto, List<Object>> toRow = d -> Arrays.asList(
            d.getUserIndex(),
            (d.getUserEmail() != null && !d.getUserEmail().isBlank()) ? d.getUserEmail() : d.getUserId(),
            d.getUserRoleKorNm(), d.getUserName(), d.getUserPhone(), d.getStoreName(),
            d.getUserCmCurrent(), d.getUserCmpCurrent(), d.getUserCashCurrent());

        if (zip) CsvExportWriter.writeZippedCsv(out, headers, nextBatch, toRow, MAX_ROWS_PER_FILE, "member_asset_details");
        else CsvExportWriter.writeCsv(out, headers, nextBatch, toRow);
    }

    // ===== 내역 =====

    public boolean needsZipMemberAccount(UserCmLogSearchRequestDto filter) {
        return userCmLogService.countForExport(cloneFilter(filter)) > MAX_ROWS_PER_FILE;
    }

    public void streamMemberAccount(UserCmLogSearchRequestDto f, boolean zip, OutputStream out) throws IOException {
        List<String> headers = List.of("거래번호", "TS", "거래사유", "거래시간", "쿠폰금액",
            "요청자이메일", "요청자역할", "상대방이메일", "상대방이름", "상대방역할", "거래유형");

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
        Function<UserCmLogResponseDto, List<Object>> toRow = d -> Arrays.asList(
            d.getUserCmLogIndex(), d.getUserCmLogValue(), d.getUserCmLogReason(),
            d.getUserCmLogCreateTime(), d.getUserCouponValue(),
            d.getEventTriggerUserEmail(), d.getEventTriggerUserRole(),
            d.getEventPartyUserEmail(), d.getEventPartyUserName(), d.getEventPartyUserRole(),
            d.getTransactionTypeName());

        if (zip) CsvExportWriter.writeZippedCsv(out, headers, nextBatch, toRow, MAX_ROWS_PER_FILE, "member_account");
        else CsvExportWriter.writeCsv(out, headers, nextBatch, toRow);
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
