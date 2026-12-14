package com.example.ims.dto;

import com.example.ims.entity.CapaActionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] CAPA 세부 시정·예방조치 과제 등록/수정 요청 DTO
 * [사용 위치] CapaController 및 CAPA 상세 조치과제 관리 모달
 * [주의사항] status 값은 PENDING, IN_PROGRESS, COMPLETED, CANCELLED 중 하나를 사용
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CapaActionItemRequest {

    /** 조치 유형 (CORRECTIVE / PREVENTIVE 등, 필수) */
    @NotNull(message = "조치 유형은 필수입니다.")
    private CapaActionType actionType;

    /** 조치과제 제목 (필수) */
    @NotBlank(message = "조치과제 제목은 필수입니다.")
    private String title;

    /** 상세 실행 내용 (필수) */
    @NotBlank(message = "상세 실행 내용은 필수입니다.")
    private String description;

    /** 실행 담당자 성명 (필수) */
    @NotBlank(message = "실행 담당자는 필수입니다.")
    private String assignedTo;

    /** 목표 완료일 (YYYY-MM-DD, 필수) */
    @NotNull(message = "목표 완료일은 필수입니다.")
    private LocalDate targetDate;

    /** 조치 진행 상태 (PENDING, IN_PROGRESS, COMPLETED, CANCELLED) */
    private String status; // PENDING, IN_PROGRESS, COMPLETED, CANCELLED
    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate completionDate;
    /** 완료 처리 비고 */
    private String completionNotes;
}
