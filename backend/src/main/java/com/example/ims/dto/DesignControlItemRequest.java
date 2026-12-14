package com.example.ims.dto;

import com.example.ims.entity.DesignItemType;
import com.example.ims.entity.VerificationResultStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 의료기기 설계개발 통제 항목(입력/출력/검증/유효성확인/이관) 등록·수정 요청 DTO
 * [사용 위치] DesignControlController (/api/eqms/design-controls) 및 설계개발 관리 모달
 * [주의사항] itemType, title, specification, responsiblePerson은 필수 입력 항목
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DesignControlItemRequest {

    /** 통제 항목 코드 (예: DI-001, DO-001) */
    private String itemCode;

    /** 설계 통제 항목 유형 (INPUT, OUTPUT, VERIFICATION, VALIDATION, TRANSFER, 필수) */
    @NotNull(message = "통제 유형은 필수입니다.")
    private DesignItemType itemType;

    /** 항목 제목 (필수) */
    @NotBlank(message = "항목명은 필수입니다.")
    private String title;

    /** 상세 설계 사양 (필수) */
    @NotBlank(message = "상세 사양은 필수입니다.")
    private String specification;

    /** 적합 판정(합격) 기준 */
    private String acceptanceCriteria;

    /** 검증/시험 방법 */
    private String verificationMethod;

    /** 검증 결과 판정 상태 */
    private VerificationResultStatus verificationResult;

    /** 검증 결과 요약 */
    private String resultSummary;

    /** 증빙 문서 첨부 URL */
    private String evidenceDocUrl;

    /** 상위 연계 설계입력 항목 코드 (추적성 매트릭스 연결용) */
    private String parentInputItemCode;

    /** 연계 위험관리 위해요인 코드 (ISO 14971 Hazard) */
    private String riskHazardCode;

    /** 담당자 성명 (필수) */
    @NotBlank(message = "담당자는 필수입니다.")
    private String responsiblePerson;

    /** 진행 상태 */
    private String status;
}
