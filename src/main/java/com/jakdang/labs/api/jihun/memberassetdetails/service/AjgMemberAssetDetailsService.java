package com.jakdang.labs.api.jihun.memberassetdetails.service;

import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetDetailsResponseDto;
import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetDetailsSearchDto;
import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetTransactionRequest;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgMemberAssetDetailsCountRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgMemberAssetDetailsRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgUserCmLogRepository;
import com.jakdang.labs.api.jihun.memberassetdetails.repository.AjgUserCmRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.ArrayList;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AjgMemberAssetDetailsService {
    
    private final AjgMemberAssetDetailsRepository ajgMemberAssetDetailsRepository;
    private final AjgMemberAssetDetailsCountRepository ajgMemberAssetDetailsCountRepository;
    private final AjgUserCmLogRepository userCmLogRepository;
    private final AjgUserCmRepository userCmRepository;
    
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
        
        List<Object[]> results = ajgMemberAssetDetailsRepository.findMemberAssetDetails(
            userEmail,
            userName,
            userPhone,
            userRoleIndex,
            pageable
        );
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

    private String normalizeSearchKeyword(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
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
        dto.setTemporaryStoreCashValue(row[17] != null ? (String) row[17] : "0");
        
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
    
    public PaymentResult processPayment(
            String userId,
            Integer amount,
            String reason,
            String adminUserId,
            String idempotencyKey) {
        try {
            log.info("TS 지급 처리: {}, 금액: {}, 사유: {}", userId, amount, reason);

            if (idempotencyKey != null && !idempotencyKey.trim().isEmpty()) {
                String normalizedKey = idempotencyKey.trim();
                int insertedLogs = userCmLogRepository.insertPaymentLogWithIdempotencyKey(
                    adminUserId,
                    userId,
                    amount,
                    reason,
                    normalizedKey
                );

                if (insertedLogs == 0) {
                    int existingLogs = userCmLogRepository.countPaymentLogByIdempotencyKey(userId, normalizedKey);
                    if (existingLogs > 0) {
                        log.info("이미 처리된 지급 요청 스킵: userId={}, idempotencyKey={}", userId, normalizedKey);
                        return new PaymentResult(userId, true, "이미 처리된 요청");
                    }
                    throw new IllegalStateException("거래 내역 기록 실패: " + userId);
                }

                int updatedRows = userCmRepository.increaseCmDepositByUserId(userId, amount);
                if (updatedRows != 1) {
                    throw new IllegalStateException("회원 CM 잔액 갱신 실패: " + userId);
                }

                return new PaymentResult(userId, true, "처리 완료");
            }

            int updatedRows = userCmRepository.increaseCmDepositByUserId(userId, amount);
            if (updatedRows != 1) {
                throw new IllegalStateException("회원 CM 잔액 갱신 실패: " + userId);
            }

            int insertedLogs = userCmLogRepository.insertPaymentLog(adminUserId, userId, amount, reason);
            if (insertedLogs != 1) {
                throw new IllegalStateException("거래 내역 기록 실패: " + userId);
            }
            return new PaymentResult(userId, true, "처리 완료");
        } catch (Exception e) {
            log.error("TS 지급 처리 중 오류: {}", e.getMessage(), e);
            throw new RuntimeException("TS 지급 처리 중 오류: " + e.getMessage(), e);
        }
    }
    
    public boolean processCollection(String userId, Integer amount, String reason, String adminUserId) {
        try {
            log.info("TS 회수 처리: {}, 금액: {}, 사유: {}", userId, amount, reason);

            int updatedRows = userCmRepository.decreaseCmWithdrawalByUserId(userId, amount);
            if (updatedRows != 1) {
                throw new IllegalStateException("회원 CM 회수 갱신 실패: " + userId);
            }

            int insertedLogs = userCmLogRepository.insertCollectionLog(adminUserId, userId, amount, reason);
            if (insertedLogs != 1) {
                throw new IllegalStateException("회수 거래 내역 기록 실패: " + userId);
            }

            return true;
        } catch (Exception e) {
            log.error("TS 회수 처리 중 오류: {}", e.getMessage());
            throw new RuntimeException("TS 회수 처리 중 오류: " + e.getMessage(), e);
        }
    }
    
    /**
     * 전체 트랜잭션 방식의 다중 TS 지급 처리
     * 모든 회원이 성공해야만 커밋, 하나라도 실패하면 전체 롤백
     */
    @Transactional
    public BulkPaymentResult processBulkPaymentWithFullTransaction(
            List<MemberAssetTransactionRequest.MemberTarget> members,
            Integer amount,
            String reason,
            String adminUserId,
            String idempotencyKey) {
        String transactionId = UUID.randomUUID().toString();
        List<PaymentResult> results = new ArrayList<>();
        List<String> userIds = new ArrayList<>();
        
        log.info("=== 전체 트랜잭션 TS 지급 시작 ===");
        log.info("트랜잭션 ID: {}", transactionId);
        log.info("처리할 회원 수: {}", members.size());
        log.info("지급 금액: {}", amount);
        log.info("사유: {}", reason);
        
        try {
            log.info("=== TS 지급 처리 시작 ===");
            for (MemberAssetTransactionRequest.MemberTarget member : members) {
                String userId = member.getUserId();
                userIds.add(userId);
                
                log.info("회원 처리 시작: {}", userId);
                
                PaymentResult result = processPayment(userId, amount, reason, adminUserId, idempotencyKey);
                
                if (result.isSuccess()) {
                    results.add(result);
                    log.info("회원 처리 성공: {}", userId);
                } else {
                    String errorMsg = "회원 처리 실패: " + userId;
                    log.error(errorMsg);
                    throw new RuntimeException(errorMsg);
                }
            }
            
            log.info("=== 전체 트랜잭션 TS 지급 완료 ===");
            return new BulkPaymentResult(true, "모든 TS 지급 처리 완료", results);
            
        } catch (Exception e) {
            // 전체 롤백
            log.error("=== 전체 트랜잭션 롤백 ===");
            log.error("실패 원인: {}", e.getMessage());

            throw new RuntimeException("TS 지급 처리 실패: " + e.getMessage(), e);
        }
    }
    
    /**
     * 전체 트랜잭션 방식의 다중 TS 회수 처리
     * 모든 회원이 성공해야만 커밋, 하나라도 실패하면 전체 롤백
     */
    @Transactional
    public BulkPaymentResult processBulkCollectionWithFullTransaction(
            List<MemberAssetTransactionRequest.MemberTarget> members,
            Integer amount,
            String reason,
            String adminUserId) {
        String transactionId = UUID.randomUUID().toString();
        List<PaymentResult> results = new ArrayList<>();
        List<String> userIds = new ArrayList<>();
        
        log.info("=== 전체 트랜잭션 TS 회수 시작 ===");
        log.info("트랜잭션 ID: {}", transactionId);
        log.info("처리할 회원 수: {}", members.size());
        log.info("회수 금액: {}", amount);
        log.info("사유: {}", reason);
        
        try {
            log.info("=== TS 회수 처리 시작 ===");
            for (MemberAssetTransactionRequest.MemberTarget member : members) {
                String userId = member.getUserId();
                userIds.add(userId);

                log.info("회원 처리 시작: {}", userId);

                boolean result = processCollection(userId, amount, reason, adminUserId);
                
                if (result) {
                    results.add(new PaymentResult(userId, true, "처리 완료"));
                    log.info("회원 처리 성공: {}", userId);
                } else {
                    String errorMsg = "회원 처리 실패: " + userId;
                    log.error(errorMsg);
                    throw new RuntimeException(errorMsg);
                }
            }
            
            log.info("=== 전체 트랜잭션 TS 회수 완료 ===");
            return new BulkPaymentResult(true, "모든 TS 회수 처리 완료", results);
            
        } catch (Exception e) {
            // 전체 롤백
            log.error("=== 전체 트랜잭션 롤백 ===");
            log.error("실패 원인: {}", e.getMessage());

            throw new RuntimeException("TS 회수 처리 실패: " + e.getMessage(), e);
        }
    }
    
    /**
     * 개별 회원 처리 결과
     */
    public static class PaymentResult {
        private String userId;
        private boolean success;
        private String message;
        
        public PaymentResult(String userId, boolean success, String message) {
            this.userId = userId;
            this.success = success;
            this.message = message;
        }
        
        // Getters
        public String getUserId() { return userId; }
        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
    }
    
    /**
     * 전체 다중 처리 결과
     */
    public static class BulkPaymentResult {
        private boolean overallSuccess;
        private String message;
        private List<PaymentResult> results;
        private int totalCount;
        private int successCount;
        private int failureCount;
        
        public BulkPaymentResult(boolean overallSuccess, String message, List<PaymentResult> results) {
            this.overallSuccess = overallSuccess;
            this.message = message;
            this.results = results;
            this.totalCount = results.size();
            this.successCount = (int) results.stream().filter(r -> r.isSuccess()).count();
            this.failureCount = totalCount - successCount;
        }
        
        // Getters
        public boolean isOverallSuccess() { return overallSuccess; }
        public String getMessage() { return message; }
        public List<PaymentResult> getResults() { return results; }
        public int getTotalCount() { return totalCount; }
        public int getSuccessCount() { return successCount; }
        public int getFailureCount() { return failureCount; }
    }
} 
