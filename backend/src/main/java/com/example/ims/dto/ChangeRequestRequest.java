package com.example.ims.dto;

import com.example.ims.entity.ChangeCategory;
import com.example.ims.entity.ChangeStatus;
import com.example.ims.entity.ChangeUrgency;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 변경요청서(CR) 등록 및 수정 요청 DTO
 * [사용 위치] ChangeControlController 및 변경관리 등록/수정 모달
 * [주의사항] changeNumber 미입력 시 서버에서 CR-yyyyMM-xxx 형식으로 자동 채번
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChangeRequestRequest {

    /** 변경관리 번호 (비어 있으면 서버 자동 채번 CR-yyyyMM-xxx) */
    private String changeNumber; // 비어있으면 자동채번 CR-yyyyMM-xxx

    /** 변경 제목 (필수) */
    @NotBlank(message = "변경 제목은 필수입니다.")
    private String title;

    /** 변경 대상 분류 (필수) */
    @NotNull(message = "변경 대상 분류는 필수입니다.")
    private ChangeCategory category;

    /** 변경 긴급도 (기본값: STANDARD) */
    @Builder.Default
    private ChangeUrgency urgency = ChangeUrgency.STANDARD;

    /** 변경 진행 상태 (기본값: DRAFT) */
    @Builder.Default
    private ChangeStatus status = ChangeStatus.DRAFT;

    /** 변경 대상 품목명 */
    private String targetItemName;
    /** 변경 대상 품목 코드 */
    private String itemCode;

    /** 기안자 성명 (필수) */
    @NotBlank(message = "기안자 성명은 필수입니다.")
    private String initiatorName;

    /** 기안 부서명 (필수) */
    @NotBlank(message = "기안 부서는 필수입니다.")
    private String department;

    /** 기안 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "기안 일자는 필수입니다.")
    private LocalDate requestDate;

    /** 목표 완료일 (YYYY-MM-DD) */
    private LocalDate targetCompletionDate;
    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate actualCompletionDate;

    /** 변경 사유 및 배경 (필수) */
    @NotBlank(message = "변경 사유 및 배경은 필수입니다.")
    private String changeReason;

    /** 변경 전 현황(As-Is, 필수) */
    @NotBlank(message = "변경 전 현황(As-Is)은 필수입니다.")
    private String currentState;

    /** 변경 후 사양(To-Be, 필수) */
    @NotBlank(message = "변경 후 사양(To-Be)은 필수입니다.")
    private String proposedChange;

    // 영향평가
    /** 규제/인허가 영향 여부 */
    @Builder.Default
    private Boolean regulatoryImpact = false;
    /** 규제 영향 상세 내용 */
    private String regulatoryDetails;

    /** 품질/안전성 영향 여부 */
    @Builder.Default
    private Boolean qualitySafetyImpact = false;
    /** 품질/안전성 영향 상세 내용 */
    private String qualityDetails;

    /** 밸리데이션 재실시 필요 여부 */
    @Builder.Default
    private Boolean validationRequired = false;
    /** 밸리데이션 상세 내용 */
    private String validationDetails;

    // 양방향 추적성 연계
    /** 연계 위험평가(ISO 14971) ID */
    private Long riskAssessmentId;
    /** 연계 위험평가 관리번호 */
    private String riskAssessmentCode;
    /** 연계 표준문서(DMS) ID */
    private Long dmsDocumentId;
    /** 연계 표준문서 번호 */
    private String dmsDocumentNumber;
    /** 연계 설계개발 프로젝트 ID */
    private Long designProjectId;
    /** 연계 설계개발 프로젝트 코드 */
    private String designProjectCode;

    // 효과성 검증 계획
    /** 효과성 검증 필수 여부 (기본값: true) */
    @Builder.Default
    private Boolean effectivenessRequired = true;
    /** 효과성 검증 목표일 (YYYY-MM-DD) */
    private LocalDate effectivenessDueDate;
}
