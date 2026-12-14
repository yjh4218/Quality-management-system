package com.example.ims.dto;

import com.example.ims.entity.NcrActionStatus;
import com.example.ims.entity.NcrActionType;
import com.example.ims.entity.VerificationResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] NCR(부적합품 보고서) 후속 조치과제 등록 및 수정 요청 DTO
 * [사용 위치] NonConformanceController (/api/eqms/ncr) 및 NCR 조치과제 모달
 * [주의사항] actionType, description, assignee는 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NcrActionItemRequest {

    /** 조치 항목 순번 */
    private Integer itemOrder;

    /** 조치 유형 (봉쇄/격리/재작업/시정 등, 필수) */
    @NotNull(message = "조치 유형은 필수입니다.")
    private NcrActionType actionType;

    /** 조치 과제 상세 내용 (필수) */
    @NotBlank(message = "조치 과제 내용은 필수입니다.")
    private String description;

    /** 조치 담당자 성명 (필수) */
    @NotBlank(message = "담당자는 필수입니다.")
    private String assignee;

    /** 완료 예정일 (YYYY-MM-DD) */
    private LocalDate dueDate;

    /** 조치 진행 상태 */
    private NcrActionStatus status;

    /** 조치 검증 결과 판정 */
    private VerificationResult verificationResult;

    /** 검증 의견 메모 */
    private String verificationNotes;
}
