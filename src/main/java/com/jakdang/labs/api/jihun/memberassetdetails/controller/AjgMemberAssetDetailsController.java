package com.jakdang.labs.api.jihun.memberassetdetails.controller;

import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetDetailsResponseDto;
import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetDetailsSearchDto;
import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetTransactionRequest;
import com.jakdang.labs.api.jihun.memberassetdetails.service.AjgMemberAssetDetailsService;
import com.jakdang.labs.api.jihun.memberassetdetails.service.AjgMemberAssetDetailsService.Operation;
import com.jakdang.labs.api.auth.dto.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/memberassetdetails")
@RequiredArgsConstructor
@Slf4j
public class AjgMemberAssetDetailsController {
    
    private final AjgMemberAssetDetailsService ajgMemberAssetDetailsService;
    
    @GetMapping
    public ResponseEntity<Page<MemberAssetDetailsResponseDto>> getMemberAssetDetails(
            @RequestParam(name = "page", defaultValue = "0") Integer page,
            @RequestParam(name = "size", defaultValue = "25") Integer size) {
        
        // 최대 크기 제한 (메모리 보호)
        int maxSize = 100000;
        if (size != null && size > maxSize) {
            size = maxSize;
        }
        
        // 요청된 크기 우선 사용, 기본값 25
        int actualSize = size != null && size > 0 ? size : 25;
        MemberAssetDetailsSearchDto.PaginationInfo paginationInfo = new MemberAssetDetailsSearchDto.PaginationInfo(page, actualSize);
        MemberAssetDetailsSearchDto searchDto = new MemberAssetDetailsSearchDto(null, paginationInfo);
        
        Page<MemberAssetDetailsResponseDto> result = ajgMemberAssetDetailsService.searchMemberAssetDetails(searchDto);
        return ResponseEntity.ok(result);
    }
    
    @PostMapping("/search")
    public ResponseEntity<Page<MemberAssetDetailsResponseDto>> searchMemberAssetDetails(
            @RequestBody MemberAssetDetailsSearchDto searchDto) {
        Page<MemberAssetDetailsResponseDto> result = ajgMemberAssetDetailsService.searchMemberAssetDetails(searchDto);
        return ResponseEntity.ok(result);
    }
    
    @GetMapping("/search")
    public ResponseEntity<Page<MemberAssetDetailsResponseDto>> searchMemberAssetDetailsGet(
            @RequestParam(required = false) String userEmail,
            @RequestParam(required = false) String userName,
            @RequestParam(required = false) String userPhone,
            @RequestParam(required = false) Integer userRoleIndex,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "25") Integer size) {
        
        // 최대 크기 제한 (메모리 보호)
        int maxSize = 100000;
        if (size != null && size > maxSize) {
            size = maxSize;
        }
        
        // 요청된 크기 우선 사용, 기본값 25
        int actualSize = size != null && size > 0 ? size : 25;
        MemberAssetDetailsSearchDto.SearchCriteria searchCriteria = new MemberAssetDetailsSearchDto.SearchCriteria(userEmail, userName, userPhone, userRoleIndex);
        MemberAssetDetailsSearchDto.PaginationInfo paginationInfo = new MemberAssetDetailsSearchDto.PaginationInfo(page, actualSize);
        MemberAssetDetailsSearchDto searchDto = new MemberAssetDetailsSearchDto(searchCriteria, paginationInfo);
        
        Page<MemberAssetDetailsResponseDto> result = ajgMemberAssetDetailsService.searchMemberAssetDetails(searchDto);
        return ResponseEntity.ok(result);
    }
    
    @GetMapping("/lookup/grades")
    public ResponseEntity<Map<String, Object>> getGrades() {
        try {
            List<Map<String, Object>> grades = ajgMemberAssetDetailsService.getUserRoles();
            return ResponseEntity.ok(Map.of("success", true, "data", grades));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "등급 조회 중 오류가 발생했습니다."));
        }
    }
    
    @PostMapping("/payment")
    public ResponseEntity<Map<String, Object>> processPayment(
            @RequestBody MemberAssetTransactionRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return processTransaction(Operation.PAYMENT, request, idempotencyKey, userDetails);
    }

    @PostMapping("/collection")
    public ResponseEntity<Map<String, Object>> processCollection(
            @RequestBody MemberAssetTransactionRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return processTransaction(Operation.COLLECTION, request, idempotencyKey, userDetails);
    }

    private ResponseEntity<Map<String, Object>> processTransaction(
            Operation operation,
            MemberAssetTransactionRequest request,
            String idempotencyKey,
            CustomUserDetails userDetails) {
        String invalid = validate(operation, request, idempotencyKey, userDetails);
        if (invalid != null) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", invalid));
        }
        try {
            AjgMemberAssetDetailsService.BulkPaymentResult result = ajgMemberAssetDetailsService.processBulk(
                operation, request.getMembers(), request.getAmount(), request.getReason(),
                userDetails.getUserId(), idempotencyKey);
            int total = result.results().size();
            // 실패는 예외로 전파(전체 롤백)되므로 여기 도달한 결과는 전원 성공.
            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", result.message(),
                "totalCount", total,
                "successCount", total,
                "failureCount", 0,
                "results", result.results()
            ));
        } catch (AjgMemberAssetDetailsService.IdempotencyConflictException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("success", false, "message", e.getMessage()));
        } catch (Exception e) {
            log.warn("TS {} 처리 실패(전체 롤백): {}", operation.word, e.getMessage(), e);
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "처리 중 오류가 발생했습니다: " + e.getMessage()));
        }
    }

    /** 요청 검증. 문제가 없으면 null, 있으면 400 메시지. */
    private String validate(
            Operation operation,
            MemberAssetTransactionRequest request,
            String idempotencyKey,
            CustomUserDetails userDetails) {
        Integer amount = request.getAmount();
        List<MemberAssetTransactionRequest.MemberTarget> members = request.getMembers();
        if (amount == null) {
            return operation.word + " 금액(amount)이 필요합니다.";
        }
        if (amount <= 0) {
            return operation.word + " 금액(amount)은 0보다 커야 합니다.";
        }
        // 멱등키 필수: 키 없으면 멱등 보호 없이 중복 반영 가능 → 거부
        if (idempotencyKey == null || idempotencyKey.trim().isEmpty()) {
            return "Idempotency-Key 헤더가 필요합니다.";
        }
        if (members == null || members.isEmpty()) {
            return "처리할 회원 목록이 필요합니다.";
        }
        if (members.stream().anyMatch(m -> m.getUserId() == null || m.getUserId().trim().isEmpty())) {
            return "회원 UUID(userId)가 비어 있는 요청이 있습니다.";
        }
        if (userDetails == null || userDetails.getUserId() == null || userDetails.getUserId().trim().isEmpty()) {
            return "로그인 사용자 정보를 확인할 수 없습니다.";
        }
        return null;
    }
}
