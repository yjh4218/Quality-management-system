package com.example.ims.dto;

import com.example.ims.entity.DesignPhase;
import com.example.ims.entity.GateDecision;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * [기능 정의] 설계개발 단계별 심의(Design Review) 및 게이트 승인 기록 요청 DTO
 * [사용 위치] DesignControlController 및 설계 심의 등록 모달
 * [주의사항] reviewPhase, reviewTitle, reviewDate, attendees, reviewSummary, gateDecision 필수 입력
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DesignReviewRecordRequest {

    /** 심의 관리번호 (미입력 시 자동 채번) */
    private String reviewNumber;

    /** 심의 대상 설계 단계 (필수) */
    @NotNull(message = "심의 단계는 필수입니다.")
    private DesignPhase reviewPhase;

    /** 심의 회의 제목 (필수) */
    @NotBlank(message = "심의 제목은 필수입니다.")
    private String reviewTitle;

    /** 심의 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "심의 일자는 필수입니다.")
    private LocalDate reviewDate;

    /** 참석자 명단 (필수) */
    @NotBlank(message = "참석자 명단은 필수입니다.")
    private String attendees;

    /** 심의 논의 내용 요약 (필수) */
    @NotBlank(message = "심의 내용은 필수입니다.")
    private String reviewSummary;

    /** 심의 후속 조치사항 */
    private String actionItems;

    /** 단계 게이트 의결 판정 (PASS, CONDITIONAL, HOLD 등, 필수) */
    @NotNull(message = "게이트 결정은 필수입니다.")
    private GateDecision gateDecision;

    /** 연계 전자결재 문서 ID (선택) */
    private Long approvalDocumentId;
}
