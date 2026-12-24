package com.example.ims.controller;

import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.Product;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.service.PackagingSpecExportService;
import com.example.ims.dto.PackagingSpecFullDto;
import com.example.ims.dto.ProductBomSummaryDto;
import com.example.ims.service.PackagingSpecService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import com.example.ims.service.ManufacturerScope;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 제품별 포장사양서(팔레트 적재 기준, 구성품 BOM 스냅샷) 작성·개정·다운로드를 담당합니다.
 * [주요 역할] 사양서 조회/등록/개정, 엑셀·PDF 자동 생성 및 이력 관리
 * [접근 권한/격리 정책] ROLE_MANUFACTURER는 본인 배정 품목 사양서만 조회 가능(타사 IDOR 403 차단), ROLE_RESPONSIBLE_SALES 동적 권한 적용
 * [연관 서비스/화면] PackagingSpecificationRepository, PackagingSpecExportService / ProductDrawer.jsx
 */
@Tag(name = "02-포장사양서 & 엑셀/PDF 출력", description = "국내/수입/수출 포장사양서 작성·개정 및 Apache POI/iText 문서 출력 API")
@Slf4j
@RestController
@RequestMapping("/api/packaging-specs")
@RequiredArgsConstructor
public class PackagingSpecificationController {

    private final PackagingSpecificationRepository specRepository;
    private final ProductRepository productRepository;
    private final PackagingSpecExportService exportService;
    private final PackagingSpecService specService;
    private final com.example.ims.repository.PackagingMethodImageRepository methodImageRepository;
    private final com.example.ims.service.FileStorageService fileStorageService;
    private final org.springframework.cache.CacheManager cacheManager;
    private final com.example.ims.repository.UserRepository userRepository;
    private final com.example.ims.service.PlanningSetSharing sharing;
    private final com.example.ims.repository.PackagingSpecComponentRepository componentRepository;
    private final com.example.ims.service.ManufacturerFileGuard fileGuard;

    private boolean canAccessProduct(Long productId, UserDetails userDetails) {
        if (productId == null)
            return false;
        if (userDetails == null)
            return true;
        com.example.ims.entity.User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
        if (user == null)
            return false;
        if (!ManufacturerScope.isManufacturer(user))
            return true;

        return productRepository.findById(productId)
                .map(product -> ManufacturerScope.owns(user, product)
                        || sharing.isShared(user.getUsername(), productId))
                .orElse(false);
    }

    /** 조회만 허용된 공동 제조사의 요청인지 */
    private boolean isShared(Long productId, UserDetails userDetails) {
        return userDetails != null && sharing.isShared(userDetails.getUsername(), productId);
    }

    private java.util.function.Predicate<com.example.ims.entity.PackagingSpecComponent> visibleRows(Long productId,
            UserDetails userDetails) {
        return isShared(productId, userDetails) ? sharing.visibleRows(userDetails.getUsername(), productId) : null;
    }

    private String currentName() {
        org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        return auth != null ? auth.getName() : null;
    }

    private void requireOwner(Long productId) {
        sharing.requireOwner(currentName(), productId);
    }

    private void requireOwnerOfSpec(Long specId) {
        if (specId != null) {
            // 없는 번호는 -1 로 넘겨 타사 품목과 같은 응답을 준다.
            requireOwner(specRepository.findById(specId).map(PackagingSpecification::getProduct)
                    .map(com.example.ims.entity.Product::getId).orElse(-1L));
        }
    }

    private void requireOwnerOfImage(Long imageId) {
        requireOwnerOfSpec(methodImageRepository.findById(imageId)
                .map(com.example.ims.entity.PackagingMethodImage::getPackagingSpecId).orElse(-1L));
    }

    /** 제조사 계정은 사양서의 품목을 다른 품목으로 바꿔 저장할 수 없다. */
    private void requireSameProduct(PackagingSpecification spec) {
        if (spec.getId() == null || spec.getProduct() == null || sharing.manufacturerUser(currentName()) == null) {
            return;
        }
        boolean same = specRepository.findById(spec.getId())
                .filter(saved -> saved.getProduct().getId().equals(spec.getProduct().getId()))
                .isPresent();
        if (!same) {
            throw new org.springframework.security.access.AccessDeniedException("이 품목을 변경할 권한이 없습니다.");
        }
    }

    /** 제조사 계정이 본문에 담은 파일 경로는 이 품목에 있던 값이거나 자사 파일이어야 한다. */
    private void requireOwnFiles(Long productId, java.util.function.Supplier<List<String>> submitted) {
        com.example.ims.entity.User manufacturer = sharing.manufacturerUser(currentName());
        if (manufacturer != null) {
            fileGuard.require(manufacturer, submitted.get(), fileGuard.storedPathsOf(productId));
        }
    }

    private boolean isVisible(Product product, UserDetails userDetails) {
        return userRepository.findByUsername(userDetails.getUsername())
                .filter(user -> sharing.access(user, product) != com.example.ims.service.PlanningSetSharing.Access.NONE)
                .isPresent();
    }

