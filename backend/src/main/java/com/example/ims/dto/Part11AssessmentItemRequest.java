package com.example.ims.dto;

import com.example.ims.entity.Part11ComplianceStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 21 CFR Part 11 전자기록/전자서명 적합성 평가 항목 등록·수정 요청 DTO
 * [사용 위치] OfficialRecordController (/api/eqms/official-records/part11) 및 Part 11 평가 모달
 * [주의사항] sectionCode, requirementTitle, complianceStatus는 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Part11AssessmentItemRequest {

    /** 규제 조항 코드 (예: §11.10(a), 필수) */
    @NotBlank(message = "규제 조항 코드는 필수입니다.")
    private String sectionCode;

    /** 규제 요건 명칭 (필수) */
    @NotBlank(message = "요건 명칭은 필수입니다.")
    private String requirementTitle;

    /** 적용 규제 표준 (21 CFR Part 11, EU Annex 11 등) */
    private String regulatoryStandard;
    /** 요건 상세 설명 */
    private String requirementDetails;

    /** 적합성 판정 상태 (필수) */
    @NotNull(message = "적합성 판정은 필수입니다.")
    private Part11ComplianceStatus complianceStatus;

    /** 시스템 구현 현황 요약 */
    private String implementationSummary;
    /** 입증 증빙 문서명/경로 */
    private String evidenceDocument;
    /** 평가자 성명 */
    private String assessedBy;
    /** 평가 일자 (YYYY-MM-DD) */
    private LocalDate assessedDate;
    /** 검토/확인자 성명 */
    private String verifiedBy;
    /** 화면 표시 정렬 순서 */
    private Integer displayOrder;
}
