package com.jakdang.labs.api.jihun.memberassetdetails.repository;

import com.jakdang.labs.entity.AssetTransactionIdempotency;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface AssetTransactionIdempotencyRepository extends JpaRepository<AssetTransactionIdempotency, Long> {

    Optional<AssetTransactionIdempotency> findByAdminUserIdAndOperationTypeAndIdempotencyKey(
        String adminUserId,
        String operationType,
        String idempotencyKey
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        INSERT IGNORE INTO asset_transaction_idempotency (
            idempotency_key,
            operation_type,
            admin_user_id,
            request_fingerprint,
            status,
            created_at,
            updated_at,
            expires_at
        )
        VALUES (
            :idempotencyKey,
            :operationType,
            :adminUserId,
            :requestFingerprint,
            :status,
            :createdAt,
            :updatedAt,
            :expiresAt
        )
        """, nativeQuery = true)
    int insertIgnore(
        @Param("idempotencyKey") String idempotencyKey,
        @Param("operationType") String operationType,
        @Param("adminUserId") String adminUserId,
        @Param("requestFingerprint") String requestFingerprint,
        @Param("status") String status,
        @Param("createdAt") LocalDateTime createdAt,
        @Param("updatedAt") LocalDateTime updatedAt,
        @Param("expiresAt") LocalDateTime expiresAt
    );

    /** 선점 행 상태 갱신(PROCESSING → SUCCEEDED). 엔티티 재조회 + merge 없이 UNIQUE 키로 1회 UPDATE. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE asset_transaction_idempotency
        SET status = :status, response_message = :responseMessage, updated_at = :updatedAt
        WHERE admin_user_id = :adminUserId
          AND operation_type = :operationType
          AND idempotency_key = :idempotencyKey
        """, nativeQuery = true)
    int updateStatus(
        @Param("adminUserId") String adminUserId,
        @Param("operationType") String operationType,
        @Param("idempotencyKey") String idempotencyKey,
        @Param("status") String status,
        @Param("responseMessage") String responseMessage,
        @Param("updatedAt") LocalDateTime updatedAt
    );
}
