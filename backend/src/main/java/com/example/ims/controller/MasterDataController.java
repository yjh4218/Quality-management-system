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

/**
 * 마스터 데이터 관리 API (Feature 2, 3, 4, 11)
 */
@RestController
@RequestMapping("/api/admin/master-data")
@RequiredArgsConstructor
public class MasterDataController {

    private final MasterDataService masterDataService;
    private final com.example.ims.service.BomCategoryService bomCategoryService;
    private final com.example.ims.service.FileStorageService fileStorageService;

    // --- Common Uploads ---
    @PostMapping("/upload")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY_TEAM')")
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
    @GetMapping("/templates")
    @PreAuthorize("hasRole('ADMIN') or @perm.canAny('VIEW', 'packagingTemplates', 'spaceRatioCalculator', 'outboxCalculator') or hasAuthority('MENU_PACKAGING_VIEW')")
    public ResponseEntity<List<PackagingMethodTemplate>> getTemplates() {
        return ResponseEntity.ok(masterDataService.getAllTemplates());
    }

    @PostMapping("/templates")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY_TEAM') or @perm.can('packagingTemplates', 'EDIT') or hasAuthority('MENU_PACKAGING_EDIT')")
    public ResponseEntity<PackagingMethodTemplate> saveTemplate(
            @jakarta.validation.Valid @RequestBody PackagingMethodTemplate template,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(masterDataService.saveTemplate(template, userDetails.getUsername()));
    }



    // --- Materials (Feature 11) ---
    @GetMapping("/materials")
    public ResponseEntity<List<MasterPackagingMaterial>> getMaterials(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(masterDataService.getAllMaterials(userDetails.getUsername()));
    }

    @PostMapping("/materials")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY_TEAM')")
    public ResponseEntity<MasterPackagingMaterial> saveMaterial(
            @jakarta.validation.Valid @RequestBody MasterPackagingMaterial material,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(masterDataService.saveMaterial(material, userDetails.getUsername()));
    }

    @GetMapping("/materials/search")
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

    @GetMapping("/materials/check-bom-code")
    public ResponseEntity<?> checkBomCode(@RequestParam String bomCode) {
        try {
            return ResponseEntity.ok(masterDataService.checkBomCodeExists(bomCode));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("BOM 코드 중복 확인 중 오류가 발생했습니다.");
        }
    }

    @GetMapping("/materials/generate-code")
    public ResponseEntity<?> generateBomCode(@RequestParam(required = false, defaultValue = "기타") String type) {
        try {
            return ResponseEntity.ok(masterDataService.generateNextBomCode(type));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("BOM 코드 자동 생성 중 오류가 발생했습니다.");
        }
    }

    // --- BOM Categories ---
    @GetMapping("/bom-categories/active")
    public ResponseEntity<?> getActiveBomCategories() {
        try {
            return ResponseEntity.ok(ApiResponse.success(bomCategoryService.getAllActiveCategories()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("활성 BOM 카테고리 목록을 가져오는 중 오류가 발생했습니다."));
        }
    }

    @GetMapping("/bom-categories/all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> getAllBomCategories() {
        try {
            return ResponseEntity.ok(ApiResponse.success(bomCategoryService.getAllCategories()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("전체 BOM 카테고리 목록을 가져오는 중 오류가 발생했습니다."));
        }
    }

    @PostMapping("/bom-categories")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> saveBomCategory(@jakarta.validation.Valid @RequestBody BomCategory category, @AuthenticationPrincipal UserDetails userDetails) {
        try {
            return ResponseEntity.ok(ApiResponse.success(bomCategoryService.saveCategory(category, userDetails.getUsername())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("BOM 카테고리 저장 중 오류가 발생했습니다."));
        }
    }

    @DeleteMapping("/bom-categories/{id}/soft")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> softDeleteBomCategory(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        try {
            bomCategoryService.softDelete(id, userDetails.getUsername());
            return ResponseEntity.ok(ApiResponse.success(null));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("BOM 카테고리 숨김 처리 중 오류가 발생했습니다."));
        }
    }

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
    @GetMapping("/stickers")
    public ResponseEntity<List<ChannelStickerImage>> getStickers() {
        return ResponseEntity.ok(masterDataService.getAllStickers());
    }

    @PostMapping("/stickers")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY_TEAM')")
    public ResponseEntity<ChannelStickerImage> saveSticker(
            @jakarta.validation.Valid @RequestBody ChannelStickerImage sticker,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(masterDataService.saveSticker(sticker, userDetails.getUsername()));
    }
}
