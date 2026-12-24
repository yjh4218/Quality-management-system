package com.example.ims.controller;

import com.example.ims.dto.ProductionAuditDTO;
import com.example.ims.service.ProductionAuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 생산감리(Production Audit) 컨트롤러.
 * [보안] 모든 엔드포인트에 역할 기반 접근 제어(RBAC)를 적용합니다.
 */
/**
 * [기능 정의] 신제품 초도 생산 시 6단계 실사 사진 감리 제출, 품질팀 검토/승인/반려 및 알림 발송을 담당합니다.
 * [주요 역할] 대기/전체 목록 조회, 감리 저장/승인/반려/공개 토글, 포장/채널 스티커 컨텍스트 조회, 알림 메일 발송
 * [접근 권한/격리 정책] ROLE_MANUFACTURER는 자사 품목 감리만 등록/조회 가능, 최종 승인/공개 전환은 품질/관리자 전용
 * [연관 서비스/화면] ProductionAuditService / ProductionAuditPage.jsx, ProductionAuditDrawer.jsx, ProductionAuditDashboardPage.jsx
 */
@Tag(name = "03-신제품 생산감리(사진 감리)", description = "6종 공정 사진(용기/단상자/적재/내외박스/팔레트) 등록·승인/반려·채널 스티커 가이드 API")
@RestController
@RequestMapping("/api/production-audits")
@RequiredArgsConstructor
@Slf4j
public class ProductionAuditController {
    private final ProductionAuditService service;

