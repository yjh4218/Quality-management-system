package com.example.ims.controller;

import com.example.ims.config.RoleConstants;
import com.example.ims.entity.ManufacturerAudit;
import com.example.ims.service.ManufacturerAuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;
import com.example.ims.util.UploadType;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 정기 제조사 품질감사(Audit) 결과 등록, 항목별 점수 집계, 등급 산정 및 보고서 출력을 처리합니다.
 * [주요 역할] 감사 실시 등록/수정, 대시보드 점수 추이, Apache POI 엑셀 감사보고서 다운로드
 * [접근 권한/격리 정책] 사내 품질/감사 권한자 등록·승인, 제조사는 자사 공개 평가 결과만 열람 가능
 * [연관 서비스/화면] ManufacturerAuditService / ManufacturerAuditPage.jsx, ManufacturerAuditDashboard.jsx
 */
@Tag(name = "03-제조사 정기 품질감사", description = "협력사 현장 품질평가 실사 채점, 이력 비교, 대시보드 및 엑셀 보고서 API")
@RestController
@RequestMapping("/api/manufacturer-audits")
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class ManufacturerAuditController {

    private final ManufacturerAuditService auditService;
    private final com.example.ims.service.FileStorageService fileStorageService;

    private final com.example.ims.repository.UserRepository userRepository;

    private com.example.ims.entity.User getUser(Authentication authentication) {
        if (authentication == null) return null;
        return userRepository.findByUsername(authentication.getName()).orElse(null);
    }

    /**
     * 제조사 정기 품질감사 목록/상세 조회 (searchAudits)
     * - 주요 처리 흐름: 제조사 정기 품질감사 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 정기 품질감사 목록/상세 조회 (searchAudits)", description = "제조사 정기 품질감사 GET 엔드포인트(/search) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')")
    @GetMapping("/search")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')")
    public ResponseEntity<List<ManufacturerAudit>> searchAudits(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String manufacturerName,
            @RequestParam(required = false) String manufacturerCode,
            @RequestParam(required = false) String grade) {
        
        com.example.ims.entity.User user = getUser(authentication);
        if (user != null && (user.getRole().contains(RoleConstants.MANUFACTURER) || "제조사".equals(user.getDepartment()))) {
            String mfrName = user.getManufacturer() != null ? user.getManufacturer().getName() : user.getCompanyName();
            manufacturerName = com.example.ims.service.ManufacturerScope.filterName(mfrName);
        }

        return ResponseEntity.ok(auditService.searchAudits(startDate, endDate, manufacturerName, manufacturerCode, grade));
    }

    /**
     * 제조사 정기 품질감사 신규 등록/제출 (createAudit)
     * - 주요 처리 흐름: 제조사 정기 품질감사 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 정기 품질감사 신규 등록/제출 (createAudit)", description = "제조사 정기 품질감사 POST 엔드포인트(/) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'EDIT')")
    @PostMapping
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'EDIT')")
    public ResponseEntity<ManufacturerAudit> createAudit(@jakarta.validation.Valid @RequestBody ManufacturerAudit audit, Authentication authentication) {
        if (authentication != null) {
            audit.setModifierInfo(authentication.getName());
        }
        return ResponseEntity.ok(auditService.saveAudit(audit));
    }


    /**
     * 제조사 정기 품질감사 파일 업로드/서빙 (uploadPhoto)
     * - 주요 처리 흐름: 제조사 정기 품질감사 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 정기 품질감사 파일 업로드/서빙 (uploadPhoto)", description = "제조사 정기 품질감사 POST 엔드포인트(/upload-photo) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'EDIT')")
    @PostMapping("/upload-photo")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'EDIT')")
    public ResponseEntity<String> uploadPhoto(@RequestParam("file") org.springframework.web.multipart.MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("File is empty");
        }
        // 3MB limit as requested
        if (file.getSize() > 3 * 1024 * 1024) {
            return ResponseEntity.badRequest().body("파일 크기는 3MB를 초과할 수 없습니다.");
        }

        String fileName = fileStorageService.storeFile(file, UploadType.AUDIT_PHOTO, "audit_photo");
        return ResponseEntity.ok("/uploads/" + fileName);
    }

    private boolean isUserForbiddenForAudit(com.example.ims.entity.User user, Long auditId) {
        if (user == null) return false;
        boolean isMfr = (user.getRole() != null && user.getRole().contains(RoleConstants.MANUFACTURER))
                || "제조사".equals(user.getDepartment());
        if (!isMfr) return false;

        ManufacturerAudit audit = auditService.getAuditById(auditId).orElse(null);
        if (audit == null) return true; // not found treated as inaccessible or not found

        String callerMfr = user.getManufacturer() != null ? user.getManufacturer().getName() : user.getCompanyName();
        String auditMfr = audit.getManufacturer() != null ? audit.getManufacturer().getName() : null;

        return callerMfr == null || auditMfr == null || !callerMfr.trim().equalsIgnoreCase(auditMfr.trim());
    }

    /**
     * 제조사 정기 품질감사 수정/상태 전이 (updateAudit)
     * - 주요 처리 흐름: 제조사 정기 품질감사 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 정기 품질감사 수정/상태 전이 (updateAudit)", description = "제조사 정기 품질감사 PUT 엔드포인트(/{id}) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'EDIT')")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'EDIT')")
    public ResponseEntity<ManufacturerAudit> updateAudit(@PathVariable Long id, @jakarta.validation.Valid @RequestBody ManufacturerAudit audit, Authentication authentication) {
        com.example.ims.entity.User user = getUser(authentication);
        if (user != null && ((user.getRole() != null && user.getRole().contains(RoleConstants.MANUFACTURER)) || "제조사".equals(user.getDepartment()))) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        if (authentication != null) {
            audit.setModifierInfo(authentication.getName());
        }
        audit.setId(id);
        return ResponseEntity.ok(auditService.saveAudit(audit));
    }

    /**
     * 제조사 정기 품질감사 삭제/복구 (deleteAudit)
     * - 주요 처리 흐름: 제조사 정기 품질감사 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 정기 품질감사 삭제/복구 (deleteAudit)", description = "제조사 정기 품질감사 DELETE 엔드포인트(/{id}) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'DELETE')")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'DELETE')")
    public ResponseEntity<Void> deleteAudit(@PathVariable Long id, Authentication authentication) {
        com.example.ims.entity.User user = getUser(authentication);
        if (user != null && ((user.getRole() != null && user.getRole().contains(RoleConstants.MANUFACTURER)) || "제조사".equals(user.getDepartment()))) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        auditService.deleteAudit(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * 제조사 정기 품질감사 목록/상세 조회 (getAuditHistory)
     * - 주요 처리 흐름: 제조사 정기 품질감사 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 정기 품질감사 목록/상세 조회 (getAuditHistory)", description = "제조사 정기 품질감사 GET 엔드포인트(/{id}/history) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')")
    @GetMapping("/{id}/history")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')")
    public ResponseEntity<?> getAuditHistory(@PathVariable Long id, Authentication authentication) {
        com.example.ims.entity.User user = getUser(authentication);
        if (isUserForbiddenForAudit(user, id)) {
            log.warn("[SECURITY] Manufacturer user '{}' unauthorized audit history access attempt for Audit ID: {}",
                    user != null ? user.getUsername() : "unknown", id);
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(auditService.getAuditHistory(id));
    }

    /**
     * [고도화 12] Audit 결과를 Excel로 내보냅니다.
     */
    @Operation(summary = "제조사 정기 품질감사 파일/문서 내보내기 (exportExcel)", description = "제조사 정기 품질감사 GET 엔드포인트(/{id}/export/excel) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')")
    @GetMapping("/{id}/export/excel")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')")
    public ResponseEntity<?> exportExcel(@PathVariable Long id, Authentication authentication) {
        try {
            com.example.ims.entity.User user = getUser(authentication);
            if (isUserForbiddenForAudit(user, id)) {
                log.warn("[SECURITY] Manufacturer user '{}' unauthorized audit excel export attempt for Audit ID: {}",
                        user != null ? user.getUsername() : "unknown", id);
                return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
            }

            log.info("[EXPORT] Generating Audit Excel for ID: {}", id);
            byte[] excel = auditService.generateAuditExcel(id);
            return ResponseEntity.ok()
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Audit_Report_" + id + ".xlsx")
                    .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excel);
        } catch (Exception e) {
            log.error("[EXPORT] Excel Export failed for audit {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(java.util.Map.of("message", "Excel 생성 중 오류가 발생했습니다: " + e.getMessage()));
        }
    }

    /**
     * 제조사 정기 품질감사 파일/문서 내보내기 (exportAuditsExcel)
     * - 주요 처리 흐름: 제조사 정기 품질감사 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 정기 품질감사 파일/문서 내보내기 (exportAuditsExcel)", description = "제조사 정기 품질감사 GET 엔드포인트(/export/excel) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')")
    @GetMapping("/export/excel")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasRole(T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME) or @perm.can('manufacturerAudits', 'VIEW')")
    public ResponseEntity<?> exportAuditsExcel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String manufacturerName,
            @RequestParam(required = false) String manufacturerCode,
            @RequestParam(required = false) String grade,
            Authentication authentication) {
        try {
            com.example.ims.entity.User user = getUser(authentication);
            if (user != null && ((user.getRole() != null && user.getRole().contains(RoleConstants.MANUFACTURER)) || "제조사".equals(user.getDepartment()))) {
                String mfrName = user.getManufacturer() != null ? user.getManufacturer().getName() : user.getCompanyName();
                manufacturerName = com.example.ims.service.ManufacturerScope.filterName(mfrName);
            }

            String username = authentication != null ? authentication.getName() : "anonymous";
            log.info("[EXPORT] Generating Bulk Audit Excel for user: {}", username);
            byte[] excel = auditService.exportAuditsExcel(startDate, endDate, manufacturerName, manufacturerCode, grade, username);
            return ResponseEntity.ok()
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Manufacturer_Audits_" + LocalDate.now() + ".xlsx")
                    .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excel);
        } catch (Exception e) {
            log.error("[EXPORT] Bulk Excel Export failed: {}", e.getMessage(), e);
            return ResponseEntity.status(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(java.util.Map.of("message", "Excel 생성 중 오류가 발생했습니다: " + e.getMessage()));
        }
    }
}
