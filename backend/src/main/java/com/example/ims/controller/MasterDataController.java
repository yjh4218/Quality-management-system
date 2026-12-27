package com.example.ims.controller;

import com.example.ims.entity.*;
import com.example.ims.dto.ApiResponse;
import com.example.ims.service.MasterDataService;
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
 * 마스터 데이터 관리 API (Feature 2, 3, 4, 11)
 */
/**
 * [기능 정의] 포장공정 템플릿, 포장 부자재, 공통 스펙 등 시스템 기준정보 엔티티를 관리합니다.
 * [주요 역할] 동적 마스터 데이터 엔티티 조회, 등록, 수정, 삭제 및 이미지 업로드
 * [접근 권한/격리 정책] ROLE_RESPONSIBLE_SALES 동적 권한(@perm.can) 적용, ROLE_MANUFACTURER는 배정 범위 외 403 차단
 * [연관 서비스/화면] MasterDataService / PackagingTemplatePage.jsx, BomMasterPage.jsx, MasterCommonSpecSplitView.jsx
 */
@Tag(name = "02-마스터 기준데이터 관리", description = "포장공정 템플릿, 부자재·레이어, 공통 스펙 등 마스터 기준정보 통합 API")
@RestController
@RequestMapping("/api/admin/master-data")
@RequiredArgsConstructor
public class MasterDataController {

    private final MasterDataService masterDataService;
    private final com.example.ims.service.BomCategoryService bomCategoryService;
    private final com.example.ims.service.FileStorageService fileStorageService;

