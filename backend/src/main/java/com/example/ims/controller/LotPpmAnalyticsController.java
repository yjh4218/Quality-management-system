package com.example.ims.controller;

import com.example.ims.dto.LotPpmAnalysisDto;
import com.example.ims.dto.QualityAnalyticsSummaryDto;
import com.example.ims.service.LotRootCauseAnalysisService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 기간·품목·제조사별 LOT 불량률(PPM) 및 클레임 근본원인 통계를 집계합니다.
 * [주요 역할] PPM 지수 산출, 제조사별 품질 추이, 불량 유형 Top N 분석 데이터 반환
 * [접근 권한/격리 정책] 사내 품질/클레임 열람 권한 보유자(ROLE_MANUFACTURER는 자사 품목 기준으로만 격리)
 * [연관 서비스/화면] LotRootCauseAnalysisService / LotPpmDashboardPage.jsx
 */
@Tag(name = "04-LOT PPM·근본원인 분석", description = "입고수량 대비 클레임 발생 불량률(PPM), 대/중/소 분류 파레토 및 제조사 스코어 분석 API")
@RestController
@RequestMapping("/api/quality-analytics")
@RequiredArgsConstructor
public class LotPpmAnalyticsController {

    private final LotRootCauseAnalysisService lotRootCauseAnalysisService;

    /**
     * LOT PPM·근본원인 분석 목록/상세 조회 (getLotPpmAnalysis)
     * - 주요 처리 흐름: LOT PPM·근본원인 분석 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME, T(com.example.ims.config.RoleConstants).QUALITY_NAME, T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "LOT PPM·근본원인 분석 목록/상세 조회 (getLotPpmAnalysis)", description = "LOT PPM·근본원인 분석 GET 엔드포인트(/lot-ppm) - 권한: hasAnyRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME, T(com.example.ims.config.RoleConstants).QUALITY_NAME, T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME)")
    @GetMapping("/lot-ppm")
    @PreAuthorize("hasAnyRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME, T(com.example.ims.config.RoleConstants).QUALITY_NAME, T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME)")
    public ResponseEntity<List<LotPpmAnalysisDto>> getLotPpmAnalysis(
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String lotNumber,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false, defaultValue = "false") boolean groupByMaster) {
        
        List<LotPpmAnalysisDto> results = lotRootCauseAnalysisService.analyzeLotPpm(itemCode, productName, lotNumber, startDate, endDate, groupByMaster);
        return ResponseEntity.ok(results);
    }

    /**
     * LOT PPM·근본원인 분석 통계/KPI 조회 (getQualityAnalyticsSummary)
     * - 주요 처리 흐름: LOT PPM·근본원인 분석 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME, T(com.example.ims.config.RoleConstants).QUALITY_NAME, T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "LOT PPM·근본원인 분석 통계/KPI 조회 (getQualityAnalyticsSummary)", description = "LOT PPM·근본원인 분석 GET 엔드포인트(/summary) - 권한: hasAnyRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME, T(com.example.ims.config.RoleConstants).QUALITY_NAME, T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME)")
    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME, T(com.example.ims.config.RoleConstants).QUALITY_NAME, T(com.example.ims.config.RoleConstants).QUALITY_TEAM_NAME)")
    public ResponseEntity<QualityAnalyticsSummaryDto> getQualityAnalyticsSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        
        QualityAnalyticsSummaryDto summary = lotRootCauseAnalysisService.getQualityAnalyticsSummary(startDate, endDate);
        return ResponseEntity.ok(summary);
    }
}
