package com.jakdang.labs.api.jihun.memberaccount.service;

import com.jakdang.labs.api.jihun.memberaccount.dto.UserCmLogSearchRequestDto;
import com.jakdang.labs.api.jihun.memberaccount.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserCmLogExportCountTest {

    private final AjhUserCmLogRepository logs = mock(AjhUserCmLogRepository.class);
    private final AjhUserCmLogSearchRepository searches = mock(AjhUserCmLogSearchRepository.class);
    private final AjhUserRoleRepository roles = mock(AjhUserRoleRepository.class);
    private final AjhUserCmLogValueTypeRepository values = mock(AjhUserCmLogValueTypeRepository.class);
    private final AjhUserCmLogPaymentRepository payments = mock(AjhUserCmLogPaymentRepository.class);
    private final AjhUserCmLogTransactionTypeRepository transactions = mock(AjhUserCmLogTransactionTypeRepository.class);
    private final UserCmLogService service = new UserCmLogService(
        logs, searches, roles, values, payments, transactions);

    @Test
    void countForExport_doesNotMutateRequestOrFetchAndMapRows() {
        UserCmLogSearchRequestDto request = fullRequest();
        List<Object> before = snapshot(request);
        when(searches.count(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
            .thenReturn(42L);

        assertEquals(42L, service.countForExport(request));

        assertEquals(before, snapshot(request));
        verify(searches).count("from@example.com", "to@example.com", "Target", 1L, 2L, 3L,
            LocalDateTime.of(2026, 7, 1, 0, 0),
            LocalDateTime.of(2026, 7, 2, 23, 59, 59, 999_999_999), 4L, 5L);
        verifyNoMoreInteractions(searches);
        verifyNoInteractions(logs, roles, values, payments, transactions);
    }

    @Test
    void countFailure_leavesCallerRequestUnchanged() {
        UserCmLogSearchRequestDto request = fullRequest();
        List<Object> before = snapshot(request);
        RuntimeException failure = new IllegalStateException("count failed");
        when(searches.count(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
            .thenThrow(failure);

        assertSame(failure, assertThrows(RuntimeException.class, () -> service.countForExport(request)));
        assertEquals(before, snapshot(request));
        verifyNoInteractions(logs, roles, values, payments, transactions);
    }

    @ParameterizedTest
    @MethodSource("filters")
    void searchAndCount_shareExistingNormalization(UserCmLogSearchRequestDto request, Object[] expected) {
        when(searches.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
            .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 25), 0));
        when(searches.count(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
            .thenReturn(0L);
        List<Object> before = snapshot(request);

        service.searchUserCmLogs(request);
        service.countForExport(request);

        Object[] searchArguments = mockingDetails(searches).getInvocations().stream()
            .filter(invocation -> invocation.getMethod().getName().equals("search"))
            .findFirst().orElseThrow().getArguments();
        Object[] countArguments = mockingDetails(searches).getInvocations().stream()
            .filter(invocation -> invocation.getMethod().getName().equals("count"))
            .findFirst().orElseThrow().getArguments();
        assertArrayEquals(expected, Arrays.copyOf(searchArguments, 10));
        assertArrayEquals(expected, countArguments);
        assertEquals(before, snapshot(request));
        verifyNoInteractions(logs, roles, values, payments, transactions);
    }

    private static Stream<Arguments> filters() {
        UserCmLogSearchRequestDto legacy = UserCmLogSearchRequestDto.builder()
            .eventTriggerUserEmail(" ").eventPartyUserEmail(null).eventPartyUserName(" ")
            .userIndexEventTrigger(" legacy-from ").userIndexEventParty(" legacy-to ")
            .userRoleIndex(-1L).userRoleIndex2(0L).userCmLogValueTypeIndex(-2L)
            .userCmLogPaymentIndex(0L).userCmLogTransactionTypeIndex(-3L)
            .userCmLogCreateTimeStart("2026-07-01 12:30:00")
            .userCmLogCreateTimeEnd("invalid-date").size(25).build();
        return Stream.of(
            Arguments.of(fullRequest(), new Object[] {"from@example.com", "to@example.com", "Target",
                1L, 2L, 3L, LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 7, 2, 23, 59, 59, 999_999_999), 4L, 5L}),
            Arguments.of(legacy, new Object[] {"legacy-from", "legacy-to", null, -1L, 0L, -2L,
                LocalDateTime.of(2026, 7, 1, 12, 30), null, 0L, -3L}),
            Arguments.of(new UserCmLogSearchRequestDto(), new Object[10])
        );
    }

    private static UserCmLogSearchRequestDto fullRequest() {
        return UserCmLogSearchRequestDto.builder()
            .eventTriggerUserEmail(" from@example.com ").eventPartyUserEmail(" to@example.com ")
            .eventPartyUserName(" Target ")
            .userIndexEventTrigger("ignored-from").userIndexEventParty("ignored-to")
            .userRoleIndex(1L).userRoleIndex2(2L).userCmLogValueTypeIndex(3L)
            .userCmLogCreateTimeStart(" 2026-07-01 ").userCmLogCreateTimeEnd("2026-07-02")
            .userCmLogPaymentIndex(4L).userCmLogTransactionTypeIndex(5L)
            .page(7).size(89).searchType("EXACT").build();
    }

    private static List<Object> snapshot(UserCmLogSearchRequestDto request) {
        return Arrays.asList(request.getUserIndexEventTrigger(), request.getUserIndexEventParty(),
            request.getEventTriggerUserEmail(), request.getEventPartyUserEmail(), request.getEventPartyUserName(),
            request.getUserRoleIndex(), request.getUserRoleIndex2(), request.getUserCmLogValueTypeIndex(),
            request.getUserCmLogCreateTimeStart(), request.getUserCmLogCreateTimeEnd(),
            request.getUserCmLogPaymentIndex(), request.getUserCmLogTransactionTypeIndex(),
            request.getPage(), request.getSize(), request.getSearchType());
    }
}
