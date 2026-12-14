package com.example.ims.service.packaging.spaceratio;

/**
 * 국가별 포장공간비율 목표 치수/부피 역산 최적화 유틸리티.
 *
 * <p>[기능 정의]
 * 과대포장 법규 기준 비율을 만족하기 위해 허용되는 최대 내측 부피 또는 판매포장 부피를 역산한다.</p>
 *
 * <p>[주요 역할]
 * - 한국 기준 목표 내측 부피 역산({@code optimizeKorea})
 * - 중국/EU 기준 k계수 반영 목표 판매포장 부피 역산({@code optimizeChinaOrEu})
 * - 일본 충전율(40% 이상) 기준 목표 외용적 역산({@code optimizeJapan})</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 무상태(Stateless) 정적 유틸리티 메서드로 구성</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link KoreaSpaceRatioStrategy}, {@link ChinaSpaceRatioStrategy}, {@link EuSpaceRatioStrategy}, {@link JapanSpaceRatioStrategy}</p>
 */
public class SpaceRatioOptimizer {

    /**
     * 한국 포장공간비율 기준을 충족하는 최대 허용 내측 부피를 역산한다.
     * (목표 내측부피 = 내용물체적 ÷ (1 - 기준비율))
     *
     * @param lastOuterVolume 최내측 포장(또는 내용물) 기준 체적
     * @param limitPercent    허용 최대 포장공간비율(%)
     * @return 허용 최대 포장 부피 (기준비율이 100% 이상이면 0.0)
     */
    public static double optimizeKorea(double lastOuterVolume, double limitPercent) {
        // 기준 비율을 소수로 변환하고 100% 이상인 비정상 입력은 0.0으로 방어
        double limitDecimal = limitPercent / 100.0;
        if (limitDecimal >= 1.0) return 0.0;
        return lastOuterVolume / (1.0 - limitDecimal);
    }

    /**
     * 중국/EU 포장공간비율 기준을 충족하는 최대 허용 판매포장 부피를 역산한다.
     * (목표 판매포장부피 = k × 내용물체적 ÷ (1 - 기준비율))
     *
     * @param contentVolume 내용물 실체적
     * @param k             국가별 품목/용량 보정 계수(k)
     * @param limitPercent  허용 최대 포장공간비율(%)
     * @return 허용 최대 판매포장 부피 (기준비율이 100% 이상이면 0.0)
     */
    public static double optimizeChinaOrEu(double contentVolume, double k, double limitPercent) {
        // 보정 계수 k를 반영한 최대 판매포장 부피 역산 (100% 이상 기준 방어)
        double limitDecimal = limitPercent / 100.0;
        if (limitDecimal >= 1.0) return 0.0;
        return (k * contentVolume) / (1.0 - limitDecimal);
    }

    /**
     * 일본 충전율 기준(40% 이상)을 충족하는 최대 허용 외용적을 역산한다.
     * (목표 외용적 <= 내용물체적 ÷ 0.4)
     *
     * @param contentVolume 내용물 실체적
     * @return 허용 최대 외용적
     */
    public static double optimizeJapan(double contentVolume) {
        return contentVolume / 0.4;
    }
}
