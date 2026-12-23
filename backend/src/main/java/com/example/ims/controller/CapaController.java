package com.example.ims.controller;

import com.example.ims.dto.*;
import com.example.ims.entity.CapaCategory;
import com.example.ims.entity.CapaRiskLevel;
import com.example.ims.entity.CapaSourceType;
import com.example.ims.entity.CapaStatus;
import com.example.ims.service.CapaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] NCR·클레임·심사·변경 등 5대 결함 소스 연계 시정 및 예방조치(CAPA)를 관리합니다.
 * [주요 역할] 5-Why/Fishbone 6M 원인분석, 조치과제 CRUD, 유효성 검증 및 미검증 종결 차단 가드
 * [접근 권한/격리 정책] @perm.can('capaManagement', ...) 기반 사내 품질·관리자 권한 통제
 * [연관 서비스/화면] CapaService / CapaManagementPage.jsx
 */
@Tag(name = "04-시정 및 예방조치(CAPA)", description = "ISO 13485 §8.5 / 21 CFR 820.100 기반 CAPA 워크플로 및 효과성 검증 API")
@RestController
@RequestMapping("/api/capa")
@RequiredArgsConstructor
public class CapaController {

    private final CapaService capaService;

    /**
     * 6대 핵심 KPI 요약 조회
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 통계/KPI 조회 (getKpiSummary)", description = "시정 및 예방조치(CAPA) GET 엔드포인트(/kpis) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('VIEW_CAPA')")
    @GetMapping("/kpis")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('VIEW_CAPA')")
    public ResponseEntity<CapaKpiResponse> getKpiSummary() {
        return ResponseEntity.ok(capaService.getKpiSummary());
    }

    /**
     * 다차원 검색 및 페이징 목록 조회
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 목록/상세 조회 (searchCapas)", description = "시정 및 예방조치(CAPA) GET 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('VIEW_CAPA')")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('VIEW_CAPA')")
    public ResponseEntity<Page<CapaResponse>> searchCapas(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) CapaSourceType sourceType,
            @RequestParam(required = false) CapaStatus status,
            @RequestParam(required = false) CapaCategory category,
            @RequestParam(required = false) CapaRiskLevel riskLevel,
            @RequestParam(required = false) String assignedTo,
            @RequestParam(required = false) Boolean overdueOnly,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<CapaResponse> response = capaService.searchCapas(
                keyword, sourceType, status, category, riskLevel, assignedTo, overdueOnly, startDate, endDate, pageRequest
        );
        return ResponseEntity.ok(response);
    }

    /**
     * 상세 조회
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 목록/상세 조회 (getCapaById)", description = "시정 및 예방조치(CAPA) GET 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('VIEW_CAPA')")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('VIEW_CAPA')")
    public ResponseEntity<CapaResponse> getCapaById(@PathVariable Long id) {
        return ResponseEntity.ok(capaService.getCapaById(id));
    }

    /**
     * 신규 CAPA 발의/등록
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 신규 등록/제출 (createCapa)", description = "시정 및 예방조치(CAPA) POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    public ResponseEntity<CapaResponse> createCapa(
            @Valid @RequestBody CapaCreateRequest request,
            Authentication auth) {
        String username = (auth != null) ? auth.getName() : "system";
        CapaResponse response = capaService.createCapa(request, username);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * 근본원인 분석 (5-Why & Fishbone) 기록
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 전체 수정 (recordRootCause)", description = "시정 및 예방조치(CAPA) PUT 엔드포인트(/{id}/root-cause) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    @PutMapping("/{id}/root-cause")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    public ResponseEntity<CapaResponse> recordRootCause(
            @PathVariable Long id,
            @Valid @RequestBody CapaRootCauseRequest request,
            Authentication auth) {
        String username = (auth != null) ? auth.getName() : "system";
        return ResponseEntity.ok(capaService.recordRootCause(id, request, username));
    }

    /**
     * 조치과제 추가
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 신규 등록/제출 (addActionItem)", description = "시정 및 예방조치(CAPA) POST 엔드포인트(/{id}/actions) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    @PostMapping("/{id}/actions")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    public ResponseEntity<CapaActionItemResponse> addActionItem(
            @PathVariable Long id,
            @Valid @RequestBody CapaActionItemRequest request,
            Authentication auth) {
        String username = (auth != null) ? auth.getName() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(capaService.addActionItem(id, request, username));
    }

    /**
     * 조치과제 수정
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 수정/상태 전이 (updateActionItem)", description = "시정 및 예방조치(CAPA) PUT 엔드포인트(/actions/{itemId}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    @PutMapping("/actions/{itemId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    public ResponseEntity<CapaActionItemResponse> updateActionItem(
            @PathVariable Long itemId,
            @Valid @RequestBody CapaActionItemRequest request,
            Authentication auth) {
        String username = (auth != null) ? auth.getName() : "system";
        return ResponseEntity.ok(capaService.updateActionItem(itemId, request, username));
    }

    /**
     * 조치과제 완료 검증
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 전체 수정 (verifyActionItem)", description = "시정 및 예방조치(CAPA) PUT 엔드포인트(/actions/{itemId}/verify) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    @PutMapping("/actions/{itemId}/verify")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    public ResponseEntity<CapaActionItemResponse> verifyActionItem(
            @PathVariable Long itemId,
            @RequestParam(required = false) String verifiedBy,
            @RequestParam(required = false) String notes,
            Authentication auth) {
        String username = (auth != null) ? auth.getName() : "system";
        return ResponseEntity.ok(capaService.verifyActionItem(itemId, verifiedBy, notes, username));
    }

    @Operation(summary = "조치과제 취소 요청 (사유 필수, 다른 직책자의 승인 필요)")
    @PostMapping("/actions/{itemId}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    public ResponseEntity<com.example.ims.entity.RecordCancellationRequest> cancelActionItem(
            @PathVariable Long itemId, @RequestBody java.util.Map<String, String> body, Authentication auth) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(capaService.requestActionItemCancel(itemId, body.get("reason"), auth.getName()));
    }

    /**
     * 효과성 검증 (Effectiveness Review) 수행
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 전체 수정 (evaluateEffectiveness)", description = "시정 및 예방조치(CAPA) PUT 엔드포인트(/{id}/effectiveness) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    @PutMapping("/{id}/effectiveness")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    public ResponseEntity<CapaResponse> evaluateEffectiveness(
            @PathVariable Long id,
            @Valid @RequestBody CapaEffectivenessRequest request,
            Authentication auth) {
        String username = (auth != null) ? auth.getName() : "system";
        return ResponseEntity.ok(capaService.evaluateEffectiveness(id, request, username));
    }

    /**
     * 최종 종결 (Closure)
     */
    @Operation(summary = "시정 및 예방조치(CAPA) 전체 수정 (closeCapa)", description = "시정 및 예방조치(CAPA) PUT 엔드포인트(/{id}/close) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    @PutMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    public ResponseEntity<CapaResponse> closeCapa(
            @PathVariable Long id,
            @Valid @RequestBody CapaCloseRequest request,
            Authentication auth) {
        String username = (auth != null) ? auth.getName() : "system";
        return ResponseEntity.ok(capaService.closeCapa(id, request, username));
    }

