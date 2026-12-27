package com.example.ims.controller;

import com.example.ims.entity.Brand;
import com.example.ims.repository.BrandRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 자사 및 취급 브랜드 기준정보를 등록·조회·수정·삭제하는 REST 컨트롤러입니다.
 * [주요 역할] 브랜드 목록/상세 조회, 등록, 수정, Soft Delete 처리
 * [접근 권한/격리 정책] @perm.can('brands', ...) 기반 조회·수정·삭제 권한 통제
 * [연관 서비스/화면] BrandRepository / BrandManagementPage.jsx
 */
@Tag(name = "02-브랜드 마스터", description = "제품 브랜드 기준정보 CRUD API")
@RestController
@RequestMapping("/api/brands")
@RequiredArgsConstructor
public class BrandController {
    private final BrandRepository brandRepository;
    private final com.example.ims.repository.ProductRepository productRepository;
    private final com.example.ims.service.AuditLogService auditLogService;

    /**
     * 브랜드 마스터 목록/상세 조회 (getAll)
     * - 주요 처리 흐름: 브랜드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "브랜드 마스터 목록/상세 조회 (getAll)", description = "브랜드 마스터 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize("!hasRole('MANUFACTURER')")
    @org.springframework.cache.annotation.Cacheable(value = "brands", key = "'all'")
    public List<Brand> getAll() {
        return brandRepository.findAll();
    }

    /**
     * 브랜드 마스터 신규 등록/제출 (create)
     * - 주요 처리 흐름: 브랜드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "브랜드 마스터 신규 등록/제출 (create)", description = "브랜드 마스터 POST 엔드포인트(/) - 권한: hasRole('ADMIN')")
    @PostMapping
    @PreAuthorize("@perm.can('brands', 'EDIT') and !@perm.isManufacturer()")
    @org.springframework.cache.annotation.CacheEvict(value = "brands", allEntries = true)
    public ResponseEntity<Brand> create(@jakarta.validation.Valid @RequestBody Brand brand, @AuthenticationPrincipal UserDetails userDetails) {
        brand.setId(null);
        Brand saved = brandRepository.save(brand);
        auditLogService.logEntityChange("BRAND", saved.getId(), "CREATE", userDetails.getUsername(),
                null, userDetails.getUsername(), null, null,
                "신규 브랜드 등록: " + saved.getName(), null, saved);
        return ResponseEntity.ok(saved);
    }

    /**
     * 브랜드 마스터 수정/상태 전이 (update)
     * - 주요 처리 흐름: 브랜드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "브랜드 마스터 수정/상태 전이 (update)", description = "브랜드 마스터 PUT 엔드포인트(/{id}) - 권한: hasRole('ADMIN')")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('brands', 'EDIT') and !@perm.isManufacturer()")
    @org.springframework.cache.annotation.CacheEvict(value = "brands", allEntries = true)
    public ResponseEntity<Brand> update(@PathVariable Long id, @jakarta.validation.Valid @RequestBody Brand brandDetails, @AuthenticationPrincipal UserDetails userDetails) {
        Brand brand = brandRepository.findById(id).orElse(null);
        if (brand == null) {
            return ResponseEntity.notFound().build();
        }
        String oldJson = auditLogService.toCompactJson(brand);
        
        brand.setName(brandDetails.getName());
        brand.setType(brandDetails.getType());
        
        Brand updated = brandRepository.save(brand);
        auditLogService.logEntityChange("BRAND", updated.getId(), "UPDATE", userDetails.getUsername(),
                null, userDetails.getUsername(), null, null,
                "브랜드 정보 수정: " + updated.getName(), oldJson, updated);
        return ResponseEntity.ok(updated);
    }

    /**
     * 브랜드 마스터 삭제/복구 (delete)
     * - 주요 처리 흐름: 브랜드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "브랜드 마스터 삭제/복구 (delete)", description = "브랜드 마스터 DELETE 엔드포인트(/{id}) - 권한: hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('brands', 'DELETE') and !@perm.isManufacturer()")
    @org.springframework.cache.annotation.CacheEvict(value = "brands", allEntries = true)
    public ResponseEntity<?> delete(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        Brand brand = brandRepository.findById(id).orElse(null);
        if (brand == null) {
            return ResponseEntity.notFound().build();
        }
        if (productRepository.existsByBrandId(id)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                    .body(java.util.Map.of(
                            "error", "DataIntegrityViolation",
                            "message", "해당 브랜드를 참조하고 있는 제품 데이터가 존재하여 삭제할 수 없습니다."
                    ));
        }
        String oldJson = auditLogService.toCompactJson(brand);
        brandRepository.deleteById(id);
        auditLogService.logEntityChange("BRAND", id, "DELETE", userDetails.getUsername(), 
                null, userDetails.getUsername(), null, null,
                "브랜드 삭제: " + brand.getName(), oldJson, null);
        return ResponseEntity.ok().build();
    }
}
