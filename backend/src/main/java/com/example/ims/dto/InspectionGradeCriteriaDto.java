package com.example.ims.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InspectionGradeCriteriaDto {
    @NotNull(message = "이력 조회 기간(일)은 필수입니다.")
    @Min(value = 1, message = "이력 조회 기간은 1일 이상이어야 합니다.")
    private Integer lookbackDays;

    @NotNull(message = "집중 점검 전환 부적합 건수는 필수입니다.")
    @Min(value = 1, message = "집중 점검 전환 부적합 건수는 1건 이상이어야 합니다.")
    private Integer tightenedDefectCount;

    @NotNull(message = "집중 점검 해제 연속 적합 횟수는 필수입니다.")
    @Min(value = 1, message = "집중 점검 해제 연속 적합 횟수는 1회 이상이어야 합니다.")
    private Integer releaseConsecutivePass;

    @NotNull(message = "간소화 점검 연속 적합 횟수는 필수입니다.")
    @Min(value = 1, message = "간소화 점검 연속 적합 횟수는 1회 이상이어야 합니다.")
    private Integer reducedConsecutivePass;
}
