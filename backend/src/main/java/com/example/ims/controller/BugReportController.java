package com.example.ims.controller;

import com.example.ims.entity.BugReport;
import com.example.ims.service.BugReportService;
import com.example.ims.service.FileStorageService;
import com.example.ims.util.UploadType;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.example.ims.repository.UserRepository;
import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 시스템 오류 자동 리포트 및 사용자 개선 제안 접수·상태 관리를 담당하는 컨트롤러입니다.
 * [주요 역할] 오류 제보 접수(익명/인증), 관리자 목록 조회, 상태/우선순위 변경 및 미해결 건수 조회
 * [접근 권한/격리 정책] POST 제출은 익명/전 사용자 허용(Rate/에러 정제), 조회·처리·삭제는 ROLE_ADMIN 전용
 * [연관 서비스/화면] BugReportService, FileStorageService / BugReportPage.jsx, FeedbackCaptureModal.jsx
 */
@Tag(name = "01-버그리포트·장애 추적", description = "프론트엔드 오류 자동 수집·사용자 피드백 제출 및 처리 관리 API")
@RestController
@RequestMapping("/api/bug-reports")
@RequiredArgsConstructor
public class BugReportController {

    private final BugReportService bugReportService;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

    /**
     * 버그리포트·장애 추적 신규 등록/제출 (submitReport)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: permitAll()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 신규 등록/제출 (submitReport)", description = "버그리포트·장애 추적 POST 엔드포인트(/) - 권한: permitAll()")
    @PostMapping
    @PreAuthorize("permitAll()")
    public ResponseEntity<BugReport> submitReport(@jakarta.validation.Valid @RequestBody(required = false) com.example.ims.dto.BugReportSubmitRequest request, Authentication authentication) {
        com.example.ims.dto.BugReportSubmitRequest dto = (request != null) ? request : new com.example.ims.dto.BugReportSubmitRequest();
        String screen = (dto.getScreenName() != null && !dto.getScreenName().trim().isEmpty()) ? dto.getScreenName().trim() : "전역 자동 감지";
        String desc = (dto.getDescription() != null && !dto.getDescription().trim().isEmpty()) ? dto.getDescription().trim() : "시스템 자동 감지 런타임 오류";
        
        BugReport targetReport = BugReport.builder()
                .reporterUsername(dto.getReporterUsername())
                .reporterName(dto.getReporterName())
                .screenName(screen)
                .url(dto.getUrl())
                .steps(dto.getSteps())
                .description(desc)
                .serverError(dto.getServerError())
                .severity(dto.getSeverity() != null ? dto.getSeverity() : "CRITICAL")
                .errorCategory(dto.getErrorCategory() != null ? dto.getErrorCategory() : "UNKNOWN")
                .reportType(dto.getReportType() != null ? dto.getReportType() : "BUG")
                .environment(dto.getEnvironment() != null ? dto.getEnvironment() : "PROD")
                .screenshotPath(dto.getScreenshotPath())
                .build();

        applyReporterInfo(targetReport, authentication);
        return ResponseEntity.ok(bugReportService.submitReport(targetReport));
    }

    /**
     * 버그리포트·장애 추적 신규 등록/제출 (submitFeedback)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 신규 등록/제출 (submitFeedback)", description = "버그리포트·장애 추적 POST 엔드포인트(/feedback) - 권한: isAuthenticated()")
    @PostMapping(value = "/feedback", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<BugReport> submitFeedback(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "screenName", required = false) String screenName,
            @RequestParam(value = "url", required = false) String url,
            @RequestParam(value = "description") String description,
            @RequestParam(value = "severity", required = false, defaultValue = "MEDIUM") String severity,
            @RequestParam(value = "environment", required = false, defaultValue = "PROD") String environment,
            @RequestParam(value = "steps", required = false) String steps,
            Authentication authentication) {
        String screenshotPath = null;
        if (file != null && !file.isEmpty()) {
            final long maxScreenshotBytes = 10L * 1024 * 1024;
            if (file.getSize() > maxScreenshotBytes) {
                return ResponseEntity.badRequest().build();
            }
            String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
            java.util.Set<String> blockedExts = java.util.Set.of(".exe", ".sh", ".html", ".htm", ".js", ".svg", ".jsp", ".php", ".bat", ".cmd", ".vbs");
            java.util.Set<String> allowedExts = java.util.Set.of(".png", ".jpg", ".jpeg", ".webp", ".gif");
            if (blockedExts.stream().anyMatch(originalName::endsWith) || allowedExts.stream().noneMatch(originalName::endsWith)) {
                return ResponseEntity.badRequest().build();
            }
            String contentType = file.getContentType();
            if (contentType == null || !contentType.toLowerCase().startsWith("image/") || contentType.toLowerCase().contains("svg")) {
                return ResponseEntity.badRequest().build();
            }
            String storedName = fileStorageService.storeFile(file, UploadType.GENERAL, "feedback");
            screenshotPath = "/uploads/" + storedName;
        }

        BugReport feedback = BugReport.builder()
                .screenName(screenName != null && !screenName.isBlank() ? screenName.trim() : "화면 개선 제안")
                .url(url)
                .steps(steps)
                .description(description != null ? description.trim() : "")
                .severity(severity)
                .errorCategory("FEEDBACK")
                .reportType("FEEDBACK")
                .environment("LOCAL".equalsIgnoreCase(environment) ? "LOCAL" : "PROD")
                .screenshotPath(screenshotPath)
                .build();

        applyReporterInfo(feedback, authentication);
        return ResponseEntity.ok(bugReportService.submitReport(feedback));
    }

    private void applyReporterInfo(BugReport targetReport, Authentication authentication) {

        if (authentication != null && authentication.isAuthenticated()) {
            String username = authentication.getName();
            if (username != null && !username.trim().isEmpty() && !"anonymousUser".equalsIgnoreCase(username)) {
                if (targetReport.getReporterUsername() == null || targetReport.getReporterUsername().trim().isEmpty() || "unknown".equalsIgnoreCase(targetReport.getReporterUsername()) || "ANONYMOUS_USER".equalsIgnoreCase(targetReport.getReporterUsername())) {
                    targetReport.setReporterUsername(username);
                }
                if (targetReport.getReporterName() == null || targetReport.getReporterName().trim().isEmpty()
                        || targetReport.getReporterName().contains("undefined") || targetReport.getReporterName().contains("null")
                        || "ANONYMOUS_USER".equalsIgnoreCase(targetReport.getReporterName()) || "시스템 익명 사용자".equalsIgnoreCase(targetReport.getReporterName())) {
                    userRepository.findByUsername(username).ifPresent(u -> {
                        String company = (u.getManufacturer() != null && u.getManufacturer().getName() != null)
                                ? u.getManufacturer().getName()
                                : (u.getCompanyName() != null && !u.getCompanyName().isBlank() ? u.getCompanyName() : "HQ(본사)");
                        String dept = (u.getDepartment() != null && !u.getDepartment().isBlank()) ? u.getDepartment() : "품질관리팀";
                        String displayName = (u.getName() != null && !u.getName().isBlank()) ? u.getName() : username;
                        targetReport.setReporterName(company + " / " + dept + " / " + displayName);
                    });
                }
            }
        }
        if (targetReport.getReporterUsername() == null || targetReport.getReporterUsername().trim().isEmpty() || "unknown".equalsIgnoreCase(targetReport.getReporterUsername()) || "undefined".equalsIgnoreCase(targetReport.getReporterUsername())) {
            targetReport.setReporterUsername("ANONYMOUS_USER");
        }
        if (targetReport.getReporterName() == null || targetReport.getReporterName().trim().isEmpty() || targetReport.getReporterName().contains("undefined")) {
            targetReport.setReporterName("시스템 익명 사용자");
        }
    }

    /**
     * 버그리포트·장애 추적 목록/상세 조회 (getAllReports)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 목록/상세 조회 (getAllReports)", description = "버그리포트·장애 추적 GET 엔드포인트(/) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping
    @PreAuthorize("@perm.can('bugReports', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<BugReport>> getAllReports(
            @RequestParam(required = false) String reportType,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false, defaultValue = "false") boolean all) {
        return ResponseEntity.ok(bugReportService.getReports(reportType, startDate, endDate, all));
    }

    /**
     * 버그리포트·장애 추적 목록/상세 조회 (getReportById)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 목록/상세 조회 (getReportById)", description = "버그리포트·장애 추적 GET 엔드포인트(/{id}) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping("/{id}")
    @PreAuthorize("@perm.can('bugReports', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<BugReport> getReportById(@PathVariable Long id) {
        return ResponseEntity.ok(bugReportService.getReportById(id));
    }

    /**
     * 버그리포트·장애 추적 통계/KPI 부분 수정 (updateStatus)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 통계/KPI 부분 수정 (updateStatus)", description = "버그리포트·장애 추적 PATCH 엔드포인트(/{id}/status) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PatchMapping("/{id}/status")
    @PreAuthorize("@perm.can('bugReports', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<BugReport> updateStatus(@PathVariable Long id, @jakarta.validation.Valid @RequestBody com.example.ims.dto.BugReportStatusUpdateDto payload) {
        String status = payload.status();
        return ResponseEntity.ok(bugReportService.updateStatus(id, status));
    }

    /**
     * 버그리포트·장애 추적 삭제/복구 (deleteReport)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 삭제/복구 (deleteReport)", description = "버그리포트·장애 추적 DELETE 엔드포인트(/{id}) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('bugReports', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, Object>> deleteReport(@PathVariable Long id) {
        bugReportService.deleteReport(id);
        return ResponseEntity.ok(java.util.Map.of("success", true));
    }

    /**
     * 버그리포트·장애 추적 등록/처리 (markAsReadBatch)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 등록/처리 (markAsReadBatch)", description = "버그리포트·장애 추적 POST 엔드포인트(/read-batch) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/read-batch")
    @PreAuthorize("@perm.can('bugReports', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, Object>> markAsReadBatch(
            @RequestBody java.util.Map<String, java.util.List<Long>> payload,
            Authentication authentication) {
        java.util.List<Long> ids = payload != null ? payload.get("ids") : null;
        String username = authentication != null ? authentication.getName() : "ADMIN";
        bugReportService.markAsReadBatch(ids, username);
        return ResponseEntity.ok(java.util.Map.of("success", true));
    }

    /**
     * 버그리포트·장애 추적 통계/KPI 등록/처리 (updateStatusBatch)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 통계/KPI 등록/처리 (updateStatusBatch)", description = "버그리포트·장애 추적 POST 엔드포인트(/batch-status) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/batch-status")
    @PreAuthorize("@perm.can('bugReports', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, Object>> updateStatusBatch(
            @RequestBody java.util.Map<String, Object> payload,
            Authentication authentication) {
        Object rawIds = payload != null ? payload.get("ids") : null;
        String status = payload != null && payload.get("status") != null ? payload.get("status").toString() : "IN_PROGRESS";
        String username = authentication != null ? authentication.getName() : "ADMIN";
        if (rawIds instanceof java.util.List<?>) {
            java.util.List<Long> ids = ((java.util.List<?>) rawIds).stream()
                    .map(o -> Long.valueOf(o.toString()))
                    .collect(java.util.stream.Collectors.toList());
            bugReportService.updateStatusBatch(ids, status, username);
        }
        return ResponseEntity.ok(java.util.Map.of("success", true, "status", status));
    }

    /**
     * 버그리포트·장애 추적 목록/상세 조회 (markAllAsRead)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 목록/상세 조회 (markAllAsRead)", description = "버그리포트·장애 추적 POST 엔드포인트(/read-all) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/read-all")
    @PreAuthorize("@perm.can('bugReports', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, Object>> markAllAsRead(Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "ADMIN";
        bugReportService.markAllAsRead(username);
        return ResponseEntity.ok(java.util.Map.of("success", true));
    }

    /**
     * 버그리포트·장애 추적 통계/KPI 조회 (getOpenCount)
     * - 주요 처리 흐름: 버그리포트·장애 추적 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "버그리포트·장애 추적 통계/KPI 조회 (getOpenCount)", description = "버그리포트·장애 추적 GET 엔드포인트(/open-count) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping("/open-count")
    @PreAuthorize("@perm.can('bugReports', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, Long>> getOpenCount() {
        return ResponseEntity.ok(java.util.Map.of("openCount", bugReportService.getOpenReportCount()));
    }
}
