package com.example.ims.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 제조사별 입고검사 등급(일반/집중/간소화) 자동 전환 기준 설정 DTO
 * [사용 위치] InspectionGradeCriteriaController (/api/inspection-grade-criteria) 및 검사등급 기준 설정 모달
 * [주의사항] 모든 기준값은 1 이상의 정수 필수 입력
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InspectionGradeCriteriaDto {
    /** 이력 조회 대상 기간 (일 단위, 최소 1일) */
    @NotNull(message = "이력 조회 기간(일)은 필수입니다.")
    @Min(value = 1, message = "이력 조회 기간은 1일 이상이어야 합니다.")
    private Integer lookbackDays;

    /** 집중 점검(Tightened) 전환 기준 부적합 건수 (최소 1건) */
    @NotNull(message = "집중 점검 전환 부적합 건수는 필수입니다.")
    @Min(value = 1, message = "집중 점검 전환 부적합 건수는 1건 이상이어야 합니다.")
    private Integer tightenedDefectCount;

    /** 집중 점검 해제 필요 연속 적합 횟수 (최소 1회) */
    @NotNull(message = "집중 점검 해제 연속 적합 횟수는 필수입니다.")
    @Min(value = 1, message = "집중 점검 해제 연속 적합 횟수는 1회 이상이어야 합니다.")
    private Integer releaseConsecutivePass;

    /** 간소화 점검(Reduced) 전환 연속 적합 횟수 (최소 1회) */
    @NotNull(message = "간소화 점검 연속 적합 횟수는 필수입니다.")
    @Min(value = 1, message = "간소화 점검 연속 적합 횟수는 1회 이상이어야 합니다.")
    private Integer reducedConsecutivePass;
}
