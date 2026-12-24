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
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 제품 마스터에 연계된 시험성적서(미생물/중금속/안정성 등)를 조회·등록·삭제합니다.
 * [주요 역할] 품목별 성적서 목록 조회, 업로드 및 메타데이터 관리
 * [접근 권한/격리 정책] 제조사 계정은 본인 배정 품목만 접근 허용
 * [연관 서비스/화면] ProductTestReportRepository, ProductRepository / ProductDrawer.jsx
 */
@Tag(name = "03-제품 시험성적서 첨부", description = "품목별 공인/자체 시험성적서 파일 등록 및 조회 API")
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductTestReportController {

    private final ProductTestReportRepository testReportRepository;
    private final ProductRepository productRepository;
    private final com.example.ims.repository.UserRepository userRepository;
    private final com.example.ims.service.FileStorageService fileStorageService;

    private boolean canAccessProduct(Long productId, org.springframework.security.core.userdetails.UserDetails userDetails) {
        if (productId == null) return false;
        if (userDetails == null) return true;
        org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        boolean isManufacturer = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_MANUFACTURER"));
        if (!isManufacturer) return true;

        Product product = productRepository.findById(productId).orElse(null);
        if (product == null) return false;

        return userRepository.findByUsername(userDetails.getUsername())
                .filter(user -> com.example.ims.service.ManufacturerScope.owns(user, product))
                .isPresent();
    }

    /**
     * 제품 시험성적서 첨부 목록/상세 조회 (getTestReports)
     * - 주요 처리 흐름: 제품 시험성적서 첨부 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품 시험성적서 첨부 목록/상세 조회 (getTestReports)", description = "제품 시험성적서 첨부 GET 엔드포인트(/{id}/test-reports) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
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

    /**
     * 제품 시험성적서 첨부 신규 등록/제출 (addTestReport)
     * - 주요 처리 흐름: 제품 시험성적서 첨부 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품 시험성적서 첨부 신규 등록/제출 (addTestReport)", description = "제품 시험성적서 첨부 POST 엔드포인트(/{id}/test-reports) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER')")
    @PostMapping("/{id}/test-reports")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER')) and !@perm.isManufacturer()")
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

        // 파일명은 저장된 원래 이름을 우선하며, 제조사는 자사가 올린 파일만 연결한다.
        String fileName = fileStorageService.originalFileName(payload.filePath()).orElse(payload.fileName());
        com.example.ims.entity.User user = userDetails == null ? null
                : userRepository.findByUsername(userDetails.getUsername()).orElse(null);
        if (user != null && com.example.ims.service.ManufacturerScope.isManufacturer(user)) {
            java.util.Optional<String> owned = fileStorageService.ownedFileName(payload.filePath(), user, "/uploads/",
                    org.springframework.web.servlet.support.ServletUriComponentsBuilder.fromCurrentContextPath()
                            .path("/uploads/").toUriString());
            if (owned.isEmpty()) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                        .body(Map.of("success", false, "message", "본인 회사가 올린 파일만 등록할 수 있습니다."));
            }
            fileName = owned.get();
        }

        ProductTestReport report = new ProductTestReport();
        report.setProduct(product);
        report.setReportName(payload.reportName());
        report.setFileName(fileName);
        report.setFilePath(payload.filePath());
        report.setFileType(payload.fileType());

        testReportRepository.save(report);
        return ResponseEntity.ok(Map.of("success", true, "data", report));
    }

    /**
     * 제품 시험성적서 첨부 삭제/복구 (deleteTestReport)
     * - 주요 처리 흐름: 제품 시험성적서 첨부 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품 시험성적서 첨부 삭제/복구 (deleteTestReport)", description = "제품 시험성적서 첨부 DELETE 엔드포인트(/test-reports/{reportId}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @DeleteMapping("/test-reports/{reportId}")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')) and !@perm.isManufacturer()")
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
