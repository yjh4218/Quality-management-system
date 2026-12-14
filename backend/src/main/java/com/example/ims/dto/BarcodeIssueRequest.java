package com.example.ims.dto;

import com.example.ims.entity.BarcodeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] GS1/UDI 바코드 및 라벨 신규 발행 요청 DTO
 * [사용 위치] TraceabilityController 및 LOT 추적성·바코드 발행 화면
 * [주의사항] expirationDateString은 GS1 AI(17) 규격인 YYMMDD 6자리 형식 사용
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BarcodeIssueRequest {

    /** 연계 배치/LOT 번호 (필수) */
    @NotBlank(message = "연계 LOT 번호는 필수입니다.")
    private String batchNumber;

    /** 바코드 규격 유형 (GS1_128, GS1_DATAMATRIX 등, 필수) */
    @NotNull(message = "바코드 규격 유형은 필수입니다.")
    private BarcodeType barcodeType;

    /** GTIN 상품식별코드 (13~14자리, AI 01) */
    private String gtin; // 13~14자리 상품식별코드 (01)

    /** 사용기한 문자열 (YYMMDD 형식, AI 17) */
    private String expirationDateString; // YYMMDD (17)

    /** 일련번호 (AI 21) */
    private String serialNumber; // 일련번호 (21)

    /** 사용자 지정 바코드 문자열 (미입력 시 서버 자동 조합) */
    private String customBarcodeValue; // 사용자 지정 바코드 문자열(있을 경우)
}
