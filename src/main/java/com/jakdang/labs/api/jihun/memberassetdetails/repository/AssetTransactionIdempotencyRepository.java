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
}
