package com.example.ims.service.packaging.spaceratio;

import com.example.ims.entity.Product;
import com.example.ims.entity.PackagingComponent;
import com.example.ims.entity.PackagingSpaceRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 중국 국가표준 GB 23350-2021(화장품·식품 과대포장 제한) 기반 공극률 및 포장층수 계산 전략.
 *
 * <p>[기능 정의]
 * 순함량(Q, mL/g) 구간별 공극률 상한(30%~85%), 제형별 필요 공간 계수(k), 최대 포장층수(기본 4층 이하)를 검증한다.</p>
 *
 * <p>[주요 역할]
 * - 1겹 포장 자동 합격 처리 및 최대 허용 층수 초과 여부 검증
 * - 제형({@link com.example.ims.entity.ContentType})별 k값(액상/크림 9, 분말 15, 왁스 20, 치약 5) 매핑
 * - 판매포장 체적과 {@code k × 내용물체적} 기반 공극률 산출 및 목표 판매포장부피 역산 제시</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - DB 규칙 맵({@code ruleMap})을 주입받아 동적 기준(층수, Q>50 상한)을 반영하는 무상태 전략 객체</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link PackagingSpaceRatioStrategy}, {@link SpaceRatioRuleService}, {@link SpaceRatioService}</p>
 */
public class ChinaSpaceRatioStrategy implements PackagingSpaceRatioStrategy {

    private final Map<String, PackagingSpaceRule> ruleMap;

    /**
     * 기본 설정(빈 규칙 맵)으로 전략 인스턴스를 생성한다.
     */
    public ChinaSpaceRatioStrategy() {
        this(Collections.emptyMap());
    }

    /**
     * DB 규칙 맵을 주입하여 중국 포장공간비율 전략 인스턴스를 생성한다.
     *
     * @param ruleMap 규칙 코드별 {@link PackagingSpaceRule} 맵
     */
    public ChinaSpaceRatioStrategy(Map<String, PackagingSpaceRule> ruleMap) {
        this.ruleMap = ruleMap != null ? ruleMap : Collections.emptyMap();
    }

    /**
     * GB 23350-2021 순함량(Q, mL/g) 구간별 공극률 상한(%)을 반환한다.
     *
     * @param q 순함량(mL 또는 g)
     * @return 허용 최대 공극률(%)
     */
    public static double resolveGb23350MaxRatio(double q) {
        if (q <= 1.0) return 85.0;
        if (q <= 5.0) return 70.0;
        if (q <= 15.0) return 60.0;
        if (q <= 30.0) return 50.0;
        if (q <= 50.0) return 40.0;
        return 30.0;
    }

