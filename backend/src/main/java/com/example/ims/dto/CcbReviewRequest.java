package com.example.ims.dto;

import com.example.ims.entity.CcbDecision;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] CCB(Change Control Board) 변경 심의 및 의결 등록 요청 DTO
 * [사용 위치] ChangeControlController 및 변경관리 CCB 심의 모달
 * [주의사항] 심의일자, 참석자 명단, 심의 요약, 의결 판정(ccbDecision) 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CcbReviewRequest {

    /** CCB 심의 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "CCB 심의 일자는 필수입니다.")
    private LocalDate ccbReviewDate;

    /** CCB 참석자 명단 (필수) */
    @NotBlank(message = "CCB 참석자 명단은 필수입니다.")
    private String ccbAttendees;

    /** CCB 심의 논의 요약 (필수) */
    @NotBlank(message = "CCB 심의 요약은 필수입니다.")
    private String ccbSummary;

    /** CCB 의결 판정 (승인/조건부승인/반려 등, 필수) */
    @NotNull(message = "CCB 의결 판정은 필수입니다.")
    private CcbDecision ccbDecision;

    /** 조건부 승인 시 이행 조건 */
    private String ccbConditions;
}
