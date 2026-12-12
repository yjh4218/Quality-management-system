package com.example.ims.service.packaging.spaceratio;

import com.example.ims.entity.Product;
import com.example.ims.entity.PackagingComponent;
import com.example.ims.entity.PackagingSpaceRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 유럽연합 EU PPWR Regulation (EU) 2025/40 Article 24 기반 수송·집합·이커머스 포장 공극률 계산 전략.
 *
 * <p>[기능 정의]
 * 아웃박스 총 체적 대비 판매포장(단상자 × 입수량) 총합 체적의 빈 공간 비율(공극률)이 기준치(기본 50% 이하)를 만족하는지 검증한다.</p>
 *
 * <p>[주요 역할]
 * - Void fill(완충재) 공간의 빈 공간(Empty Space) 산입 여부 안내 플래그 생성
 * - 아웃박스 외용적 및 판매포장 × 입수량 기반 공극률 계산
 * - EU 수송규격 충족을 위한 권장 아웃박스 체적 역산 제시</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - DB 규칙 맵({@code ruleMap}) 및 완충재 반영 플래그를 주입받는 무상태 전략 객체</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link PackagingSpaceRatioStrategy}, {@link SpaceRatioRuleService}, {@link SpaceRatioService}</p>
 */
public class EuSpaceRatioStrategy implements PackagingSpaceRatioStrategy {

    private final Map<String, PackagingSpaceRule> ruleMap;
    private final boolean useVoidFill;

    /**
     * 기본 설정(빈 규칙 맵, 완충재 반영)으로 전략 인스턴스를 생성한다.
     */
    public EuSpaceRatioStrategy() {
        this(Collections.emptyMap(), true);
    }

    /**
     * DB 규칙 맵과 완충재 사용 여부를 지정하여 EU 전략 인스턴스를 생성한다.
     *
     * @param ruleMap     규칙 코드별 {@link PackagingSpaceRule} 맵
     * @param useVoidFill 완충재(Void fill) 사용 여부
     */
    public EuSpaceRatioStrategy(Map<String, PackagingSpaceRule> ruleMap, boolean useVoidFill) {
        this.ruleMap = ruleMap != null ? ruleMap : Collections.emptyMap();
        this.useVoidFill = useVoidFill;
    }

    /**
     * EU PPWR 수송·이커머스 포장 공극률 기준에 따라 비율을 계산하고 합격 여부를 판정한다.
     *
     * @param product    제품 엔티티 (아웃박스, 치수, 인박스 입수 정보 포함)
     * @param components 포장 구성품 목록
     * @return 유럽연합(EU) 공극률 판정 결과 {@link RatioResult}
     */
    @Override
    public RatioResult calculate(Product product, List<PackagingComponent> components) {
        PackagingSpaceRule euRule = ruleMap.get(SpaceRatioRuleService.EU_TRANSPORT);
        double euLimit = (euRule != null && euRule.getMaxRatioPct() != null) ? euRule.getMaxRatioPct() : 50.0;
        boolean voidFillAsEmpty = euRule == null || !Boolean.FALSE.equals(euRule.getCountVoidFillAsEmpty());

        List<String> flags = new ArrayList<>();
        flags.add("EU PPWR Regulation (EU) 2025/40 Article 24 기준 (집합·운송·이커머스 포장 최대 공극률 " + euLimit + "% 이하)");
        if (voidFillAsEmpty) {
            flags.add("에어캡·종이 등 Void fill(완충재) 공간도 빈 공간(Empty Space)으로 산입" + (useVoidFill ? " (완충재 사용 반영)" : ""));
        }
        flags.add("판매포장(단상자): 고정 % 상한 대신 기능상 최소한 축소 의무 (이중벽·가짜 바닥 금지)");

        // 포장총부피 (아웃박스 외용적)
        double outboxVol = 0.0;
        if (product.getOutboxInfo() != null && product.getOutboxInfo().getOutboxWidth() != null 
                && product.getOutboxInfo().getOutboxLength() != null && product.getOutboxInfo().getOutboxHeight() != null) {
            outboxVol = product.getOutboxInfo().getOutboxWidth() 
                      * product.getOutboxInfo().getOutboxLength() 
                      * product.getOutboxInfo().getOutboxHeight();
        }

        // 판매포장부피 (단품/세트 개별 포장 박스 총합 체적)
        double singleBoxVol = 0.0;
        if (product.getDimensions() != null && product.getDimensions().getWidth() != null 
                && product.getDimensions().getLength() != null && product.getDimensions().getHeight() != null) {
            singleBoxVol = product.getDimensions().getWidth() 
                         * product.getDimensions().getLength() 
                         * product.getDimensions().getHeight();
        }

        // 수량 배수 처리 (아웃박스당입수)
        int inQty = 1;
        if (product.getInboxInfo() != null && product.getInboxInfo().getInboxQuantity() != null) {
            inQty = product.getInboxInfo().getInboxQuantity();
        }

        double totalSalesVol = singleBoxVol * inQty;

        if (outboxVol <= 0 || totalSalesVol <= 0) {
            return RatioResult.builder()
                    .country("EU")
                    .status("UNABLE_TO_CALCULATE")
                    .detailMessage("아웃박스 또는 판매포장 치수 정보가 부재하여 EU 포장비율을 계산할 수 없습니다.")
                    .flags(flags)
                    .build();
        }

        // 계산식: (포장총부피 - 판매포장부피) ÷ 포장총부피 * 100
        double ratio = ((outboxVol - totalSalesVol) / outboxVol) * 100.0;
        
        // 기준: 50% 이하 (DB 동적 기준)
        boolean isPass = (ratio <= euLimit);
        String status = isPass ? "PASS" : "FAIL";

        String detail = String.format("EU 수송포장 공극률: %.1f%% (합격선: %.1f%% 이하, 아웃박스체적: %.0f mm³, 입수: %d)", 
                ratio, euLimit, outboxVol, inQty);

        // 역산 결과 제안
        double targetOutboxVol = totalSalesVol / (1.0 - (euLimit / 100.0));
        String recommended = String.format("EU 수송규격 만족 권장 아웃박스체적: %.0f mm³ 이하 (현재: %.0f mm³)", 
                targetOutboxVol, outboxVol);

        return RatioResult.builder()
                .country("EU")
                .ratio(ratio)
                .status(status)
                .detailMessage(detail)
                .recommendedSpec(recommended)
                .flags(flags)
                .build();
    }
}
