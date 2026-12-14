package com.example.ims.dto;

import com.example.ims.entity.ComplaintActionType;
import com.example.ims.entity.NcrActionStatus;
import com.example.ims.entity.VerificationResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 고객 불만·안전성 평가 후속 조치과제 등록/수정 요청 DTO
 * [사용 위치] ComplaintSafetyController 및 불만 안전성 평가 상세 모달
 * [주의사항] actionType, title, description, assigneeName, dueDate는 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComplaintActionItemRequest {

    /** 조치 유형 (필수) */
    @NotNull(message = "조치 유형은 필수입니다.")
    private ComplaintActionType actionType;

    /** 조치 과제 제목 (필수) */
    @NotBlank(message = "조치 제목은 필수입니다.")
    private String title;

    /** 조치 상세 내용 (필수) */
    @NotBlank(message = "조치 상세 내용은 필수입니다.")
    private String description;

    /** 담당자 성명 (필수) */
    @NotBlank(message = "담당자 성명은 필수입니다.")
    private String assigneeName;

    /** 담당자 소속 부서 */
    private String assigneeDept;

    /** 완료 예정일 (YYYY-MM-DD, 필수) */
    @NotNull(message = "완료 예정일은 필수입니다.")
    private LocalDate dueDate;

    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate completedDate;
    /** 조치 진행 상태 */
    private NcrActionStatus status;
    /** 조치 결과 요약 */
    private String actionResult;
    /** 검증자 성명 */
    private String verifiedBy;
    /** 효과성 검증 판정 결과 */
    private VerificationResult verificationResult;
}
