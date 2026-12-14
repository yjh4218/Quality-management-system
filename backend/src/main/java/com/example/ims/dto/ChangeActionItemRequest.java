package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 변경실행 조치항목 등록/수정 요청 DTO
 * [사용 위치] ChangeControlController 및 변경관리 실행 조치 탭
 * [주의사항] status 기본값은 "PENDING"이며 PENDING/IN_PROGRESS/COMPLETED/CANCELLED 사용
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChangeActionItemRequest {

    /** 조치 실행 순번 */
    private Integer actionOrder;

    /** 조치 과제명 (필수) */
    @NotBlank(message = "조치 과제명은 필수입니다.")
    private String actionTitle;

    /** 상세 실행 내용 */
    private String actionDetails;

    /** 담당자 성명 (필수) */
    @NotBlank(message = "담당자 성명은 필수입니다.")
    private String assignedPerson;

    /** 담당 부서명 */
    private String assignedDepartment;

    /** 완료 예정일 (YYYY-MM-DD, 필수) */
    @NotNull(message = "완료 예정일은 필수입니다.")
    private LocalDate dueDate;

    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate completionDate;

    /** 진행 상태 (기본값: PENDING) */
    @Builder.Default
    private String status = "PENDING"; // PENDING, IN_PROGRESS, COMPLETED, CANCELLED

    /** 증빙 문서 첨부 URL */
    private String evidenceDocUrl;
    /** 검증 의견 메모 */
    private String verificationNotes;
}
