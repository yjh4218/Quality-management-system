package com.example.ims.dto;

import com.example.ims.entity.RiskAssessment;
import com.example.ims.entity.RiskHazardItem;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * [기능 정의] ISO 14971 위험성 평가 상세·목록 조회 응답 DTO
 * [사용 위치] RiskManagementController 및 위험관리 상세 드로어·그리드
 * [주의사항] fromEntity()에서 초기/잔여 위험 수용성별 건수 집계 및 includeItems 옵션에 따른 하위 목록 포함
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RiskAssessmentResponse {

    /** 위험평가 ID */
    private Long id;
    /** 낙관적 락 버전 */
    private Long version;
    /** 평가 문서 번호 */
    private String assessmentNo;
    /** 평가 제목 */
    private String title;
    /** 대상 품목 ID */
    private Long productId;
    /** 대상 품목 코드 */
    private String productCode;
    /** 대상 품목명 */
    private String productName;
    /** 제품군 구분 */
    private String targetFamily;
    /** 위험관리 단계 */
    private String riskPhase;
    /** 버전 태그 */
    private String versionTag;
    /** 문서 상태 */
    private String status;
    /** 작성자 */
    private String author;
    /** 검토자 */
    private String reviewer;
    /** 승인자 */
    private String approver;
    /** 평가 기준일 (YYYY-MM-DD) */
    private LocalDate assessmentDate;
    /** 승인일 (YYYY-MM-DD) */
    private LocalDate approvalDate;
    /** 적용 범위 설명 */
    private String scopeDescription;
    /** 종합 잔여위험 수용 가능 여부 */
    private Boolean overallResidualRiskAcceptable;
    /** 종합 결론 */
    private String overallConclusion;

    /** 전체 위해요인 항목 수 */
    private int hazardCount;
    /** 초기 위험 수용불가(UNACCEPTABLE) 건수 */
    private int unacceptableCount;
    /** 초기 위험 ALARP 건수 */
    private int alarpCount;
    /** 초기 위험 수용가능(ACCEPTABLE) 건수 */
    private int acceptableCount;

    /** 잔여 위험 수용불가(UNACCEPTABLE) 건수 */
    private int residualUnacceptableCount;
    /** 잔여 위험 ALARP 건수 */
    private int residualAlarpCount;
    /** 잔여 위험 수용가능(ACCEPTABLE) 건수 */
    private int residualAcceptableCount;

    /** 하위 위해요인 상세 목록 (includeItems=true 시 포함) */
    private List<RiskHazardItem> hazardItems;

    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
    /** 생성자 아이디 */
    private String createdBy;
    /** 최종 수정자 아이디 */
    private String updatedBy;

    /**
     * RiskAssessment 엔티티를 응답 DTO로 변환하고 초기/잔여 위험 등급별 건수를 집계합니다.
     * @param entity 위험성 평가 엔티티
     * @param includeItems 하위 위해요인 목록(hazardItems) 포함 여부
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static RiskAssessmentResponse fromEntity(RiskAssessment entity, boolean includeItems) {
        if (entity == null) return null;

        // 1. 하위 위해요인 항목 순회하며 초기/잔여 위험 수용성 등급별 건수 집계
        List<RiskHazardItem> items = entity.getHazardItems();
        int total = items != null ? items.size() : 0;
        int unacc = 0, alarp = 0, acc = 0;
        int resUnacc = 0, resAlarp = 0, resAcc = 0;

        if (items != null) {
            for (RiskHazardItem it : items) {
                if ("UNACCEPTABLE".equals(it.getInitialAcceptability())) unacc++;
                else if ("ALARP".equals(it.getInitialAcceptability())) alarp++;
                else acc++;

                if ("UNACCEPTABLE".equals(it.getResidualAcceptability())) resUnacc++;
                else if ("ALARP".equals(it.getResidualAcceptability())) resAlarp++;
                else resAcc++;
            }
        }

        // 2. 평가 기본정보 및 위험 등급별 집계 수치 매핑
        return RiskAssessmentResponse.builder()
                .id(entity.getId())
                .version(entity.getVersion())
                .assessmentNo(entity.getAssessmentNo())
                .title(entity.getTitle())
                .productId(entity.getProductId())
                .productCode(entity.getProductCode())
                .productName(entity.getProductName())
                .targetFamily(entity.getTargetFamily())
                .riskPhase(entity.getRiskPhase())
                .versionTag(entity.getVersionTag())
                .status(entity.getStatus())
                .author(entity.getAuthor())
                .reviewer(entity.getReviewer())
                .approver(entity.getApprover())
                .assessmentDate(entity.getAssessmentDate())
                .approvalDate(entity.getApprovalDate())
                .scopeDescription(entity.getScopeDescription())
                .overallResidualRiskAcceptable(entity.getOverallResidualRiskAcceptable())
                .overallConclusion(entity.getOverallConclusion())
                .hazardCount(total)
                .unacceptableCount(unacc)
                .alarpCount(alarp)
                .acceptableCount(acc)
                .residualUnacceptableCount(resUnacc)
                .residualAlarpCount(resAlarp)
                .residualAcceptableCount(resAcc)
                .hazardItems(includeItems ? items : null)
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .build();
    }
}