    /**
     * 감리 목록 조회 (모든 역할 허용)
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 목록/상세 조회 (getAllAudits)", description = "신제품 생산감리(사진 감리) GET 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    public ResponseEntity<List<ProductionAuditDTO>> getAllAudits(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String manufacturerName,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false, defaultValue = "false") boolean all) {
        return ResponseEntity.ok(service.getAllAudits(userDetails.getUsername(), manufacturerName, startDate, endDate, all));
    }

    /**
     * 신제품 생산감리(사진 감리) 목록/상세 조회 (getAuditById)
     * - 주요 처리 흐름: 신제품 생산감리(사진 감리) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 목록/상세 조회 (getAuditById)", description = "신제품 생산감리(사진 감리) GET 엔드포인트(/{id:\\d+}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @GetMapping("/{id:\\d+}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    public ResponseEntity<ProductionAuditDTO> getAuditById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.getAuditById(id, userDetails.getUsername()));
    }

    /**
     * 대기 중인 감리 목록 조회 (모든 역할 허용)
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 목록/상세 조회 (getAllPendingAudits)", description = "신제품 생산감리(사진 감리) GET 엔드포인트(/pending) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    public ResponseEntity<List<ProductionAuditDTO>> getAllPendingAudits(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String manufacturerName) {
        return ResponseEntity.ok(service.getPendingAudits(userDetails.getUsername(), manufacturerName));
    }

    /**
     * 품목코드 기준 포장사양서/BOM 조건부 노출 플래그 단건 조회
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 목록/상세 조회 (getPackagingContext)", description = "신제품 생산감리(사진 감리) GET 엔드포인트(/packaging-context/{itemCode}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @GetMapping("/packaging-context/{itemCode}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    public ResponseEntity<ProductionAuditService.PackagingAuditContext> getPackagingContext(
            @PathVariable String itemCode,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.getPackagingContextFor(itemCode, userDetails.getUsername()));
    }

    /**
     * 신규 감리 생성 (관리자, 품질팀 권한)
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 신규 등록/제출 (createAudit)", description = "신제품 생산감리(사진 감리) POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    public ResponseEntity<ProductionAuditDTO> createAudit(@jakarta.validation.Valid @RequestBody ProductionAuditDTO dto,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.createAudit(dto, userDetails.getUsername()));
    }

    /**
     * 감리 정보 수정 (관리자, 품질팀 권한)
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 수정/상태 전이 (updateAudit)", description = "신제품 생산감리(사진 감리) PUT 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    public ResponseEntity<ProductionAuditDTO> updateAudit(@PathVariable Long id, @jakarta.validation.Valid @RequestBody ProductionAuditDTO dto,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.updateAudit(id, dto, userDetails.getUsername()));
    }

    /**
     * 감리 삭제 (관리자, 품질팀 권한)
     * [무결성] 서비스 레이어에서 소프트 딜리트(is_deleted=true)로 처리됩니다.
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 삭제/복구 (deleteAudit)", description = "신제품 생산감리(사진 감리) DELETE 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    public ResponseEntity<Void> deleteAudit(@PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        service.deleteAudit(id, userDetails.getUsername());
        return ResponseEntity.noContent().build();
    }

    /**
     * 신제품 생산감리(사진 감리) 메일/독촉 발송 (getAuditEmailPreview)
     * - 주요 처리 흐름: 신제품 생산감리(사진 감리) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 메일/독촉 발송 (getAuditEmailPreview)", description = "신제품 생산감리(사진 감리) GET 엔드포인트(/{id}/email-preview) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES'), 제조사 제외")
    @GetMapping("/{id}/email-preview")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') and !@perm.isManufacturer()")
    public ResponseEntity<Map<String, String>> getAuditEmailPreview(@PathVariable String id) {
        return ResponseEntity.ok(service.getAuditEmailPreview(id));
    }

    /**
     * 신제품 생산감리(사진 감리) 메일/독촉 발송 (sendAuditCustomEmail)
     * - 주요 처리 흐름: 신제품 생산감리(사진 감리) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 메일/독촉 발송 (sendAuditCustomEmail)", description = "신제품 생산감리(사진 감리) POST 엔드포인트(/{id}/send-email) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES'), 제조사 제외")
    @PostMapping("/{id}/send-email")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, Object>> sendAuditCustomEmail(@PathVariable String id, @jakarta.validation.Valid @RequestBody com.example.ims.dto.AuditCustomEmailRequestDto emailRequest, @AuthenticationPrincipal UserDetails userDetails) {
        boolean isMock = service.sendAuditCustomEmail(id, emailRequest, userDetails);
        java.util.Map<String, Object> res = new java.util.HashMap<>();
        res.put("success", true);
        res.put("isMock", isMock);
        res.put("message", isMock ? "SMTP_NOT_CONFIGURED" : "EMAIL_SENT");
        return ResponseEntity.ok(res);
    }

    /**
     * 감리 변경 이력 조회 (ADMIN, QUALITY 허용)
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 목록/상세 조회 (getHistory)", description = "신제품 생산감리(사진 감리) GET 엔드포인트(/{id}/history) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<List<com.example.ims.entity.ProductionAuditHistory>> getHistory(@PathVariable Long id) {
        return ResponseEntity.ok(service.getHistory(id));
    }

    /**
     * 감리 공개/비공개 토글 (관리자, 품질팀 권한)
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 수정/상태 전이 (toggleProductDisclosure)", description = "신제품 생산감리(사진 감리) PATCH 엔드포인트(/pending/{itemCode}/disclosure) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PatchMapping("/pending/{itemCode}/disclosure")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    public ResponseEntity<Void> toggleProductDisclosure(
            @PathVariable String itemCode,
            @jakarta.validation.Valid @RequestBody com.example.ims.dto.ProductDisclosureUpdateDto body,
            @AuthenticationPrincipal UserDetails userDetails) {
        boolean isDisclosed = Boolean.TRUE.equals(body.isDisclosed());
        log.info("[CONTROLLER] Toggle Disclosure - ItemCode: {}, isDisclosed: {}", itemCode, isDisclosed);
        service.toggleProductDisclosure(itemCode, isDisclosed, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    /**
     * 신제품 생산감리(사진 감리) 파일/문서 내보내기 (exportAudits)
     * - 주요 처리 흐름: 신제품 생산감리(사진 감리) 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "신제품 생산감리(사진 감리) 파일/문서 내보내기 (exportAudits)", description = "신제품 생산감리(사진 감리) GET 엔드포인트(/export) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    public ResponseEntity<byte[]> exportAudits(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String manufacturerName,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false, defaultValue = "false") boolean all) throws java.io.IOException {
        
        String username = userDetails.getUsername();
        log.info(">>>> [EXPORT] Production Audit Excel - User: {}, FilterMfr: {}", username, manufacturerName);
        
        try {
            byte[] excelFile = service.exportAudits(username, manufacturerName, itemCode, productName, startDate, endDate, all);
            
            return ResponseEntity.ok()
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Production_Audit_Export.xlsx")
                    .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excelFile);
        } catch (Exception e) {
            log.error(">>>> [EXPORT] [ERROR] Production Audit Excel failed for user {}: {}", username, e.getMessage(), e);
            throw e;
        }
    }
}
