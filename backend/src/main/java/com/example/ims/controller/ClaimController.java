package com.example.ims.controller;

import com.example.ims.dto.ClaimDashboardDto;
import com.example.ims.entity.Claim;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.ClaimService;
import com.example.ims.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.example.ims.entity.ClaimHistory;
import org.springframework.security.access.prepost.PreAuthorize;
import com.example.ims.util.UploadType;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 클레임(Claim) 관리 컨트롤러.
 * [보안 강화] 제조사와 본사 간의 데이터 접근 권한을 엄격히 분리하며, 상태 변경 및 파일 업로드 시 RBAC 권한을 검증합니다.
 */
/**
 * [기능 정의] 고객/품질 클레임 접수, 제조사 공유, 대책서 업로드, 알림 메일 발송 및 LOT 역추적을 제공합니다.
 * [주요 역할] 페이징/필터 조회, 클레임 등록/수정/임시저장, 제조사 공유, 메일 발송 및 치명 클레임 재요청
 * [접근 권한/격리 정책] ROLE_MANUFACTURER는 sharedWithManufacturer=true 및 자사 품목만 조회/응답 가능(타사 IDOR 차단)
 * [연관 서비스/화면] ClaimService, FileStorageService / ClaimManagementPage.jsx, ClaimDrawer.jsx
 */
