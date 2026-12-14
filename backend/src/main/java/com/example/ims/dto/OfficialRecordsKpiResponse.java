package com.example.ims.dto;

import lombok.*;

/**
 * [기능 정의] 공식기록물·전자서명(21 CFR Part 11) 대시보드 KPI 요약 응답 DTO
 * [사용 위치] OfficialRecordController 및 공식기록물·전자서명 대시보드 카드
 * [주의사항] part11ComplianceRate, hybridPolicyRate, integrityValidRate는 백분율(%) 단위
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OfficialRecordsKpiResponse {

    /** 누적 전자서명 총 건수 */
    private Long totalSignatures;
    /** 품질책임자 최종 인가 서명 건수 */
    private Long qualityAuthoritySignatures;
    /** 21 CFR Part 11 준수율 (%) */
    private Double part11ComplianceRate;
    /** 활성 기록 보존 정책 수 */
    private Long activePolicies;
    /** 하이브리드 원본 정책 비율 (%) */
    private Double hybridPolicyRate;
    /** 전자서명 해시 무결성 검증 통과율 (%) */
    private Double integrityValidRate;
}
