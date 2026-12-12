package com.example.ims.service.packaging.spaceratio;

import com.example.ims.entity.Product;
import com.example.ims.entity.PackagingComponent;
import com.example.ims.entity.PackagingLayer;
import com.example.ims.entity.PackagingSpaceRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 한국 환경부 「제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙」 기반 포장공간비율 계산 전략.
 *
 * <p>[기능 정의]
 * 단품(일반 10%, 세정제 15%, 택배 50%) 및 종합제품(25%, 복합재질/PVC 완충재 20%)의 포장공간비율과 포장횟수(2차 이내)를 검증한다.</p>
 *
 * <p>[주요 역할]
 * - 인체/두발 세정용 제품 자동 판별 및 30mL 이하 소형 단품 면제 판정
 * - 1차/2차 등 다중 레이어 캐스케이드 연쇄 계산(완충재 사용 시 외경 +5mm 가산 규칙 적용)
 * - 종합제품(세트) 개별 구성품 및 세트 최외곽 아웃박스 비율 이중 판정
 * - 초과 시 허용 최대 내측부피 역산 권장 사양 제시</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - DB 규칙 맵({@code ruleMap})을 생성자로 주입받는 무상태 전략 객체</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link PackagingSpaceRatioStrategy}, {@link SpaceRatioRuleService}, {@link SpaceRatioService}</p>
 */
public class KoreaSpaceRatioStrategy implements PackagingSpaceRatioStrategy {

    private final Map<String, PackagingSpaceRule> ruleMap;
    private final boolean usesCompositePvcCushion;
    private final boolean isParcel;
    private final boolean isPerfume;

    /**
     * 기본 설정(빈 규칙 맵, 단품 일반 기준)으로 전략 인스턴스를 생성한다.
     */
    public KoreaSpaceRatioStrategy() {
        this(Collections.emptyMap(), false, false, false);
    }

    /**
     * DB 규칙 맵과 한국 특수 포장 조건을 지정하여 전략 인스턴스를 생성한다.
     *
     * @param ruleMap                 규칙 코드별 {@link PackagingSpaceRule} 맵
     * @param usesCompositePvcCushion 복합재질/PVC 완충재 사용 여부 (세트 기준 20% 적용)
     * @param isParcel                택배 포장 여부 (50% 기준 적용)
     * @param isPerfume               향수류 여부 (제외 대상 확인 플래그 표기)
     */
    public KoreaSpaceRatioStrategy(Map<String, PackagingSpaceRule> ruleMap, boolean usesCompositePvcCushion, boolean isParcel, boolean isPerfume) {
        this.ruleMap = ruleMap != null ? ruleMap : Collections.emptyMap();
        this.usesCompositePvcCushion = usesCompositePvcCushion;
        this.isParcel = isParcel;
        this.isPerfume = isPerfume;
    }

    /**
     * 규칙 맵에서 지정된 키의 최대 허용 비율(%)을 조회하고, 없으면 기본값을 반환한다.
     *
     * @param key      규칙 코드
     * @param fallback 기본 허용 비율(%)
     * @return 최대 허용 포장공간비율(%)
     */
    private double ruleRatio(String key, double fallback) {
        PackagingSpaceRule r = ruleMap.get(key);
        return (r != null && r.getMaxRatioPct() != null) ? r.getMaxRatioPct() : fallback;
    }

