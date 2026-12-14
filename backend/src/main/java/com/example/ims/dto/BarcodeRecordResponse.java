package com.example.ims.dto;

import com.example.ims.entity.BarcodeRecord;
import com.example.ims.entity.BarcodeStatus;
import com.example.ims.entity.BarcodeType;
import lombok.*;

import java.time.LocalDateTime;

/**
 * [기능 정의] 발행된 바코드 레코드 조회 응답 DTO
 * [사용 위치] TraceabilityController 및 바코드 발행 이력 그리드
 * [주의사항] fromEntity()에서 바코드 유형 설명 및 상태별 배지 색상(statusColor) 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BarcodeRecordResponse {

    /** 바코드 레코드 ID */
    private Long id;
    /** 생성된 전체 바코드 문자열 */
    private String barcodeValue;
    /** 바코드 규격 유형 열거형 */
    private BarcodeType barcodeType;
    /** 바코드 규격 유형 설명 */
    private String barcodeTypeDesc;
    /** 연계 LOT 번호 */
    private String batchNumber;
    /** 품목명 */
    private String itemName;
    /** GTIN 상품식별코드 */
    private String gtin;
    /** 사용기한 문자열 (YYMMDD) */
    private String expirationDateString;
    /** 일련번호 */
    private String serialNumber;
    /** 누적 출력 횟수 */
    private Integer printCount;
    /** 바코드 상태 열거형 */
    private BarcodeStatus status;
    /** 바코드 상태 한글 설명 */
    private String statusDesc;
    /** UI 상태 배지 HEX 색상 코드 */
    private String statusColor;
    /** 발행자 아이디 */
    private String issuedBy;
    /** 발행 일시 */
    private LocalDateTime createdAt;

    /**
     * BarcodeRecord 엔티티를 응답 DTO로 변환합니다.
     * @param entity 바코드 레코드 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static BarcodeRecordResponse fromEntity(BarcodeRecord entity) {
        if (entity == null) return null;
        // 바코드 메타정보 및 유형·상태 설명/색상 안전 매핑
        return BarcodeRecordResponse.builder()
                .id(entity.getId())
                .barcodeValue(entity.getBarcodeValue())
                .barcodeType(entity.getBarcodeType())
                .barcodeTypeDesc(entity.getBarcodeType() != null ? entity.getBarcodeType().getDescription() : "")
                .batchNumber(entity.getBatchNumber())
                .gtin(entity.getGtin())
                .expirationDateString(entity.getExpirationDateString())
                .serialNumber(entity.getSerialNumber())
                .printCount(entity.getPrintCount())
                .status(entity.getStatus())
                .statusDesc(entity.getStatus() != null ? entity.getStatus().getDescription() : "")
                .statusColor(entity.getStatus() != null ? entity.getStatus().getColor() : "#94a3b8")
                .issuedBy(entity.getIssuedBy())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
