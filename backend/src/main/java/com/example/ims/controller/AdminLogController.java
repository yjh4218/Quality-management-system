package com.example.ims.controller;

import com.example.ims.entity.AuditLog;
import com.example.ims.service.AuditLogService;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 데이터 생성·수정·삭제 이력(AuditLog)을 조회·감사하는 관리자 전용 REST 컨트롤러입니다.
 * [주요 역할] SHA-256 무결성 해시 기반 불변 감사 이력 조회 및 페이징 검색
 * [접근 권한/격리 정책] ROLE_ADMIN 전용 (물리적 삭제 엔드포인트 전면 제거됨)
 * [연관 서비스/화면] AuditLogService / LogManagementPage.jsx
 */
@Tag(name = "01-시스템 변경 감사로그", description = "불변 감사로그(AuditLog) 조회 및 아카이브 API")
@RestController
@RequestMapping("/api/admin/logs")
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class AdminLogController {

    private final AuditLogService auditLogService;

    /**
     * 시스템 변경 감사로그 목록/상세 조회 (getAllLogs)
     * - 주요 처리 흐름: 시스템 변경 감사로그 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('logs', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 변경 감사로그 목록/상세 조회 (getAllLogs)", description = "시스템 변경 감사로그 GET 엔드포인트(/) - 권한: @perm.can('logs', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('logs', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<org.springframework.data.domain.Page<AuditLog>> getAllLogs(
            @org.springframework.web.bind.annotation.RequestParam(required = false) String entityType,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String search,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String startDate,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String endDate,
            @org.springframework.data.web.PageableDefault(size = 50, sort = "modifiedAt", direction = org.springframework.data.domain.Sort.Direction.DESC) org.springframework.data.domain.Pageable pageable) {
        log.info("[DEBUG] Accessing Global Audit Logs. Params: entityType={}, search={}", entityType, search);
        return ResponseEntity.ok(auditLogService.searchLogs(entityType, search, startDate, endDate, com.example.ims.util.PageableUtils.clamp(pageable)));
    }

    @Operation(summary = "감사 로그 HMAC 체인 무결성 검증", description = "관리자 전용 감사 로그 해시 체인 검증 API")
    @GetMapping("/verify-chain")
    @PreAuthorize("@perm.can('logs', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, Object>> verifyChain() {
        return ResponseEntity.ok(auditLogService.verifyChain());
    }

    @org.springframework.web.bind.annotation.PostMapping("/{logId}/restore")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> restoreFromLog(@org.springframework.web.bind.annotation.PathVariable Long logId, @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        auditLogService.restoreFromLog(logId, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }
}