    private boolean isSpecVisible(Long specId, UserDetails userDetails) {
        return userRepository.findByUsername(userDetails.getUsername())
                .filter(user -> !ManufacturerScope.isManufacturer(user) || specRepository.findById(specId)
                        .flatMap(spec -> productRepository.findById(spec.getProduct().getId()))
                        .filter(product -> ManufacturerScope.owns(user, product)
                                || sharing.isShared(user.getUsername(), product.getId()))
                        .isPresent())
                .isPresent();
    }

    private void evictSpecCaches(PackagingSpecification spec) {
        if (spec == null || cacheManager == null)
            return;
        try {
            if (spec.getProduct() != null && spec.getProduct().getId() != null) {
                Long productId = spec.getProduct().getId();
                org.springframework.cache.Cache excelCache = cacheManager.getCache("spec_excel");
                if (excelCache != null)
                    excelCache.evict(productId);
                org.springframework.cache.Cache pdfCache = cacheManager.getCache("spec_pdf");
                if (pdfCache != null)
                    pdfCache.evict(productId);
                log.debug("[CACHE-EVICT] Successfully evicted spec_excel and spec_pdf for productId: {}", productId);
            }
        } catch (Exception e) {
            log.warn("Failed to evict spec caches: {}", e.getMessage());
        }
    }