    // ─── 취소 요청 · 승인 (4-5) ───

    @Operation(summary = "취소 요청 이력 조회")
    @GetMapping("/{id}/cancellation-requests")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'USER') or hasAuthority('VIEW_CAPA')")
    public ResponseEntity<java.util.List<com.example.ims.entity.RecordCancellationRequest>> getCancellationHistory(
            @PathVariable Long id) {
        return ResponseEntity.ok(capaService.getCancellationHistory(id));
    }

    @Operation(summary = "취소 요청 (사유 필수)")
    @PostMapping("/{id}/cancellation-requests")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or hasAuthority('MANAGE_CAPA')")
    public ResponseEntity<com.example.ims.entity.RecordCancellationRequest> requestCancellation(
            @PathVariable Long id, @RequestBody java.util.Map<String, String> body, Authentication auth) {
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(capaService.requestCancellation(id, body.get("reason"), auth.getName()));
    }

    @Operation(summary = "취소 승인 (요청자·작성자 본인 불가)")
    @PostMapping("/{id}/cancellation-requests/{requestId}/approve")
    @PreAuthorize("hasAnyRole('QUALITY', 'RESPONSIBLE_SALES')")
    public ResponseEntity<CapaResponse> approveCancellation(
            @PathVariable Long id, @PathVariable Long requestId,
            @RequestBody(required = false) java.util.Map<String, String> body, Authentication auth) {
        return ResponseEntity.ok(capaService.approveCancellation(
                id, requestId, body == null ? null : body.get("comment"), auth.getName()));
    }

    @Operation(summary = "취소 반려 (의견 필수)")
    @PostMapping("/{id}/cancellation-requests/{requestId}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES')")
    public ResponseEntity<com.example.ims.entity.RecordCancellationRequest> rejectCancellation(
            @PathVariable Long id, @PathVariable Long requestId,
            @RequestBody java.util.Map<String, String> body, Authentication auth) {
        return ResponseEntity.ok(capaService.rejectCancellation(id, requestId, body.get("comment"), auth.getName()));
    }
}
