package com.example.ims.service.packaging.spaceratio;

import com.example.ims.entity.Product;
import com.example.ims.entity.PackagingComponent;
import java.util.List;

/**
 * 국가별 포장공간비율(과대포장) 계산 전략 인터페이스.
 *
 * <p>[기능 정의]
 * Strategy 패턴 기반으로 각 국가/지역별 법규에 따른 포장공간비율 또는 충전율을 계산하고 판정 결과를 반환한다.</p>
 *
 * <p>[주요 역할]
 * - 제품 정보({@link Product})와 포장 구성품 목록({@link PackagingComponent})을 입력받아 국가별 계산 수행</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 순수 계산 인터페이스(Stateless)로 구현체는 Spring 빈으로 등록되어 주입됨</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link KoreaSpaceRatioStrategy}, {@link ChinaSpaceRatioStrategy}, {@link EuSpaceRatioStrategy}, {@link JapanSpaceRatioStrategy}, {@link UsSpaceRatioStrategy}, {@link TaiwanSpaceRatioStrategy}, {@link RatioResult}</p>
 */
public interface PackagingSpaceRatioStrategy {
    /**
     * 국가별 포장공간비율 계산 및 법규 준수 여부 판정을 실행한다.
     *
     * @param product    제품 기본 사양 및 용량 정보
     * @param components 포장재 구성품 및 레이어 목록
     * @return 계산된 비율, 상태 및 권장 사양이 포함된 {@link RatioResult}
     */
    RatioResult calculate(Product product, List<PackagingComponent> components);
}
