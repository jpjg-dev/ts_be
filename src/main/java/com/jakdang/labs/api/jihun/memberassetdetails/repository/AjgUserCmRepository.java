package com.jakdang.labs.api.jihun.memberassetdetails.repository;

import com.jakdang.labs.entity.UserCm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AjgUserCmRepository extends JpaRepository<UserCm, Integer> {
    // user_cm_index(PK)로 조회 및 저장

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE user_cm cm
        JOIN user_tesseris ut ON cm.user_cm_index = ut.user_index
        SET cm.user_cm_deposit = cm.user_cm_deposit + :amount
        WHERE ut.users_id = :userId
        """, nativeQuery = true)
    int increaseCmDepositByUserId(@Param("userId") String userId, @Param("amount") Integer amount);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE user_cm cm
        JOIN user_tesseris ut ON cm.user_cm_index = ut.user_index
        SET cm.user_cm_withdrawal = COALESCE(cm.user_cm_withdrawal, 0) - :amount
        WHERE ut.users_id = :userId
        """, nativeQuery = true)
    int decreaseCmWithdrawalByUserId(@Param("userId") String userId, @Param("amount") Integer amount);
} 
