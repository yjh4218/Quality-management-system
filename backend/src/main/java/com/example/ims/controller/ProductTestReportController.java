package com.example.ims.controller;

import com.example.ims.entity.Product;
import com.example.ims.entity.ProductTestReport;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.ProductTestReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductTestReportController {

    private final ProductTestReportRepository testReportRepository;
    private final ProductRepository productRepository;
    private final com.example.ims.repository.UserRepository userRepository;

    private boolean canAccessProduct(Long productId, org.springframework.security.core.userdetails.UserDetails userDetails) {
        if (productId == null) return false;
        if (userDetails == null) return true;
        org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        boolean isManufacturer = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_MANUFACTURER"));
        if (!isManufacturer) return true;

        Product product = productRepository.findById(productId).orElse(null);
        if (product == null) return false;

        String productCompany = (product.getManufacturer() != null && !product.getManufacturer().trim().isEmpty())
                ? product.getManufacturer().trim()
                : ((product.getManufacturerInfo() != null && product.getManufacturerInfo().getName() != null)
                        ? product.getManufacturerInfo().getName().trim() : "");
        if (productCompany.isEmpty()) return true;

        if (userDetails == null) return false;
        com.example.ims.entity.User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
        if (user == null) return false;

        String userCompany = (user.getCompanyName() != null && !user.getCompanyName().trim().isEmpty())
                ? user.getCompanyName().trim()
                : ((user.getManufacturer() != null && user.getManufacturer().getName() != null)
                        ? user.getManufacturer().getName().trim() : "");

        if (userCompany.isEmpty() || productCompany.isEmpty()) return false;
        return userCompany.equalsIgnoreCase(productCompany) || userCompany.contains(productCompany) || productCompany.contains(userCompany);
    }

    @GetMapping("/{id}/test-reports")
    public ResponseEntity<List<ProductTestReport>> getTestReports(
            @PathVariable Long id,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        if (!canAccessProduct(id, userDetails)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        List<ProductTestReport> reports = testReportRepository.findByProductIdAndIsDeletedFalse(id);
        return ResponseEntity.ok(reports);
    }

    @PostMapping("/{id}/test-reports")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER')")
    public ResponseEntity<?> addTestReport(
            @PathVariable Long id,
            @jakarta.validation.Valid @RequestBody com.example.ims.dto.ProductTestReportCreateDto payload,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        if (!canAccessProduct(id, userDetails)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        Product product = productRepository.findById(id).orElse(null);
        if (product == null) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Product not found"));
        }

        ProductTestReport report = new ProductTestReport();
        report.setProduct(product);
        report.setReportName(payload.reportName());
        report.setFileName(payload.fileName());
        report.setFilePath(payload.filePath());
        report.setFileType(payload.fileType());

        testReportRepository.save(report);
        return ResponseEntity.ok(Map.of("success", true, "data", report));
    }

    @DeleteMapping("/test-reports/{reportId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    public ResponseEntity<?> deleteTestReport(@PathVariable Long reportId) {
        ProductTestReport report = testReportRepository.findById(reportId).orElse(null);
        if (report != null) {
            report.setIsDeleted(true);
            report.setDeletedAt(LocalDateTime.now());
            testReportRepository.save(report);
        }
        return ResponseEntity.ok(Map.of("success", true));
    }
}
