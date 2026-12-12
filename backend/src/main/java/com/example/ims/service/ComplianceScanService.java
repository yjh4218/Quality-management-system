package com.example.ims.service;

import com.example.ims.dto.ComplianceScanDto;
import com.example.ims.entity.IngredientLimitDetail;
import com.example.ims.entity.RegulatoryIngredient;
import com.example.ims.repository.RegulatoryIngredientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 화장품/원료 전성분 규제 준수 여부를 국가별로 일괄 스캔하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 사용자가 입력한 전성분 텍스트를 토큰화하여 규제 DB({@link RegulatoryIngredient})와 대조하고,
 * 대상 국가(KR, EU, CN, US, JP) 및 제품 유형별 배합 금지/제한 한도를 판정합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>입력 전성분 문자열 파싱(쉼표/줄바꿈/슬래시 구분) 및 소문자 정규화</li>
 *   <li>배치 쿼리({@code findByNames})를 통한 규제 성분 일괄 조회 및 메모리 맵핑</li>
 *   <li>세부 한도 테이블({@link IngredientLimitDetail}) 우선 평가 후 국가별 기본 컬럼 규칙 Fallback 적용</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>{@code @Transactional(readOnly = true)} 적용</li>
 *   <li>성분 토큰별 개별 DB 조회 대신 배치 조회 후 HashMap O(1) 매칭으로 N+1 쿼리 방지</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link RegulatoryIngredientRepository}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ComplianceScanService {

    private final RegulatoryIngredientRepository regulatoryIngredientRepository;

    /**
     * 입력된 전성분 목록을 파싱하여 대상 국가별 배합 금지/제한 규제 준수 여부를 스캔합니다.
     *
     * @param request 전성분 텍스트, 대상 국가 목록, 제품 유형이 포함된 요청 DTO
     * @return 전체 적합 여부 및 위반/주의 성분 목록이 담긴 응답 DTO
     */
    @Transactional(readOnly = true)
    public ComplianceScanDto.Response scanIngredients(ComplianceScanDto.Request request) {
        if (request == null || request.getIngredientsText() == null || request.getIngredientsText().trim().isEmpty()) {
            return ComplianceScanDto.Response.builder()
                    .compliant(true)
                    .items(new ArrayList<>())
                    .build();
        }

        // 1. Parse raw text into tokens
        List<String> rawTokens = Arrays.stream(request.getIngredientsText().split("[,\\n\\r\\t/]+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());

        if (rawTokens.isEmpty()) {
            return ComplianceScanDto.Response.builder()
                    .compliant(true)
                    .items(new ArrayList<>())
                    .build();
        }

        List<String> searchTokens = rawTokens.stream()
                .map(String::toLowerCase)
                .collect(Collectors.toList());

        // 2. Fetch matches from DB in batch
        List<RegulatoryIngredient> matchedIngredients = regulatoryIngredientRepository.findByNames(searchTokens);

        // Map for fast lookup by name
        Map<String, RegulatoryIngredient> nameMap = new HashMap<>();
        for (RegulatoryIngredient ing : matchedIngredients) {
            if (ing.getKoreanName() != null) {
                nameMap.put(ing.getKoreanName().trim().toLowerCase(), ing);
            }
            if (ing.getInciName() != null) {
                nameMap.put(ing.getInciName().trim().toLowerCase(), ing);
            }
        }

        List<ComplianceScanDto.ResultItem> scanResults = new ArrayList<>();
        boolean isCompliant = true;

        List<String> targetCountries = request.getCountries() == null || request.getCountries().isEmpty()
                ? List.of("KR") // Default to Korea
                : request.getCountries();

        // 3. Evaluate each input token
        for (String originalToken : rawTokens) {
            String lowerToken = originalToken.toLowerCase();
            RegulatoryIngredient ingredient = nameMap.get(lowerToken);

            if (ingredient != null) {
                // Check status for each target country
                for (String country : targetCountries) {
                    ComplianceScanDto.ResultItem item = evaluateCompliance(originalToken, ingredient, country, request.getProductType());
                    if (item != null) {
                        scanResults.add(item);
                        if ("CRITICAL".equals(item.getStatus())) {
                            isCompliant = false;
                        }
                    }
                }
            }
        }

        return ComplianceScanDto.Response.builder()
                .compliant(isCompliant)
                .items(scanResults)
                .build();
    }

    /**
     * 단일 매칭 성분에 대해 지정된 국가 및 제품 유형 기준의 규제 상태(SAFE/WARNING/CRITICAL)를 판정합니다.
     *
     * @param originalToken 원본 입력 성분명
     * @param ingredient    매칭된 규제 성분 엔티티
     * @param country       대상 국가 코드
     * @param productType   제품 유형 (null 허용)
     * @return 주의/금지 항목 결과 DTO (제한 없는 안전 성분이면 {@code null})
     */
    private ComplianceScanDto.ResultItem evaluateCompliance(String originalToken, RegulatoryIngredient ingredient, String country, String productType) {
        String status = "SAFE"; // SAFE, WARNING, CRITICAL
        String restrictionType = "ALLOWED";
        Double limitPercent = null;
        String conditionText = "";

        // First, check Advanced limit details from database (joined details)
        if (ingredient.getLimitDetails() != null && !ingredient.getLimitDetails().isEmpty()) {
            for (IngredientLimitDetail detail : ingredient.getLimitDetails()) {
                if (country.equalsIgnoreCase(detail.getCountry())) {
                    // Match product type if specified
                    if (productType == null || detail.getProductType() == null || 
                        productType.equalsIgnoreCase(detail.getProductType())) {
                        
                        limitPercent = detail.getLimitPercent();
                        conditionText = detail.getConditionText();
                        
                        if (limitPercent != null && limitPercent == 0.0) {
                            status = "CRITICAL";
                            restrictionType = "BANNED";
                        } else if (limitPercent != null) {
                            status = "WARNING";
                            restrictionType = "RESTRICTED";
                        }
                        
                        return ComplianceScanDto.ResultItem.builder()
                                .inputName(originalToken)
                                .matchedKoreanName(ingredient.getKoreanName())
                                .matchedInciName(ingredient.getInciName())
                                .casNumber(ingredient.getCasNumber())
                                .status(status)
                                .country(country.toUpperCase())
                                .restrictionType(restrictionType)
                                .limitPercentage(limitPercent)
                                .conditionText(conditionText)
                                .build();
                    }
                }
            }
        }

        // Fallback to column-based simple rules on RegulatoryIngredient
        String targetStatus = null;
        Double targetLimit = null;

        switch (country.toUpperCase()) {
            case "EU":
                targetStatus = ingredient.getEuStatus();
                targetLimit = ingredient.getEuLimit();
                break;
            case "CN":
                targetStatus = ingredient.getCnStatus();
                targetLimit = ingredient.getCnLimit();
                break;
            case "US":
                targetStatus = ingredient.getUsStatus();
                targetLimit = ingredient.getUsLimit();
                break;
            case "JP":
                targetStatus = ingredient.getJpStatus();
                targetLimit = ingredient.getJpLimit();
                break;
            case "KR":
            default:
                targetStatus = ingredient.getKrStatus();
                targetLimit = ingredient.getKrLimit();
                break;
        }

        if (targetStatus != null) {
            restrictionType = targetStatus.toUpperCase();
            if (restrictionType.contains("PROHIBITED") || restrictionType.contains("BANNED") || restrictionType.contains("금지")) {
                status = "CRITICAL";
                restrictionType = "BANNED";
            } else if (restrictionType.contains("RESTRICTED") || restrictionType.contains("제한") || targetLimit != null) {
                status = "WARNING";
                restrictionType = "RESTRICTED";
                limitPercent = targetLimit;
            }
        }

        if (!"SAFE".equals(status)) {
            return ComplianceScanDto.ResultItem.builder()
                    .inputName(originalToken)
                    .matchedKoreanName(ingredient.getKoreanName())
                    .matchedInciName(ingredient.getInciName())
                    .casNumber(ingredient.getCasNumber())
                    .status(status)
                    .country(country.toUpperCase())
                    .restrictionType(restrictionType)
                    .limitPercentage(limitPercent)
                    .conditionText(ingredient.getRemarks())
                    .build();
        }

        return null; // Safe items that have no special restrictions can be skipped or included as SAFE
    }
}
