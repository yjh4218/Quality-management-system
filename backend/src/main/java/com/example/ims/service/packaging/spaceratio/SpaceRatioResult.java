package com.example.ims.service.packaging.spaceratio;

import java.util.List;

/**
 * 포장공간비율 규칙 평가 결과 DTO.
 *
 * <p>[기능 정의]
 * {@link SpaceRatioRuleService}가 국가별 규칙을 적용하여 산출한 포장공간비율, 판정 상태, 상세 설명, 권장 규격 및 주의 플래그를 반환한다.</p>
 *
 * <p>[주요 역할]
 * - 국가별 시뮬레이션/검증 결과 프론트엔드 및 호출자 전달</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 단순 응답 DTO로 별도 트랜잭션이나 보안 로직 없음</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link SpaceRatioRuleService}, {@link SpaceRatioRequest}</p>
 */
public class SpaceRatioResult {
    private String country;
    private Double ratio;
    private String status;
    private String detailMessage;
    private String recommendedSpec;
    private List<String> flags;

    public SpaceRatioResult() {}

    public SpaceRatioResult(String country, Double ratio, String status, String detailMessage, String recommendedSpec, List<String> flags) {
        this.country = country;
        this.ratio = ratio;
        this.status = status;
        this.detailMessage = detailMessage;
        this.recommendedSpec = recommendedSpec;
        this.flags = flags;
    }

    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }

    public Double getRatio() { return ratio; }
    public void setRatio(Double ratio) { this.ratio = ratio; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getDetailMessage() { return detailMessage; }
    public void setDetailMessage(String detailMessage) { this.detailMessage = detailMessage; }

    public String getRecommendedSpec() { return recommendedSpec; }
    public void setRecommendedSpec(String recommendedSpec) { this.recommendedSpec = recommendedSpec; }

    public List<String> getFlags() { return flags; }
    public void setFlags(List<String> flags) { this.flags = flags; }
}
