package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.entity.ChangeCategory;
import com.example.ims.entity.ChangeStatus;
import com.example.ims.entity.ChangeUrgency;
import com.example.ims.service.ChangeControlService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 🔄 변경관리 (Change Control) REST API 컨트롤러
 * ISO 13485:2016 §7.3.9 / ISO 22716:2007 §11 / 21 CFR 820.70
 */
/**
 * [기능 정의] 원료·공정·포장·설비·문서 변경 요청부터 영향평가, CCB 의결, 효과성 검증까지 관리합니다.
 * [주요 역할] 변경안 상신, 영향평가 등록, CCB 위원회 심의 의결, 실행과제 추적
 * [접근 권한/격리 정책] @perm.can('changeControl', ...) 기반 품질·관리자 통제
 * [연관 서비스/화면] ChangeControlService / ChangeControlManagementPage.jsx
 */
@Tag(name = "04-변경관리(Change Control)", description = "ISO 13485 §7.3.9 / 21 CFR 820.70 기반 5분류 변경 영향평가 및 CCB 심의 API")
@RestController
@RequestMapping("/api/quality/change-controls")
@RequiredArgsConstructor
public class ChangeControlController {

    private final ChangeControlService service;

    // =========================================================================
    // 1. 변경요청서 (Change Requests)
    // =========================================================================

