package com.jakdang.labs.api.jihun.common.service;

import com.jakdang.labs.api.jihun.common.util.CsvExportWriter;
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
import java.util.List;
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
    private static final int EXPORT_BATCH_SIZE = 5000;

    private final AjgMemberAssetDetailsService memberAssetDetailsService;
    private final UserCmLogService userCmLogService;

    // 현황 CSV 컬럼 정의 (헤더 ↔ 값 1:1, 순서 = 출력 순서)
    private static final List<Column<MemberAssetDetailsResponseDto>> ASSET_COLUMNS = List.of(
        new Column<>("사용자번호",     MemberAssetDetailsResponseDto::getUserIndex),
        new Column<>("사용자ID",       d -> notBlank(d.getUserEmail()) ? d.getUserEmail() : d.getUserId()),
        new Column<>("사용자역할",     MemberAssetDetailsResponseDto::getUserRoleKorNm),
        new Column<>("사용자이름",     MemberAssetDetailsResponseDto::getUserName),
        new Column<>("사용자전화번호", MemberAssetDetailsResponseDto::getUserPhone),
        new Column<>("가맹점명",       MemberAssetDetailsResponseDto::getStoreName),
        new Column<>("TS현재잔액",     MemberAssetDetailsResponseDto::getUserCmCurrent),
        new Column<>("CMP현재잔액",    MemberAssetDetailsResponseDto::getUserCmpCurrent),
        new Column<>("현금현재잔액",   MemberAssetDetailsResponseDto::getUserCashCurrent)
    );

    // 내역 CSV 컬럼 정의
    private static final List<Column<UserCmLogResponseDto>> ACCOUNT_COLUMNS = List.of(
        new Column<>("거래번호",     UserCmLogResponseDto::getUserCmLogIndex),
        new Column<>("TS",           UserCmLogResponseDto::getUserCmLogValue),
        new Column<>("거래사유",     UserCmLogResponseDto::getUserCmLogReason),
        new Column<>("거래시간",     UserCmLogResponseDto::getUserCmLogCreateTime),
        new Column<>("쿠폰금액",     UserCmLogResponseDto::getUserCouponValue),
        new Column<>("요청자이메일", UserCmLogResponseDto::getEventTriggerUserEmail),
        new Column<>("요청자역할",   UserCmLogResponseDto::getEventTriggerUserRole),
        new Column<>("상대방이메일", UserCmLogResponseDto::getEventPartyUserEmail),
        new Column<>("상대방이름",   UserCmLogResponseDto::getEventPartyUserName),
        new Column<>("상대방역할",   UserCmLogResponseDto::getEventPartyUserRole),
        new Column<>("거래유형",     UserCmLogResponseDto::getTransactionTypeName)
    );

    // ===== 현황 =====

    public boolean needsZipMemberAssetDetails(String userEmail, String userName, String userPhone, Integer userRoleIndex) {
        return memberAssetDetailsService.countForExport(userEmail, userName, userPhone, userRoleIndex) > MAX_ROWS_PER_FILE;
    }

    public void streamMemberAssetDetails(String userEmail, String userName, String userPhone,
            Integer userRoleIndex, boolean zip, OutputStream out) throws IOException {
        Integer[] cursor = { null }; // 키셋 커서(마지막 user_index), 클로저에서 갱신
        Supplier<List<MemberAssetDetailsResponseDto>> nextBatch = () -> {
            List<MemberAssetDetailsResponseDto> b = memberAssetDetailsService.findForExport(
                userEmail, userName, userPhone, userRoleIndex, cursor[0], EXPORT_BATCH_SIZE);
            if (!b.isEmpty()) cursor[0] = b.get(b.size() - 1).getUserIndex();
            return b;
        };

        if (zip) CsvExportWriter.writeZippedCsv(out, ASSET_COLUMNS, nextBatch, MAX_ROWS_PER_FILE, "member_asset_details");
        else CsvExportWriter.writeCsv(out, ASSET_COLUMNS, nextBatch);
    }

    // ===== 내역 =====

    public boolean needsZipMemberAccount(UserCmLogSearchRequestDto filter) {
        return userCmLogService.countForExport(cloneFilter(filter)) > MAX_ROWS_PER_FILE;
    }

    public void streamMemberAccount(UserCmLogSearchRequestDto f, boolean zip, OutputStream out) throws IOException {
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

        if (zip) CsvExportWriter.writeZippedCsv(out, ACCOUNT_COLUMNS, nextBatch, MAX_ROWS_PER_FILE, "member_account");
        else CsvExportWriter.writeCsv(out, ACCOUNT_COLUMNS, nextBatch);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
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