    /**
     * 제품 유형(단품/종합제품) 및 레이어 구성에 따라 한국 포장공간비율을 계산하고 합격 여부를 판정한다.
     *
     * @param product    제품 엔티티
     * @param components 포장 구성품 및 레이어 목록
     * @return 한국(KR) 포장공간비율 판정 결과 {@link RatioResult}
     */
    @Override
    public RatioResult calculate(Product product, List<PackagingComponent> components) {
        if (components == null || components.isEmpty()) {
            return RatioResult.builder()
                    .country("KR")
                    .status("UNABLE_TO_CALCULATE")
                    .detailMessage("포장 구성품 정보가 없어 계산할 수 없습니다.")
                    .build();
        }

        // 인체/두발 세정용 제품 여부 판단 (샴푸, 바디, 클렌징, 세정 등 키워드 필터링)
        boolean isCleansing = false;
        String typeName = "";
        if (product.getProductType() != null) {
            typeName = product.getProductType().name().toLowerCase();
        }
        if (product.getProductName() != null) {
            typeName += "_" + product.getProductName().toLowerCase();
        }
        if (typeName.contains("shampoo") || typeName.contains("샴푸") || 
            typeName.contains("wash") || typeName.contains("워시") || 
            typeName.contains("cleans") || typeName.contains("클렌징") || 
            typeName.contains("soap") || typeName.contains("비누") ||
            typeName.contains("세정")) {
            isCleansing = true;
        }

        double singleLimit = isCleansing
                ? ruleRatio(SpaceRatioRuleService.KR_CLEANSING, 15.0)
                : ruleRatio(SpaceRatioRuleService.KR_GENERAL, 10.0);
        if (isParcel) {
            singleLimit = ruleRatio(SpaceRatioRuleService.KR_PARCEL, 50.0);
        }
        double setLimit = usesCompositePvcCushion
                ? ruleRatio(SpaceRatioRuleService.KR_SET_PVC, 20.0)
                : ruleRatio(SpaceRatioRuleService.KR_SET_STANDARD, 25.0);

        PackagingSpaceRule genRule = ruleMap.get(SpaceRatioRuleService.KR_GENERAL);
        double exemptMl = (genRule != null && genRule.getExemptVolumeMl() != null) ? genRule.getExemptVolumeMl() : 30.0;
        double cushionAllowanceMm = (genRule != null && genRule.getCushionAllowanceMm() != null) ? genRule.getCushionAllowanceMm() : 5.0;

        List<String> flags = new ArrayList<>();
        if (isPerfume) {
            flags.add("향수류는 일반 화장품 10% 기준 제외 대상 여부 확인 필요");
        }
        
        // 1. 단품 계산 (PackagingComponent가 1개인 경우)
        if (components.size() == 1 && !product.isPlanningSet()) {
            double volMl = product.getContentVolumeMl() != null ? product.getContentVolumeMl() : 0.0;
            if (!isParcel && !isCleansing && volMl > 0 && volMl <= exemptMl) {
                flags.add(String.format("내용량 %.1fmL/g 이하 단위 화장품 적용 제외 (기준: %.0fmL 이하)", volMl, exemptMl));
                return RatioResult.builder()
                        .country("KR")
                        .ratio(0.0)
                        .status("PASS")
                        .detailMessage(String.format("내용량 %.1fmL(<=%.0fmL) 소형 단품 화장품으로 한국 포장공간비율 기준 적용 제외 대상입니다.", volMl, exemptMl))
                        .flags(flags)
                        .build();
            }
            PackagingComponent comp = components.get(0);
            List<PackagingLayer> layers = comp.getLayers();
            if (layers == null || layers.isEmpty()) {
                return RatioResult.builder()
                        .country("KR")
                        .status("UNABLE_TO_CALCULATE")
                        .detailMessage("단품에 포장 레이어(1차/2차 등)가 등록되어 있지 않습니다.")
                        .build();
            }

            if (layers.size() >= 3) {
                flags.add("포장횟수 기준(2차 이내 원칙) 확인 필요 (현재 레이어 수: " + layers.size() + "차)");
            }

            // 1mL = 1000mm³ 환산 내용물 체적
            double contentVolume = (product.getContentVolumeMl() != null ? product.getContentVolumeMl() : 0.0) * 1000.0;
            
            // 캐스케이드 연쇄 계산 진행
            double lastOuterVolume = contentVolume;
            double finalRatio = 0.0;
            StringBuilder pathMsg = new StringBuilder();

            for (int i = 0; i < layers.size(); i++) {
                PackagingLayer layer = layers.get(i);
                double innerVol = layer.getInnerLengthMm() * layer.getInnerWidthMm() * layer.getInnerHeightMm();
                if (innerVol <= 0) {
                    return RatioResult.builder()
                            .country("KR")
                            .status("UNABLE_TO_CALCULATE")
                            .detailMessage(layer.getLayerOrder() + "차 레이어의 내측 부피가 0 이하입니다.")
                            .build();
                }

                // 완충재 사용 시 내용물 외경에 5mm 가산 규칙
                double targetContentVol = lastOuterVolume;
                if (layer.getUsesCushioningMaterial() != null && layer.getUsesCushioningMaterial()) {
                    // 직육면체 각 변에 +5mm 가산 효과 적용 (부피 간이 가산 계산 반영)
                    if (i > 0) {
                        PackagingLayer prevLayer = layers.get(i - 1);
                        double cushioningVol = (prevLayer.getOuterLengthMm() + cushionAllowanceMm) 
                                             * (prevLayer.getOuterWidthMm() + cushionAllowanceMm) 
                                             * (prevLayer.getOuterHeightMm() + cushionAllowanceMm);
                        targetContentVol = cushioningVol;
                    } else {
                        // 내용물 자체 가산 (contentVolume을 가상 구형으로 환산 혹은 직육면체 가정)
                        double side = Math.cbrt(contentVolume);
                        targetContentVol = Math.pow(side + cushionAllowanceMm, 3);
                    }
                }

                finalRatio = ((innerVol - targetContentVol) / innerVol) * 100.0;
                pathMsg.append(String.format("[%d차 %s: %.1f%%] ", layer.getLayerOrder(), layer.getLayerType(), finalRatio));
                
                // 다음 레이어 연쇄를 위한 외측 부피 갱신
                lastOuterVolume = layer.getOuterLengthMm() * layer.getOuterWidthMm() * layer.getOuterHeightMm();
            }

            boolean isPass = (finalRatio <= singleLimit);
            String status = isPass ? "PASS" : "FAIL";
            String detail = pathMsg + (isPass ? "한국 포장공간비율 통과" : "한국 포장공간비율 초과 (기준: " + singleLimit + "%)");

            // 역산 추천 권장 사양 산출
            String recommended = "";
            if (!isPass && !layers.isEmpty()) {
                PackagingLayer outerMost = layers.get(layers.size() - 1);
                double targetInnerVol = lastOuterVolume / (1.0 - (singleLimit / 100.0));
                recommended = String.format("최외곽 레이어 권장 내측부피: %.0f mm³ 이하로 조정 필요 (현재: %.0f mm³)", 
                        targetInnerVol, outerMost.getInnerLengthMm() * outerMost.getInnerWidthMm() * outerMost.getInnerHeightMm());
            }

            return RatioResult.builder()
                    .country("KR")
                    .ratio(finalRatio)
                    .status(status)
                    .detailMessage(detail)
                    .recommendedSpec(recommended)
                    .flags(flags)
                    .build();
        } 
        
        // 2. 종합제품(세트) 계산 (PackagingComponent가 2개 이상인 경우)
        else {
            StringBuilder detail = new StringBuilder();
            boolean allComponentsPass = true;
            double maxComponentRatio = 0.0;
            
            // (a) 각 구성품별 개별 판정 (10%/15%, 캐스케이드 적용)
            for (int k = 0; k < components.size(); k++) {
                PackagingComponent comp = components.get(k);
                List<PackagingLayer> layers = comp.getLayers();
                if (layers == null || layers.isEmpty()) {
                    detail.append(String.format("[구성품 %d번 '%s': 레이어 데이터 없음 (불합격)] ", k+1, comp.getComponentName()));
                    allComponentsPass = false;
                    continue;
                }

                if (layers.size() >= 3) {
                    flags.add(String.format("구성품 '%s' 포장횟수 기준(2차 이내) 확인 필요", comp.getComponentName()));
                }

                // 각 구성품별 contentVolume 도출
                double contentVolume = (product.getContentVolumeMl() != null ? product.getContentVolumeMl() : 0.0) * 1000.0;
                double lastOuterVolume = contentVolume;
                double compRatio = 0.0;

                for (int i = 0; i < layers.size(); i++) {
                    PackagingLayer layer = layers.get(i);
                    double innerVol = layer.getInnerLengthMm() * layer.getInnerWidthMm() * layer.getInnerHeightMm();
                    if (innerVol <= 0) {
                        compRatio = 100.0;
                        break;
                    }
                    double targetContentVol = lastOuterVolume;
                    if (layer.getUsesCushioningMaterial() != null && layer.getUsesCushioningMaterial()) {
                        double side = Math.cbrt(lastOuterVolume);
                        targetContentVol = Math.pow(side + 5.0, 3);
                    }
                    compRatio = ((innerVol - targetContentVol) / innerVol) * 100.0;
                    lastOuterVolume = layer.getOuterLengthMm() * layer.getOuterWidthMm() * layer.getOuterHeightMm();
                }

                maxComponentRatio = Math.max(maxComponentRatio, compRatio);
                boolean compPass = (compRatio <= singleLimit);
                if (!compPass) {
                    allComponentsPass = false;
                }
                detail.append(String.format("[구성품 %d번 '%s': %.1f%% (%s)] ", k+1, comp.getComponentName(), compRatio, compPass ? "PASS" : "FAIL"));
            }

            // (b) 세트 전체 최외곽 포장 기준 (25% 이하) 판정
            // 세트 전체는 모든 구성품의 1차(또는 최외곽) 부피의 합을 "내용물 전체 체적"으로 보고, 
            // 세트 아웃박스(전체 최소 포장) 내측부피와의 비율을 구합니다.
            double totalComponentOuterVolume = 0.0;
            for (PackagingComponent comp : components) {
                List<PackagingLayer> layers = comp.getLayers();
                if (layers != null && !layers.isEmpty()) {
                    PackagingLayer outerMost = layers.get(layers.size() - 1);
                    totalComponentOuterVolume += (outerMost.getOuterLengthMm() * outerMost.getOuterWidthMm() * outerMost.getOuterHeightMm());
                } else {
                    // 레이어가 없는 경우 1mL * 1000 기본 환산 가산
                    totalComponentOuterVolume += (product.getContentVolumeMl() != null ? product.getContentVolumeMl() : 0.0) * 1000.0;
                }
            }

            // 세트 최외곽 포장은 제품 치수(Product.dimensions) 정보를 활용
            double setBoxInnerVolume = 0.0;
            if (product.getDimensions() != null && product.getDimensions().getWidth() != null 
                    && product.getDimensions().getLength() != null && product.getDimensions().getHeight() != null) {
                setBoxInnerVolume = product.getDimensions().getWidth() 
                                  * product.getDimensions().getLength() 
                                  * product.getDimensions().getHeight();
            }

            double setRatio = 0.0;
            boolean setPass = false;
            if (setBoxInnerVolume > 0) {
                setRatio = ((setBoxInnerVolume - totalComponentOuterVolume) / setBoxInnerVolume) * 100.0;
                setPass = (setRatio <= setLimit);
            }

            detail.append(String.format("[세트 전체 아웃박스: %.1f%% (%s)] ", setRatio, setBoxInnerVolume > 0 ? (setPass ? "PASS" : "FAIL") : "규격 미확인"));

            boolean finalPass = allComponentsPass && setPass;
            String status = finalPass ? "PASS" : "FAIL";

            String recommended = "";
            if (!setPass && setBoxInnerVolume > 0) {
                double targetSetVol = totalComponentOuterVolume / (1.0 - (setLimit / 100.0));
                recommended = String.format("세트 아웃박스 권장 내측부피: %.0f mm³ 이하로 조정 필요 (현재: %.0f mm³)", 
                        targetSetVol, setBoxInnerVolume);
            }

            return RatioResult.builder()
                    .country("KR")
                    .ratio(setRatio) // 종합 세트는 아웃박스 비율을 주 비율로 표기
                    .status(status)
                    .detailMessage(detail.toString())
                    .recommendedSpec(recommended)
                    .flags(flags)
                    .build();
        }
    }
}
