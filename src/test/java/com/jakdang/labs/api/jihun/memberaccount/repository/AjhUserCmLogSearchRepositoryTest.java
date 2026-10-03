package com.jakdang.labs.api.jihun.memberaccount.repository;

import com.jakdang.labs.entity.UserCmLog;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AjhUserCmLogSearchRepositoryTest {

    private final EntityManager entityManager = mock(EntityManager.class);
    @SuppressWarnings("unchecked")
    private final TypedQuery<Long> countQuery = mock(TypedQuery.class);
    @SuppressWarnings("unchecked")
    private final TypedQuery<UserCmLog> listQuery = mock(TypedQuery.class);
    private final AjhUserCmLogSearchRepository repository = new AjhUserCmLogSearchRepository(entityManager);

    @Test
    void countAndSearch_reuseIdenticalCountQueryAndFilterBindings() {
        when(entityManager.createQuery(anyString(), eq(Long.class))).thenReturn(countQuery);
        when(entityManager.createQuery(anyString(), eq(UserCmLog.class))).thenReturn(listQuery);
        when(countQuery.getSingleResult()).thenReturn(7L);
        when(listQuery.getResultList()).thenReturn(List.of());
        LocalDateTime start = LocalDateTime.of(2026, 7, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 7, 2, 23, 59, 59, 999_999_999);

        long total = repository.search(" from ", " to ", " name ", 1L, 2L, 3L, start, end,
            4L, 5L, PageRequest.of(0, 1)).getTotalElements();
        Map<String, Object> searchBindings = bindings(countQuery);
        clearInvocations(countQuery);
        assertEquals(total, repository.count(" from ", " to ", " name ", 1L, 2L, 3L, start, end, 4L, 5L));

        ArgumentCaptor<String> jpql = ArgumentCaptor.forClass(String.class);
        verify(entityManager, times(2)).createQuery(jpql.capture(), eq(Long.class));
        assertEquals(jpql.getAllValues().get(0), jpql.getAllValues().get(1));
        assertFalse(jpql.getValue().contains("FETCH"));
        assertTrue(jpql.getValue().contains("COUNT(DISTINCT ucl.userCmLogIndex)"));
        assertEquals(searchBindings, bindings(countQuery));
        assertEquals(Map.of("triggerUserKeyword", "%from%", "partyUserKeyword", "%to%",
            "partyUserNameKeyword", "%name%", "triggerRoleIndex", 1, "partyRoleIndex", 2,
            "valueTypeIndex", 3, "startDate", start, "endDate", end,
            "paymentIndex", 4, "transactionTypeIndex", 5), bindings(countQuery));
        for (String condition : List.of("etuUser.email LIKE :triggerUserKeyword OR etuUser.id LIKE :triggerUserKeyword",
                "epuUser.email LIKE :partyUserKeyword OR epuUser.id LIKE :partyUserKeyword",
                "epuUser.name LIKE :partyUserNameKeyword", "etu.userRoleIndex = :triggerRoleIndex",
                "epu.userRoleIndex = :partyRoleIndex", "ucl.userCmLogValueTypeIndex = :valueTypeIndex",
                "ucl.userCmLogCreateTime >= :startDate", "ucl.userCmLogCreateTime <= :endDate",
                "ucl.userCmLogPaymentIndex = :paymentIndex", "ucl.userCmLogTransactionTypeIndex = :transactionTypeIndex")) {
            assertTrue(jpql.getValue().contains(condition), condition);
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void countOnly_ignoresExistingNonpositiveFiltersWithoutFetchingRows(Long filter) {
        when(entityManager.createQuery(anyString(), eq(Long.class))).thenReturn(countQuery);
        when(countQuery.getSingleResult()).thenReturn(11L);

        assertEquals(11L, repository.count(null, " ", "", filter, filter, filter, null, null, filter, filter));

        ArgumentCaptor<String> jpql = ArgumentCaptor.forClass(String.class);
        verify(entityManager).createQuery(jpql.capture(), eq(Long.class));
        verifyNoMoreInteractions(entityManager);
        assertTrue(jpql.getValue().endsWith(" WHERE 1 = 1"));
        assertFalse(jpql.getValue().contains("FETCH"));
        verify(countQuery).getSingleResult();
        verifyNoMoreInteractions(countQuery);
        verifyNoInteractions(listQuery);
    }

    private static Map<String, Object> bindings(TypedQuery<?> query) {
        Map<String, Object> result = new HashMap<>();
        mockingDetails(query).getInvocations().stream()
            .filter(invocation -> invocation.getMethod().getName().equals("setParameter"))
            .forEach(invocation -> result.put(invocation.getArgument(0), invocation.getArgument(1)));
        return result;
    }
}
