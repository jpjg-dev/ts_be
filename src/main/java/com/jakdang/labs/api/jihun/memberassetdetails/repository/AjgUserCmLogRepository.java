package com.jakdang.labs.api.jihun.memberassetdetails.repository;

import com.jakdang.labs.entity.UserCmLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
 
@Repository
public interface AjgUserCmLogRepository extends JpaRepository<UserCmLog, Integer> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        INSERT INTO user_cm_log (
            user_cm_log_payment_index,
            user_cm_log_transaction_type_index,
            user_cm_log_value_type_index,
            user_index_event_trigger,
            user_index_event_party,
            user_cm_log_value,
            user_cm_log_reason,
            user_cm_log_create_time
        )
        SELECT
            1,
            2,
            2,
            admin_ut.user_index,
            target_ut.user_index,
            :amount,
            :reason,
            NOW()
        FROM user_tesseris admin_ut
        JOIN user_tesseris target_ut ON target_ut.users_id = :targetUserId
        WHERE admin_ut.users_id = :adminUserId
        """, nativeQuery = true)
    int insertPaymentLog(
        @Param("adminUserId") String adminUserId,
        @Param("targetUserId") String targetUserId,
        @Param("amount") Integer amount,
        @Param("reason") String reason
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        INSERT IGNORE INTO user_cm_log (
            user_cm_log_payment_index,
            user_cm_log_transaction_type_index,
            user_cm_log_value_type_index,
            user_index_event_trigger,
            user_index_event_party,
            user_cm_log_value,
            user_cm_log_reason,
            payment_idempotency_key,
            user_cm_log_create_time
        )
        SELECT
            1,
            2,
            2,
            admin_ut.user_index,
            target_ut.user_index,
            :amount,
            :reason,
            :idempotencyKey,
            NOW()
        FROM user_tesseris admin_ut
        JOIN user_tesseris target_ut ON target_ut.users_id = :targetUserId
        WHERE admin_ut.users_id = :adminUserId
        """, nativeQuery = true)
    int insertPaymentLogWithIdempotencyKey(
        @Param("adminUserId") String adminUserId,
        @Param("targetUserId") String targetUserId,
        @Param("amount") Integer amount,
        @Param("reason") String reason,
        @Param("idempotencyKey") String idempotencyKey
    );

    @Query(value = """
        SELECT COUNT(*)
        FROM user_cm_log log
        JOIN user_tesseris target_ut ON log.user_index_event_party = target_ut.user_index
        WHERE log.user_cm_log_payment_index = 1
          AND target_ut.users_id = :targetUserId
          AND log.payment_idempotency_key = :idempotencyKey
        """, nativeQuery = true)
    int countPaymentLogByIdempotencyKey(
        @Param("targetUserId") String targetUserId,
        @Param("idempotencyKey") String idempotencyKey
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        INSERT INTO user_cm_log (
            user_cm_log_payment_index,
            user_cm_log_transaction_type_index,
            user_cm_log_value_type_index,
            user_index_event_trigger,
            user_index_event_party,
            user_cm_log_value,
            user_cm_log_reason,
            user_cm_log_create_time
        )
        SELECT
            2,
            3,
            2,
            admin_ut.user_index,
            target_ut.user_index,
            :amount,
            :reason,
            NOW()
        FROM user_tesseris admin_ut
        JOIN user_tesseris target_ut ON target_ut.users_id = :targetUserId
        WHERE admin_ut.users_id = :adminUserId
        """, nativeQuery = true)
    int insertCollectionLog(
        @Param("adminUserId") String adminUserId,
        @Param("targetUserId") String targetUserId,
        @Param("amount") Integer amount,
        @Param("reason") String reason
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        INSERT IGNORE INTO user_cm_log (
            user_cm_log_payment_index,
            user_cm_log_transaction_type_index,
            user_cm_log_value_type_index,
            user_index_event_trigger,
            user_index_event_party,
            user_cm_log_value,
            user_cm_log_reason,
            payment_idempotency_key,
            user_cm_log_create_time
        )
        SELECT
            2,
            3,
            2,
            admin_ut.user_index,
            target_ut.user_index,
            :amount,
            :reason,
            :idempotencyKey,
            NOW()
        FROM user_tesseris admin_ut
        JOIN user_tesseris target_ut ON target_ut.users_id = :targetUserId
        WHERE admin_ut.users_id = :adminUserId
        """, nativeQuery = true)
    int insertCollectionLogWithIdempotencyKey(
        @Param("adminUserId") String adminUserId,
        @Param("targetUserId") String targetUserId,
        @Param("amount") Integer amount,
        @Param("reason") String reason,
        @Param("idempotencyKey") String idempotencyKey
    );

    @Query(value = """
        SELECT COUNT(*)
        FROM user_cm_log log
        JOIN user_tesseris target_ut ON log.user_index_event_party = target_ut.user_index
        WHERE log.user_cm_log_payment_index = 2
          AND target_ut.users_id = :targetUserId
          AND log.payment_idempotency_key = :idempotencyKey
        """, nativeQuery = true)
    int countCollectionLogByIdempotencyKey(
        @Param("targetUserId") String targetUserId,
        @Param("idempotencyKey") String idempotencyKey
    );
}
