package com.example.ims.controller;

import com.example.ims.dto.ApiResponse;
import com.example.ims.service.ProductIngredientService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 화장품/의약외품 원료 성분별 국내외 규제 한도 및 주의사항 규칙을 관리하는 컨트롤러입니다.
 * [주요 역할] 규제 성분 CRUD, 제품 전성분 매핑 조회, 규제 이력 추적 및 크롤러 연동
 * [접근 권한/격리 정책] @perm.can('ingredientCompliance', ...) 권한 통제
 * [연관 서비스/화면] ProductIngredientService / IngredientCompliancePage.jsx
 */
@Tag(name = "02-성분 안전성 규제 기준", description = "원료 성분·배합 한도·규제 변경 이력·주의사항 규칙 관리 API")
@RestController
@RequestMapping("/api/quality/ingredients")
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_VIEW') and !@perm.isManufacturer()")
public class IngredientSafetyController {

    private final ProductIngredientService ingredientService;

    /**
     * 성분 안전성 규제 기준 등록/처리 (analyzeIngredients)
     * - 주요 처리 흐름: 성분 안전성 규제 기준 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "성분 안전성 규제 기준 등록/처리 (analyzeIngredients)", description = "성분 안전성 규제 기준 POST 엔드포인트(/analyze) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/analyze")
    public ResponseEntity<ApiResponse<List<ProductIngredientService.IngredientAnalysisResult>>> analyzeIngredients(
            @RequestParam("file") MultipartFile file) {
        try {
            List<ProductIngredientService.IngredientAnalysisResult> results = ingredientService
                    .analyzeIngredientsFromExcel(file);
            return ResponseEntity.ok(ApiResponse.success(results));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("엑셀 파일 처리 중 오류가 발생했습니다: " + e.getMessage()));
        }
    }

    /**
     * 성분 안전성 규제 기준 목록/상세 조회 (listAllIngredients)
     * - 주요 처리 흐름: 성분 안전성 규제 기준 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "성분 안전성 규제 기준 목록/상세 조회 (listAllIngredients)", description = "성분 안전성 규제 기준 GET 엔드포인트(/list) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/list")
    public ResponseEntity<ApiResponse<org.springframework.data.domain.Page<com.example.ims.entity.RegulatoryIngredient>>> listAllIngredients(
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        try {
            org.springframework.data.domain.Pageable pageable = com.example.ims.util.PageableUtils.of(page, size);
            org.springframework.data.domain.Page<com.example.ims.entity.RegulatoryIngredient> result = 
                    ingredientService.getRegulatoryIngredientsPaged(search, pageable);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Failed to list paged ingredients", e);
            throw e;
        }
    }

    /**
     * 성분 안전성 규제 기준 목록/상세 조회 (getRegulationHistory)
     * - 주요 처리 흐름: 성분 안전성 규제 기준 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "성분 안전성 규제 기준 목록/상세 조회 (getRegulationHistory)", description = "성분 안전성 규제 기준 GET 엔드포인트(/history) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/history")
    public ResponseEntity<ApiResponse<org.springframework.data.domain.Page<com.example.ims.entity.IngredientRegulationHistory>>> getRegulationHistory(
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "50") int size) {
        try {
            org.springframework.data.domain.Pageable pageable = com.example.ims.util.PageableUtils.of(page, size);
            org.springframework.data.domain.Page<com.example.ims.entity.IngredientRegulationHistory> result = 
                    ingredientService.getRegulationHistoryPaged(search, pageable);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Failed to list paged ingredient history", e);
            throw e;
        }
    }

    /**
     * 성분 안전성 규제 기준 등록/처리 (triggerManualSync)
     * - 주요 처리 흐름: 성분 안전성 규제 기준 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_EDIT', 'INGREDIENT_SAFETY_SYNC')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "성분 안전성 규제 기준 등록/처리 (triggerManualSync)", description = "성분 안전성 규제 기준 POST 엔드포인트(/sync) - 권한: hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_EDIT', 'INGREDIENT_SAFETY_SYNC') and !@perm.isManufacturer()")
    @PostMapping("/sync")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_EDIT', 'INGREDIENT_SAFETY_SYNC') and !@perm.isManufacturer()")
    public ResponseEntity<ApiResponse<String>> triggerManualSync(
            @RequestParam(value = "countries", defaultValue = "KR,EU,US,CN,JP") String countries) {
        try {
            log.info(">>>> [MANUAL SYNC] Triggered for: {}", countries);
            List<String> countryList = List.of(countries.split(","));
            ingredientService.triggerManualSync(countryList);
            return ResponseEntity.ok(ApiResponse.success("최신 데이터 동기화가 성공적으로 완료되었습니다."));
        } catch (Exception e) {
            log.error("Manual sync failed", e);
            return ResponseEntity.badRequest().body(ApiResponse.error("데이터 동기화 중 오류가 발생했습니다: " + e.getMessage()));
        }
    }

    /**
     * 성분 안전성 규제 기준 파일/문서 내보내기 (exportToExcel)
     * - 주요 처리 흐름: 성분 안전성 규제 기준 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_EDIT', 'INGREDIENT_SAFETY_SYNC')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "성분 안전성 규제 기준 파일/문서 내보내기 (exportToExcel)", description = "성분 안전성 규제 기준 GET 엔드포인트(/export) - 권한: hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_EDIT', 'INGREDIENT_SAFETY_SYNC') and !@perm.isManufacturer()")
    @GetMapping("/export")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_EDIT', 'INGREDIENT_SAFETY_SYNC') and !@perm.isManufacturer()")
    public ResponseEntity<byte[]> exportToExcel() {
        try {
            byte[] excelContent = ingredientService.exportRegulatoryIngredientsToExcel();
            return ResponseEntity.ok()
                    .header("Content-Disposition",
                            "attachment; filename=Global_Ingredient_Regulations_" + java.time.LocalDate.now() + ".xlsx")
                    .header("Content-Type", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    .body(excelContent);
        } catch (Exception e) {
            log.error("Excel export failed", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 성분 안전성 규제 기준 통계/KPI 조회 (getSyncStatus)
     * - 주요 처리 흐름: 성분 안전성 규제 기준 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "성분 안전성 규제 기준 통계/KPI 조회 (getSyncStatus)", description = "성분 안전성 규제 기준 GET 엔드포인트(/sync-status) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/sync-status")
    public ResponseEntity<Boolean> getSyncStatus() {
        return ResponseEntity.ok(ingredientService.isSyncing());
    }

    /**
     * 성분 안전성 규제 기준 수정/상태 전이 (updateIngredient)
     * - 주요 처리 흐름: 성분 안전성 규제 기준 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "성분 안전성 규제 기준 수정/상태 전이 (updateIngredient)", description = "성분 안전성 규제 기준 PUT 엔드포인트(/{id}) - 권한: hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_EDIT') and !@perm.isManufacturer()")
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'MENU_INGREDIENTCOMPLIANCE_EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<ApiResponse<com.example.ims.entity.RegulatoryIngredient>> updateIngredient(
            @PathVariable("id") Long id,
            @RequestBody com.example.ims.dto.RegulatoryIngredientUpdateDto updatedData) {
        try {
            com.example.ims.entity.RegulatoryIngredient result = ingredientService.updateRegulatoryIngredient(id, updatedData);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Exception e) {
            log.error("Failed to update ingredient", e);
            return ResponseEntity.badRequest().body(ApiResponse.error("성분 정보 수정 중 오류가 발생했습니다: " + e.getMessage()));
        }
    }
}