    /**
     * 중국 GB 23350-2021 기준으로 포장층수 및 공극률을 계산하여 판정 결과를 반환한다.
     *
     * @param product    제품 엔티티
     * @param components 포장 구성품 목록
     * @return 중국(CN) 공극률 판정 결과 {@link RatioResult}
     */
    @Override
    public RatioResult calculate(Product product, List<PackagingComponent> components) {
        PackagingSpaceRule cnRule = ruleMap.get(SpaceRatioRuleService.CN_GB23350);
        int maxAllowedLayers = (cnRule != null && cnRule.getMaxLayers() != null) ? cnRule.getMaxLayers() : 4;

        List<String> flags = new ArrayList<>();
        flags.add("중국 GB 23350-2021 순함량 구간별 공극률 상한 및 포장층수 " + maxAllowedLayers + "층 이하 검증");

        // 1. 판매포장 층수 확인 (구성품의 레이어 수 기반)
        int maxLayerCount = 0;
        if (components != null) {
            for (PackagingComponent comp : components) {
                if (comp.getLayers() != null) {
                    maxLayerCount = Math.max(maxLayerCount, comp.getLayers().size());
                }
            }
        }

        // 1겹 포장이면 계산 없이 자동 통과
        if (maxLayerCount == 1) {
            return RatioResult.builder()
                    .country("CN")
                    .ratio(0.0)
                    .status("PASS")
                    .detailMessage("판매포장 층수가 1겹이므로 GB 23350-2021 규정에 따라 무조건 합격입니다.")
                    .flags(flags)
                    .build();
        }

        boolean layerViolation = maxLayerCount > maxAllowedLayers;
        if (layerViolation) {
            flags.add("규격 위반: 판매포장 층수가 " + maxAllowedLayers + "층을 초과했습니다 (현재: " + maxLayerCount + "층)");
        }

        // 2. k값 설정
        double k = 9.0; // 디폴트 액상
        if (product.getContentType() != null) {
            switch (product.getContentType()) {
                case LIQUID:
                    k = 9.0;
                    break;
                case CREAM_EMULSION:
                    k = 9.0; // 크림/에멀전도 액상계열 준용
                    break;
                case POWDER:
                    k = 15.0;
                    break;
                case WAX:
                    k = 20.0;
                    break;
                case TOOTHPASTE:
                    k = 5.0;
                    break;
                case MASK_SHEET:
                    k = 9.0; // 마스크팩은 액상 기준 잠정 사용
                    flags.add("마스크팩에 대한 GB 23350-2021 k값 확인 필요 플래그");
                    break;
                default:
                    k = 9.0;
                    break;
            }
        }

        // 3. 부피 및 비율 계산
        double contentVol = (product.getContentVolumeMl() != null ? product.getContentVolumeMl() : 0.0) * 1000.0;
        
        // 판매포장 부피 (최외곽 Product.dimensions 사용 - 손잡이/잠금장치 포함된 외용적)
        double boxVol = 0.0;
        if (product.getDimensions() != null && product.getDimensions().getWidth() != null 
                && product.getDimensions().getLength() != null && product.getDimensions().getHeight() != null) {
            boxVol = product.getDimensions().getWidth() 
                   * product.getDimensions().getLength() 
                   * product.getDimensions().getHeight();
        }

        if (boxVol <= 0) {
            return RatioResult.builder()
                    .country("CN")
                    .status("UNABLE_TO_CALCULATE")
                    .detailMessage("외곽 판매포장 치수 정보가 부재하여 계산할 수 없습니다.")
                    .flags(flags)
                    .build();
        }

        double qMl = product.getContentVolumeMl() != null ? product.getContentVolumeMl() : 0.0;
        double limitPct = resolveGb23350MaxRatio(qMl);
        // DB 상에 Q>50 기준 상한(기본 30%)이 개정된 경우 반영
        if (qMl > 50.0 && cnRule != null && cnRule.getMaxRatioPct() != null) {
            limitPct = cnRule.getMaxRatioPct();
        }

        // 포장공간비율 = (판매포장체적 - k * 내용물체적) ÷ 판매포장체적 * 100
        double ratio = ((boxVol - (k * contentVol)) / boxVol) * 100.0;

        boolean isPass = !layerViolation && (ratio <= limitPct);
        String status = isPass ? "PASS" : "FAIL";

        String detail = String.format("중국 GB 23350-2021 공극률: %.1f%% (상한: %.0f%%, 순함량: %.1fmL, k=%.1f, 층수: %d/%d층)",
                ratio, limitPct, qMl, k, maxLayerCount, maxAllowedLayers);

        // 역산 권장 제안
        double targetBoxVol = (k * contentVol) / (1.0 - (limitPct / 100.0));
        String recommended = String.format("GB 23350-2021 (%.0f%% 이하) 통과 권장 판매포장부피: %.0f mm³ 이하 (현재: %.0f mm³)",
                limitPct, targetBoxVol, boxVol);

        return RatioResult.builder()
                .country("CN")
                .ratio(ratio)
                .status(status)
                .detailMessage(detail)
                .recommendedSpec(recommended)
                .flags(flags)
                .build();
    }
}
