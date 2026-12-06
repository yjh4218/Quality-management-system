package com.example.ims.controller;

import com.example.ims.dto.InspectionGradeCriteriaDto;
import com.example.ims.service.QualityReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/quality-reports")
@RequiredArgsConstructor
public class InspectionGradeCriteriaController {

    private final QualityReportService qualityReportService;

    @GetMapping("/inspection-grade-criteria")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<InspectionGradeCriteriaDto> getCriteria() {
        return ResponseEntity.ok(qualityReportService.getInspectionGradeCriteria());
    }

    @PutMapping("/inspection-grade-criteria")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES') or hasAuthority('MENU_QUALITY_EDIT')")
    public ResponseEntity<?> updateCriteria(
            @Valid @RequestBody InspectionGradeCriteriaDto dto,
            @AuthenticationPrincipal UserDetails userDetails) {
        try {
            String username = userDetails != null ? userDetails.getUsername() : "SYSTEM";
            return ResponseEntity.ok(qualityReportService.updateInspectionGradeCriteria(dto, username));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
