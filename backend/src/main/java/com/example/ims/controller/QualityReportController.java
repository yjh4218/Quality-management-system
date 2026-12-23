package com.example.ims.controller;

import com.example.ims.config.RoleConstants;
import com.example.ims.entity.QualityReport;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;
import com.example.ims.entity.WmsInboundHistory;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.FileStorageService;
import com.example.ims.service.QualityReportService;
import com.example.ims.service.WmsService;
import com.example.ims.util.UploadType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 입고품질 원장 관리, 부적합 통계, COA 국/영문 업로드, 성적서 일괄 요청 메일 및 회신 이력을 담당합니다.
 * [주요 역할] 입고 목록/부적합 통계 조회, WMS 동기화, JdbcTemplate 배치 기반 성적서 일괄 요청, 독촉 메일 발송
 * [접근 권한/격리 정책] ROLE_MANUFACTURER는 자사 입고·COA 이력만 조회/업로드 가능, 성적서 요청·품질 판정은 사내 품질팀 전용
 * [연관 서비스/화면] WmsService, QualityReportService, UserRepository / QualityManagementPage.jsx, CoaRequestHistoryPage.jsx, CoaRequestPreviewModal.jsx
 */
@Tag(name = "03-입고 품질검사 & COA 일괄 요청", description = "WMS 입고품질 조회·검사등급 판정·COA 업로드·성적서 일괄 발송 및 이력 KPI API")
@Slf4j
@RestController
@RequestMapping("/api/quality")
@RequiredArgsConstructor
public class QualityReportController {

    private final WmsService wmsService;
    private final QualityReportService qualityReportService;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

    @org.springframework.beans.factory.annotation.Value("${app.quality.inbound.default-months:3}")
    private int inboundDefaultMonths = 3;