    // --- Common Uploads ---
    /**
     * 마스터 기준데이터 관리 파일 업로드/서빙 (uploadFile)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 파일 업로드/서빙 (uploadFile)", description = "마스터 기준데이터 관리 POST 엔드포인트(/upload) - 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')")
    @PostMapping("/upload")
    @PreAuthorize("@perm.can('bomMaster', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<String> uploadFile(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @RequestParam(value = "prefix", required = false, defaultValue = "MASTER") String prefix) {
        String fileName = fileStorageService.storeFile(file, prefix);
        String fileDownloadUri = org.springframework.web.servlet.support.ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/uploads/")
                .path(fileName)
                .toUriString();
        return ResponseEntity.ok(fileDownloadUri);
    }

    // --- Templates (Feature 2) ---
    /**
     * 마스터 기준데이터 관리 목록/상세 조회 (getTemplates)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN') or @perm.canAny('VIEW', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PACKAGING_VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 목록/상세 조회 (getTemplates)", description = "마스터 기준데이터 관리 GET 엔드포인트(/templates) - 권한: (hasRole('ADMIN') or @perm.canAny('VIEW', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PACKAGING_VIEW')) and !@perm.isManufacturer()")
    @GetMapping("/templates")
    @PreAuthorize("(hasRole('ADMIN') or @perm.canAny('VIEW', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PACKAGING_VIEW')) and !@perm.isManufacturer()")
    public ResponseEntity<List<PackagingMethodTemplate>> getTemplates() {
        return ResponseEntity.ok(masterDataService.getAllTemplates());
    }

    /**
     * 마스터 기준데이터 관리 신규 등록/제출 (saveTemplate)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM') or @perm.can('packagingTemplates', 'EDIT') or hasAuthority('MENU_PACKAGING_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 신규 등록/제출 (saveTemplate)", description = "마스터 기준데이터 관리 POST 엔드포인트(/templates) - 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM') or @perm.can('packagingTemplates', 'EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    @PostMapping("/templates")
    @PreAuthorize("@perm.can('packagingTemplates', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<PackagingMethodTemplate> saveTemplate(
            @jakarta.validation.Valid @RequestBody PackagingMethodTemplate template,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(masterDataService.saveTemplate(template, userDetails.getUsername()));
    }



    // --- Materials (Feature 11) ---
    /**
     * 마스터 기준데이터 관리 목록/상세 조회 (getMaterials)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 목록/상세 조회 (getMaterials)", description = "마스터 기준데이터 관리 GET 엔드포인트(/materials) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/materials")
    @PreAuthorize("!hasRole('MANUFACTURER')")
    public ResponseEntity<List<MasterPackagingMaterial>> getMaterials(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(masterDataService.getAllMaterials(userDetails.getUsername()));
    }

    /**
     * 마스터 기준데이터 관리 신규 등록/제출 (saveMaterial)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 신규 등록/제출 (saveMaterial)", description = "마스터 기준데이터 관리 POST 엔드포인트(/materials) - 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')")
    @PostMapping("/materials")
    @PreAuthorize("@perm.can('bomMaster', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<MasterPackagingMaterial> saveMaterial(
            @jakarta.validation.Valid @RequestBody MasterPackagingMaterial material,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(masterDataService.saveMaterial(material, userDetails.getUsername()));
    }

    /**
     * 마스터 기준데이터 관리 목록/상세 조회 (searchMaterials)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 목록/상세 조회 (searchMaterials)", description = "마스터 기준데이터 관리 GET 엔드포인트(/materials/search) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/materials/search")
    @PreAuthorize("!hasRole('MANUFACTURER')")
    public ResponseEntity<List<MasterPackagingMaterial>> searchMaterials(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String bomCode,
            @RequestParam(required = false) String componentName,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String detailedType,
            @RequestParam(required = false) String detailedMaterial,
            @RequestParam(required = false) String manufacturer) {
        return ResponseEntity.ok(masterDataService.searchMaterials(userDetails.getUsername(), bomCode, componentName, type, detailedType, detailedMaterial, manufacturer));
    }

    /**
     * 마스터 기준데이터 관리 조회 (checkBomCode)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 조회 (checkBomCode)", description = "마스터 기준데이터 관리 GET 엔드포인트(/materials/check-bom-code) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/materials/check-bom-code")
    @PreAuthorize("@perm.can('bomMaster', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<?> checkBomCode(@RequestParam String bomCode) {
        try {
            return ResponseEntity.ok(masterDataService.checkBomCodeExists(bomCode));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("BOM 코드 중복 확인 중 오류가 발생했습니다.");
        }
    }

    /**
     * 마스터 기준데이터 관리 조회 (generateBomCode)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 조회 (generateBomCode)", description = "마스터 기준데이터 관리 GET 엔드포인트(/materials/generate-code) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/materials/generate-code")
    @PreAuthorize("@perm.can('bomMaster', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<?> generateBomCode(@RequestParam(required = false, defaultValue = "기타") String type) {
        try {
            return ResponseEntity.ok(masterDataService.generateNextBomCode(type));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("BOM 코드 자동 생성 중 오류가 발생했습니다.");
        }
    }

    // --- BOM Categories ---
    /**
     * 마스터 기준데이터 관리 목록/상세 조회 (getActiveBomCategories)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 목록/상세 조회 (getActiveBomCategories)", description = "마스터 기준데이터 관리 GET 엔드포인트(/bom-categories/active) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/bom-categories/active")
    @PreAuthorize("!hasRole('MANUFACTURER')")
    public ResponseEntity<?> getActiveBomCategories() {
        try {
            return ResponseEntity.ok(ApiResponse.success(bomCategoryService.getAllActiveCategories()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("활성 BOM 카테고리 목록을 가져오는 중 오류가 발생했습니다."));
        }
    }

    /**
     * 마스터 기준데이터 관리 목록/상세 조회 (getAllBomCategories)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 목록/상세 조회 (getAllBomCategories)", description = "마스터 기준데이터 관리 GET 엔드포인트(/bom-categories/all) - 권한: hasRole('ADMIN')")
    @GetMapping("/bom-categories/all")
    @PreAuthorize("@perm.can('bomMaster', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<?> getAllBomCategories() {
        try {
            return ResponseEntity.ok(ApiResponse.success(bomCategoryService.getAllCategories()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("전체 BOM 카테고리 목록을 가져오는 중 오류가 발생했습니다."));
        }
    }

    /**
     * 마스터 기준데이터 관리 신규 등록/제출 (saveBomCategory)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 신규 등록/제출 (saveBomCategory)", description = "마스터 기준데이터 관리 POST 엔드포인트(/bom-categories) - 권한: hasRole('ADMIN')")
    @PostMapping("/bom-categories")
    @PreAuthorize("@perm.can('bomMaster', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> saveBomCategory(@jakarta.validation.Valid @RequestBody BomCategory category, @AuthenticationPrincipal UserDetails userDetails) {
        try {
            return ResponseEntity.ok(ApiResponse.success(bomCategoryService.saveCategory(category, userDetails.getUsername())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("BOM 카테고리 저장 중 오류가 발생했습니다."));
        }
    }

    /**
     * 마스터 기준데이터 관리 삭제/복구 (softDeleteBomCategory)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 삭제/복구 (softDeleteBomCategory)", description = "마스터 기준데이터 관리 DELETE 엔드포인트(/bom-categories/{id}/soft) - 권한: hasRole('ADMIN')")
    @DeleteMapping("/bom-categories/{id}/soft")
    @PreAuthorize("@perm.can('bomMaster', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<?> softDeleteBomCategory(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        try {
            bomCategoryService.softDelete(id, userDetails.getUsername());
            return ResponseEntity.ok(ApiResponse.success(null));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("BOM 카테고리 숨김 처리 중 오류가 발생했습니다."));
        }
    }

    /**
     * 마스터 기준데이터 관리 삭제/복구 (hardDeleteBomCategory)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 삭제/복구 (hardDeleteBomCategory)", description = "마스터 기준데이터 관리 DELETE 엔드포인트(/bom-categories/{id}/hard) - 권한: hasRole('ADMIN')")
    @DeleteMapping("/bom-categories/{id}/hard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> hardDeleteBomCategory(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        try {
            bomCategoryService.hardDelete(id, userDetails.getUsername());
            return ResponseEntity.ok(ApiResponse.success(null));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("BOM 카테고리 영구 삭제 중 오류가 발생했습니다."));
        }
    }

    // --- Channel Stickers (Feature 8) ---
    /**
     * 마스터 기준데이터 관리 목록/상세 조회 (getStickers)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 목록/상세 조회 (getStickers)", description = "마스터 기준데이터 관리 GET 엔드포인트(/stickers) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/stickers")
    @PreAuthorize("!hasRole('MANUFACTURER')")
    public ResponseEntity<List<ChannelStickerImage>> getStickers() {
        return ResponseEntity.ok(masterDataService.getAllStickers());
    }

    /**
     * 마스터 기준데이터 관리 신규 등록/제출 (saveSticker)
     * - 주요 처리 흐름: 마스터 기준데이터 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "마스터 기준데이터 관리 신규 등록/제출 (saveSticker)", description = "마스터 기준데이터 관리 POST 엔드포인트(/stickers) - 권한: hasAnyRole('ADMIN', 'QUALITY_TEAM')")
    @PostMapping("/stickers")
    @PreAuthorize("@perm.can('bomMaster', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<ChannelStickerImage> saveSticker(
            @jakarta.validation.Valid @RequestBody ChannelStickerImage sticker,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(masterDataService.saveSticker(sticker, userDetails.getUsername()));
    }
}
