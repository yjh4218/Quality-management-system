package com.example.ims.dto;

import com.example.ims.entity.Part11ComplianceStatus;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 21 CFR Part 11 적합성 평가 항목 조회 응답 DTO
 * [사용 위치] OfficialRecordController 및 Part 11 평가 체크리스트 그리드
 * [주의사항] complianceStatusDescription은 적합성 판정 Enum 한글 설명
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Part11AssessmentItemResponse {

    /** 평가 항목 ID */
    private Long id;
    /** 규제 조항 코드 */
    private String sectionCode;
    /** 요건 명칭 */
    private String requirementTitle;
    /** 적용 규제 표준 */
    private String regulatoryStandard;
    /** 요건 상세 설명 */
    private String requirementDetails;
    /** 적합성 판정 열거형 */
    private Part11ComplianceStatus complianceStatus;
    /** 적합성 판정 한글 설명 */
    private String complianceStatusDescription;
    /** 시스템 구현 현황 요약 */
    private String implementationSummary;
    /** 증빙 문서 */
    private String evidenceDocument;
    /** 평가자 성명 */
    private String assessedBy;
    /** 평가 일자 (YYYY-MM-DD) */
    private LocalDate assessedDate;
    /** 확인자 성명 */
    private String verifiedBy;
    /** 표시 순서 */
    private Integer displayOrder;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
}
