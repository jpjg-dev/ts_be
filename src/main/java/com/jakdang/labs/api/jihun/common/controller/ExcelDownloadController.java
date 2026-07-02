package com.jakdang.labs.api.jihun.common.controller;

import com.jakdang.labs.api.jihun.common.service.ExcelDownloadService;
import com.jakdang.labs.api.jihun.memberaccount.dto.UserCmLogSearchRequestDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/common/exceldownload")
@RequiredArgsConstructor
@Slf4j
public class ExcelDownloadController {

    private final ExcelDownloadService excelDownloadService;

    /** 회원 자산 현황 CSV/ZIP 스트리밍 (검색 필터 반영, 건수 제한 없음). */
    @GetMapping("/memberassetdetails")
    public ResponseEntity<StreamingResponseBody> exportMemberAssetDetails(
            @RequestParam(required = false) String userEmail,
            @RequestParam(required = false) String userName,
            @RequestParam(required = false) String userPhone,
            @RequestParam(required = false) Integer userRoleIndex,
            @RequestParam(required = false) String columns) {

        List<String> columnFields = parseColumns(columns);
        boolean zip = excelDownloadService.needsZipMemberAssetDetails(userEmail, userName, userPhone, userRoleIndex);
        StreamingResponseBody body = os ->
            excelDownloadService.streamMemberAssetDetails(userEmail, userName, userPhone, userRoleIndex, columnFields, zip, os);
        return build(body, zip, "member_asset_details");
    }

    /** 회원 자산 내역 CSV/ZIP 스트리밍 (검색 필터 반영, 건수 제한 없음). */
    @GetMapping("/memberaccount")
    public ResponseEntity<StreamingResponseBody> exportMemberAccount(
            @RequestParam(required = false) String eventTriggerUserEmail,
            @RequestParam(required = false) String eventPartyUserEmail,
            @RequestParam(required = false) String eventPartyUserName,
            @RequestParam(required = false) Long userRoleIndex,
            @RequestParam(required = false) Long userRoleIndex2,
            @RequestParam(required = false) Long userCmLogValueTypeIndex,
            @RequestParam(required = false) String userCmLogCreateTimeStart,
            @RequestParam(required = false) String userCmLogCreateTimeEnd,
            @RequestParam(required = false) Long userCmLogPaymentIndex,
            @RequestParam(required = false) Long userCmLogTransactionTypeIndex,
            @RequestParam(required = false) String columns) {

        UserCmLogSearchRequestDto filter = UserCmLogSearchRequestDto.builder()
            .eventTriggerUserEmail(eventTriggerUserEmail)
            .eventPartyUserEmail(eventPartyUserEmail)
            .eventPartyUserName(eventPartyUserName)
            .userRoleIndex(userRoleIndex)
            .userRoleIndex2(userRoleIndex2)
            .userCmLogValueTypeIndex(userCmLogValueTypeIndex)
            .userCmLogCreateTimeStart(userCmLogCreateTimeStart)
            .userCmLogCreateTimeEnd(userCmLogCreateTimeEnd)
            .userCmLogPaymentIndex(userCmLogPaymentIndex)
            .userCmLogTransactionTypeIndex(userCmLogTransactionTypeIndex)
            .build();

        List<String> columnFields = parseColumns(columns);
        boolean zip = excelDownloadService.needsZipMemberAccount(filter);
        StreamingResponseBody body = os -> excelDownloadService.streamMemberAccount(filter, columnFields, zip, os);
        return build(body, zip, "member_account");
    }

    /** columns(콤마 구분 field 키 목록, ASCII)를 파싱. null/빈값이면 null 반환 → 서비스가 registry 전체로 폴백. */
    private List<String> parseColumns(String columns) {
        if (columns == null || columns.isBlank()) return null;
        List<String> fields = Arrays.stream(columns.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
        return fields.isEmpty() ? null : fields;
    }

    private ResponseEntity<StreamingResponseBody> build(StreamingResponseBody body, boolean zip, String base) {
        String filename = base + (zip ? ".zip" : ".csv");
        MediaType type = zip ? MediaType.parseMediaType("application/zip")
                             : MediaType.parseMediaType("text/csv; charset=UTF-8");
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
            .contentType(type)
            .body(body);
    }
}
