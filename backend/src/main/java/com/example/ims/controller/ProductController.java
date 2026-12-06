package com.example.ims.controller;

import com.example.ims.entity.Product;
import com.example.ims.entity.ProductHistory;
import com.example.ims.dto.ProductIngredientDto;
import com.example.ims.dto.ProductSummaryRecord;
import com.example.ims.service.FileStorageService;
import com.example.ims.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import com.example.ims.util.UploadType;


import java.io.IOException;
import java.util.List;

/**
 * 제품 마스터 관리 컨트롤러.
 * [보안 강화] 모든 생성/수정/삭제 요청은 RBAC(Role-Based Access Control)을 통해 권한이 검증됩니다.
 * [데이터 무결성] @Valid 어노테이션을 통해 서버 측에서 2차 데이터 유효성 검사를 수행합니다.
 */
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class ProductController {

    private final ProductService productService;
    private final FileStorageService fileStorageService;

    @GetMapping
    public ResponseEntity<org.springframework.data.domain.Page<ProductSummaryRecord>> getProducts(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        // 제품 목록 페이징 조회 수행
        return ResponseEntity.ok(productService.getProductsPaginated(userDetails.getUsername(), page, size));
    }

    @GetMapping("/ingredient-template")
    public ResponseEntity<byte[]> downloadIngredientTemplate() {
        try {
            byte[] excelFile = productService.generateIngredientTemplate();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Ingredient_Template.xlsx")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excelFile);
        } catch (IOException e) {
            log.error("Failed to generate ingredient template: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<Product> getProduct(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "anonymousUser";
        return productService.getProductById(id, username)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')")
    public ResponseEntity<Product> createProduct(@jakarta.validation.Valid @RequestBody Product product,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(productService.createProduct(product, userDetails.getUsername()));
    }

    @GetMapping("/check-duplicate/{itemCode}")
    public ResponseEntity<Boolean> checkDuplicate(@PathVariable String itemCode) {
        log.debug("Checking duplicate for itemCode: {}", itemCode);
        return ResponseEntity.ok(productService.checkItemCodeDuplicate(itemCode));
    }

    @RequestMapping(value = "/{id}", method = {RequestMethod.PUT, RequestMethod.POST})
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')")
    public ResponseEntity<Product> updateProduct(@PathVariable Long id, @jakarta.validation.Valid @RequestBody Product product,
            @AuthenticationPrincipal UserDetails userDetails) {
        log.debug(">>>> [CONTROLLER] ID: {}, Product: {}, Channels count: {}", id, product.getProductName(), (product.getChannels() != null ? product.getChannels().size() : 0));
        return ResponseEntity.ok(productService.updateProduct(id, product, userDetails.getUsername()));
    }

    @PostMapping("/upload")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')")
    public ResponseEntity<String> uploadFile(@RequestParam("file") MultipartFile file,
                                             @RequestParam(value = "productName", required = false) String productName,
                                             @RequestParam(value = "uploadType", required = false) String uploadType,
                                             @RequestParam(value = "extraInfo", required = false) String extraInfo) {
        // 파일 업로드 및 저장 처리
        UploadType ut = UploadType.GENERAL;
        if (uploadType != null) {
            try {
                ut = UploadType.valueOf(uploadType.toUpperCase());
            } catch (IllegalArgumentException e) {
                // Keep general
            }
        }
        String fileName = fileStorageService.storeFile(file, ut, productName, extraInfo);

        String fileDownloadUri = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/uploads/")
                .path(fileName)
                .toUriString();

        return ResponseEntity.ok(fileDownloadUri);
    }

    @PostMapping("/upload-ingredients")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')")
    public ResponseEntity<List<ProductIngredientDto>> uploadIngredientsFile(@RequestParam("file") MultipartFile file) {
        try {
            log.info("Processing Excel file for ingredients upload: {}", file.getOriginalFilename());
            List<com.example.ims.dto.ProductIngredientDto> parsedIngredients = productService.parseIngredientsExcel(file);
            return ResponseEntity.ok(parsedIngredients);
        } catch (Exception e) {
            log.error("Error parsing Excel file: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_DELETE')")
    public ResponseEntity<Void> deleteProduct(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        productService.deleteProduct(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> restoreProduct(@PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        productService.restoreProduct(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}/hard")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> hardDeleteProduct(@PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        productService.hardDeleteProduct(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES', 'QUALITY_TEAM', 'MANUFACTURER')")
    public ResponseEntity<List<ProductHistory>> getHistory(@PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "anonymousUser";
        return ResponseEntity.ok(productService.getHistory(id, username));
    }

    @GetMapping("/master/{itemCode}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES', 'QUALITY_TEAM', 'MANUFACTURER')")
    public ResponseEntity<Product> loadMaster(@PathVariable String itemCode,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "anonymousUser";
        Product master = productService.loadMasterProduct(itemCode, username);
        if (master == null) {
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.ok(master);
    }

    @GetMapping("/search")
    public ResponseEntity<org.springframework.data.domain.Page<ProductSummaryRecord>> search(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String englishProductName,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String manufacturer,
            @RequestParam(required = false) String ingredients,
            @RequestParam(required = false) Boolean isMaster,
            @RequestParam(required = false) java.util.List<String> channelNames,
            org.springframework.data.domain.Pageable pageable) {
        return ResponseEntity
                .ok(productService.searchProducts(userDetails.getUsername(), itemCode, productName, englishProductName, brand, manufacturer, ingredients, isMaster, channelNames, com.example.ims.util.PageableUtils.clamp(pageable)));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('ADMIN','QUALITY','SALES','MANUFACTURER','RESPONSIBLE_SALES')")
    public ResponseEntity<byte[]> exportProducts(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String englishProductName,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String manufacturer,
            @RequestParam(required = false) String ingredients) throws IOException {
        
        String username = userDetails.getUsername();
        log.info(">>>> [EXPORT] Product Excel - User: {}, Filters: itemCode={}, productName={}", username, itemCode, productName);
        
        try {
            byte[] excelFile = productService.exportProducts(username, itemCode, productName, englishProductName, brand, manufacturer, ingredients);
            
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Product_Master_Export.xlsx")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(excelFile);
        } catch (Exception e) {
            log.error(">>>> [EXPORT] [ERROR] Product Excel generation failed for user {}: {}", username, e.getMessage(), e);
            throw e;
        }
    }

    @GetMapping("/master-common-specs")
    public ResponseEntity<List<com.example.ims.dto.MasterCommonSpecDto.MasterCommonSpecGroupDto>> getMasterCommonSpecs(
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(productService.getMasterCommonSpecs(userDetails.getUsername()));
    }

    @PostMapping("/master-common-specs/sync")
    @PreAuthorize("not hasRole('MANUFACTURER') and (hasRole('ADMIN') or hasAuthority('MENU_PRODUCTS_EDIT'))")
    public ResponseEntity<java.util.Map<String, Object>> syncMasterCommonSpecs(
            @RequestBody com.example.ims.dto.MasterCommonSpecDto.MasterSpecSyncRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        int updatedCount = productService.syncMasterCommonSpecs(request, userDetails.getUsername());
        return ResponseEntity.ok(java.util.Map.of(
                "success", true,
                "updatedCount", updatedCount,
                "message", String.format("%d개 파생 품목에 마스터 공통 스펙을 동기화했습니다.", updatedCount)
        ));
    }

}
