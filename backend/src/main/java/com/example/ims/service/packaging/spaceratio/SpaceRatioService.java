package com.example.ims.service.packaging.spaceratio;

import com.example.ims.entity.Product;
import com.example.ims.entity.PackagingComponent;
import com.example.ims.entity.SpaceRatioCheckLog;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.PackagingComponentRepository;
import com.example.ims.repository.SpaceRatioCheckLogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 6개국(한국, 중국, 대만, 일본, EU, 미국) 포장공간비율 통합 검증 및 시뮬레이션 오케스트레이션 서비스.
 *
 * <p>[기능 정의]
 * 등록된 제품 기준 6개국 포장공간비율 일괄 검증, 독립 계산기 시뮬레이션 및 검증 이력 조회를 제공한다.</p>
 *
 * <p>[주요 역할]
 * - DB 법규 기준({@link SpaceRatioRuleService#getRuleMap()})을 로드하여 6개국 전략({@link PackagingSpaceRatioStrategy}) 순차 실행
 * - 제품 기반 검증({@code checkProductSpaceRatio}) 및 독립 계산기({@code calculateSpaceRatio}) 실행 결과 JSON 이력({@link SpaceRatioCheckLog}) 저장
 * - 검증 이력 최신순 페이징 조회</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 검증 및 로그 저장 메서드에 {@code @Transactional}, 이력 조회에 {@code @Transactional(readOnly = true)} 적용
 * - 로그 JSON 직렬화/저장 실패 시 예외를 격리하여 계산 결과 반환에 영향을 주지 않음</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link ProductRepository}, {@link PackagingComponentRepository}, {@link SpaceRatioCheckLogRepository}, {@link SpaceRatioRuleService}, {@link PackagingSpaceRatioStrategy}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpaceRatioService {

    private final ProductRepository productRepository;
    private final PackagingComponentRepository componentRepository;
    private final SpaceRatioCheckLogRepository logRepository;
    private final SpaceRatioRuleService ruleService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 특정 제품 ID를 기준으로 DB에 등록된 포장 구성품 및 최신 법규 기준을 적용해 6개국 포장공간비율을 검증하고 이력을 저장한다.
     *
     * @param productId 검증 대상 제품 ID
     * @param username  검증 실행자 계정명
     * @return 6개국(KR, CN, TW, JP, EU, US)별 {@link SpaceRatioResult} 목록
     * @throws IllegalArgumentException 제품을 찾을 수 없는 경우
     */
    @Transactional
    public List<SpaceRatioResult> checkProductSpaceRatio(Long productId, String username) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("해당 제품을 찾을 수 없습니다."));

        List<PackagingComponent> components = componentRepository.findByProductId(productId);
        java.util.Map<String, com.example.ims.entity.PackagingSpaceRule> ruleMap = ruleService.getRuleMap();

        List<RatioResult> rawResults = new ArrayList<>();
        rawResults.add(new KoreaSpaceRatioStrategy(ruleMap, false, false, false).calculate(product, components));
        rawResults.add(new ChinaSpaceRatioStrategy(ruleMap).calculate(product, components));
        rawResults.add(new TaiwanSpaceRatioStrategy().calculate(product, components));
        rawResults.add(new JapanSpaceRatioStrategy().calculate(product, components));
        rawResults.add(new EuSpaceRatioStrategy(ruleMap, false).calculate(product, components));
        rawResults.add(new UsSpaceRatioStrategy().calculate(product, components));

        List<SpaceRatioResult> results = rawResults.stream()
                .map(r -> new SpaceRatioResult(
                        r.getCountry(),
                        r.getRatio(),
                        r.getStatus(),
                        r.getDetailMessage(),
                        r.getRecommendedSpec(),
                        r.getFlags()
                )).collect(Collectors.toList());

        // 기록 저장
        try {
            String requestJson = objectMapper.writeValueAsString(product);
            String resultsJson = objectMapper.writeValueAsString(results);
            SpaceRatioCheckLog checkLog = SpaceRatioCheckLog.builder()
                    .productId(productId)
                    .itemCode(product.getItemCode())
                    .productName(product.getProductName())
                    .requestJson(requestJson)
                    .resultsJson(resultsJson)
                    .username(username)
                    .build();
            logRepository.save(checkLog);
        } catch (Exception e) {
            log.error("Failed to save SpaceRatioCheckLog", e);
        }

        return results;
    }

    /**
     * 제품 등록 없이 입력 파라미터만으로 가상 제품·레이어를 구성하여 6개국 포장공간비율을 시뮬레이션하고 이력을 저장한다.
     *
     * @param request  독립 계산기 입력 DTO (null인 경우 기본 객체 생성)
     * @param username 실행자 계정명
     * @return 6개국별 {@link SpaceRatioResult} 목록
     */
    @Transactional
    public List<SpaceRatioResult> calculateSpaceRatio(SpaceRatioRequest request, String username) {
        if (request == null) {
            request = new SpaceRatioRequest();
        }
        // 독립 계산을 위한 임시 Product 및 구성 생성
        Product tempProduct = new Product();
        tempProduct.setContentVolumeMl(request.getContentVolumeMl());
        tempProduct.setContentType(request.getContentType());
        tempProduct.setPlanningSet(request.getIsPlanningSet() != null ? request.getIsPlanningSet() : false);
        if (Boolean.TRUE.equals(request.getIsCleansingProduct())) {
            tempProduct.setProductName("클렌징 세정용");
        }

        // 치수(dimensions) 정보 설정
        com.example.ims.entity.Dimensions dims = new com.example.ims.entity.Dimensions();
        dims.setWidth(request.getPackagingWidth());
        dims.setLength(request.getPackagingLength());
        dims.setHeight(request.getPackagingHeight());
        tempProduct.setDimensions(dims);

        // 가상 구성품 및 1개 레이어 생성
        List<PackagingComponent> tempComponents = new ArrayList<>();
        if (request.getNumberOfLayers() != null && request.getNumberOfLayers() > 0) {
            PackagingComponent comp = new PackagingComponent();
            comp.setComponentName("임시 계산용 용기");
            
            List<com.example.ims.entity.PackagingLayer> layers = new ArrayList<>();
            for (int i = 1; i <= request.getNumberOfLayers(); i++) {
                com.example.ims.entity.PackagingLayer layer = com.example.ims.entity.PackagingLayer.builder()
                        .layerOrder(i)
                        .layerType("CONTAINER")
                        .innerLengthMm(request.getPackagingLength() != null ? request.getPackagingLength() : 0.0)
                        .innerWidthMm(request.getPackagingWidth() != null ? request.getPackagingWidth() : 0.0)
                        .innerHeightMm(request.getPackagingHeight() != null ? request.getPackagingHeight() : 0.0)
                        .outerLengthMm(request.getPackagingLength() != null ? request.getPackagingLength() : 0.0)
                        .outerWidthMm(request.getPackagingWidth() != null ? request.getPackagingWidth() : 0.0)
                        .outerHeightMm(request.getPackagingHeight() != null ? request.getPackagingHeight() : 0.0)
                        .usesCushioningMaterial(false)
                        .build();
                layers.add(layer);
            }
            comp.setLayers(layers);
            tempComponents.add(comp);
        }

        java.util.Map<String, com.example.ims.entity.PackagingSpaceRule> ruleMap = ruleService.getRuleMap();
        boolean usePvc = Boolean.TRUE.equals(request.getUsesCompositePvcCushion());
        boolean isParcel = Boolean.TRUE.equals(request.getIsParcel());
        boolean isPerfume = Boolean.TRUE.equals(request.getIsPerfume());
        boolean useVoidFill = Boolean.TRUE.equals(request.getUseVoidFill());

        List<RatioResult> rawResults = new ArrayList<>();
        rawResults.add(new KoreaSpaceRatioStrategy(ruleMap, usePvc, isParcel, isPerfume).calculate(tempProduct, tempComponents));
        rawResults.add(new ChinaSpaceRatioStrategy(ruleMap).calculate(tempProduct, tempComponents));
        rawResults.add(new TaiwanSpaceRatioStrategy().calculate(tempProduct, tempComponents));
        rawResults.add(new JapanSpaceRatioStrategy().calculate(tempProduct, tempComponents));
        rawResults.add(new EuSpaceRatioStrategy(ruleMap, useVoidFill).calculate(tempProduct, tempComponents));
        rawResults.add(new UsSpaceRatioStrategy().calculate(tempProduct, tempComponents));

        List<SpaceRatioResult> results = rawResults.stream()
                .map(r -> new SpaceRatioResult(
                        r.getCountry(),
                        r.getRatio(),
                        r.getStatus(),
                        r.getDetailMessage(),
                        r.getRecommendedSpec(),
                        r.getFlags()
                )).collect(Collectors.toList());

        // 기록 저장
        try {
            String requestJson = objectMapper.writeValueAsString(request);
            String resultsJson = objectMapper.writeValueAsString(results);
            SpaceRatioCheckLog checkLog = SpaceRatioCheckLog.builder()
                    .itemCode("CALCULATOR")
                    .productName("독립 계산기 실행")
                    .requestJson(requestJson)
                    .resultsJson(resultsJson)
                    .username(username)
                    .build();
            logRepository.save(checkLog);
        } catch (Exception e) {
            log.error("Failed to save SpaceRatioCheckLog for Calculator", e);
        }

        return results;
    }

    /**
     * 포장공간비율 검증 및 계산기 실행 이력을 최신순으로 페이징 조회한다.
     *
     * @param pageable 페이징 및 정렬 정보
     * @return 페이징된 {@link SpaceRatioCheckLog} 목록
     */
    @Transactional(readOnly = true)
    public Page<SpaceRatioCheckLog> getCheckLogs(Pageable pageable) {
        return logRepository.findAllByOrderByCheckedAtDesc(pageable);
    }
}
