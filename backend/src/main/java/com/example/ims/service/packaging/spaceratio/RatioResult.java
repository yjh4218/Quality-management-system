package com.example.ims.service.packaging.spaceratio;

import java.util.ArrayList;
import java.util.List;

/**
 * 국가별 포장공간비율 계산 결과 모델.
 *
 * <p>[기능 정의]
 * {@link PackagingSpaceRatioStrategy} 구현체가 산출한 국가별 포장공간비율, 판정 상태, 상세 메시지, 권장 사양 및 경고 플래그를 담는다.</p>
 *
 * <p>[주요 역할]
 * - 계산 결과 전달 및 수동 빌더({@link Builder})를 통한 불변적 객체 조립 지원</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 단순 데이터 전송 모델(POJO)로 트랜잭션 및 보안 컨텍스트에 비의존적</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link PackagingSpaceRatioStrategy}, {@link SpaceRatioService}</p>
 */
public class RatioResult {
    private String country;
    private Double ratio;
    private String status;
    private String detailMessage;
    private String recommendedSpec;
    private List<String> flags = new ArrayList<>();

    public RatioResult() {}

    public RatioResult(String country, Double ratio, String status, String detailMessage, String recommendedSpec, List<String> flags) {
        this.country = country;
        this.ratio = ratio;
        this.status = status;
        this.detailMessage = detailMessage;
        this.recommendedSpec = recommendedSpec;
        this.flags = flags != null ? flags : new ArrayList<>();
    }

    // Getters and Setters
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

    /**
     * 빌더 인스턴스를 생성한다.
     *
     * @return {@link Builder} 인스턴스
     */
    // Builder
    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private String country;
        private Double ratio;
        private String status;
        private String detailMessage;
        private String recommendedSpec;
        private List<String> flags = new ArrayList<>();

        public Builder country(String v) { this.country = v; return this; }
        public Builder ratio(Double v) { this.ratio = v; return this; }
        public Builder status(String v) { this.status = v; return this; }
        public Builder detailMessage(String v) { this.detailMessage = v; return this; }
        public Builder recommendedSpec(String v) { this.recommendedSpec = v; return this; }
        public Builder flags(List<String> v) { this.flags = v; return this; }

        public RatioResult build() {
            return new RatioResult(country, ratio, status, detailMessage, recommendedSpec, flags);
        }
    }
}
