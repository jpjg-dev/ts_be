package com.jakdang.labs.api.jihun.memberassetdetails.service;

import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetTransactionRequest.MemberTarget;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgUserCmLogRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgUserCmRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AssetTransactionIdempotencyRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.service.AjgMemberAssetDetailsService.BulkPaymentResult;
import com.jakdang.labs.api.jihun.memberassetdetails.service.AjgMemberAssetDetailsService.IdempotencyConflictException;
import com.jakdang.labs.api.jihun.memberassetdetails.service.AjgMemberAssetDetailsService.Operation;
import com.jakdang.labs.entity.AssetTransactionIdempotency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 지급/회수 + 멱등 처리 분기 검증 (리포지토리 mock).
 * 실제 SQL/트랜잭션 롤백은 검증하지 않는다 — 여기서는 "언제 어떤 쓰기를 하는가/하지 않는가"만 본다.
 */
class AjgMemberAssetDetailsServiceTest {

    private static final String ADMIN = "admin-uuid";
    private static final String KEY = "key-1";
    private static final List<MemberTarget> MEMBERS = List.of(new MemberTarget("m1"), new MemberTarget("m2"));

    private AjgUserCmLogRepository logRepo;
    private AjgUserCmRepository cmRepo;
    private AssetTransactionIdempotencyRepository idemRepo;
    private AjgMemberAssetDetailsService service;

