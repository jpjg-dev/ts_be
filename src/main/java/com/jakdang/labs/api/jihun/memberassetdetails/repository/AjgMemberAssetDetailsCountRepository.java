package com.jakdang.labs.api.jihun.memberassetdetails.repository;

import com.jakdang.labs.api.auth.entity.QUserEntity;
import com.jakdang.labs.entity.QUserTesseris;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AjgMemberAssetDetailsCountRepository {

    private final JPAQueryFactory queryFactory;

    public long countMemberAssetDetails(
            String userEmail,
            String userName,
            String userPhone,
            Integer userRoleIndex) {
        QUserTesseris userTesseris = QUserTesseris.userTesseris;
        QUserEntity user = QUserEntity.userEntity;

        BooleanBuilder where = new BooleanBuilder();
        if (hasText(userEmail)) {
            where.and(user.email.startsWith(userEmail.trim()));
        }
        if (hasText(userName)) {
            where.and(user.name.startsWith(userName.trim()));
        }
        if (hasText(userPhone)) {
            where.and(user.phone.startsWith(userPhone.trim()));
        }

        if (canCountByUsersOnly(userName, userEmail, userPhone, userRoleIndex)) {
            Long count = queryFactory
                .select(user.id.count())
                .from(user)
                .where(where)
                .fetchOne();
            return count != null ? count : 0L;
        }

        boolean needsUserJoin = hasText(userEmail) || hasText(userName) || hasText(userPhone);
        JPAQuery<Long> query = queryFactory
            .select(userTesseris.userIndex.count())
            .from(userTesseris);

        if (userRoleIndex != null) {
            where.and(userTesseris.userRoleIndex.eq(userRoleIndex));
        }
        if (needsUserJoin) {
            query.leftJoin(userTesseris.usersId, user);
        }

        Long count = query.where(where).fetchOne();
        return count != null ? count : 0L;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private boolean canCountByUsersOnly(
            String userName,
            String userEmail,
            String userPhone,
            Integer userRoleIndex) {
        return (hasText(userEmail) || hasText(userName) || hasText(userPhone))
            && userRoleIndex == null;
    }
}
