package com.jakdang.labs.api.jihun.common.service;

import com.jakdang.labs.api.jihun.common.util.CsvExportWriter.Column;
import com.jakdang.labs.api.jihun.memberaccount.dto.UserCmLogResponseDto;
import com.jakdang.labs.api.jihun.memberaccount.dto.UserCmLogSearchRequestDto;
import com.jakdang.labs.api.jihun.memberaccount.service.UserCmLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * resolveColumns 화이트리스트 해석 로직 검증.
 * 실제 서비스 인스턴스는 생성자에 도메인 서비스가 필요하므로, 여기서는 null 의존성으로 인스턴스화하고
 * (resolveColumns는 의존성을 쓰지 않는 순수 로직) package-private 메서드를 직접 호출한다.
 */
class ExcelDownloadServiceTest {

    private final ExcelDownloadService service = new ExcelDownloadService(null, null);

    private Map<String, Column<String>> registry() {
        Map<String, Column<String>> r = new LinkedHashMap<>();
        r.put("a", new Column<>("A헤더", s -> "A:" + s));
        r.put("b", new Column<>("B헤더", s -> "B:" + s));
        return r;
    }

    @Test
    void resolveColumns_preservesRequestOrderAndSkipsUnknownFields() {
        List<String> fields = List.of("b", "unknownField", "a");

        List<Column<String>> resolved = service.resolveColumns(fields, registry());

        assertEquals(2, resolved.size(), "unknownField는 스킵되어야 함");
        assertEquals("B헤더", resolved.get(0).header(), "요청 순서(b 먼저) 유지");
        assertEquals("A헤더", resolved.get(1).header());
        assertEquals("B:x", resolved.get(0).value().apply("x"));
        assertEquals("A:x", resolved.get(1).value().apply("x"));
    }

    @Test
    void resolveColumns_fallsBackToFullRegistryWhenFieldsNullOrEmpty() {
        // fields 없으면 registry 전체를 삽입 순서(a,b)대로
        List<Column<String>> fromNull = service.resolveColumns(null, registry());
        assertEquals(List.of("A헤더", "B헤더"), fromNull.stream().map(Column::header).toList());

        List<Column<String>> fromEmpty = service.resolveColumns(List.of(), registry());
        assertEquals(List.of("A헤더", "B헤더"), fromEmpty.stream().map(Column::header).toList());
    }

    @Test
    void resolveColumns_fallsBackToFullRegistryWhenAllFieldsUnknown() {
        List<String> fields = List.of("nope1", "nope2");

        List<Column<String>> resolved = service.resolveColumns(fields, registry());

        assertEquals(List.of("A헤더", "B헤더"), resolved.stream().map(Column::header).toList());
    }

    @Test
    void emailId_stripsDomain_dateOnly_yields_yyyyMMdd() throws Exception {
        var emailId = ExcelDownloadService.class.getDeclaredMethod("emailId", String.class);
        emailId.setAccessible(true);
        assertEquals("user1", emailId.invoke(null, "user1@example.com"));
        assertEquals("", emailId.invoke(null, (Object) null));
        assertEquals("noatsign", emailId.invoke(null, "noatsign"));

        var dateOnly = ExcelDownloadService.class.getDeclaredMethod("dateOnly", Object.class);
        dateOnly.setAccessible(true);
        assertEquals("2026-07-02", dateOnly.invoke(null, "2026-07-02T08:21:00"));
        assertEquals("2026-07-02", dateOnly.invoke(null, "2026-07-02 08:21:00"));
        assertEquals("", dateOnly.invoke(null, (Object) null));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1_000_000, 1_000_001})
    void needsZipMemberAccount_passesOriginalRequestAndPreservesThreshold(long count) {
        UserCmLogService accounts = mock(UserCmLogService.class);
        ExcelDownloadService downloads = new ExcelDownloadService(null, accounts);
        UserCmLogSearchRequestDto filter = UserCmLogSearchRequestDto.builder()
            .userIndexEventTrigger("legacy-from").userIndexEventParty("legacy-to")
            .page(7).size(89).build();
        when(accounts.countForExport(any())).thenReturn(count);

        assertEquals(count > 1_000_000, downloads.needsZipMemberAccount(filter));

        verify(accounts).countForExport(same(filter));
        verifyNoMoreInteractions(accounts);
        assertEquals(7, filter.getPage());
        assertEquals(89, filter.getSize());
        assertEquals("legacy-from", filter.getUserIndexEventTrigger());
        assertEquals("legacy-to", filter.getUserIndexEventParty());
    }

    @Test
    void countThenStream_usesCallerFiltersForEveryBatch() throws IOException {
        UserCmLogService accounts = mock(UserCmLogService.class);
        ExcelDownloadService downloads = new ExcelDownloadService(null, accounts);
        UserCmLogSearchRequestDto filter = UserCmLogSearchRequestDto.builder()
            .eventTriggerUserEmail(" from ").eventPartyUserEmail(" to ").eventPartyUserName(" Target ")
            .userRoleIndex(1L).userRoleIndex2(2L).userCmLogValueTypeIndex(3L)
            .userCmLogCreateTimeStart("2026-07-01").userCmLogCreateTimeEnd("2026-07-02")
            .userCmLogPaymentIndex(4L).userCmLogTransactionTypeIndex(5L)
            .page(7).size(89).build();
        when(accounts.countForExport(any())).thenReturn(1L);
        when(accounts.findForExport(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyInt()))
            .thenReturn(List.of(UserCmLogResponseDto.builder().userCmLogIndex(10L)
                .eventTriggerUserEmail("alice@example.com").build()), List.of());
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        boolean zip = downloads.needsZipMemberAccount(filter);
        downloads.streamMemberAccount(filter, List.of("fromId"), zip, out);

        verify(accounts).countForExport(same(filter));
        verify(accounts).findForExport(" from ", " to ", " Target ", 1L, 2L, 3L,
            "2026-07-01", "2026-07-02", 4L, 5L, null, 30000);
        verify(accounts).findForExport(" from ", " to ", " Target ", 1L, 2L, 3L,
            "2026-07-01", "2026-07-02", 4L, 5L, 10L, 30000);
        verifyNoMoreInteractions(accounts);
        assertEquals(7, filter.getPage());
        assertEquals(89, filter.getSize());
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("alice\r\n"));
    }
}
