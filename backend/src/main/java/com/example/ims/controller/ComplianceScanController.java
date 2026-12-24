package com.example.ims.controller;

import com.example.ims.dto.ComplianceScanDto;
import com.example.ims.dto.IngredientPrecautionDto;
import com.example.ims.service.ComplianceScanService;
import com.example.ims.service.IngredientPrecautionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 제품 전성분 목록을 식약처·글로벌 규제 한도 데이터베이스와 대조해 부적합 성분을 스캔합니다.
 * [주요 역할] 전성분 금지·배합한도 초과 자동 검출 및 라벨 주의사항 문구 생성
 * [접근 권한/격리 정책] @perm.can('ingredientCompliance', ...) 권한 기반 통제
 * [연관 서비스/화면] ComplianceScanService, IngredientPrecautionService / IngredientCompliancePage.jsx
 */
@Tag(name = "02-전성분 규제 스캔", description = "제품 전성분과 국가별 규제/주의사항 규칙 대조 스캔 API")
@RestController
@RequestMapping("/api/compliance")
@RequiredArgsConstructor
public class ComplianceScanController {

    private final ComplianceScanService complianceScanService;
    private final IngredientPrecautionService ingredientPrecautionService;

    /**
     * 전성분 규제 스캔 등록/처리 (scanIngredients)
     * - 주요 처리 흐름: 전성분 규제 스캔 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전성분 규제 스캔 등록/처리 (scanIngredients)", description = "전성분 규제 스캔 POST 엔드포인트(/scan) - 권한: isAuthenticated()")
    @PostMapping("/scan")
    @PreAuthorize("@perm.can('ingredientCompliance', 'VIEW') or hasAuthority('INGREDIENT_SAFETY_VIEW') or @perm.isManufacturer()")
    public ResponseEntity<ComplianceScanDto.Response> scanIngredients(@RequestBody ComplianceScanDto.Request request) {
        return ResponseEntity.ok(complianceScanService.scanIngredients(request));
    }

    /**
     * 전성분 규제 스캔 등록/처리 (evaluatePrecautions)
     * - 주요 처리 흐름: 전성분 규제 스캔 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전성분 규제 스캔 등록/처리 (evaluatePrecautions)", description = "전성분 규제 스캔 POST 엔드포인트(/evaluate-precautions) - 권한: isAuthenticated()")
    @PostMapping("/evaluate-precautions")
    @PreAuthorize("@perm.can('ingredientCompliance', 'VIEW') or hasAuthority('INGREDIENT_SAFETY_VIEW') or @perm.isManufacturer()")
    public ResponseEntity<IngredientPrecautionDto.EvaluateResponse> evaluatePrecautions(@RequestBody IngredientPrecautionDto.EvaluateRequest request) {
        return ResponseEntity.ok(ingredientPrecautionService.evaluatePrecautions(request));
    }
}
