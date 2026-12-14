package com.example.ims.dto;

import com.example.ims.entity.NcrDispositionType;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] NCR 부적합품 처리 방안(폐기/반품/재작업/특채) 결정 요청 DTO
 * [사용 위치] NonConformanceController 및 NCR 처리(Disposition) 결정 모달
 * [주의사항] 재작업 선택 시 reworkInstructions, 특채/양보 선택 시 concessionJustification 필수
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NcrDispositionRequest {

    /** 부적합품 처리 방안 유형 (필수) */
    @NotNull(message = "처리(Disposition) 방안은 필수입니다.")
    private NcrDispositionType dispositionType;

    /** 처리 상세 내용 */
    private String dispositionDetails;

    /** 재작업 지시사항 (재작업 선택 시 필수) */
    private String reworkInstructions; // 재작업 선택 시 필수

    /** 특채/양보 타당성 근거 (특채 선택 시 필수) */
    private String concessionJustification; // 특채/양보 선택 시 타당성 근거 필수

    /** CAPA 연계 필요 여부 */
    private Boolean capaRequired;
    /** 연계 CAPA 관리번호 */
    private String capaReferenceId;
    /** CAPA 연계 판단 근거 */
    private String capaRationale;
}
