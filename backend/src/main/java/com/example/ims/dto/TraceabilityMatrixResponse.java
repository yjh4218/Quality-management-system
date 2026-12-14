package com.example.ims.dto;

import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * [기능 정의] LOT 정방향/역방향 양방향 추적성 트리 매트릭스 응답 DTO
 * [사용 위치] TraceabilityController (/api/eqms/traceability/matrix) 및 추적성 트리 시각화 화면
 * [주의사항] queryDirection은 FORWARD(원자재→완제품→출하) 또는 BACKWARD(완제품→원자재)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TraceabilityMatrixResponse {

    /** 조회 기준 LOT 번호 */
    private String queryBatchNumber;
    /** 추적 방향 (FORWARD: 정방향, BACKWARD: 역방향) */
    private String queryDirection; // FORWARD (정방향: 원자재->완제품->출하), BACKWARD (역방향: 완제품->원자재)
    /** 추적 트리 루트 노드 */
    private TraceabilityTreeNode rootNode;
    /** 연관된 전체 배치 수 */
    private int totalRelatedBatches;
    /** 추적성 커버리지 비율 (%) */
    private BigDecimal traceabilityCoverageRate; // %
    /** 매트릭스 생성 일시 문자열 */
    private String generatedAt;

    /**
     * [기능 정의] 추적성 트리 개별 배치 노드 DTO (재귀 children 구조)
     * [사용 위치] TraceabilityMatrixResponse.rootNode 및 하위 자식 노드
     * [주의사항] depth로 트리 깊이(0부터 시작)를 표현
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TraceabilityTreeNode {
        /** 배치/LOT 번호 */
        private String batchNumber;
        /** 공정 단계 코드 */
        private String batchStage;
        /** 공정 단계 한글 설명 */
        private String batchStageDesc;
        /** 품목 코드 */
        private String itemCode;
        /** 품목명 */
        private String itemName;
        /** 규격/사양 */
        private String specification;
        /** 배치 수량 */
        private BigDecimal quantity;
        /** 수량 단위 */
        private String unit;
        /** 품질 판정 상태 코드 */
        private String qualityStatus;
        /** 품질 판정 상태 설명 */
        private String qualityStatusDesc;
        /** 상태 배지 HEX 색상 */
        private String qualityStatusColor;
        /** 공급사/제조사명 */
        private String supplierOrManufacturer;
        /** 투입 공정 단계명 */
        private String processStep;
        /** 투입 수량 */
        private BigDecimal inputQuantity;
        /** 공정 수율 (%) */
        private BigDecimal yieldRatio;
        /** 트리 탐색 깊이 (0부터 시작) */
        private int depth;

        /** 하위(또는 상위) 연결 배치 노드 목록 */
        @Builder.Default
        private List<TraceabilityTreeNode> children = new ArrayList<>();
    }
}
