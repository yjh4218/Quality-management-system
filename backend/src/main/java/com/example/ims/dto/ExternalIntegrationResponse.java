package com.example.ims.dto;

import com.example.ims.entity.ExternalIntegrationLog;
import com.example.ims.entity.IntegrationStatus;
import com.example.ims.entity.IntegrationSystemType;
import com.example.ims.entity.InterfaceType;
import com.example.ims.entity.TransferProtocol;
import lombok.*;

import java.time.LocalDateTime;

/**
 * [기능 정의] 외부 시스템 연계 이력 및 대사 상태 조회 응답 DTO
 * [사용 위치] TraceabilityController 및 외부 연계 이력 그리드
 * [주의사항] fromEntity()에서 각 Enum 설명 및 상태 배지 색상(statusColor) 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExternalIntegrationResponse {

    /** 연계 로그 ID */
    private Long id;
    /** 연계 로그 관리번호 */
    private String logNumber;
    /** 외부 시스템 유형 열거형 */
    private IntegrationSystemType systemType;
    /** 외부 시스템 유형 설명 */
    private String systemTypeDesc;
    /** 인터페이스 유형 열거형 */
    private InterfaceType interfaceType;
    /** 인터페이스 유형 설명 */
    private String interfaceTypeDesc;
    /** 전송 프로토콜 열거형 */
    private TransferProtocol transferProtocol;
    /** 전송 프로토콜 설명 */
    private String transferProtocolDesc;
    /** 연계 상태 열거형 */
    private IntegrationStatus status;
    /** 연계 상태 설명 */
    private String statusDesc;
    /** UI 상태 배지 HEX 색상 */
    private String statusColor;
    /** 대상 LOT 번호 */
    private String targetBatchNumber;
    /** 대상 품목명 */
    private String targetItemName;
    /** 요청 페이로드 */
    private String requestPayload;
    /** 응답 페이로드 */
    private String responsePayload;
    /** 처리 건수 */
    private Integer recordCount;
    /** 불일치 건수 */
    private Integer discrepancyCount;
    /** 대사 승인자 */
    private String reconciledBy;
    /** 대사 비고 */
    private String reconciliationNotes;
    /** 대사 완료 일시 */
    private LocalDateTime reconciledAt;
    /** 생성자 아이디 */
    private String createdBy;
    /** 생성 일시 */
    private LocalDateTime createdAt;

    /**
     * ExternalIntegrationLog 엔티티를 응답 DTO로 변환합니다.
     * @param entity 외부 연계 로그 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static ExternalIntegrationResponse fromEntity(ExternalIntegrationLog entity) {
        if (entity == null) return null;
        // 연계 기본 정보, Enum 설명 및 상태 색상 null-safe 매핑
        return ExternalIntegrationResponse.builder()
                .id(entity.getId())
                .logNumber(entity.getLogNumber())
                .systemType(entity.getSystemType())
                .systemTypeDesc(entity.getSystemType() != null ? entity.getSystemType().getDescription() : "")
                .interfaceType(entity.getInterfaceType())
                .interfaceTypeDesc(entity.getInterfaceType() != null ? entity.getInterfaceType().getDescription() : "")
                .transferProtocol(entity.getTransferProtocol())
                .transferProtocolDesc(entity.getTransferProtocol() != null ? entity.getTransferProtocol().getDescription() : "")
                .status(entity.getStatus())
                .statusDesc(entity.getStatus() != null ? entity.getStatus().getDescription() : "")
                .statusColor(entity.getStatus() != null ? entity.getStatus().getColor() : "#94a3b8")
                .targetBatchNumber(entity.getTargetBatchNumber())
                .requestPayload(entity.getRequestPayload())
                .responsePayload(entity.getResponsePayload())
                .recordCount(entity.getRecordCount())
                .discrepancyCount(entity.getDiscrepancyCount())
                .reconciledBy(entity.getReconciledBy())
                .reconciliationNotes(entity.getReconciliationNotes())
                .reconciledAt(entity.getReconciledAt())
                .createdBy(entity.getCreatedBy())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
