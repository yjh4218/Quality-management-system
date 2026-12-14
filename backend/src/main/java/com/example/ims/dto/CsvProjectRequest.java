package com.example.ims.dto;

import com.example.ims.entity.CsvProjectStatus;
import com.example.ims.entity.GampCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] CSV(컴퓨터화 시스템 밸리데이션) 프로젝트 등록 및 수정 요청 DTO
 * [사용 위치] CsvValidationController 및 CSV 프로젝트 생성/수정 모달
 * [주의사항] GAMP 5 카테고리 및 밸리데이션·QA 책임자 성명 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvProjectRequest {
    /** 프로젝트 코드 (필수) */
    @NotBlank(message = "프로젝트 코드는 필수입니다.")
    private String projectCode;

    /** 프로젝트 명칭 (필수) */
    @NotBlank(message = "프로젝트 명칭은 필수입니다.")
    private String projectName;

    /** 대상 시스템 버전 (필수) */
    @NotBlank(message = "대상 시스템 버전은 필수입니다.")
    private String systemVersion;

    /** GAMP 5 소프트웨어 분류 카테고리 (필수) */
    @NotNull(message = "GAMP 5 카테고리는 필수입니다.")
    private GampCategory gampCategory;

    /** 대상 시스템 개요 설명 */
    private String systemDescription;

    /** 밸리데이션 책임자(Lead) 성명 (필수) */
    @NotBlank(message = "밸리데이션 책임자(Lead)는 필수입니다.")
    private String validationLead;

    /** 품질관리 책임자(QA Manager) 성명 (필수) */
    @NotBlank(message = "품질관리 책임자는 필수입니다.")
    private String qaManager;

    /** 경영진 스폰서 성명 */
    private String executiveSponsor;
    /** 계획 시작일 (YYYY-MM-DD) */
    private LocalDate plannedStartDate;
    /** 계획 종료일 (YYYY-MM-DD) */
    private LocalDate plannedEndDate;
    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate actualCompletionDate;
    /** 프로젝트 진행 상태 */
    private CsvProjectStatus projectStatus;
    /** 밸리데이션 종합 결론 */
    private String overallConclusion;
}
