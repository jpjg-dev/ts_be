package com.jakdang.labs.api.jihun.memberassetdetails.service;

import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetDetailsResponseDto;
import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetDetailsSearchDto;
import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetTransactionRequest;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgMemberAssetDetailsCountRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgMemberAssetDetailsRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgUserCmLogRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgUserCmRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AssetTransactionIdempotencyRepository;
import com.jakdang.labs.entity.AssetTransactionIdempotency;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.ArrayList;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
@Slf4j
public class AjgMemberAssetDetailsService {

    private static final String IDEMPOTENCY_PROCESSING = "PROCESSING";
    private static final String IDEMPOTENCY_SUCCEEDED = "SUCCEEDED";
    private static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);
    
    private final AjgMemberAssetDetailsRepository ajgMemberAssetDetailsRepository;
    private final AjgMemberAssetDetailsCountRepository ajgMemberAssetDetailsCountRepository;
    private final AjgUserCmLogRepository userCmLogRepository;
    private final AjgUserCmRepository userCmRepository;
    private final AssetTransactionIdempotencyRepository idempotencyRepository;
    
    public Page<MemberAssetDetailsResponseDto> searchMemberAssetDetails(MemberAssetDetailsSearchDto searchDto) {
        // 요청된 크기 우선 사용, 기본값 25
        int page = searchDto.getPage() != null ? searchDto.getPage() : 0;
        int size = searchDto.getSize() != null && searchDto.getSize() > 0 ? searchDto.getSize() : 25;
        String userEmail = normalizeSearchKeyword(searchDto.getUserEmail());
        String userName = normalizeSearchKeyword(searchDto.getUserName());
        String userPhone = normalizeSearchKeyword(searchDto.getUserPhone());
        Integer userRoleIndex = searchDto.getUserRoleIndex();
        Pageable pageable = PageRequest.of(page, size);
        
        // 검색 파라미터 로깅
        log.info("=== 검색 파라미터 디버깅 ===");
        log.info("userEmail: {}", userEmail);
        log.info("userName: {}", userName);
        log.info("userPhone: {}", userPhone);
        log.info("userRoleIndex: {}", userRoleIndex);
        log.info("==========================");
        
        List<Object[]> results;
        if (hasUserSearchCondition(userEmail, userName, userPhone)) {
            List<String> userIds = ajgMemberAssetDetailsRepository.findUserIdsBySearch(
                userEmail,
                userName,
                userPhone,
                userRoleIndex,
                pageable
            );
            results = userIds.isEmpty()
                ? List.of()
                : ajgMemberAssetDetailsRepository.findMemberAssetDetailsByUserIds(userIds);
        } else {
            results = ajgMemberAssetDetailsRepository.findMemberAssetDetails(
                userEmail,
                userName,
                userPhone,
                userRoleIndex,
                pageable
            );
        }
        long totalCount = ajgMemberAssetDetailsCountRepository.countMemberAssetDetails(
            userEmail,
            userName,
            userPhone,
            userRoleIndex
        );
        
        // Object[]를 DTO로 변환
        List<MemberAssetDetailsResponseDto> dtos = results.stream()
            .map(this::mapToDto)
            .collect(Collectors.toList());
        
        return new org.springframework.data.domain.PageImpl<>(
            dtos, 
            pageable, 
            totalCount
        );
    }

    /** export용 키셋 조회 (lastUserIndex 이후 limit개). 마지막 페이지면 limit 미만 반환. */
    public List<MemberAssetDetailsResponseDto> findForExport(String userEmail, String userName,
            String userPhone, Integer userRoleIndex, Integer lastUserIndex, int limit) {
        List<Object[]> rows = ajgMemberAssetDetailsRepository.findMemberAssetDetailsForExport(
            normalizeSearchKeyword(userEmail), normalizeSearchKeyword(userName),
            normalizeSearchKeyword(userPhone), userRoleIndex, lastUserIndex,
            PageRequest.of(0, limit));
        return rows.stream().map(this::mapToDto).collect(Collectors.toList());
    }

    /** export 대상 총건수 (csv vs zip 결정용). 기존 count 쿼리 재사용. */
    public long countForExport(String userEmail, String userName, String userPhone, Integer userRoleIndex) {
        return ajgMemberAssetDetailsCountRepository.countMemberAssetDetails(
            normalizeSearchKeyword(userEmail), normalizeSearchKeyword(userName),
            normalizeSearchKeyword(userPhone), userRoleIndex);
    }

    private String normalizeSearchKeyword(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private boolean hasUserSearchCondition(String userEmail, String userName, String userPhone) {
        return userEmail != null || userName != null || userPhone != null;
    }
    
    private MemberAssetDetailsResponseDto mapToDto(Object[] row) {
        MemberAssetDetailsResponseDto dto = new MemberAssetDetailsResponseDto();
        
        // 안전한 null 체크와 타입 변환
        dto.setUserIndex(row[0] != null ? (Integer) row[0] : null);
        dto.setUserId(row[1] != null ? (String) row[1] : null);
        dto.setUserName(row[2] != null ? (String) row[2] : null);
        dto.setUserPhone(row[3] != null ? (String) row[3] : null);
        dto.setUserEmail(row[4] != null ? (String) row[4] : null); // 이메일 필드 매핑
        dto.setUserRoleKorNm(row[5] != null ? (String) row[5] : "알 수 없음");
        dto.setStoreName(row[6] != null ? (String) row[6] : null);
        dto.setUserCmCurrent(row[7] != null ? String.valueOf(row[7]) : "0");
        dto.setUserCmpCurrent(row[8] != null ? String.valueOf(row[8]) : "0");
        dto.setUserCashCurrent(row[9] != null ? String.valueOf(row[9]) : "0");
        
        // LocalDateTime 변환 (안전한 처리)
        if (row[10] != null) {
            try {
                if (row[10] instanceof LocalDateTime) {
                    dto.setUserCreateTime((LocalDateTime) row[10]);
                } else if (row[10] instanceof java.sql.Timestamp) {
                    dto.setUserCreateTime(((java.sql.Timestamp) row[10]).toLocalDateTime());
                } else if (row[10] instanceof String) {
                    dto.setUserCreateTime(LocalDateTime.parse((String) row[10], DateTimeFormatter.ISO_LOCAL_DATE_TIME));
                } else {
                    dto.setUserCreateTime(null);
                }
            } catch (Exception e) {
                log.error("userCreateTime 변환 오류: {}", e.getMessage());
                dto.setUserCreateTime(null);
            }
        } else {
            dto.setUserCreateTime(null);
        }
        
        dto.setUserBankName(row[11] != null ? (String) row[11] : null);
        dto.setUserBankNumber(row[12] != null ? (String) row[12] : null);
        dto.setUserBankHolder(row[13] != null ? (String) row[13] : null);
        dto.setUserJumin(row[14] != null ? (String) row[14] : null);
        dto.setSuggestionUserId(row[15] != null ? (String) row[15] : null);
        dto.setSuggestionUserName(row[16] != null ? (String) row[16] : null);
        dto.setTemporaryStoreCashValue(row[17] != null ? String.valueOf(row[17]) : "0");
        
        return dto;
    }
    
    public List<Map<String, Object>> getUserRoles() {
        List<Object[]> roles = ajgMemberAssetDetailsRepository.findUserRoles();
        return roles.stream()
            .map(role -> Map.of(
                "index", role[0] != null ? role[0] : 0,
                "name", role[1] != null ? role[1] : "알 수 없음"
            ))
            .collect(Collectors.toList());
    }
    
    /**
     * 지급/회수 구분. name()은 멱등 테이블 operation_type·요청 지문에 그대로 쓰인다(기존 "PAYMENT"/"COLLECTION"과 동일).
     * paymentIndex/transactionTypeIndex = user_cm_log 거래 구분값.
     */
    public enum Operation {
        PAYMENT("지급", 1, 2),
        COLLECTION("회수", 2, 3);

        public final String word;
        final int paymentIndex;
        final int transactionTypeIndex;

        Operation(String word, int paymentIndex, int transactionTypeIndex) {
            this.word = word;
            this.paymentIndex = paymentIndex;
            this.transactionTypeIndex = transactionTypeIndex;
        }

        String label() {
            return "TS " + word;
        }
    }

    /**
     * 다중 회원 TS 지급/회수. 한 트랜잭션: 하나라도 실패(예외)하면 멱등 선점 행까지 전체 롤백.
     * 같은 멱등키 + 같은 요청이 이미 성공했으면 잔액을 건드리지 않고 "이미 처리된 요청"을 반환한다.
     */
    @Transactional
    public BulkPaymentResult processBulk(
            Operation operation,
            List<MemberAssetTransactionRequest.MemberTarget> members,
            Integer amount,
            String reason,
            String adminUserId,
            String idempotencyKey) {
        // 컨트롤러가 400으로 먼저 막는다. 서비스 단독 호출 대비 방어적 재확인.
        String key = normalizeSearchKeyword(idempotencyKey);
        if (key == null) {
            throw new IllegalStateException("멱등키 누락");
        }
        if (claimIdempotency(operation, members, amount, reason, adminUserId, key)) {
            List<PaymentResult> replay = members.stream()
                .map(member -> new PaymentResult(member.getUserId(), true, "이미 처리된 요청"))
                .collect(Collectors.toList());
            return new BulkPaymentResult("이미 처리된 요청", replay);
        }

        log.info("{} 시작: admin={}, members={}, amount={}", operation.label(), adminUserId, members.size(), amount);
        List<PaymentResult> results = new ArrayList<>(members.size());
        for (MemberAssetTransactionRequest.MemberTarget member : members) {
            results.add(applyOne(operation, member.getUserId(), amount, reason, adminUserId, key));
        }

        String message = "모든 " + operation.label() + " 처리 완료";
        int marked = idempotencyRepository.updateStatus(
            adminUserId, operation.name(), key, IDEMPOTENCY_SUCCEEDED, message, LocalDateTime.now());
        if (marked != 1) {
            // 선점 행이 사라졌으면 키가 PROCESSING으로 남아 재시도가 막힌다 → 잔액까지 전체 롤백
            throw new IllegalStateException("멱등 기록 성공 표시 실패: " + key);
        }
        return new BulkPaymentResult(message, results);
    }

    /**
     * 회원 1명 반영. 거래 로그 INSERT(UNIQUE: 구분+회원+키)를 먼저 해서,
     * 같은 키로 이미 반영된 회원(요청 내 중복 회원, TTL 만료 후 재요청)이면 잔액 갱신을 건너뛴다.
     * 잔액은 원자적 UPDATE(deposit + / withdrawal -)로 갱신해 lost update를 막는다.
     */
    private PaymentResult applyOne(
            Operation operation, String userId, Integer amount, String reason, String adminUserId, String key) {
        int insertedLogs = userCmLogRepository.insertLogWithIdempotencyKey(
            operation.paymentIndex, operation.transactionTypeIndex, adminUserId, userId, amount, reason, key);
        if (insertedLogs == 0) {
            if (userCmLogRepository.countLogByIdempotencyKey(operation.paymentIndex, userId, key) > 0) {
                log.info("이미 처리된 {} 스킵: userId={}", operation.label(), userId);
                return new PaymentResult(userId, true, "이미 처리된 요청");
            }
            // 키 중복이 아닌데 0건 = 관리자/대상 회원이 없음
            throw new IllegalStateException(operation.label() + " 거래 내역 기록 실패: " + userId);
        }

        int updatedRows = operation == Operation.PAYMENT
            ? userCmRepository.increaseCmDepositByUserId(userId, amount)
            : userCmRepository.decreaseCmWithdrawalByUserId(userId, amount);
        if (updatedRows != 1) {
            throw new IllegalStateException(operation.label() + " 잔액 갱신 실패: " + userId);
        }
        return new PaymentResult(userId, true, "처리 완료");
    }

    /**
     * 멱등키 선점. 반환값 true = 같은 요청이 이미 성공(재전송) → 처리 생략.
     * 신규 키면 PROCESSING 행을 INSERT IGNORE로 선점하고 false.
     * 같은 키에 다른 요청 내용이거나 아직 처리 중이면 IdempotencyConflictException(409).
     */
    private boolean claimIdempotency(
            Operation operation,
            List<MemberAssetTransactionRequest.MemberTarget> members,
            Integer amount,
            String reason,
            String adminUserId,
            String key) {
        String operationType = operation.name();
        String fingerprint = createRequestFingerprint(operationType, members, amount, reason, adminUserId);
        LocalDateTime now = LocalDateTime.now();
        AssetTransactionIdempotency existing = idempotencyRepository
            .findByAdminUserIdAndOperationTypeAndIdempotencyKey(adminUserId, operationType, key)
            .orElse(null);

        // TTL(24h) 지난 기록은 삭제 후 새 요청으로 처리
        if (existing != null && existing.getExpiresAt() != null && existing.getExpiresAt().isBefore(now)) {
            idempotencyRepository.delete(existing);
            idempotencyRepository.flush();
            existing = null;
        }

        if (existing == null) {
            int inserted = idempotencyRepository.insertIgnore(
                key, operationType, adminUserId, fingerprint, IDEMPOTENCY_PROCESSING,
                now, now, now.plus(IDEMPOTENCY_TTL));
            if (inserted == 1) {
                return false;
            }
            // 동시에 같은 키가 먼저 선점함
            existing = idempotencyRepository
                .findByAdminUserIdAndOperationTypeAndIdempotencyKey(adminUserId, operationType, key)
                .orElseThrow(() -> new IdempotencyConflictException("동일한 Idempotency-Key 요청이 아직 처리 중입니다."));
        }

        if (!fingerprint.equals(existing.getRequestFingerprint())) {
            throw new IdempotencyConflictException("동일한 Idempotency-Key로 다른 요청 내용을 처리할 수 없습니다.");
        }
        if (IDEMPOTENCY_SUCCEEDED.equals(existing.getStatus())) {
            log.info("이미 성공한 멱등 요청 스킵: operationType={}, idempotencyKey={}", operationType, key);
            return true;
        }
        throw new IdempotencyConflictException("동일한 Idempotency-Key 요청이 아직 처리 중입니다.");
    }

    private String createRequestFingerprint(
            String operationType,
            List<MemberAssetTransactionRequest.MemberTarget> members,
            Integer amount,
            String reason,
            String adminUserId) {
        String normalizedMembers = members.stream()
            .map(MemberAssetTransactionRequest.MemberTarget::getUserId)
            .map(String::trim)
            .sorted()
            .collect(Collectors.joining(","));
        String source = String.join("|",
            operationType,
            String.valueOf(amount),
            reason != null ? reason.trim() : "",
            adminUserId,
            normalizedMembers
        );
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(source.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fingerprint 생성 실패", e);
        }
    }

    /** 개별 회원 처리 결과 (JSON: userId, success, message) */
    public record PaymentResult(String userId, boolean success, String message) {}

    /** 다중 처리 결과. 실패는 예외로 전파되므로 여기 담긴 결과는 모두 성공이다. */
    public record BulkPaymentResult(String message, List<PaymentResult> results) {}

    public static class IdempotencyConflictException extends RuntimeException {
        public IdempotencyConflictException(String message) {
            super(message);
        }
    }
}
