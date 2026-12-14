package com.example.ims.dto;

import com.example.ims.entity.ProductFamily;
import com.example.ims.entity.TrainingCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] 표준 교육과정 마스터 등록 및 수정 요청 DTO
 * [사용 위치] TrainingController (/api/eqms/training/courses) 및 교육과정 등록 모달
 * [주의사항] cycleMonths는 개월 단위(12=연간, 6=반기, 0=일회성), trainingHours는 시간 단위
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrainingCourseRequest {

    /** 교육과정 코드 (필수) */
    @NotBlank(message = "교육과정 코드는 필수입니다.")
    private String courseCode;

    /** 교육과정 명칭 (필수) */
    @NotBlank(message = "교육과정 명칭은 필수입니다.")
    private String courseName;

    /** 교육 카테고리 (GMP, MEDICAL_DEVICE 등, 필수) */
    @NotNull(message = "교육 카테고리는 필수입니다.")
    private TrainingCategory category;

    /** 적용 제품군 (COMMON, COSMETICS, MEDICAL_DEVICE, 필수) */
    @NotNull(message = "적용 제품군은 필수입니다.")
    private ProductFamily targetFamily;

    /** 대상 직무/부서 */
    private String targetAudience;

    /** 교육 갱신 주기 (개월 단위, 필수) */
    @NotNull(message = "교육 주기는 필수입니다.")
    private Integer cycleMonths;

    /** 수료 기준 합격 점수 */
    private Integer passingScore;

    /** 교육 시간 (시간 단위) */
    private Double trainingHours;

    /** 법정/규제 필수 교육 여부 */
    private Boolean isRequired;

    /** 강사/교육 기관 */
    private String instructor;

    /** 교육 목표 및 커리큘럼 설명 */
    private String description;

    /** 교육 교재/자료 URL */
    private String materialUrl;

    /** 과정 운영 상태 (ACTIVE, INACTIVE) */
    private String status;
}
