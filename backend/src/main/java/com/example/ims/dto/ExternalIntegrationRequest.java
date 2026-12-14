package com.example.ims.dto;

import com.example.ims.entity.IntegrationStatus;
import com.example.ims.entity.IntegrationSystemType;
import com.example.ims.entity.InterfaceType;
import com.example.ims.entity.TransferProtocol;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] 외부 시스템(ERP/MES/WMS 등) 연계 실행 및 수기 대사 요청 DTO
 * [사용 위치] TraceabilityController 및 외부 시스템 연계 관리 모달
 * [주의사항] systemType, interfaceType, transferProtocol은 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExternalIntegrationRequest {

    /** 연계 대상 외부 시스템 유형 (ERP, MES, WMS 등, 필수) */
    @NotNull(message = "시스템 유형은 필수입니다.")
    private IntegrationSystemType systemType;

    /** 인터페이스 방향/유형 (INBOUND, OUTBOUND 등, 필수) */
    @NotNull(message = "인터페이스 유형은 필수입니다.")
    private InterfaceType interfaceType;

    /** 전송 프로토콜 방식 (REST_API, CSV_BATCH, MANUAL_RECONCILIATION, 필수) */
    @NotNull(message = "전송 방식은 필수입니다.")
    private TransferProtocol transferProtocol;

    /** 연계 대상 배치/LOT 번호 */
    private String targetBatchNumber;

    /** 전송 요청 페이로드 (JSON/CSV 요약) */
    private String requestPayload;

    /** 전송/대사 레코드 건수 */
    private Integer recordCount;

    /** 수량/데이터 불일치 건수 */
    private Integer discrepancyCount;

    /** 대사 검토 및 비고 메모 */
    private String reconciliationNotes;
}
