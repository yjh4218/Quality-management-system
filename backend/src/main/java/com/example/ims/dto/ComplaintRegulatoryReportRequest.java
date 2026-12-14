package com.example.ims.dto;

import com.example.ims.entity.ReportabilityStatus;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 고객 불만·이상사례 규제기관(식약처/FDA 등) 보고 실적 등록 요청 DTO
 * [사용 위치] ComplaintSafetyController 및 불만 안전성 평가 규제보고 모달
 * [주의사항] reportabilityStatus는 필수이며 보고 완료 시 보고일·접수번호 함께 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComplaintRegulatoryReportRequest {

    /** 규제기관 보고 상태 (필수) */
    @NotNull(message = "규제기관 보고 상태는 필수입니다.")
    private ReportabilityStatus reportabilityStatus;

    /** 규제기관 실제 보고 일자 (YYYY-MM-DD) */
    private LocalDate authorityReportDate;
    /** 규제기관 접수/보고 번호 */
    private String authorityReportNumber;
    /** 규제기관 회신 및 피드백 내용 */
    private String authorityFeedback;
}