    private void evictSpecCachesBySpecId(Long specId) {
        if (specId == null)
            return;
        try {
            specRepository.findById(specId).ifPresent(this::evictSpecCaches);
        } catch (Exception e) {
            log.warn("Failed to evict spec caches for specId {}: {}", specId, e.getMessage());
        }
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 목록/상세 조회 (getSpecsByProduct)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 목록/상세 조회 (getSpecsByProduct)", description = "포장사양서 & 엑셀/PDF 출력 GET 엔드포인트(/product/{productId}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/product/{productId}")
    public ResponseEntity<List<PackagingSpecification>> getSpecsByProduct(
            @PathVariable Long productId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (!canAccessProduct(productId, userDetails)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        List<PackagingSpecification> specs = specRepository.findByProductId(productId);
        if (isShared(productId, userDetails)) {
            specs = specs.stream().map(sharing::redactedSpec).toList();
        }
        return ResponseEntity.ok(specs);
    }

    /**
     * 제품코드별 포장재 BOM 리스트 통합 조회 API (EU PPWR / 규제 대응용)
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 목록/상세 조회 (getProductBomSummaries)", description = "포장사양서 & 엑셀/PDF 출력 GET 엔드포인트(/product-bom-summary) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('VIEW', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_VIEW') or hasAuthority('MENU_PACKAGING_VIEW')")
    @GetMapping("/product-bom-summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('VIEW', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_VIEW') or hasAuthority('MENU_PACKAGING_VIEW')")
    public ResponseEntity<List<ProductBomSummaryDto>> getProductBomSummaries(
            @RequestParam(required = false) String productId,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String bomType,
            @RequestParam(required = false, defaultValue = "true") Boolean latestOnly) {
        Long pId = null;
        if (productId != null && !productId.trim().isEmpty() && !"null".equalsIgnoreCase(productId.trim())
                && !"undefined".equalsIgnoreCase(productId.trim())) {
            try {
                pId = Long.parseLong(productId.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        try {
            return ResponseEntity.ok(specService.getProductBomSummaries(pId, itemCode, keyword, bomType, latestOnly,
                    sharing.ownProductIds(currentName())));
        } catch (Exception e) {
            log.error("Failed to fetch product BOM summaries: {}", e.getMessage(), e);
            return ResponseEntity.ok(java.util.Collections.emptyList());
        }
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 신규 등록/제출 (saveSpec)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 신규 등록/제출 (saveSpec)", description = "포장사양서 & 엑셀/PDF 출력 POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PostMapping
    @org.springframework.transaction.annotation.Transactional
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<PackagingSpecification> saveSpec(
            @jakarta.validation.Valid @RequestBody PackagingSpecification spec,
            @AuthenticationPrincipal UserDetails userDetails) {
        requireOwner(spec.getProduct() != null ? spec.getProduct().getId() : null);
        requireOwnerOfSpec(spec.getId());
        // 제조사 계정은 하위 BOM 행을 함께 보내는 저장을 쓰지 않는다(화면은 save-full 사용).
        if (spec.getBomItems() != null && !spec.getBomItems().isEmpty()
                && sharing.manufacturerUser(currentName()) != null) {
            throw new org.springframework.security.access.AccessDeniedException("이 항목을 변경할 권한이 없습니다.");
        }
        requireOwnFiles(spec.getProduct() != null ? spec.getProduct().getId() : null,
                () -> com.example.ims.service.ManufacturerFileGuard.pathsOf(spec));
        spec.setLastModifiedBy(userDetails.getUsername());

        List<PackagingSpecification> existingSpecs = specRepository.findByProductId(spec.getProduct().getId());

        PackagingSpecification latestSpec = null;
        int maxVersion = 0;
        for (PackagingSpecification existing : existingSpecs) {
            if (existing.getVersion() != null && existing.getVersion() > maxVersion) {
                maxVersion = existing.getVersion();
                latestSpec = existing;
            }
        }

        spec.setVersion(maxVersion + 1);

        if (latestSpec == null) {
            spec.setRevisionNotes("최초 등록");
        } else {
            StringBuilder notes = new StringBuilder();

            String oldText = latestSpec.getPackagingMethodText() == null ? "" : latestSpec.getPackagingMethodText();
            String newText = spec.getPackagingMethodText() == null ? "" : spec.getPackagingMethodText();
            if (!oldText.equals(newText)) {
                notes.append("포장방법 기재내용 변경");
            }

            String oldImg = latestSpec.getPackagingMethodImage() == null ? "" : latestSpec.getPackagingMethodImage();
            String newImg = spec.getPackagingMethodImage() == null ? "" : spec.getPackagingMethodImage();

            if (!oldImg.equals(newImg)) {
                if (notes.length() > 0)
                    notes.append(", ");
                if (oldImg.isEmpty()) {
                    notes.append("포장방법 사진 추가");
                } else if (newImg.isEmpty()) {
                    notes.append("포장방법 사진 삭제");
                } else {
                    notes.append("포장방법 사진 변경");
                }
            }

            if (notes.length() == 0) {
                notes.append("내용 변경 없음 (단순 재저장)");
            }

            spec.setRevisionNotes(notes.toString());
        }

        PackagingSpecification savedSpec = specRepository.save(spec);

        if (existingSpecs.size() >= 5) {
            existingSpecs.sort((a, b) -> {
                int vA = a.getVersion() == null ? 0 : a.getVersion();
                int vB = b.getVersion() == null ? 0 : b.getVersion();
                return Integer.compare(vA, vB);
            });
            int numToDelete = existingSpecs.size() - 4;
            for (int i = 0; i < numToDelete; i++) {
                specRepository.delete(existingSpecs.get(i));
            }
        }

        return ResponseEntity.ok(savedSpec);
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 목록/상세 조회 (getMasterSpecTemplate)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 목록/상세 조회 (getMasterSpecTemplate)", description = "포장사양서 & 엑셀/PDF 출력 GET 엔드포인트(/master-copy/{itemCode}) - 권한: hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator')")
    @GetMapping("/master-copy/{itemCode}")
    @PreAuthorize("hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator')")
    public ResponseEntity<PackagingSpecification> getMasterSpecTemplate(@PathVariable String itemCode,
            @AuthenticationPrincipal UserDetails userDetails) {
        return productRepository.findByItemCode(itemCode)
                .filter(p -> isVisible(p, userDetails))
                .map((Product p) -> {
                    List<PackagingSpecification> specs = specRepository.findByProductId(p.getId());
                    if (specs.isEmpty())
                        return ResponseEntity.notFound().<PackagingSpecification>build().getBody();
                    // Return the first one as template (or logic to find 'master' spec)
                    PackagingSpecification template = specs.get(0);
                    return PackagingSpecification.builder()
                            .packagingMethodText(template.getPackagingMethodText())
                            .packagingMethodImage(template.getPackagingMethodImage())
                            .build();
                })
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Endpoint to download the Packaging Specification as an Excel (.xlsx) file.
     * 엑셀 파일 포맷으로 포장사양서를 다운로드합니다.
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 파일/문서 내보내기 (exportToExcel)", description = "포장사양서 & 엑셀/PDF 출력 GET 엔드포인트(/export-excel/{productId}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/export-excel/{productId}")
    public ResponseEntity<Resource> exportToExcel(
            @PathVariable Long productId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (!canAccessProduct(productId, userDetails)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        try {
            Product product = productRepository.findById(productId).orElse(null);
            String itemCode = product != null && product.getItemCode() != null ? product.getItemCode()
                    : String.valueOf(productId);
            byte[] excelBytes = exportService.generateExcel(productId, visibleRows(productId, userDetails));
            ByteArrayResource resource = new ByteArrayResource(excelBytes);

            String rawFilename = "포장사양서_" + itemCode + ".xlsx";
            org.springframework.http.ContentDisposition contentDisposition = org.springframework.http.ContentDisposition
                    .attachment()
                    .filename(rawFilename, java.nio.charset.StandardCharsets.UTF_8)
                    .build();

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                    .header(HttpHeaders.CACHE_CONTROL, "no-cache, no-store, must-revalidate")
                    .header(HttpHeaders.PRAGMA, "no-cache")
                    .header(HttpHeaders.EXPIRES, "0")
                    .contentType(MediaType
                            .parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(resource);
        } catch (Exception e) {
            log.error("Failed to export packaging spec to excel: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Endpoint to download the Packaging Specification as a PDF file.
     * PDF 파일 포맷으로 포장사양서를 다운로드합니다.
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 파일/문서 내보내기 (exportToPdf)", description = "포장사양서 & 엑셀/PDF 출력 GET 엔드포인트(/export-pdf/{productId}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/export-pdf/{productId}")
    public ResponseEntity<Resource> exportToPdf(
            @PathVariable Long productId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (!canAccessProduct(productId, userDetails)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        try {
            Product product = productRepository.findById(productId).orElse(null);
            String itemCode = product != null && product.getItemCode() != null ? product.getItemCode()
                    : String.valueOf(productId);
            byte[] pdfBytes = exportService.generatePdf(productId, visibleRows(productId, userDetails));
            ByteArrayResource resource = new ByteArrayResource(pdfBytes);

            String rawFilename = "포장사양서_" + itemCode + ".pdf";
            org.springframework.http.ContentDisposition contentDisposition = org.springframework.http.ContentDisposition
                    .attachment()
                    .filename(rawFilename, java.nio.charset.StandardCharsets.UTF_8)
                    .build();

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(resource);
        } catch (Exception e) {
            log.error("Failed to export packaging spec to pdf: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 목록/상세 조회 (getFullSpecByProduct)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 목록/상세 조회 (getFullSpecByProduct)", description = "포장사양서 & 엑셀/PDF 출력 GET 엔드포인트(/full/product/{productId}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/full/product/{productId}")
    public ResponseEntity<PackagingSpecFullDto> getFullSpecByProduct(
            @PathVariable Long productId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (!canAccessProduct(productId, userDetails)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        try {
            PackagingSpecFullDto fullDto = specService.getFullSpecByProductId(productId);
            var rows = visibleRows(productId, userDetails);
            if (rows != null && fullDto.getSpec() != null) {
                fullDto.setSpec(sharing.redactedSpec(fullDto.getSpec()));
                fullDto.setComponents(fullDto.getComponents().stream().filter(rows).toList());
            }
            return ResponseEntity.ok(fullDto);
        } catch (Exception e) {
            log.error("Failed to get full packaging spec for product {}: {}", productId, e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 신규 등록/제출 (saveFullSpec)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 신규 등록/제출 (saveFullSpec)", description = "포장사양서 & 엑셀/PDF 출력 POST 엔드포인트(/save-full) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PostMapping("/save-full")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<PackagingSpecFullDto> saveFullSpec(
            @jakarta.validation.Valid @RequestBody PackagingSpecFullDto dto,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (dto.getSpec() != null) {
            requireOwner(dto.getSpec().getProduct() != null ? dto.getSpec().getProduct().getId() : null);
            requireOwnerOfSpec(dto.getSpec().getId());
            requireSameProduct(dto.getSpec());
            requireOwnFiles(dto.getSpec().getProduct() != null ? dto.getSpec().getProduct().getId() : null, () -> {
                List<String> paths = new java.util.ArrayList<>(
                        com.example.ims.service.ManufacturerFileGuard.pathsOf(dto.getSpec()));
                paths.addAll(com.example.ims.service.ManufacturerFileGuard.pathsOfRows(dto.getComponents()));
                if (dto.getMethodImages() != null) {
                    dto.getMethodImages().forEach(image -> paths
                            .addAll(com.example.ims.service.ManufacturerFileGuard.pathsOf(image)));
                }
                return paths;
            });
        }
        try {
            String username = userDetails != null ? userDetails.getUsername() : "system";
            PackagingSpecFullDto saved = specService.saveFullSpec(dto, username);
            return ResponseEntity.ok(saved);
        } catch (org.springframework.orm.ObjectOptimisticLockingFailureException
                | jakarta.persistence.OptimisticLockException e) {
            log.warn("Optimistic locking failure saving packaging spec: {}", e.getMessage());
            throw e;
        } catch (RuntimeException e) {
            log.warn("Business validation error saving packaging spec: {}", e.getMessage());
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    e.getMessage(), e);
        } catch (Exception e) {
            log.error("Internal error saving packaging spec: {}", e.getMessage(), e);
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                    "포장사양서 저장 중 오류 발생: " + e.getMessage(), e);
        }
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 목록/상세 조회 (getProductInfoByItemCode)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 목록/상세 조회 (getProductInfoByItemCode)", description = "포장사양서 & 엑셀/PDF 출력 GET 엔드포인트(/product-info/{itemCode}) - 권한: hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator')")
    @GetMapping("/product-info/{itemCode}")
    @PreAuthorize("hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator')")
    public ResponseEntity<Product> getProductInfoByItemCode(@PathVariable String itemCode,
            @AuthenticationPrincipal UserDetails userDetails) {
        return productRepository.findByItemCode(itemCode)
                .filter(p -> isVisible(p, userDetails))
                .flatMap(p -> isShared(p.getId(), userDetails)
                        ? sharing.redactedByItemCode(itemCode)
                        : java.util.Optional.of(p))
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // --- PackagingMethodImage REST APIs ---

    /**
     * 포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (getMethodImages)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (getMethodImages)", description = "포장사양서 & 엑셀/PDF 출력 GET 엔드포인트(/{specId}/method-images) - 권한: hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator', 'bomMaster', 'productBomInquiry', 'claims', 'claimDashboard', 'quality', 'qualityDashboard', 'lotPpmDashboard', 'documentRequests', 'qualityPhotoAudit', 'productionAuditDashboard', 'dynScreenProduct', 'dynScreenClaim')")
    @GetMapping("/{specId}/method-images")
    @PreAuthorize("hasRole('MANUFACTURER') or @perm.canAny('VIEW', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator', 'bomMaster', 'productBomInquiry', 'claims', 'claimDashboard', 'quality', 'qualityDashboard', 'lotPpmDashboard', 'documentRequests', 'qualityPhotoAudit', 'productionAuditDashboard', 'dynScreenProduct', 'dynScreenClaim')")
    public ResponseEntity<List<com.example.ims.entity.PackagingMethodImage>> getMethodImages(
            @PathVariable Long specId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (!isSpecVisible(specId, userDetails)) {
            return ResponseEntity.notFound().build();
        }
        List<com.example.ims.entity.PackagingMethodImage> activeList = methodImageRepository.findActiveBySpecId(specId);
        log.info(">>>> [METHOD-IMAGES] GET specId={}, activeCount={}", specId, activeList.size());
        return ResponseEntity.ok(activeList);
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (batchUploadMethodImages)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (batchUploadMethodImages)", description = "포장사양서 & 엑셀/PDF 출력 POST 엔드포인트(/{specId}/method-images/batch-upload) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PostMapping("/{specId}/method-images/batch-upload")
    @org.springframework.transaction.annotation.Transactional
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<List<com.example.ims.entity.PackagingMethodImage>> batchUploadMethodImages(
            @PathVariable Long specId,
            @RequestParam("files") org.springframework.web.multipart.MultipartFile[] files,
            @RequestParam(value = "insertAfterId", required = false) Long insertAfterId) {
        requireOwnerOfSpec(specId);

        log.info(">>>> [METHOD-IMAGES] BATCH-UPLOAD START specId={}, filesCount={}", specId,
                files != null ? files.length : 0);
        if (files == null || files.length == 0) {
            return ResponseEntity.badRequest().build();
        }

        // 1회 20장 제한 및 파일형식 확인
        if (files.length > 20) {
            throw new RuntimeException("1회 업로드 제한(20장)을 초과했습니다.");
        }

        for (org.springframework.web.multipart.MultipartFile file : files) {
            String orig = file.getOriginalFilename();
            if (orig == null)
                continue;
            String lower = orig.toLowerCase();
            if (!lower.endsWith(".jpg") && !lower.endsWith(".jpeg") && !lower.endsWith(".png")
                    && !lower.endsWith(".webp")) {
                throw new RuntimeException("지원하지 않는 이미지 포맷입니다. (jpg, png, webp만 허용)");
            }
            if (file.getSize() > 10 * 1024 * 1024) {
                throw new RuntimeException("파일 크기 제한(10MB)을 초과하는 이미지가 있습니다.");
            }
        }

        List<com.example.ims.entity.PackagingMethodImage> activeImages = methodImageRepository
                .findActiveBySpecId(specId);

        double insertOrder = 1000.0;
        if (insertAfterId != null) {
            int targetIdx = -1;
            for (int i = 0; i < activeImages.size(); i++) {
                if (activeImages.get(i).getId().equals(insertAfterId)) {
                    targetIdx = i;
                    break;
                }
            }
            if (targetIdx != -1) {
                if (targetIdx == activeImages.size() - 1) {
                    insertOrder = activeImages.get(targetIdx).getDisplayOrder() + 1000.0;
                } else {
                    double prevOrder = activeImages.get(targetIdx).getDisplayOrder();
                    double nextOrder = activeImages.get(targetIdx + 1).getDisplayOrder();
                    insertOrder = (prevOrder + nextOrder) / 2.0;
                }
            }
        } else {
            if (!activeImages.isEmpty()) {
                insertOrder = activeImages.get(activeImages.size() - 1).getDisplayOrder() + 1000.0;
            }
        }

        List<com.example.ims.entity.PackagingMethodImage> uploadedList = new java.util.ArrayList<>();
        double step = 1000.0;
        if (insertAfterId != null && activeImages.size() > 1) {
            step = 1.0; // insert within existing items
        }

        double currentOrder = insertOrder;
        for (org.springframework.web.multipart.MultipartFile file : files) {
            try {
                String storedFileName = fileStorageService.storeFile(file, com.example.ims.util.UploadType.GENERAL,
                        "pkg_method");
                String fileUrl = "/uploads/" + storedFileName;

                String currentUsername = "system";
                org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
                        .getContext().getAuthentication();
                if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
                    currentUsername = auth.getName();
                }

                com.example.ims.entity.PackagingMethodImage img = com.example.ims.entity.PackagingMethodImage.builder()
                        .packagingSpecId(specId)
                        .imageUrl(fileUrl)
                        .imagePath(fileUrl)
                        .displayOrder(currentOrder)
                        .layoutWidthPx(400)
                        .layoutHeightPx(300)
                        .createdBy(currentUsername)
                        .build();

                uploadedList.add(img);
                currentOrder += step;
            } catch (Exception e) {
                // 개별 업로드 진행률 지원 및 일부 실패 시에도 로깅 후 진행
                log.error("Failed to process method image upload: {}", e.getMessage(), e);
            }
        }

        List<com.example.ims.entity.PackagingMethodImage> savedList = uploadedList.isEmpty()
                ? uploadedList
                : methodImageRepository.saveAll(uploadedList);

        evictSpecCachesBySpecId(specId);
        return ResponseEntity.ok(savedList);
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (updateMethodImage)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (updateMethodImage)", description = "포장사양서 & 엑셀/PDF 출력 PUT 엔드포인트(/method-images/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PutMapping("/method-images/{id}")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<com.example.ims.entity.PackagingMethodImage> updateMethodImage(
            @PathVariable Long id,
            @RequestBody com.example.ims.entity.PackagingMethodImage updateDto) {
        requireOwnerOfImage(id);

        com.example.ims.entity.PackagingMethodImage existing = methodImageRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Image not found"));

        com.example.ims.entity.User manufacturer = sharing.manufacturerUser(currentName());
        if (manufacturer != null && updateDto.getThumbnailUrl() != null) {
            fileGuard.require(manufacturer, List.of(updateDto.getThumbnailUrl()),
                    new java.util.HashSet<>(com.example.ims.service.ManufacturerFileGuard.pathsOf(existing)));
        }

        if (updateDto.getDisplayOrder() != null) {
            existing.setDisplayOrder(updateDto.getDisplayOrder());
        }
        if (updateDto.getLayoutWidthPx() != null) {
            existing.setLayoutWidthPx(updateDto.getLayoutWidthPx());
        }
        if (updateDto.getLayoutHeightPx() != null) {
            existing.setLayoutHeightPx(updateDto.getLayoutHeightPx());
        }
        if (updateDto.getAnnotationsJson() != null) {
            existing.setAnnotationsJson(updateDto.getAnnotationsJson());
        }
        if (updateDto.getCaptionText() != null) {
            existing.setCaptionText(updateDto.getCaptionText());
        }
        if (updateDto.getThumbnailUrl() != null) {
            existing.setThumbnailUrl(updateDto.getThumbnailUrl());
        }

        com.example.ims.entity.PackagingMethodImage saved = methodImageRepository.save(existing);
        evictSpecCachesBySpecId(existing.getPackagingSpecId());
        return ResponseEntity.ok(saved);
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (deleteMethodImage)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (deleteMethodImage)", description = "포장사양서 & 엑셀/PDF 출력 DELETE 엔드포인트(/method-images/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @DeleteMapping("/method-images/{id}")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteMethodImage(@PathVariable Long id) {
        requireOwnerOfImage(id);
        com.example.ims.entity.PackagingMethodImage existing = methodImageRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Image not found"));
        existing.setDeletedAt(java.time.LocalDateTime.now());
        methodImageRepository.save(existing);
        evictSpecCachesBySpecId(existing.getPackagingSpecId());
        return ResponseEntity.ok().build();
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 등록/처리 (copyFromMasterSpec)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 등록/처리 (copyFromMasterSpec)", description = "포장사양서 & 엑셀/PDF 출력 POST 엔드포인트(/{targetSpecId}/method-images/copy-from/{sourceSpecId}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PostMapping("/{targetSpecId}/method-images/copy-from/{sourceSpecId}")
    @org.springframework.transaction.annotation.Transactional
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<List<com.example.ims.entity.PackagingMethodImage>> copyFromMasterSpec(
            @PathVariable Long targetSpecId,
            @PathVariable Long sourceSpecId) {
        requireOwnerOfSpec(targetSpecId);
        requireOwnerOfSpec(sourceSpecId);
        log.info(">>>> [METHOD-IMAGES] COPY-FROM-MASTER targetSpecId={}, sourceSpecId={}", targetSpecId, sourceSpecId);
        if (targetSpecId.equals(sourceSpecId)) {
            throw new IllegalArgumentException("동일한 포장사양서로는 복사할 수 없습니다.");
        }
        List<com.example.ims.entity.PackagingMethodImage> sourceImages = methodImageRepository
                .findActiveBySpecId(sourceSpecId);
        if (sourceImages.isEmpty()) {
            return ResponseEntity.ok(java.util.Collections.emptyList());
        }

        String currentUsername = "system";
        org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            currentUsername = auth.getName();
        }

        List<com.example.ims.entity.PackagingMethodImage> copiedList = new java.util.ArrayList<>();
        for (com.example.ims.entity.PackagingMethodImage src : sourceImages) {
            com.example.ims.entity.PackagingMethodImage copy = com.example.ims.entity.PackagingMethodImage.builder()
                    .packagingSpecId(targetSpecId)
                    .imageUrl(src.getImageUrl())
                    .imagePath(src.getImagePath())
                    .thumbnailUrl(src.getThumbnailUrl())
                    .displayOrder(src.getDisplayOrder())
                    .layoutWidthPx(src.getLayoutWidthPx())
                    .layoutHeightPx(src.getLayoutHeightPx())
                    .annotationsJson(src.getAnnotationsJson())
                    .captionText(src.getCaptionText())
                    .createdBy(currentUsername)
                    .build();
            copiedList.add(methodImageRepository.save(copy));
        }

        evictSpecCachesBySpecId(targetSpecId);
        return ResponseEntity.ok(copiedList);
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 등록/처리 (copyFromProductItemCode)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 등록/처리 (copyFromProductItemCode)", description = "포장사양서 & 엑셀/PDF 출력 POST 엔드포인트(/{targetSpecId}/method-images/copy-from-product/{sourceItemCode}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PostMapping("/{targetSpecId}/method-images/copy-from-product/{sourceItemCode}")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<List<com.example.ims.entity.PackagingMethodImage>> copyFromProductItemCode(
            @PathVariable Long targetSpecId,
            @PathVariable String sourceItemCode) {
        requireOwnerOfSpec(targetSpecId);
        if (sharing.manufacturerUser(currentName()) != null) {
            requireOwner(productRepository.findByItemCode(sourceItemCode.trim())
                    .map(com.example.ims.entity.Product::getId).orElse(-1L));
        }
        String currentUsername = "admin";
        org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            currentUsername = auth.getName();
        }
        List<com.example.ims.entity.PackagingMethodImage> copiedList = specService
                .copyMethodImagesByItemCode(targetSpecId, sourceItemCode, currentUsername);
        evictSpecCachesBySpecId(targetSpecId);
        return ResponseEntity.ok(copiedList);
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 등록/처리 (aggregateBom)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 등록/처리 (aggregateBom)", description = "포장사양서 & 엑셀/PDF 출력 POST 엔드포인트(/components/aggregate-bom) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/components/aggregate-bom")
    public ResponseEntity<List<java.util.Map<String, Object>>> aggregateBom(
            @RequestBody List<java.util.Map<String, Object>> components,
            @AuthenticationPrincipal UserDetails userDetails) {
        com.example.ims.entity.User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
        List<java.util.Map<String, Object>> aggregated = specService.aggregateBomByComponents(components,
                product -> user != null
                        && sharing.access(user, product) != com.example.ims.service.PlanningSetSharing.Access.NONE,
                product -> user != null
                        && sharing.access(user, product) == com.example.ims.service.PlanningSetSharing.Access.SHARED
                                ? sharing.visibleRows(user.getUsername(), product.getId())
                                : null);
        return ResponseEntity.ok(aggregated);
    }

    /**
     * 포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (restoreMethodImage)
     * - 주요 처리 흐름: 포장사양서 & 엑셀/PDF 출력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (restoreMethodImage)", description = "포장사양서 & 엑셀/PDF 출력 POST 엔드포인트(/method-images/{id}/restore) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PostMapping("/method-images/{id}/restore")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<com.example.ims.entity.PackagingMethodImage> restoreMethodImage(@PathVariable Long id) {
        requireOwnerOfImage(id);
        com.example.ims.entity.PackagingMethodImage existing = methodImageRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Image not found"));
        existing.setDeletedAt(null);
        com.example.ims.entity.PackagingMethodImage restored = methodImageRepository.save(existing);
        evictSpecCachesBySpecId(existing.getPackagingSpecId());
        return ResponseEntity.ok(restored);
    }

    /**
     * Upload Base64 3D snapshot for packaging specification (inbox / outbox /
     * pallet).
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (upload3DSnapshot)", description = "포장사양서 & 엑셀/PDF 출력 POST 엔드포인트(/{specId}/3d-snapshot) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PostMapping("/{specId}/3d-snapshot")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, String>> upload3DSnapshot(
            @PathVariable Long specId,
            @RequestBody java.util.Map<String, String> payload) {
        requireOwnerOfSpec(specId);
        String mode = payload.get("mode"); // "inbox" | "outbox" | "pallet"
        String base64Image = payload.get("imageBase64");
        String viewConfig = payload.get("viewConfig");
        if (base64Image == null || base64Image.trim().isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        try {
            String prefix = "pkg_3d_" + (mode != null ? mode : "snap");
            String storedFileName = fileStorageService.storeBase64Image(base64Image, prefix);
            String fileUrl = "/uploads/" + storedFileName;

            PackagingSpecification spec = specRepository.findById(specId)
                    .orElseThrow(() -> new RuntimeException("Spec not found"));

            String oldImagePath = null;
            if ("inbox".equals(mode)) {
                oldImagePath = spec.getInboxLayoutImage();
                spec.setInboxLayoutImage(fileUrl);
                if (viewConfig != null && !viewConfig.isBlank()) {
                    spec.setInboxViewConfig(viewConfig);
                }
            } else if ("outbox".equals(mode)) {
                oldImagePath = spec.getOutboxLayoutImageFile();
                spec.setOutboxLayoutImageFile(fileUrl);
                spec.setOutboxLayoutImage(fileUrl);
                if (viewConfig != null && !viewConfig.isBlank()) {
                    spec.setOutboxViewConfig(viewConfig);
                }
            } else if ("pallet_wrapped".equals(mode) || "pallet-wrapped".equals(mode)) {
                oldImagePath = spec.getPalletWrappedLayoutImage();
                spec.setPalletWrappedLayoutImage(fileUrl);
                if (viewConfig != null && !viewConfig.isBlank()) {
                    spec.setPalletWrappedViewConfig(viewConfig);
                }
            } else { // pallet or pallet-cross or pallet-normal
                oldImagePath = spec.getPalletLayoutImage();
                spec.setPalletLayoutImage(fileUrl);
                if (viewConfig != null && !viewConfig.isBlank()) {
                    spec.setPalletViewConfig(viewConfig);
                }
            }
            specRepository.save(spec);

            // [최적화 & 가비지 방지] 기존에 저장되었던 자동 3D 스냅샷 파일이 있으면 안전하게 정리
            com.example.ims.entity.User manufacturer = sharing.manufacturerUser(currentName());
            if (oldImagePath != null && !oldImagePath.equals(fileUrl) && oldImagePath.contains("pkg_3d_")
                    && (manufacturer == null || fileGuard.mayDelete(manufacturer, oldImagePath))) {
                try {
                    fileStorageService.deleteFile(oldImagePath);
                    log.debug("[3D-CLEANUP] Deleted old 3D snapshot file: {}", oldImagePath);
                } catch (Exception e) {
                    log.warn("Could not delete previous 3D snapshot: {}", oldImagePath, e);
                }
            }

            // [캐시 동기화] 엑셀/PDF 캐시 즉시 파기 -> 다음 다운로드 시 최신 3D 도면 100% 반영
            evictSpecCaches(spec);

            java.util.Map<String, String> response = new java.util.HashMap<>();
            response.put("imagePath", fileUrl);
            response.put("mode", mode);
            if (viewConfig != null) {
                response.put("viewConfig", viewConfig);
            }
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Failed to save 3D snapshot", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Upload label attachment image or channel sticker image for packaging
     * specification.
     * labelType: "inbox" | "zipperBag" | "outbox" | "pallet" | "channelSticker"
     */
    @Operation(summary = "포장사양서 & 엑셀/PDF 출력 파일 업로드/서빙 (uploadLabelImage)", description = "포장사양서 & 엑셀/PDF 출력 POST 엔드포인트(/{specId}/label-image) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PostMapping("/{specId}/label-image")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM') or @perm.canAny('EDIT', 'products', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PRODUCTS_EDIT') or hasAuthority('MENU_PACKAGING_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<java.util.Map<String, String>> uploadLabelImage(
            @PathVariable Long specId,
            @RequestParam("labelType") String labelType,
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file) {
        requireOwnerOfSpec(specId);
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", "파일이 전달되지 않았습니다."));
        }

        try {
            PackagingSpecification spec = specRepository.findById(specId)
                    .orElseThrow(() -> new RuntimeException("Spec not found"));

            String prefix = "pkg_lbl_" + labelType;
            String storedFileName = fileStorageService.storeFile(file, prefix);
            String fileUrl = "/uploads/" + storedFileName;

            if ("inbox".equalsIgnoreCase(labelType)) {
                spec.setInboxLabelImage(fileUrl);
            } else if ("zipperBag".equalsIgnoreCase(labelType)) {
                spec.setZipperBagLabelImage(fileUrl);
            } else if ("outbox".equalsIgnoreCase(labelType)) {
                spec.setOutboxLabelImage(fileUrl);
            } else if ("pallet".equalsIgnoreCase(labelType)) {
                spec.setPalletLabelImage(fileUrl);
            } else if ("channelSticker".equalsIgnoreCase(labelType)) {
                spec.setChannelStickerImageUrl(fileUrl);
            } else {
                return ResponseEntity.badRequest().body(java.util.Map.of("error", "지원하지 않는 라벨 타입입니다: " + labelType));
            }

            specRepository.save(spec);
            evictSpecCaches(spec);

            java.util.Map<String, String> response = new java.util.HashMap<>();
            response.put("fileUrl", fileUrl);
            response.put("labelType", labelType);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Failed to upload label image", e);
            return ResponseEntity.internalServerError().body(java.util.Map.of("error", e.getMessage()));
        }
    }
}