    @BeforeEach
    void setUp() {
        logRepo = mock(AjgUserCmLogRepository.class);
        cmRepo = mock(AjgUserCmRepository.class);
        idemRepo = mock(AssetTransactionIdempotencyRepository.class);
        service = new AjgMemberAssetDetailsService(null, null, logRepo, cmRepo, idemRepo);
        when(idemRepo.findByAdminUserIdAndOperationTypeAndIdempotencyKey(any(), any(), any())).thenReturn(Optional.empty());
        when(idemRepo.insertIgnore(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(1);
        when(logRepo.insertLogWithIdempotencyKey(anyInt(), anyInt(), any(), any(), any(), any(), any())).thenReturn(1);
        when(cmRepo.increaseCmDepositByUserId(any(), any())).thenReturn(1);
        when(cmRepo.decreaseCmWithdrawalByUserId(any(), any())).thenReturn(1);
        when(idemRepo.updateStatus(any(), any(), any(), any(), any(), any())).thenReturn(1);
    }

    private BulkPaymentResult run(Operation op) {
        return service.processBulk(op, MEMBERS, 1000, "reason", ADMIN, KEY);
    }

    /** 신규 처리 시 insertIgnore에 저장되는 요청 지문(fingerprint)을 얻는다. */
    private String fingerprintOf(Operation op) {
        AjgMemberAssetDetailsService fresh = new AjgMemberAssetDetailsService(
            null, null, mock(AjgUserCmLogRepository.class, inv -> 1), mock(AjgUserCmRepository.class, inv -> 1),
            mock(AssetTransactionIdempotencyRepository.class, inv ->
                inv.getMethod().getReturnType() == Optional.class ? Optional.empty() : 1));
        AssetTransactionIdempotencyRepository repo = (AssetTransactionIdempotencyRepository)
            org.springframework.test.util.ReflectionTestUtils.getField(fresh, "idempotencyRepository");
        fresh.processBulk(op, MEMBERS, 1000, "reason", ADMIN, KEY);
        ArgumentCaptor<String> fp = ArgumentCaptor.forClass(String.class);
        verify(repo).insertIgnore(any(), any(), any(), fp.capture(), any(), any(), any(), any());
        return fp.getValue();
    }

    private void existing(String fingerprint, String status, LocalDateTime expiresAt) {
        AssetTransactionIdempotency row = AssetTransactionIdempotency.builder()
            .requestFingerprint(fingerprint).status(status).expiresAt(expiresAt).build();
        when(idemRepo.findByAdminUserIdAndOperationTypeAndIdempotencyKey(ADMIN, "PAYMENT", KEY)).thenReturn(Optional.of(row));
    }

    private void assertNoBalanceWrite() {
        verify(logRepo, never()).insertLogWithIdempotencyKey(anyInt(), anyInt(), any(), any(), any(), any(), any());
        verify(cmRepo, never()).increaseCmDepositByUserId(any(), any());
        verify(cmRepo, never()).decreaseCmWithdrawalByUserId(any(), any());
    }

    @Test
    void payment_newKey_appliesEveryMemberAndMarksSucceeded() {
        BulkPaymentResult result = run(Operation.PAYMENT);

        assertEquals("모든 TS 지급 처리 완료", result.message());
        assertEquals(2, result.results().size());
        verify(idemRepo).insertIgnore(eq(KEY), eq("PAYMENT"), eq(ADMIN), any(), eq("PROCESSING"), any(), any(), any());
        verify(logRepo).insertLogWithIdempotencyKey(1, 2, ADMIN, "m1", 1000, "reason", KEY);
        verify(logRepo).insertLogWithIdempotencyKey(1, 2, ADMIN, "m2", 1000, "reason", KEY);
        verify(cmRepo).increaseCmDepositByUserId("m1", 1000);
        verify(cmRepo).increaseCmDepositByUserId("m2", 1000);
        verify(cmRepo, never()).decreaseCmWithdrawalByUserId(any(), any());
        verify(idemRepo).updateStatus(eq(ADMIN), eq("PAYMENT"), eq(KEY), eq("SUCCEEDED"), eq("모든 TS 지급 처리 완료"), any());
    }

    @Test
    void collection_usesCollectionLogTypeAndWithdrawal() {
        BulkPaymentResult result = run(Operation.COLLECTION);

        assertEquals("모든 TS 회수 처리 완료", result.message());
        verify(logRepo).insertLogWithIdempotencyKey(2, 3, ADMIN, "m1", 1000, "reason", KEY);
        verify(cmRepo).decreaseCmWithdrawalByUserId("m1", 1000);
        verify(cmRepo).decreaseCmWithdrawalByUserId("m2", 1000);
        verify(cmRepo, never()).increaseCmDepositByUserId(any(), any());
        verify(idemRepo).updateStatus(eq(ADMIN), eq("COLLECTION"), eq(KEY), eq("SUCCEEDED"), any(), any());
    }

    @Test
    void sameKeySameRequestAlreadySucceeded_replaysWithoutWriting() {
        existing(fingerprintOf(Operation.PAYMENT), "SUCCEEDED", LocalDateTime.now().plusHours(1));

        BulkPaymentResult result = run(Operation.PAYMENT);

        assertEquals("이미 처리된 요청", result.message());
        assertEquals(2, result.results().size());
        assertNoBalanceWrite();
        verify(idemRepo, never()).updateStatus(any(), any(), any(), any(), any(), any());
    }

    @Test
    void sameKeyDifferentRequest_conflicts() {
        existing("other-fingerprint", "SUCCEEDED", LocalDateTime.now().plusHours(1));

        IdempotencyConflictException e = assertThrows(IdempotencyConflictException.class, () -> run(Operation.PAYMENT));
        assertTrue(e.getMessage().contains("다른 요청 내용"));
        assertNoBalanceWrite();
    }

    @Test
    void sameKeyStillProcessing_conflicts() {
        existing(fingerprintOf(Operation.PAYMENT), "PROCESSING", LocalDateTime.now().plusHours(1));

        IdempotencyConflictException e = assertThrows(IdempotencyConflictException.class, () -> run(Operation.PAYMENT));
        assertTrue(e.getMessage().contains("처리 중"));
        assertNoBalanceWrite();
    }

    @Test
    void expiredRecord_isDeletedAndProcessedAsNew() {
        existing("old-fingerprint", "SUCCEEDED", LocalDateTime.now().minusMinutes(1));

        run(Operation.PAYMENT);

        verify(idemRepo).delete(any(AssetTransactionIdempotency.class));
        verify(cmRepo, times(2)).increaseCmDepositByUserId(any(), eq(1000));
    }

    @Test
    void concurrentClaimLost_thenReplaysWhenWinnerSucceeded() {
        AssetTransactionIdempotency winner = AssetTransactionIdempotency.builder()
            .requestFingerprint(fingerprintOf(Operation.PAYMENT)).status("SUCCEEDED")
            .expiresAt(LocalDateTime.now().plusHours(1)).build();
        when(idemRepo.findByAdminUserIdAndOperationTypeAndIdempotencyKey(ADMIN, "PAYMENT", KEY))
            .thenReturn(Optional.empty(), Optional.of(winner));
        when(idemRepo.insertIgnore(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(0);

        assertEquals("이미 처리된 요청", run(Operation.PAYMENT).message());
        assertNoBalanceWrite();
    }

    @Test
    void memberAlreadyLoggedWithKey_skipsBalanceUpdate() {
        when(logRepo.insertLogWithIdempotencyKey(anyInt(), anyInt(), any(), eq("m1"), any(), any(), any())).thenReturn(0);
        when(logRepo.countLogByIdempotencyKey(1, "m1", KEY)).thenReturn(1);

        BulkPaymentResult result = run(Operation.PAYMENT);

        assertEquals("이미 처리된 요청", result.results().get(0).message());
        verify(cmRepo, never()).increaseCmDepositByUserId(eq("m1"), any());
        verify(cmRepo).increaseCmDepositByUserId("m2", 1000);
    }

    @Test
    void logInsertFailsWithoutDuplicate_throwsForRollback() {
        when(logRepo.insertLogWithIdempotencyKey(anyInt(), anyInt(), any(), eq("m2"), any(), any(), any())).thenReturn(0);
        when(logRepo.countLogByIdempotencyKey(1, "m2", KEY)).thenReturn(0);

        assertThrows(IllegalStateException.class, () -> run(Operation.PAYMENT));
        verify(idemRepo, never()).updateStatus(any(), any(), any(), any(), any(), any());
    }

    @Test
    void balanceUpdateMissesRow_throwsForRollback() {
        when(cmRepo.increaseCmDepositByUserId("m2", 1000)).thenReturn(0);

        assertThrows(IllegalStateException.class, () -> run(Operation.PAYMENT));
        verify(idemRepo, never()).updateStatus(any(), any(), any(), any(), any(), any());
    }

    @Test
    void collectionMemberAlreadyLogged_checksCollectionLogAndSkipsWithdrawal() {
        when(logRepo.insertLogWithIdempotencyKey(eq(2), eq(3), any(), eq("m1"), any(), any(), any())).thenReturn(0);
        when(logRepo.countLogByIdempotencyKey(2, "m1", KEY)).thenReturn(1);

        run(Operation.COLLECTION);

        verify(cmRepo, never()).decreaseCmWithdrawalByUserId(eq("m1"), any());
        verify(cmRepo).decreaseCmWithdrawalByUserId("m2", 1000);
    }

    @Test
    void concurrentClaimLost_andWinnerNotVisible_conflictsAsProcessing() {
        when(idemRepo.insertIgnore(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(0);

        IdempotencyConflictException e = assertThrows(IdempotencyConflictException.class, () -> run(Operation.PAYMENT));
        assertTrue(e.getMessage().contains("처리 중"));
        assertNoBalanceWrite();
    }

    @Test
    void succeededMarkMissesRow_throwsForRollback() {
        when(idemRepo.updateStatus(any(), any(), any(), any(), any(), any())).thenReturn(0);

        assertThrows(IllegalStateException.class, () -> run(Operation.PAYMENT));
    }

    @Test
    void fingerprintFormat_isUnchanged() throws Exception {
        // 기존 저장 기록과 호환: SHA-256("operationType|amount|reason|adminUserId|정렬된 회원목록")
        byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
            .digest("PAYMENT|1000|reason|admin-uuid|m1,m2".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(java.util.HexFormat.of().formatHex(hash), fingerprintOf(Operation.PAYMENT));
    }

    @Test
    void blankKey_rejectedBeforeAnyWrite() {
        assertThrows(IllegalStateException.class,
            () -> service.processBulk(Operation.PAYMENT, MEMBERS, 1000, "reason", ADMIN, "  "));
        verify(idemRepo, never()).insertIgnore(any(), any(), any(), any(), any(), any(), any(), any());
        assertNoBalanceWrite();
    }
}