@Tag(name = "04-클레임 관리", description = "클레임 6-Step 워크플로, 제조사 대책서, 알림 메일 및 이력 조회 API")
@RestController
@RequestMapping("/api/claims")
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class ClaimController {

    private final ClaimService claimService;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

    private User getUser(UserDetails userDetails) {
        return userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }

    private String getEffectiveCompanyName(User user) {
        if (user == null) return null;
        if (user.getManufacturer() != null) {
            return user.getManufacturer().getName();
        }
        return user.getCompanyName();
    }

    /**
     * 클레임 관리 목록/상세 조회 (getClaims)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 목록/상세 조회 (getClaims)", description = "클레임 관리 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping
    @PreAuthorize("hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'claims', 'claimDashboard', 'lotPpmDashboard', 'complaintSafetyManagement', 'dynScreenClaim')")
    public ResponseEntity<List<Claim>> getClaims(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String lotNumber,
            @RequestParam(required = false) String country,
            @RequestParam(required = false) String qualityStatus,
            @RequestParam(required = false) String claimNumber,
            @RequestParam(required = false) String manufacturer,
            @RequestParam(required = false) String sharedWithManufacturer,
            @RequestParam(required = false) Boolean isCriticalClaim) {
        User user = getUser(userDetails);
        String roleStr = user.getRole();
        if (roleStr != null && !roleStr.startsWith("ROLE_")) {
            roleStr = "ROLE_" + roleStr;
        }
        
        String effectiveCompany = getEffectiveCompanyName(user);

        return ResponseEntity.ok(claimService.searchClaims(roleStr, effectiveCompany, startDate, endDate, itemCode, productName, lotNumber, country, qualityStatus, claimNumber, manufacturer, sharedWithManufacturer, isCriticalClaim));
    }

    /**
     * 클레임 관리 목록/상세 조회 (getClaimsPaged)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 목록/상세 조회 (getClaimsPaged)", description = "클레임 관리 GET 엔드포인트(/paged) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/paged")
    @PreAuthorize("hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'claims', 'claimDashboard', 'lotPpmDashboard', 'complaintSafetyManagement', 'dynScreenClaim')")
    public ResponseEntity<org.springframework.data.domain.Page<Claim>> getClaimsPaged(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String lotNumber,
            @RequestParam(required = false) String country,
            @RequestParam(required = false) String qualityStatus,
            @RequestParam(required = false) String claimNumber,
            @RequestParam(required = false) String manufacturer,
            @RequestParam(required = false) String sharedWithManufacturer,
            @RequestParam(required = false) Boolean isCriticalClaim,
            @RequestParam(required = false) String consumerReplyNeeded,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        User user = getUser(userDetails);
        String roleStr = user.getRole();
        if (roleStr != null && !roleStr.startsWith("ROLE_")) {
            roleStr = "ROLE_" + roleStr;
        }
        org.springframework.data.domain.Pageable pageable =
            com.example.ims.util.PageableUtils.of(page, size,
                org.springframework.data.domain.Sort.by("receiptDate").descending());

        String effectiveCompany = getEffectiveCompanyName(user);

        return ResponseEntity.ok(claimService.searchClaimsPaged(
            roleStr, effectiveCompany, startDate, endDate, itemCode, productName,
            lotNumber, country, qualityStatus, claimNumber, manufacturer,
            sharedWithManufacturer, isCriticalClaim, consumerReplyNeeded, pageable));
    }

    /**
     * 클레임 관리 목록/상세 조회 (getClaim)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 목록/상세 조회 (getClaim)", description = "클레임 관리 GET 엔드포인트(/{id}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'claims', 'claimDashboard', 'lotPpmDashboard', 'complaintSafetyManagement', 'dynScreenClaim')")
    public ResponseEntity<Claim> getClaim(
            @PathVariable Long id, 
            @RequestParam(required = false, defaultValue = "false") boolean fromEmail,
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = getUser(userDetails);
        return ResponseEntity.ok(claimService.forViewer(claimService.getClaim(id, user, fromEmail), user));
    }

    /**
     * 클레임 관리 통계/KPI 조회 (getDebugStatus)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 통계/KPI 조회 (getDebugStatus)", description = "클레임 관리 GET 엔드포인트(/stats/status) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping("/stats/status")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<java.util.Map<String, Object>> getDebugStatus() {
        long total = claimService.countTotalClaims();
        long shared = claimService.countSharedClaims();
        
        java.util.Map<String, Object> status = new java.util.HashMap<>();
        status.put("totalCount", total);
        status.put("sharedCount", shared);
        status.put("nonSharedCount", total - shared);
        status.put("timestamp", new java.util.Date().toString());
        return ResponseEntity.ok(status);
    }

    /**
     * 클레임 관리 통계/KPI 조회 (getDashboardStats)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 통계/KPI 조회 (getDashboardStats)", description = "클레임 관리 GET 엔드포인트(/dashboard) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'claims', 'claimDashboard', 'lotPpmDashboard', 'complaintSafetyManagement', 'dynScreenClaim')")
    public ResponseEntity<ClaimDashboardDto> getDashboardStats(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String manufacturer) {
        User user = getUser(userDetails);
        String standardizedRole = user.getRole();
        if (standardizedRole != null && !standardizedRole.startsWith("ROLE_")) {
            standardizedRole = "ROLE_" + standardizedRole;
        }
        String effectiveCompany = getEffectiveCompanyName(user);
        return ResponseEntity.ok(claimService.getDashboardStats(standardizedRole, effectiveCompany, startDate, endDate, itemCode, productName, manufacturer));
    }

    /**
     * 클레임 관리 신규 등록/제출 (createClaim)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_CLAIMS_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 신규 등록/제출 (createClaim)", description = "클레임 관리 POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_CLAIMS_EDIT')")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_CLAIMS_EDIT')")
    public ResponseEntity<Claim> createClaim(
            @jakarta.validation.Valid @RequestBody Claim claim,
            @AuthenticationPrincipal UserDetails userDetails) {
        claim.setId(null); // Mass Assignment 방어: 클라이언트가 보낸 ID 무시
        return ResponseEntity.ok(claimService.saveClaim(claim));
    }

    /**
     * 클레임 관리 삭제/복구 (deleteClaim)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 삭제/복구 (deleteClaim)", description = "클레임 관리 DELETE 엔드포인트(/{id}) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> deleteClaim(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = getUser(userDetails);
        claimService.deleteClaim(id, user);
        return ResponseEntity.noContent().build();
    }

    /**
     * 클레임 관리 메일/독촉 발송 (sendEmailToManufacturer)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 메일/독촉 발송 (sendEmailToManufacturer)", description = "클레임 관리 POST 엔드포인트(/{id}/send-email) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PostMapping("/{id}/send-email")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    public ResponseEntity<java.util.Map<String, Object>> sendEmailToManufacturer(
            @PathVariable Long id,
            @RequestBody java.util.Map<String, String> emailRequest,
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = getUser(userDetails);
        try {
            boolean isMock = claimService.sendCustomEmailToManufacturer(id, emailRequest, user);
            java.util.Map<String, Object> res = new java.util.HashMap<>();
            res.put("success", true);
            res.put("isMock", isMock);
            res.put("message", isMock ? "SMTP_NOT_CONFIGURED" : "EMAIL_SENT");
            return ResponseEntity.ok(res);
        } catch (com.example.ims.exception.RecipientException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to send email for claim {}", id, e);
            java.util.Map<String, Object> errorRes = new java.util.HashMap<>();
            errorRes.put("success", false);
            errorRes.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(errorRes);
        }
    }

    @Operation(summary = "클레임 메일 수신자 확인 (checkEmailRecipients)", description = "POST /{id}/recipient-check - 발송·저장 없이 수신자만 확인한다. 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PostMapping("/{id}/recipient-check")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    public ResponseEntity<Void> checkEmailRecipients(@PathVariable Long id,
            @RequestBody java.util.Map<String, String> emailRequest) {
        claimService.checkEmailRecipients(id, emailRequest.get("toEmail"));
        return ResponseEntity.ok().build();
    }

    /**
     * 클레임 관리 메일/독촉 발송 (getClaimEmailPreview)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 메일/독촉 발송 (getClaimEmailPreview)", description = "클레임 관리 GET 엔드포인트(/{id}/email-preview) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @GetMapping("/{id}/email-preview")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    public ResponseEntity<java.util.Map<String, Object>> getClaimEmailPreview(
            @PathVariable Long id,
            @RequestParam String templateCode) {
        try {
            return ResponseEntity.ok(claimService.getClaimEmailPreview(id, templateCode));
        } catch (Exception e) {
            log.error("Failed to generate email preview for claim {}", id, e);
            return ResponseEntity.badRequest().build();
        }
    }

    /**
     * 클레임 관리 수정/상태 전이 (updateClaim)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'MANUFACTURER') or hasAuthority('MENU_CLAIMS_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 수정/상태 전이 (updateClaim)", description = "클레임 관리 PUT 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'MANUFACTURER') or hasAuthority('MENU_CLAIMS_EDIT')")
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'MANUFACTURER') or hasAuthority('MENU_CLAIMS_EDIT')")
    public ResponseEntity<Claim> updateClaim(
            @PathVariable Long id, 
            @jakarta.validation.Valid @RequestBody Claim claim, 
            @AuthenticationPrincipal UserDetails userDetails) {
        
        User user = getUser(userDetails);
        String modifierName = user.getName() != null ? user.getName() : user.getUsername();
        
        log.debug("Incoming update request for Claim ID: {} by {}", id, modifierName);
        Claim updated = claimService.updateClaim(id, claim, user);
        return ResponseEntity.ok(claimService.forViewer(updated, user));
    }

    /**
     * 클레임 관리 목록/상세 조회 (getClaimHistory)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 목록/상세 조회 (getClaimHistory)", description = "클레임 관리 GET 엔드포인트(/{id}/history) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    public ResponseEntity<List<ClaimHistory>> getClaimHistory(@PathVariable Long id) {
        return ResponseEntity.ok(claimService.getClaimHistory(id));
    }

    /**
     * 클레임 관리 파일 업로드/서빙 (uploadResponse)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'MANUFACTURER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 파일 업로드/서빙 (uploadResponse)", description = "클레임 관리 POST 엔드포인트(/{id}/upload-response) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'MANUFACTURER')")
    @PostMapping("/{id}/upload-response")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'MANUFACTURER')")
    public ResponseEntity<String> uploadResponse(@PathVariable Long id,
                                                 @RequestParam("file") MultipartFile file,
                                                 @RequestParam(value = "productName", required = false) String productName,
                                                 @AuthenticationPrincipal UserDetails userDetails) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("File is empty");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            return ResponseEntity.badRequest().body("파일 크기는 5MB를 초과할 수 없습니다.");
        }


        Claim claim = claimService.getClaim(id, getUser(userDetails), false);
        String prefix = claim.getClaimNumber() != null ? claim.getClaimNumber() : "claim_" + id;
        String fileName = fileStorageService.storeFile(file, UploadType.CLAIM_ATTACHMENT, prefix);
        claim.setManufacturerResponsePdf("/uploads/" + fileName);
        claimService.saveClaim(claim);
        
        return ResponseEntity.ok("/uploads/" + fileName);
    }

    /**
     * 클레임 관리 파일 업로드/서빙 (uploadPhoto)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'MANUFACTURER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 파일 업로드/서빙 (uploadPhoto)", description = "클레임 관리 POST 엔드포인트(/upload-photo) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'MANUFACTURER')")
    @PostMapping("/upload-photo")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES', 'MANUFACTURER')")
    public ResponseEntity<String> uploadPhoto(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("File is empty");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            return ResponseEntity.badRequest().body("파일 크기는 5MB를 초과할 수 없습니다.");
        }

        String fileName = fileStorageService.storeFile(file, UploadType.CLAIM_ATTACHMENT, "claim_photo");
        return ResponseEntity.ok("/uploads/" + fileName);
    }

    /**
     * 클레임 관리 파일/문서 내보내기 (exportClaims)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 파일/문서 내보내기 (exportClaims)", description = "클레임 관리 GET 엔드포인트(/export) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    public ResponseEntity<byte[]> exportClaims(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String lotNumber,
            @RequestParam(required = false) String country,
            @RequestParam(required = false) String qualityStatus,
            @RequestParam(required = false) String claimNumber,
            @RequestParam(required = false) String manufacturer,
            @RequestParam(required = false) String sharedWithManufacturer,
            @RequestParam(required = false) Boolean isCriticalClaim,
            @RequestParam(required = false) String consumerReplyNeeded) throws java.io.IOException {
        
        String username = userDetails.getUsername();
        log.info(">>>> [EXPORT] Claim Excel - User: {}", username);
        
        try {
            User user = getUser(userDetails);
            String roleStr = user.getRole();
            if (roleStr != null && !roleStr.startsWith("ROLE_")) {
                roleStr = "ROLE_" + roleStr;
            }
    
            String effectiveCompany = getEffectiveCompanyName(user);
            byte[] excelFile = claimService.exportClaims(username, roleStr, effectiveCompany, startDate, endDate, itemCode, productName, lotNumber, country, qualityStatus, claimNumber, manufacturer, sharedWithManufacturer, isCriticalClaim, consumerReplyNeeded);
            
            return ResponseEntity.ok()
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Claim_Export.xlsx")
                    .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excelFile);
        } catch (Exception e) {
            log.error(">>>> [EXPORT] [ERROR] Claim Excel failed for user {}: {}", username, e.getMessage(), e);
            throw e;
        }
    }

    /**
     * 클레임 관리 등록/처리 (reRequestCriticalCapa)
     * - 주요 처리 흐름: 클레임 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "클레임 관리 등록/처리 (reRequestCriticalCapa)", description = "클레임 관리 POST 엔드포인트(/{id}/re-request) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PostMapping("/{id}/re-request")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    public ResponseEntity<Claim> reRequestCriticalCapa(
            @PathVariable Long id,
            @RequestBody java.util.Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        String reason = body.get("reason");
        return ResponseEntity.ok(claimService.reRequestCriticalCapa(id, reason, userDetails.getUsername()));
    }
}
