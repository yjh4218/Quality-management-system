package com.example.ims.service.packaging.spaceratio;

import com.example.ims.entity.Product;
import com.example.ims.entity.PackagingComponent;
import com.example.ims.entity.PackagingLayer;

import java.util.ArrayList;
import java.util.List;

/**
 * 미국 FDA FDCA §362(d) / FPLA / 캘리포니아 B&P §12606(Non-functional Slack-fill) 기반 참고 충전율 계산 전략.
 *
 * <p>[기능 정의]
 * 고정 백분율 상한 없이 오도 가능성으로 정성 판단하는 미국 규정에 맞춰, 1차 용기 충전율(%) 참고 수치만 산출한다.</p>
 *
 * <p>[주요 역할]
 * - 1차 용기 외용적 대비 내용물 체적의 충전율(%) 산출
 * - 수치적 PASS/FAIL 판정을 내리지 않고 {@code status = null} 및 규정 안내 플래그 반환</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 무상태 전략 객체 (고정 상한이 없으므로 합/불 판정 미수행)</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link PackagingSpaceRatioStrategy}, {@link SpaceRatioService}</p>
 */
public class UsSpaceRatioStrategy implements PackagingSpaceRatioStrategy {

    /**
     * 미국 참고용 1차 용기 충전율(%)을 계산한다. 고정 상한이 없으므로 {@code status}는 {@code null}로 반환된다.
     *
     * @param product    제품 엔티티
     * @param components 포장 구성품 및 1차 용기 레이어 목록
     * @return 미국(US) 참고 충전율 결과 {@link RatioResult}
     */
    @Override
    public RatioResult calculate(Product product, List<PackagingComponent> components) {
        // 1. 미국 FDA/캘리포니아 정성 평가 안내 플래그 초기화
        List<String> flags = new ArrayList<>();
        flags.add("FDA FDCA §362(d) / California B&P §12606 기준");
        flags.add("미국은 고정된 백분율(%) 상한 규격이 없으며, 오도 가능성 유무로 정성적 판단함");

        // 2. 포장 구성품 및 1차 용기 레이어 존재 여부 검증
        if (components == null || components.isEmpty()) {
            return RatioResult.builder()
                    .country("US")
                    .status(null) // 판정불가
                    .detailMessage("포장 정보 부재로 충전율 계산을 수행할 수 없습니다.")
                    .flags(flags)
                    .build();
        }

        PackagingComponent comp = components.get(0);
        List<PackagingLayer> layers = comp.getLayers();
        if (layers == null || layers.isEmpty()) {
            return RatioResult.builder()
                    .country("US")
                    .status(null)
                    .detailMessage("1차 용기 치수가 부재합니다.")
                    .flags(flags)
                    .build();
        }

        // 3. 1차 용기(layerOrder == 1 우선) 외용적(mm³) 계산 및 유효성 확인
        PackagingLayer container = layers.stream()
                .filter(l -> l.getLayerOrder() == 1)
                .findFirst()
                .orElse(layers.get(0));

        double outerVol = container.getOuterLengthMm() * container.getOuterWidthMm() * container.getOuterHeightMm();
        if (outerVol <= 0) {
            return RatioResult.builder()
                    .country("US")
                    .status(null)
                    .detailMessage("1차 용기 체적이 0 이하입니다.")
                    .flags(flags)
                    .build();
        }

        // 4. 내용물 체적(mL -> mm³ 환산) 대비 1차 용기 충전율(%) 산출 (합/불 판정 status는 null 유지)
        double contentVol = (product.getContentVolumeMl() != null ? product.getContentVolumeMl() : 0.0) * 1000.0;
        double fillRatio = (contentVol / outerVol) * 100.0;

        String detail = String.format("미국 FDA 1차용기 충전율: %.1f%% (수치 판정 제외 대상, 용기외용적: %.0f mm³)", 
                fillRatio, outerVol);

        return RatioResult.builder()
                .country("US")
                .ratio(fillRatio)
                .status(null) // 미국은 합격/불합격 결과값 자체를 반환하지 않고 null 반환
                .detailMessage(detail)
                .flags(flags)
                .build();
    }
}
