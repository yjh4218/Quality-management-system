package com.example.ims.dto;

import com.example.ims.entity.ChecklistResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 내부심사 체크리스트 항목 등록/수정 요청 DTO
 * [사용 위치] InternalAuditController 및 내부심사 체크리스트 입력 폼
 * [주의사항] internalAuditId, clauseNumber, checkpoint, result는 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditChecklistRequest {

    /** 대상 내부심사 ID (필수) */
    @NotNull(message = "대상 심사 ID는 필수입니다.")
    private Long internalAuditId;

    /** 규격 조항 번호 (필수, 예: ISO 13485 §7.4) */
    @NotBlank(message = "규격 조항 번호는 필수입니다.")
    private String clauseNumber;

    /** 점검 항목(체크포인트) 내용 (필수) */
    @NotBlank(message = "점검 항목(체크포인트)은 필수입니다.")
    private String checkpoint;

    /** 심사 방법 (문서검토, 현장확인, 인터뷰 등) */
    private String auditMethod;
    /** 확인된 객관적 증빙 기록 */
    private String evidenceNotes;

    /** 심사 판정 결과 열거형 (필수) */
    @NotNull(message = "판정 결과는 필수입니다.")
    private ChecklistResult result;

    /** 심사 수행자 성명 */
    private String auditedBy;
    /** 심사 수행 일자 (YYYY-MM-DD) */
    private LocalDate auditedDate;
    /** 비고 */
    private String remarks;
}
