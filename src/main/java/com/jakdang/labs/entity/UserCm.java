package com.jakdang.labs.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 유저 통장 테이블
 * 
 * user_cm_index -- 유저 테이블 index 참조키 값
 * user_cm_deposit -- CM 총 입금량
 * user_cm_withdrawal -- CM 총 출금량
 * user_cash_deposit -- 현금 총 입금량
 * user_cash_withdrawal -- 현금 총 출금량
 * user_cmp_deposit -- CMP 총 입금량
 * user_cmp_withdrawal -- CMP 총 출금량
 * user_cmp_init -- 초기 지급 CMP양
 * user_cm_pincode -- 유저의 pin code
 */
@Entity
@Table(name = "user_cm")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserCm {

    @Id
    @Column(name = "user_cm_index")
    private Integer userCmIndex;

    @Builder.Default
    @Column(name = "user_cm_deposit")
    private Integer userCmDeposit = 0;

    @Builder.Default
    @Column(name = "user_cm_withdrawal")
    private Integer userCmWithdrawal = 0;

    @Builder.Default
    @Column(name = "user_cash_deposit")
    private Integer userCashDeposit = 0;

    @Builder.Default
    @Column(name = "user_cash_withdrawal")
    private Integer userCashWithdrawal = 0;

    @Builder.Default
    @Column(name = "user_cmp_deposit")
    private Integer userCmpDeposit = 0;

    @Builder.Default
    @Column(name = "user_cmp_withdrawal")
    private Integer userCmpWithdrawal = 0;

    @Builder.Default
    @Column(name = "user_cmp_init")
    private Integer userCmpInit = 0;

    @Column(name = "user_cm_pincode", length = 6)
    private String userCmPincode;

    @PrePersist
    @PreUpdate
    private void normalizeNullBalances() {
        if (userCmDeposit == null) userCmDeposit = 0;
        if (userCmWithdrawal == null) userCmWithdrawal = 0;
        if (userCashDeposit == null) userCashDeposit = 0;
        if (userCashWithdrawal == null) userCashWithdrawal = 0;
        if (userCmpDeposit == null) userCmpDeposit = 0;
        if (userCmpWithdrawal == null) userCmpWithdrawal = 0;
        if (userCmpInit == null) userCmpInit = 0;
    }
} 
