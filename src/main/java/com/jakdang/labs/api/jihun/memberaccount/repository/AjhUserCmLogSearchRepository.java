package com.jakdang.labs.api.jihun.memberaccount.repository;

import com.jakdang.labs.entity.UserCmLog;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class AjhUserCmLogSearchRepository {

    private final EntityManager entityManager;

    public Page<UserCmLog> search(
            String triggerUserEmail,
            String partyUserEmail,
            String partyUserName,
            Long triggerRoleIndex,
            Long partyRoleIndex,
            Long valueTypeIndex,
            LocalDateTime startDate,
            LocalDateTime endDate,
            Long paymentIndex,
            Long transactionTypeIndex,
            Pageable pageable) {

        QueryParts parts = buildWhereClause(
            triggerUserEmail,
            partyUserEmail,
            partyUserName,
            triggerRoleIndex,
            partyRoleIndex,
            valueTypeIndex,
            startDate,
            endDate,
            paymentIndex,
            transactionTypeIndex
        );

        String selectJpql = """
            SELECT DISTINCT ucl FROM UserCmLog ucl
            LEFT JOIN FETCH ucl.userIndexEventTrigger etu
            LEFT JOIN FETCH etu.usersId etuUser
            LEFT JOIN FETCH ucl.userIndexEventParty epu
            LEFT JOIN FETCH epu.usersId epuUser
            """
            + parts.whereClause()
            + " ORDER BY ucl.userCmLogIndex DESC";

        TypedQuery<UserCmLog> selectQuery = entityManager.createQuery(selectJpql, UserCmLog.class);
        bindParameters(selectQuery, parts.parameters());
        selectQuery.setFirstResult((int) pageable.getOffset());
        selectQuery.setMaxResults(pageable.getPageSize());

        return new PageImpl<>(selectQuery.getResultList(), pageable, count(parts));
    }

    public long count(
            String triggerUserEmail,
            String partyUserEmail,
            String partyUserName,
            Long triggerRoleIndex,
            Long partyRoleIndex,
            Long valueTypeIndex,
            LocalDateTime startDate,
            LocalDateTime endDate,
            Long paymentIndex,
            Long transactionTypeIndex) {
        return count(buildWhereClause(
            triggerUserEmail,
            partyUserEmail,
            partyUserName,
            triggerRoleIndex,
            partyRoleIndex,
            valueTypeIndex,
            startDate,
            endDate,
            paymentIndex,
            transactionTypeIndex
        ));
    }

    private long count(QueryParts parts) {
        String countJpql = """
            SELECT COUNT(DISTINCT ucl.userCmLogIndex) FROM UserCmLog ucl
            LEFT JOIN ucl.userIndexEventTrigger etu
            LEFT JOIN etu.usersId etuUser
            LEFT JOIN ucl.userIndexEventParty epu
            LEFT JOIN epu.usersId epuUser
            """
            + parts.whereClause();

        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        bindParameters(countQuery, parts.parameters());

        return countQuery.getSingleResult();
    }

    private QueryParts buildWhereClause(
            String triggerUserEmail,
            String partyUserEmail,
            String partyUserName,
            Long triggerRoleIndex,
            Long partyRoleIndex,
            Long valueTypeIndex,
            LocalDateTime startDate,
            LocalDateTime endDate,
            Long paymentIndex,
            Long transactionTypeIndex) {

        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        Map<String, Object> parameters = new HashMap<>();

        if (hasText(triggerUserEmail)) {
            where.append(" AND (etuUser.email LIKE :triggerUserKeyword OR etuUser.id LIKE :triggerUserKeyword)");
            parameters.put("triggerUserKeyword", "%" + triggerUserEmail.trim() + "%");
        }
        if (hasText(partyUserEmail)) {
            where.append(" AND (epuUser.email LIKE :partyUserKeyword OR epuUser.id LIKE :partyUserKeyword)");
            parameters.put("partyUserKeyword", "%" + partyUserEmail.trim() + "%");
        }
        if (hasText(partyUserName)) {
            where.append(" AND epuUser.name LIKE :partyUserNameKeyword");
            parameters.put("partyUserNameKeyword", "%" + partyUserName.trim() + "%");
        }
        if (isPositive(triggerRoleIndex)) {
            where.append(" AND etu.userRoleIndex = :triggerRoleIndex");
            parameters.put("triggerRoleIndex", triggerRoleIndex.intValue());
        }
        if (isPositive(partyRoleIndex)) {
            where.append(" AND epu.userRoleIndex = :partyRoleIndex");
            parameters.put("partyRoleIndex", partyRoleIndex.intValue());
        }
        if (isPositive(valueTypeIndex)) {
            where.append(" AND ucl.userCmLogValueTypeIndex = :valueTypeIndex");
            parameters.put("valueTypeIndex", valueTypeIndex.intValue());
        }
        if (startDate != null) {
            where.append(" AND ucl.userCmLogCreateTime >= :startDate");
            parameters.put("startDate", startDate);
        }
        if (endDate != null) {
            where.append(" AND ucl.userCmLogCreateTime <= :endDate");
            parameters.put("endDate", endDate);
        }
        if (isPositive(paymentIndex)) {
            where.append(" AND ucl.userCmLogPaymentIndex = :paymentIndex");
            parameters.put("paymentIndex", paymentIndex.intValue());
        }
        if (isPositive(transactionTypeIndex)) {
            where.append(" AND ucl.userCmLogTransactionTypeIndex = :transactionTypeIndex");
            parameters.put("transactionTypeIndex", transactionTypeIndex.intValue());
        }

        return new QueryParts(where.toString(), parameters);
    }

    private void bindParameters(TypedQuery<?> query, Map<String, Object> parameters) {
        parameters.forEach(query::setParameter);
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private boolean isPositive(Long value) {
        return value != null && value > 0;
    }

    private record QueryParts(String whereClause, Map<String, Object> parameters) {
    }
}
