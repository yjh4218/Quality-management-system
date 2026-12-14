package com.example.ims.dto;

import com.example.ims.entity.AuthorityType;
import com.example.ims.entity.IncidentSeverity;
import com.example.ims.entity.ProductRegulatoryType;
import com.example.ims.entity.VigilanceReportClassification;
import com.example.ims.entity.VigilanceSourceType;
import com.example.ims.entity.VigilanceSubmissionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 규제당국 이상사례/부작용 보고(Vigilance / MDR) 등록 및 수정 요청 DTO
 * [사용 위치] VigilanceRecallController (/api/eqms/vigilance) 및 이상사례 보고 모달
 * [주의사항] dueDate가 null이면 reportClassification의 법정 일수에 따라 서버에서 자동 산출
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VigilanceReportRequest {

    /** 보고서 제목 (필수) */
    @NotBlank(message = "보고서 제목은 필수입니다.")
    private String title;

    /** 관할 규제기관 (MFDS, FDA, EU 등, 필수) */
    @NotNull(message = "규제기관은 필수입니다.")
    private AuthorityType authorityType;

    /** 규제 제품 유형 (필수) */
    @NotNull(message = "규제 제품 유형은 필수입니다.")
    private ProductRegulatoryType regulatoryType;

    /** 법정 보고 분류 및 기한 구분 (필수) */
    @NotNull(message = "보고 분류는 필수입니다.")
    private VigilanceReportClassification reportClassification;

    /** 사건 심각도 (필수) */
    @NotNull(message = "사건 심각도는 필수입니다.")
    private IncidentSeverity incidentSeverity;

    /** 발생 출처 유형 (필수) */
    @NotNull(message = "발생 소스는 필수입니다.")
    private VigilanceSourceType sourceType;

    /** 연계 원본 레코드 ID */
    private Long sourceId;
    /** 연계 원본 관리번호 */
    private String sourceNumber;
    /** 연계 원본 요약 설명 */
    private String sourceDescription;

    /** 대상 품목 코드 */
    private String itemCode;
    /** 대상 품목명 */
    private String productName;
    /** 대상 LOT 번호 */
    private String lotNumber;
    /** LOT 번호 미상 여부 */
    private Boolean isLotUnknown;

    /** 사례 최초 인지 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "사례 인지일자는 필수입니다.")
    private LocalDate awarenessDate;

    /** 법정 보고 마감일 (YYYY-MM-DD, null이면 분류 기준 자동 계산) */
    // dueDate가 null인 경우 분류에 따라 자동 계산됨
    private LocalDate dueDate;

    /** 실제 제출 일자 (YYYY-MM-DD) */
    private LocalDate submissionDate;
    /** 제출 진행 상태 */
    private VigilanceSubmissionStatus submissionStatus;
    /** 규제기관 접수 번호 */
    private String authoritySubmissionNumber;

    /** 이상사례 상세 설명 (필수) */
    @NotBlank(message = "이상사례 설명은 필수입니다.")
    private String incidentDescription;

    /** 환자/사용자 위해 영향 */
    private String patientImpact;
    /** 초기 인과관계 평가 */
    private String preliminaryCausality;
    /** 보고자 성명 */
    private String reporterName;
    /** 보고 대상 부서 */
    private String reportedToDepartment;
    /** 취해진 즉각 조치 */
    private String actionTaken;

    /** CAPA 연계 필요 여부 */
    private Boolean capaRequired;
    /** 연계 CAPA ID */
    private Long capaId;
    /** 연계 CAPA 관리번호 */
    private String capaNumber;
}