    /**
     * 변경관리(Change Control) 목록/상세 조회 (getChangeRequests)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 목록/상세 조회 (getChangeRequests)", description = "변경관리(Change Control) GET 엔드포인트(/requests) - 권한: @perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/requests")
    @PreAuthorize("@perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<Page<ChangeRequestResponse>> getChangeRequests(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) ChangeCategory category,
            @RequestParam(required = false) ChangeUrgency urgency,
            @RequestParam(required = false) ChangeStatus status,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return ResponseEntity.ok(service.getChangeRequests(keyword, category, urgency, status, page, size));
        }
        return ResponseEntity.ok(service.getChangeRequests(keyword, category, urgency, status, startDate, endDate, page, size));
    }

    /**
     * 변경관리(Change Control) 목록/상세 조회 (getChangeRequestById)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 목록/상세 조회 (getChangeRequestById)", description = "변경관리(Change Control) GET 엔드포인트(/requests/{id}) - 권한: @perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/requests/{id}")
    @PreAuthorize("@perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<ChangeRequestResponse> getChangeRequestById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getChangeRequestById(id));
    }

    /**
     * 변경관리(Change Control) 신규 등록/제출 (createChangeRequest)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 신규 등록/제출 (createChangeRequest)", description = "변경관리(Change Control) POST 엔드포인트(/requests) - 권한: @perm.can('changeControl', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/requests")
    @PreAuthorize("@perm.can('changeControl', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ChangeRequestResponse> createChangeRequest(
            @Valid @RequestBody ChangeRequestRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createChangeRequest(request, username));
    }

    /**
     * 변경관리(Change Control) 수정/상태 전이 (updateChangeRequest)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 수정/상태 전이 (updateChangeRequest)", description = "변경관리(Change Control) PUT 엔드포인트(/requests/{id}) - 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/requests/{id}")
    @PreAuthorize("@perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ChangeRequestResponse> updateChangeRequest(
            @PathVariable Long id,
            @Valid @RequestBody ChangeRequestRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateChangeRequest(id, request, username));
    }

    /**
     * 변경관리(Change Control) 삭제/복구 (deleteChangeRequest)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 삭제/복구 (deleteChangeRequest)", description = "변경관리(Change Control) DELETE 엔드포인트(/requests/{id}) - 권한: @perm.can('changeControl', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/requests/{id}")
    @PreAuthorize("@perm.can('changeControl', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> deleteChangeRequest(
            @PathVariable Long id,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteChangeRequest(id, username);
        return ResponseEntity.noContent().build();
    }

    /**
     * 변경관리(Change Control) 통계/KPI 등록/처리 (transitionStatus)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 통계/KPI 등록/처리 (transitionStatus)", description = "변경관리(Change Control) POST 엔드포인트(/requests/{id}/transition) - 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/requests/{id}/transition")
    @PreAuthorize("@perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ChangeRequestResponse> transitionStatus(
            @PathVariable Long id,
            @RequestParam ChangeStatus nextStatus,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.transitionStatus(id, nextStatus, username));
    }

    // =========================================================================
    // 2. CCB 심의 및 효과성 평가
    // =========================================================================

    /**
     * 변경관리(Change Control) 등록/처리 (reviewCcb)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 등록/처리 (reviewCcb)", description = "변경관리(Change Control) POST 엔드포인트(/requests/{id}/ccb-review) - 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/requests/{id}/ccb-review")
    @PreAuthorize("@perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ChangeRequestResponse> reviewCcb(
            @PathVariable Long id,
            @Valid @RequestBody CcbReviewRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.reviewCcb(id, request, username));
    }

    /**
     * 변경관리(Change Control) 등록/처리 (evaluateEffectiveness)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 등록/처리 (evaluateEffectiveness)", description = "변경관리(Change Control) POST 엔드포인트(/requests/{id}/effectiveness) - 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/requests/{id}/effectiveness")
    @PreAuthorize("@perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ChangeRequestResponse> evaluateEffectiveness(
            @PathVariable Long id,
            @Valid @RequestBody ChangeEffectivenessRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.evaluateEffectiveness(id, request, username));
    }

    // =========================================================================
    // 3. 실행 조치과제 (Change Action Items)
    // =========================================================================

    /**
     * 변경관리(Change Control) 목록/상세 조회 (getActionItems)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 목록/상세 조회 (getActionItems)", description = "변경관리(Change Control) GET 엔드포인트(/requests/{id}/action-items) - 권한: @perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/requests/{id}/action-items")
    @PreAuthorize("@perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<List<ChangeActionItemResponse>> getActionItems(@PathVariable Long id) {
        return ResponseEntity.ok(service.getActionItems(id));
    }

    /**
     * 변경관리(Change Control) 신규 등록/제출 (addActionItem)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 신규 등록/제출 (addActionItem)", description = "변경관리(Change Control) POST 엔드포인트(/requests/{id}/action-items) - 권한: @perm.can('changeControl', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/requests/{id}/action-items")
    @PreAuthorize("@perm.can('changeControl', 'CREATE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ChangeActionItemResponse> addActionItem(
            @PathVariable Long id,
            @Valid @RequestBody ChangeActionItemRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addActionItem(id, request, username));
    }

    /**
     * 변경관리(Change Control) 수정/상태 전이 (updateActionItem)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 수정/상태 전이 (updateActionItem)", description = "변경관리(Change Control) PUT 엔드포인트(/requests/{id}/action-items/{itemId}) - 권한: @perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/requests/{id}/action-items/{itemId}")
    @PreAuthorize("@perm.can('changeControl', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ChangeActionItemResponse> updateActionItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @Valid @RequestBody ChangeActionItemRequest request,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        return ResponseEntity.ok(service.updateActionItem(id, itemId, request, username));
    }

    /**
     * 변경관리(Change Control) 삭제/복구 (deleteActionItem)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 삭제/복구 (deleteActionItem)", description = "변경관리(Change Control) DELETE 엔드포인트(/requests/{id}/action-items/{itemId}) - 권한: @perm.can('changeControl', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/requests/{id}/action-items/{itemId}")
    @PreAuthorize("@perm.can('changeControl', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> deleteActionItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "system";
        service.deleteActionItem(id, itemId, username);
        return ResponseEntity.noContent().build();
    }

    // =========================================================================
    // 4. 6대 KPI 요약 통계
    // =========================================================================

    /**
     * 변경관리(Change Control) 통계/KPI 조회 (getChangeControlKpis)
     * - 주요 처리 흐름: 변경관리(Change Control) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "변경관리(Change Control) 통계/KPI 조회 (getChangeControlKpis)", description = "변경관리(Change Control) GET 엔드포인트(/kpi) - 권한: @perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    @GetMapping("/kpi")
    @PreAuthorize("@perm.can('changeControl', 'VIEW') or hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<ChangeControlKpiResponse> getChangeControlKpis() {
        return ResponseEntity.ok(service.getChangeControlKpis());
    }
}
