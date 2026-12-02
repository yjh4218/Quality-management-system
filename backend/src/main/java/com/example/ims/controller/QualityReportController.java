package com.example.ims.controller;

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

@Slf4j
@RestController
@RequestMapping("/api/quality")
@RequiredArgsConstructor
public class QualityReportController {

    private final WmsService wmsService;
    private final QualityReportService qualityReportService;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

    @org.springframework.beans.factory.annotation.Value("${app.quality.inbound.default-months:6}")
    private int inboundDefaultMonths = 6;

    private String getEffectiveCompanyName(User user) {
        if (user == null) return null;
        if (user.getManufacturer() != null) {
            return user.getManufacturer().getName();
        }
        return user.getCompanyName();
    }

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

        if (startDate != null && !startDate.isEmpty()) {
            start = java.time.LocalDate.parse(startDate).atStartOfDay(kst).toOffsetDateTime().toLocalDateTime();
        }
        if (endDate != null && !endDate.isEmpty()) {
            end = java.time.LocalDate.parse(endDate).atTime(23, 59, 59, 999999999).atZone(kst).toOffsetDateTime().toLocalDateTime();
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

    @GetMapping("/non-conforming-stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'SALES', 'RESPONSIBLE_SALES')")
    public ResponseEntity<java.util.Map<String, Object>> getNonConformingStats(
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return ResponseEntity.ok(qualityReportService.getNonConformingStats(resolveManufacturerFilter(user)));
    }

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

    @GetMapping("/inbound/release-record")
    public ResponseEntity<List<WmsInbound>> getReleaseRecord(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String date) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        String companyFilter = null;
        if ((user.getRole() != null && user.getRole().toUpperCase().contains("MANUFACTURER")) || "제조사".equals(user.getDepartment())) {
            companyFilter = getEffectiveCompanyName(user);
        }
        return ResponseEntity.ok(qualityReportService.getReleaseRecords(date, companyFilter));
    }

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

    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @PutMapping("/inbound/{id}")
    public ResponseEntity<WmsInbound> updateInbound(@PathVariable Long id, @RequestBody WmsInbound updatedData,
                                                   @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));
        boolean isInternalQuality = (user.getRole() != null && (user.getRole().contains("QUALITY") || user.getRole().contains("QUALITY_TEAM")))
                || "Quality".equalsIgnoreCase(user.getDepartment());
        boolean isResponsibleSales = user.getRole() != null && user.getRole().contains("RESPONSIBLE_SALES");
        boolean isAdmin = user.getRole() != null && user.getRole().contains("ADMIN");
        boolean isManufacturer = user.getRole() != null && user.getRole().contains("MANUFACTURER");
        
        if (!isAdmin && !isInternalQuality && !isResponsibleSales && !isManufacturer) {
            throw new RuntimeException("수정 권한이 없습니다.");
        }
        return ResponseEntity.ok(qualityReportService.updateInbound(id, updatedData, user, isAdmin));
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER', 'RESPONSIBLE_SALES')")
    @PutMapping("/inbound/batch")
    public ResponseEntity<List<WmsInbound>> updateInboundBatch(@RequestBody List<WmsInbound> updates,
                                                               @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));
        boolean isInternalQuality = (user.getRole() != null && (user.getRole().contains("QUALITY") || user.getRole().contains("QUALITY_TEAM")))
                || "Quality".equalsIgnoreCase(user.getDepartment());
        boolean isResponsibleSales = user.getRole() != null && user.getRole().contains("RESPONSIBLE_SALES");
        boolean isAdmin = user.getRole() != null && user.getRole().contains("ADMIN");
        boolean isManufacturer = user.getRole() != null && user.getRole().contains("MANUFACTURER");
        
        if (!isAdmin && !isInternalQuality && !isResponsibleSales && !isManufacturer) {
            throw new RuntimeException("수정 권한이 없습니다.");
        }
        return ResponseEntity.ok(qualityReportService.updateInboundBatch(updates, user, isAdmin));
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @DeleteMapping("/inbound/{id}")
    public ResponseEntity<Void> deleteInbound(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));
        qualityReportService.deleteInbound(id, user);
        return ResponseEntity.ok().build();
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PostMapping("/inbound/{id}/complete")
    public ResponseEntity<Void> completeInspection(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        checkQualityAuthority(userDetails);
        qualityReportService.completeInspection(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/inbound/{id}/history")
    public ResponseEntity<List<WmsInboundHistory>> getInboundHistory(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return ResponseEntity.ok(qualityReportService.getInboundHistory(id, user));
    }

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

    @PostMapping("/report")
    public ResponseEntity<QualityReport> submitReport(@RequestBody QualityReport report,
            @AuthenticationPrincipal UserDetails userDetails) {
        checkQualityAuthority(userDetails);
        report.setInspector(userDetails.getUsername());
        return ResponseEntity.ok(qualityReportService.submitReport(report));
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES')")
    @PostMapping("/fetch-wms")
    public ResponseEntity<String> triggerWmsFetch() {
        wmsService.fetchAndSaveInboundData();
        return ResponseEntity.ok("WMS sync triggered (Simulated)");
    }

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
        return normalized != null ? java.time.LocalDate.parse(normalized) : null;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES')")
    @PostMapping("/coa-requests/remind")
    public ResponseEntity<java.util.Map<String, Object>> sendCoaReminders(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody CoaRemindRequestDto dto) {
        String username = userDetails != null ? userDetails.getUsername() : "시스템";
        java.util.Map<String, Object> result = qualityReportService.sendCoaReminderEmails(dto.getLogIds(), username);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/inbound/{id}/label-info")
    public ResponseEntity<java.util.Map<String, Object>> getInboundLabelInfo(@PathVariable Long id) {
        java.util.Map<String, Object> labelInfo = qualityReportService.getInboundLabelInfo(id);
        return ResponseEntity.ok(labelInfo);
    }

    private void checkQualityAuthority(UserDetails userDetails) {
        User user = userRepository.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        boolean isInternalQuality = (user.getRole() != null && (user.getRole().contains("QUALITY") || user.getRole().contains("QUALITY_TEAM")))
                || "Quality".equalsIgnoreCase(user.getDepartment());
        boolean isResponsibleSales = user.getRole() != null && user.getRole().contains("RESPONSIBLE_SALES");
        boolean isAdmin = user.getRole() != null && user.getRole().contains("ADMIN");
        if (!isAdmin && !isInternalQuality && !isResponsibleSales) {
            throw new RuntimeException("품질 검사 및 수정을 위한 권한이 없습니다. (품질팀 또는 책임판매관리자만 가능)");
        }
    }
}
