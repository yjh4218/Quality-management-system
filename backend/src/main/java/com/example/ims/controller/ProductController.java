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
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 제품 마스터 관리 컨트롤러.
 * [보안 강화] 모든 생성/수정/삭제 요청은 RBAC(Role-Based Access Control)을 통해 권한이 검증됩니다.
 * [데이터 무결성] @Valid 어노테이션을 통해 서버 측에서 2차 데이터 유효성 검사를 수행합니다.
 */
/**
 * [기능 정의] 제품코드 마스터 CRUD, 다중 키워드/채널 페이징 검색, 마스터 품목 매핑 및 변경 이력을 제공합니다.
 * [주요 역할] 제품 페이징 검색, 단건/마스터 조회(미연결 시 200 null 정상 응답), 이력 조회, 이미지/엑셀 연동
 * [접근 권한/격리 정책] ROLE_MANUFACTURER는 본인 소속 회사 제품만 조회 가능(타사 403 IDOR 차단), 수정은 @perm.can('products', 'EDIT')
 * [연관 서비스/화면] ProductService, FileStorageService / ProductListPage.jsx, ProductDrawer.jsx, ProductDashboardPage.jsx
 */
@Tag(name = "02-제품코드 마스터", description = "제품코드 검색·상세·이력·마스터제품 조회·엑셀 일괄 업로드/다운로드 API")
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class ProductController {

    private final ProductService productService;
    private final com.example.ims.service.PlanningSetSharing sharing;
    private final FileStorageService fileStorageService;

    /**
     * 제품코드 마스터 목록/상세 조회 (getProducts)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 목록/상세 조회 (getProducts)", description = "제품코드 마스터 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping
    public ResponseEntity<org.springframework.data.domain.Page<ProductSummaryRecord>> getProducts(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        // 제품 목록 페이징 조회 수행
        return ResponseEntity.ok(productService.getProductsPaginated(userDetails.getUsername(), page, size));
    }

    /**
     * 제품코드 마스터 파일/문서 내보내기 (downloadIngredientTemplate)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 파일/문서 내보내기 (downloadIngredientTemplate)", description = "제품코드 마스터 GET 엔드포인트(/ingredient-template) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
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

    /**
     * 제품코드 마스터 목록/상세 조회 (getProduct)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 목록/상세 조회 (getProduct)", description = "제품코드 마스터 GET 엔드포인트(/{id}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/{id}")
    public ResponseEntity<Product> getProduct(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "anonymousUser";
        return productService.getProductById(id, username)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Operation(summary = "기획세트 공동 제조사 현황", description = "조회 관계(OWNER/SHARED)와 지정·자동 연결 제조사. 볼 수 없는 품목은 404")
    @GetMapping("/{id}/shared-manufacturers")
    public ResponseEntity<com.example.ims.service.PlanningSetSharing.Sharing> getSharedManufacturers(
            @PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        return sharing.describe(userDetails.getUsername(), id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * 제품코드 마스터 신규 등록/제출 (createProduct)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 신규 등록/제출 (createProduct)", description = "제품코드 마스터 POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')")
    @PostMapping
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<Product> createProduct(@jakarta.validation.Valid @RequestBody Product product,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(productService.createProduct(product, userDetails.getUsername()));
    }

    /**
     * 제품코드 마스터 조회 (checkDuplicate)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 조회 (checkDuplicate)", description = "제품코드 마스터 GET 엔드포인트(/check-duplicate/{itemCode}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/check-duplicate/{itemCode}")
    public ResponseEntity<Boolean> checkDuplicate(@PathVariable String itemCode) {
        log.debug("Checking duplicate for itemCode: {}", itemCode);
        return ResponseEntity.ok(productService.checkItemCodeDuplicate(itemCode));
    }

    /**
     * 제품코드 마스터 수정/상태 전이 (updateProduct)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 수정/상태 전이 (updateProduct)", description = "제품코드 마스터 REQUEST 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')")
    @RequestMapping(value = "/{id}", method = {RequestMethod.PUT, RequestMethod.POST})
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')) and !@perm.isManufacturer()")
    public ResponseEntity<Product> updateProduct(@PathVariable Long id, @jakarta.validation.Valid @RequestBody Product product,
            @AuthenticationPrincipal UserDetails userDetails) {
        log.debug(">>>> [CONTROLLER] ID: {}, Product: {}, Channels count: {}", id, product.getProductName(), (product.getChannels() != null ? product.getChannels().size() : 0));
        return ResponseEntity.ok(productService.updateProduct(id, product, userDetails.getUsername()));
    }

    /**
     * 제품코드 마스터 파일 업로드/서빙 (uploadFile)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 파일 업로드/서빙 (uploadFile)", description = "제품코드 마스터 POST 엔드포인트(/upload) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')")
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

    /**
     * 제품코드 마스터 파일 업로드/서빙 (uploadIngredientsFile)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 파일 업로드/서빙 (uploadIngredientsFile)", description = "제품코드 마스터 POST 엔드포인트(/upload-ingredients) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')")
    @PostMapping("/upload-ingredients")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_EDIT')) and !@perm.isManufacturer()")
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

    /**
     * 제품코드 마스터 삭제/복구 (deleteProduct)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 삭제/복구 (deleteProduct)", description = "제품코드 마스터 DELETE 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_DELETE')")
    @DeleteMapping("/{id}")
    @PreAuthorize("(hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'RESPONSIBLE_SALES') or hasAuthority('MENU_PRODUCTS_DELETE')) and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteProduct(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        productService.deleteProduct(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    /**
     * 제품코드 마스터 삭제/복구 (restoreProduct)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 삭제/복구 (restoreProduct)", description = "제품코드 마스터 POST 엔드포인트(/{id}/restore) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/{id}/restore")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> restoreProduct(@PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        productService.restoreProduct(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    /**
     * 제품코드 마스터 삭제/복구 (hardDeleteProduct)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 삭제/복구 (hardDeleteProduct)", description = "제품코드 마스터 DELETE 엔드포인트(/{id}/hard) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/{id}/hard")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> hardDeleteProduct(@PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        productService.hardDeleteProduct(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    /**
     * 제품코드 마스터 목록/상세 조회 (getHistory)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES', 'QUALITY_TEAM', 'MANUFACTURER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 목록/상세 조회 (getHistory)", description = "제품코드 마스터 GET 엔드포인트(/{id}/history) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES', 'QUALITY_TEAM', 'MANUFACTURER')")
    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES', 'QUALITY_TEAM', 'MANUFACTURER')")
    public ResponseEntity<List<ProductHistory>> getHistory(@PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : "anonymousUser";
        return ResponseEntity.ok(productService.getHistory(id, username));
    }

    /**
     * 제품코드 마스터 조회 (loadMaster)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES', 'QUALITY_TEAM', 'MANUFACTURER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 조회 (loadMaster)", description = "제품코드 마스터 GET 엔드포인트(/master/{itemCode}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'RESPONSIBLE_SALES', 'QUALITY_TEAM', 'MANUFACTURER')")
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

    /**
     * 제품코드 마스터 목록/상세 조회 (search)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 목록/상세 조회 (search)", description = "제품코드 마스터 GET 엔드포인트(/search) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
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

    /**
     * 제품코드 마스터 파일/문서 내보내기 (exportProducts)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','SALES','MANUFACTURER','RESPONSIBLE_SALES')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 파일/문서 내보내기 (exportProducts)", description = "제품코드 마스터 GET 엔드포인트(/export) - 권한: hasAnyRole('ADMIN','QUALITY','SALES','MANUFACTURER','RESPONSIBLE_SALES')")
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

    /**
     * 제품코드 마스터 목록/상세 조회 (getMasterCommonSpecs)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 목록/상세 조회 (getMasterCommonSpecs)", description = "제품코드 마스터 GET 엔드포인트(/master-common-specs) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/master-common-specs")
    public ResponseEntity<List<com.example.ims.dto.MasterCommonSpecDto.MasterCommonSpecGroupDto>> getMasterCommonSpecs(
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(productService.getMasterCommonSpecs(userDetails.getUsername()));
    }

    /**
     * 제품코드 마스터 등록/처리 (syncMasterCommonSpecs)
     * - 주요 처리 흐름: 제품코드 마스터 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: not hasRole('MANUFACTURER') and (hasRole('ADMIN') or hasAuthority('MENU_PRODUCTS_EDIT'))
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제품코드 마스터 등록/처리 (syncMasterCommonSpecs)", description = "제품코드 마스터 POST 엔드포인트(/master-common-specs/sync) - 권한: not hasRole('MANUFACTURER') and (hasRole('ADMIN') or hasAuthority('MENU_PRODUCTS_EDIT'))")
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