    private String getEffectiveCompanyName(User user) {
        if (user == null) return null;
        if (user.getManufacturer() != null) {
            return user.getManufacturer().getName();
        }
        return user.getCompanyName();
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getInboundData)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getInboundData)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/inbound) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/inbound")
    public ResponseEntity<List<WmsInbound>> getInboundData(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String lotNumber,
            @RequestParam(required = false) String manufacturer,
            @RequestParam(required = false) String excludeStatus,
            @RequestParam(required = false) String grnNumber) {
        
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        // 한국 시간(KST) 기준으로 처리하여 UTC DB와 연동 시 오차 방지
        java.time.ZoneId kst = java.time.ZoneId.of("Asia/Seoul");
        java.time.LocalDateTime start = null;
        java.time.LocalDateTime end = null;

        java.time.LocalDate parsedStart = parseOptionalDate(startDate);
        java.time.LocalDate parsedEnd = parseOptionalDate(endDate);
        if (parsedStart != null) {
            start = parsedStart.atStartOfDay(kst).toOffsetDateTime().toLocalDateTime();
        }
        if (parsedEnd != null) {
            end = parsedEnd.atTime(23, 59, 59, 999999999).atZone(kst).toOffsetDateTime().toLocalDateTime();
        }

        // [OOM 방어] 기간 및 개별 식별자 필터가 모두 비어있을 때 전체 테이블 스캔 방지를 위해 기본 조회 기간(6개월) 적용
        boolean hasIdentifierFilter = (itemCode != null && !itemCode.isBlank())
                || (productName != null && !productName.isBlank())
                || (lotNumber != null && !lotNumber.isBlank())
                || (grnNumber != null && !grnNumber.isBlank());
        if (start == null && end == null && !hasIdentifierFilter) {
            start = java.time.LocalDate.now().minusMonths(inboundDefaultMonths).atStartOfDay(kst).toOffsetDateTime().toLocalDateTime();
            end = java.time.LocalDateTime.now(kst);
        }
        
        String companyFilter = resolveManufacturerFilter(user);
        List<WmsInbound> inbounds = wmsService.searchInbound(companyFilter, start, end, itemCode, productName, lotNumber, manufacturer, excludeStatus, grnNumber);
        qualityReportService.enrichInboundInspectionLevels(inbounds, companyFilter);
        return ResponseEntity.ok(inbounds);
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 통계/KPI 조회 (getNonConformingStats)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 통계/KPI 조회 (getNonConformingStats)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/non-conforming-stats) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')")
    @GetMapping("/non-conforming-stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')")
    public ResponseEntity<java.util.Map<String, Object>> getNonConformingStats(
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return ResponseEntity.ok(qualityReportService.getNonConformingStats(resolveManufacturerFilter(user)));
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getItemInspectionLevel)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getItemInspectionLevel)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/inbound/inspection-level/{itemCode}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')")
    @GetMapping("/inbound/inspection-level/{itemCode}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')")
    public ResponseEntity<java.util.Map<String, Object>> getItemInspectionLevel(
            @PathVariable String itemCode,
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return ResponseEntity.ok(qualityReportService.getItemInspectionLevel(itemCode, resolveManufacturerFilter(user)));
    }

    private String resolveManufacturerFilter(User user) {
        if ((user.getRole() != null && user.getRole().toUpperCase().contains("MANUFACTURER")) || "제조사".equals(user.getDepartment())) {
            return getEffectiveCompanyName(user);
        }
        return null;
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getReleaseRecord)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getReleaseRecord)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/inbound/release-record) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/inbound/release-record")
    public ResponseEntity<List<WmsInbound>> getReleaseRecord(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        String companyFilter = null;
        if ((user.getRole() != null && user.getRole().toUpperCase().contains("MANUFACTURER")) || "제조사".equals(user.getDepartment())) {
            companyFilter = getEffectiveCompanyName(user);
        }
        if ((startDate != null && !startDate.isBlank()) || (endDate != null && !endDate.isBlank())) {
            return ResponseEntity.ok(qualityReportService.getReleaseRecords(date, startDate, endDate, companyFilter));
        }
        return ResponseEntity.ok(qualityReportService.getReleaseRecords(date, companyFilter));
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 파일/문서 내보내기 (exportInbound)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 파일/문서 내보내기 (exportInbound)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/export) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')")
    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')")
    public ResponseEntity<byte[]> exportInbound(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String lotNumber,
            @RequestParam(required = false) String manufacturer,
            @RequestParam(required = false) String grnNumber) throws java.io.IOException {
        
        String username = userDetails.getUsername();
        log.info(">>>> [EXPORT] Quality Excel Request - User: {}", username);
        
        try {
            User user = userRepository.findByUsername(username)
                    .orElseThrow(() -> new UsernameNotFoundException("User not found"));
            
            String role = user.getRole();
            boolean isMfr = (role != null && role.toUpperCase().contains("MANUFACTURER")) || "제조사".equals(user.getDepartment());
            String companyFilter = isMfr ? getEffectiveCompanyName(user) : null;
            
            log.info(">>>> [EXPORT] Quality Excel - Role: {}, CompanyFilter: {}", role, companyFilter);
            
            byte[] excelFile = qualityReportService.exportInbound(username, companyFilter, startDate, endDate, itemCode, productName, lotNumber, manufacturer, grnNumber);
            
            return ResponseEntity.ok()
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=InboundInspection_Export.xlsx")
                    .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excelFile);
        } catch (Exception e) {
            log.error(">>>> [EXPORT] [ERROR] Quality Excel failed for user {}: {}", username, e.getMessage(), e);
            throw e;
        }
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 수정/상태 전이 (updateInbound)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 수정/상태 전이 (updateInbound)", description = "입고 품질검사 & COA 일괄 요청 PUT 엔드포인트(/inbound/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @PutMapping("/inbound/{id}")
    public ResponseEntity<WmsInbound> updateInbound(@PathVariable Long id, @RequestBody WmsInbound updatedData,
                                                   @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));
        boolean isInternalQuality = (user.getRole() != null && (user.getRole().contains("QUALITY") || user.getRole().contains("QUALITY_TEAM")))
                || "Quality".equalsIgnoreCase(user.getDepartment());
        boolean isResponsibleSales = user.getRole() != null && user.getRole().contains("RESPONSIBLE_SALES");
        boolean isAdmin = RoleConstants.isSystemAdmin(user.getRole());
        boolean isManufacturer = user.getRole() != null && user.getRole().contains("MANUFACTURER");
        
        if (!isAdmin && !isInternalQuality && !isResponsibleSales && !isManufacturer) {
            throw new RuntimeException("수정 권한이 없습니다.");
        }
        return ResponseEntity.ok(qualityReportService.updateInbound(id, updatedData, user, isAdmin));
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 수정/상태 전이 (updateInboundBatch)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 수정/상태 전이 (updateInboundBatch)", description = "입고 품질검사 & COA 일괄 요청 PUT 엔드포인트(/inbound/batch) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @PutMapping("/inbound/batch")
    public ResponseEntity<List<WmsInbound>> updateInboundBatch(@RequestBody List<WmsInbound> updates,
                                                               @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));
        boolean isInternalQuality = (user.getRole() != null && (user.getRole().contains("QUALITY") || user.getRole().contains("QUALITY_TEAM")))
                || "Quality".equalsIgnoreCase(user.getDepartment());
        boolean isResponsibleSales = user.getRole() != null && user.getRole().contains("RESPONSIBLE_SALES");
        boolean isAdmin = RoleConstants.isSystemAdmin(user.getRole());
        boolean isManufacturer = user.getRole() != null && user.getRole().contains("MANUFACTURER");
        
        if (!isAdmin && !isInternalQuality && !isResponsibleSales && !isManufacturer) {
            throw new RuntimeException("수정 권한이 없습니다.");
        }
        return ResponseEntity.ok(qualityReportService.updateInboundBatch(updates, user, isAdmin));
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 삭제/복구 (deleteInbound)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 삭제/복구 (deleteInbound)", description = "입고 품질검사 & COA 일괄 요청 DELETE 엔드포인트(/inbound/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @DeleteMapping("/inbound/{id}")
    public ResponseEntity<Void> deleteInbound(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));
        qualityReportService.deleteInbound(id, user);
        return ResponseEntity.ok().build();
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 등록/처리 (completeInspection)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 등록/처리 (completeInspection)", description = "입고 품질검사 & COA 일괄 요청 POST 엔드포인트(/inbound/{id}/complete) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PostMapping("/inbound/{id}/complete")
    public ResponseEntity<Void> completeInspection(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        checkQualityAuthority(userDetails);
        qualityReportService.completeInspection(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getInboundHistory)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getInboundHistory)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/inbound/{id}/history) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/inbound/{id}/history")
    public ResponseEntity<List<WmsInboundHistory>> getInboundHistory(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return ResponseEntity.ok(qualityReportService.getInboundHistory(id, user));
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 파일 업로드/서빙 (uploadCoa)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 파일 업로드/서빙 (uploadCoa)", description = "입고 품질검사 & COA 일괄 요청 POST 엔드포인트(/inbound/upload-coa) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @PostMapping("/inbound/upload-coa")
    public ResponseEntity<String> uploadCoa(@RequestParam("file") MultipartFile file,
                                             @RequestParam(value = "productName", required = false) String productName) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("File is empty");
        }
        
        String fileName = fileStorageService.storeFile(file, UploadType.COA_FILE, productName);
        return ResponseEntity.ok("/uploads/" + fileName);
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 신규 등록/제출 (submitReport)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 신규 등록/제출 (submitReport)", description = "입고 품질검사 & COA 일괄 요청 POST 엔드포인트(/report) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/report")
    public ResponseEntity<QualityReport> submitReport(@RequestBody QualityReport report,
            @AuthenticationPrincipal UserDetails userDetails) {
        checkQualityAuthority(userDetails);
        report.setInspector(userDetails.getUsername());
        return ResponseEntity.ok(qualityReportService.submitReport(report));
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 목록/상세 조회 (triggerWmsFetch)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 목록/상세 조회 (triggerWmsFetch)", description = "입고 품질검사 & COA 일괄 요청 POST 엔드포인트(/fetch-wms) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PostMapping("/fetch-wms")
    public ResponseEntity<String> triggerWmsFetch() {
        wmsService.fetchAndSaveInboundData();
        return ResponseEntity.ok("WMS sync triggered (Simulated)");
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 파일/문서 내보내기 (importExcel)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 파일/문서 내보내기 (importExcel)", description = "입고 품질검사 & COA 일괄 요청 POST 엔드포인트(/import) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping("/import")
    public ResponseEntity<String> importExcel(@RequestParam("file") MultipartFile file) {
        log.info(">>>> [IMPORT] Quality Excel Upload Request - File: {}", file.getOriginalFilename());
        try {
            int count = qualityReportService.importInboundExcel(file);
            return ResponseEntity.ok(count + "건의 데이터가 성공적으로 업로드되었습니다.");
        } catch (Exception e) {
            log.error(">>>> [IMPORT] [ERROR] Excel import failed: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body("엑셀 업로드 중 오류가 발생했습니다: " + e.getMessage());
        }
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 파일/문서 내보내기 (downloadImportTemplate)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 파일/문서 내보내기 (downloadImportTemplate)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/import-template) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/import-template")
    public ResponseEntity<byte[]> downloadImportTemplate() throws java.io.IOException {
        byte[] template = qualityReportService.getImportTemplate();
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=InboundImport_Template.xlsx")
                .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(template);
    }

    public static class CoaRequestDto {
        private String startDate;
        private String endDate;
        private java.util.Map<String, String> customEmails;

        public String getStartDate() { return startDate; }
        public void setStartDate(String startDate) { this.startDate = startDate; }
        public String getEndDate() { return endDate; }
        public void setEndDate(String endDate) { this.endDate = endDate; }
        public java.util.Map<String, String> getCustomEmails() { return customEmails; }
        public void setCustomEmails(java.util.Map<String, String> customEmails) { this.customEmails = customEmails; }
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 메일/독촉 발송 (requestCoaEmails)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 메일/독촉 발송 (requestCoaEmails)", description = "입고 품질검사 & COA 일괄 요청 POST 엔드포인트(/request-coa) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping("/request-coa")
    public ResponseEntity<java.util.Map<String, Object>> requestCoaEmails(
            @RequestBody CoaRequestDto dto) {
        log.info(">>>> [COA REQUEST] Sending batch email requests from {} to {}", dto.getStartDate(), dto.getEndDate());
        java.time.LocalDate start = java.time.LocalDate.parse(dto.getStartDate());
        java.time.LocalDate end = java.time.LocalDate.parse(dto.getEndDate());
        java.util.Map<String, Object> response = qualityReportService.sendCoaRequestEmails(start, end, dto.getCustomEmails());
        return ResponseEntity.ok(response);
    }


    /**
     * 입고 품질검사 & COA 일괄 요청 미리보기 데이터 조회 (getCoaRequestPreview)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 미리보기 데이터 조회 (getCoaRequestPreview)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/request-coa/preview) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @GetMapping("/request-coa/preview")
    public ResponseEntity<List<java.util.Map<String, Object>>> getCoaRequestPreview(
            @RequestParam String startDate,
            @RequestParam String endDate) {
        log.info(">>>> [COA REQUEST PREVIEW] Generating email previews from {} to {}", startDate, endDate);
        java.time.LocalDate start = java.time.LocalDate.parse(startDate);
        java.time.LocalDate end = java.time.LocalDate.parse(endDate);
        List<java.util.Map<String, Object>> response = qualityReportService.getCoaRequestPreview(start, end);
        return ResponseEntity.ok(response);
    }

    @lombok.Data
    public static class CoaRemindRequestDto {
        private List<Long> logIds;
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getCoaRequestHistory)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES', 'MANUFACTURER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getCoaRequestHistory)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/coa-requests/history) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES', 'MANUFACTURER')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES', 'MANUFACTURER')")
    @GetMapping("/coa-requests/history")
    public ResponseEntity<java.util.Map<String, Object>> getCoaRequestHistory(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String manufacturer,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        String effectiveManufacturer = normalizeFilterParam(manufacturer);
        if (userDetails != null) {
            User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
            if (user != null && user.getRole() != null && user.getRole().contains("MANUFACTURER")) {
                String company = getEffectiveCompanyName(user);
                effectiveManufacturer = (company != null && !company.isBlank()) ? company.trim() : "__NO_COMPANY__";
            }
        }
        String effectiveStatus = normalizeFilterParam(status);
        java.time.LocalDate start;
        java.time.LocalDate end;
        try {
            start = parseOptionalDate(startDate);
            end = parseOptionalDate(endDate);
        } catch (java.time.format.DateTimeParseException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", "날짜 형식이 올바르지 않습니다. (YYYY-MM-DD)"));
        }
        java.util.Map<String, Object> history = qualityReportService.getCoaRequestHistory(effectiveManufacturer, effectiveStatus, start, end);
        return ResponseEntity.ok(history);
    }

    private String normalizeFilterParam(String val) {
        if (val == null) return null;
        String trimmed = val.trim();
        if (trimmed.isEmpty() || "ALL".equalsIgnoreCase(trimmed) || "전체".equals(trimmed)
                || "null".equalsIgnoreCase(trimmed) || "undefined".equalsIgnoreCase(trimmed)) {
            return null;
        }
        return trimmed;
    }

    private java.time.LocalDate parseOptionalDate(String val) {
        String normalized = normalizeFilterParam(val);
        if (normalized == null) return null;
        if (normalized.length() >= 10) {
            normalized = normalized.substring(0, 10);
        }
        return java.time.LocalDate.parse(normalized);
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 메일/독촉 발송 (sendCoaReminders)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 메일/독촉 발송 (sendCoaReminders)", description = "입고 품질검사 & COA 일괄 요청 POST 엔드포인트(/coa-requests/remind) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES')")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES')")
    @PostMapping("/coa-requests/remind")
    public ResponseEntity<java.util.Map<String, Object>> sendCoaReminders(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody CoaRemindRequestDto dto) {
        String username = userDetails != null ? userDetails.getUsername() : "시스템";
        java.util.Map<String, Object> result = qualityReportService.sendCoaReminderEmails(dto.getLogIds(), username);
        return ResponseEntity.ok(result);
    }

    /**
     * 입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getInboundLabelInfo)
     * - 주요 처리 흐름: 입고 품질검사 & COA 일괄 요청 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고 품질검사 & COA 일괄 요청 목록/상세 조회 (getInboundLabelInfo)", description = "입고 품질검사 & COA 일괄 요청 GET 엔드포인트(/inbound/{id}/label-info) - 권한: hasRole('MANUFACTURER') or @perm.can('quality', 'VIEW')")
    @GetMapping("/inbound/{id}/label-info")
    @PreAuthorize("hasRole('MANUFACTURER') or @perm.can('quality', 'VIEW')")
    public ResponseEntity<java.util.Map<String, Object>> getInboundLabelInfo(@PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        if (!qualityReportService.isInboundVisible(id, user)) {
            return ResponseEntity.notFound().build();
        }
        java.util.Map<String, Object> labelInfo = qualityReportService.getInboundLabelInfo(id);
        return ResponseEntity.ok(labelInfo);
    }

    private void checkQualityAuthority(UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        boolean isInternalQuality = (user.getRole() != null && (user.getRole().contains("QUALITY") || user.getRole().contains("QUALITY_TEAM")))
                || "Quality".equalsIgnoreCase(user.getDepartment());
        boolean isResponsibleSales = user.getRole() != null && user.getRole().contains("RESPONSIBLE_SALES");
        boolean isAdmin = RoleConstants.isSystemAdmin(user.getRole());
        if (!isAdmin && !isInternalQuality && !isResponsibleSales) {
            throw new RuntimeException("품질 검사 및 수정을 위한 권한이 없습니다. (품질팀 또는 책임판매관리자만 가능)");
        }
    }
}
