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

@RestController
@RequestMapping("/api/bug-reports")
@RequiredArgsConstructor
public class BugReportController {

    private final BugReportService bugReportService;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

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
                if (targetReport.getReporterName() == null || targetReport.getReporterName().trim().isEmpty() || "ANONYMOUS_USER".equalsIgnoreCase(targetReport.getReporterName()) || "시스템 익명 사용자".equalsIgnoreCase(targetReport.getReporterName())) {
                    userRepository.findByUsername(username).ifPresent(u -> {
                        String company = u.getManufacturer() != null ? u.getManufacturer().getName() : "HQ(본사)";
                        String dept = u.getDepartment() != null ? u.getDepartment() : "품질관리팀";
                        targetReport.setReporterName(company + " / " + dept + " / " + u.getName());
                    });
                }
            }
        }
        if (targetReport.getReporterUsername() == null || targetReport.getReporterUsername().trim().isEmpty() || "unknown".equalsIgnoreCase(targetReport.getReporterUsername())) {
            targetReport.setReporterUsername("ANONYMOUS_USER");
        }
        if (targetReport.getReporterName() == null || targetReport.getReporterName().trim().isEmpty()) {
            targetReport.setReporterName("시스템 익명 사용자");
        }
    }

    @GetMapping
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<List<BugReport>> getAllReports(@RequestParam(required = false) String reportType) {
        return ResponseEntity.ok(bugReportService.getReports(reportType));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<BugReport> getReportById(@PathVariable Long id) {
        return ResponseEntity.ok(bugReportService.getReportById(id));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<BugReport> updateStatus(@PathVariable Long id, @jakarta.validation.Valid @RequestBody com.example.ims.dto.BugReportStatusUpdateDto payload) {
        String status = payload.status();
        return ResponseEntity.ok(bugReportService.updateStatus(id, status));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<java.util.Map<String, Object>> deleteReport(@PathVariable Long id) {
        bugReportService.deleteReport(id);
        return ResponseEntity.ok(java.util.Map.of("success", true));
    }

    @PostMapping("/read-batch")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<java.util.Map<String, Object>> markAsReadBatch(
            @RequestBody java.util.Map<String, java.util.List<Long>> payload,
            Authentication authentication) {
        java.util.List<Long> ids = payload != null ? payload.get("ids") : null;
        String username = authentication != null ? authentication.getName() : "ADMIN";
        bugReportService.markAsReadBatch(ids, username);
        return ResponseEntity.ok(java.util.Map.of("success", true));
    }

    @PostMapping("/batch-status")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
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

    @PostMapping("/read-all")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<java.util.Map<String, Object>> markAllAsRead(Authentication authentication) {
        String username = authentication != null ? authentication.getName() : "ADMIN";
        bugReportService.markAllAsRead(username);
        return ResponseEntity.ok(java.util.Map.of("success", true));
    }

    @GetMapping("/open-count")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<java.util.Map<String, Long>> getOpenCount() {
        return ResponseEntity.ok(java.util.Map.of("openCount", bugReportService.getOpenReportCount()));
    }
}
