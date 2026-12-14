package com.example.ims.dto;

import com.example.ims.entity.FindingClassification;
import com.example.ims.entity.FindingStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 내부심사 지적사항(부적합/관찰사항) 등록 및 수정 요청 DTO
 * [사용 위치] InternalAuditController 및 내부심사 지적사항 관리 모달
 * [주의사항] internalAuditId, clauseNumber, classification, findingDetails는 필수 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditFindingRequest {

    /** 대상 내부심사 ID (필수) */
    @NotNull(message = "대상 심사 ID는 필수입니다.")
    private Long internalAuditId;

    /** 연계 체크리스트 항목 ID (선택) */
    private Long auditChecklistId;

    /** 규격 조항 번호 (필수) */
    @NotBlank(message = "규격 조항은 필수입니다.")
    private String clauseNumber;

    /** 지적사항 분류 (중부적합/경부적합/관찰사항/권고사항, 필수) */
    @NotNull(message = "지적사항 분류는 필수입니다.")
    private FindingClassification classification;

    /** 지적사항 조치 진행 상태 */
    private FindingStatus status;

    /** 지적 상세 내용 (필수) */
    @NotBlank(message = "지적 상세 내용은 필수입니다.")
    private String findingDetails;

    /** 관련 규격 요구사항 기준 */
    private String requirementCriteria;
    /** 피심사 부서 시정조치 계획 */
    private String auditeeActionPlan;
    /** 시정조치 완료 기한 (YYYY-MM-DD) */
    private LocalDate actionDueDate;
    /** 시정조치 실제 완료일 (YYYY-MM-DD) */
    private LocalDate actionCompletedDate;
    /** 연계된 CAPA 관리번호 */
    private String capaNumber;
    /** 효과성 검증자 성명 */
    private String verifiedBy;
    /** 검증 완료일 (YYYY-MM-DD) */
    private LocalDate verifiedDate;
    /** 검증 의견 및 결과 메모 */
    private String verificationNotes;
}
