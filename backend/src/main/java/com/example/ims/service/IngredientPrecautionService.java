package com.example.ims.service;

import com.example.ims.dto.IngredientPrecautionDto;
import com.example.ims.entity.IngredientPrecautionRule;
import com.example.ims.repository.IngredientPrecautionRuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>화장품/제품 전성분 사용 시 주의사항 룰 평가 및 규제 성분 안정성 검토 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 입력된 성분 목록(국문명/영문명/INCI명, 함량 %/ppm)을 활성 주의사항 룰셋 및 규제 성분 기준정보({@link RegulatoryIngredientRepository})와 대조하여 필수 경고, 주의사항 및 배합한도/금지 여부를 판정합니다.</li>
 *   <li>[주요 역할] %↔ppm 자동 환산, 카테고리 및 임계치(GT/GTE/LT/LTE/EQ/ALWAYS) 조건 평가, ruleId+성분명 기준 중복 제거, 규제 성분 일괄 조회 매칭을 수행합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] {@code @Transactional(readOnly = true)}로 동작하며, 활성 룰 전체 인메모리 매칭 및 규제 성분 IN 절 일괄 조회({@code findByNames})로 DB 왕복을 최소화합니다.</li>
 *   <li>[연관 컴포넌트] {@link IngredientPrecautionRuleRepository}, {@link com.example.ims.repository.RegulatoryIngredientRepository}</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IngredientPrecautionService {

    private final IngredientPrecautionRuleRepository ruleRepository;
    private final com.example.ims.repository.RegulatoryIngredientRepository regulatoryIngredientRepository;

    /**
     * 입력된 성분 목록에 대해 활성 주의사항 룰과 규제 성분(배합금지/배합한도) 기준정보를 일괄 평가합니다.
     *
     * @param request 평가 대상 제품 카테고리 및 성분 입력 목록 요청 DTO
     * @return 매칭된 주의사항 목록, 필수 경고 여부 및 성분별 규제 검토 결과 응답 DTO
     */
    @Transactional(readOnly = true)
    public IngredientPrecautionDto.EvaluateResponse evaluatePrecautions(IngredientPrecautionDto.EvaluateRequest request) {
        if (request == null || request.getIngredients() == null || request.getIngredients().isEmpty()) {
            return IngredientPrecautionDto.EvaluateResponse.builder()
                    .totalIngredients(0)
                    .matchedPrecautionCount(0)
                    .hasMandatoryWarnings(false)
                    .precautions(Collections.emptyList())
                    .build();
        }

        try {
            List<IngredientPrecautionDto.IngredientInput> ingredients = request.getIngredients();
            String targetCategory = request.getProductCategory() != null ? request.getProductCategory().trim().toUpperCase() : "ALL";

            // 1. 활성화된 룰 목록 전체 조회 (마스터 룰셋은 수십~수백 건 수준으로 인메모리 매칭이 가장 안전하고 빠름)
            List<IngredientPrecautionRule> activeRules = ruleRepository.findByIsActiveTrue();
            if (activeRules == null || activeRules.isEmpty()) {
                return IngredientPrecautionDto.EvaluateResponse.builder()
                        .totalIngredients(ingredients.size())
                        .matchedPrecautionCount(0)
                        .hasMandatoryWarnings(false)
                        .precautions(Collections.emptyList())
                        .build();
            }

            // 2. 성분별 룰 평가 및 매칭
            List<IngredientPrecautionDto.PrecautionItem> evaluatedItems = new ArrayList<>();
            boolean hasMandatory = false;

            for (IngredientPrecautionDto.IngredientInput ing : ingredients) {
                if (ing == null) continue;

                String kor = ing.getKorName() != null ? ing.getKorName().trim().toLowerCase() : "";
                String eng = ing.getEngName() != null ? ing.getEngName().trim().toLowerCase() : "";
                String inci = ing.getInciName() != null ? ing.getInciName().trim().toLowerCase() : "";

                if (kor.isEmpty() && eng.isEmpty() && inci.isEmpty()) continue;

                Double percent = ing.getContentPercent();
                Double ppm = ing.getContentPpm();

                // percent나 ppm이 상호 보완되도록 처리 (1% = 10,000 ppm)
                if (percent != null && ppm == null) {
                    ppm = percent * 10000.0;
                } else if (ppm != null && percent == null) {
                    percent = ppm / 10000.0;
                }

                for (IngredientPrecautionRule rule : activeRules) {
                    if (rule == null) continue;

                    String ruleKr = rule.getIngredientNameKr() != null ? rule.getIngredientNameKr().trim().toLowerCase() : "";
                    String ruleEn = rule.getIngredientNameEn() != null ? rule.getIngredientNameEn().trim().toLowerCase() : "";

                    boolean nameMatched = (!ruleKr.isEmpty() && (ruleKr.equals(kor) || kor.contains(ruleKr) || (!ruleKr.isEmpty() && kor.equals(ruleKr)))) ||
                                          (!ruleEn.isEmpty() && (ruleEn.equals(eng) || ruleEn.equals(inci) || (!eng.isEmpty() && eng.contains(ruleEn)) || (!inci.isEmpty() && inci.contains(ruleEn))));

                    if (!nameMatched) {
                        continue;
                    }

                    // 카테고리 필터링 (ALL이거나 일치하는 경우)
                    if (rule.getProductCategory() != null && 
                        !"ALL".equalsIgnoreCase(rule.getProductCategory()) && 
                        !"ALL".equalsIgnoreCase(targetCategory) && 
                        !rule.getProductCategory().equalsIgnoreCase(targetCategory)) {
                        continue;
                    }

                    // 조건 평가 (operator & threshold)
                    boolean conditionMet = evaluateCondition(rule.getOperator(), percent, ppm, rule.getThresholdPercent(), rule.getThresholdPpm());

                    if (conditionMet) {
                        if ("MANDATORY_WARNING".equalsIgnoreCase(rule.getPrecautionType())) {
                            hasMandatory = true;
                        }

                        evaluatedItems.add(IngredientPrecautionDto.PrecautionItem.builder()
                                .ruleId(rule.getId())
                                .ingredientName(ing.getKorName() != null && !ing.getKorName().isEmpty() ? ing.getKorName() : (ing.getInciName() != null ? ing.getInciName() : ing.getEngName()))
                                .matchedName(rule.getIngredientNameKr())
                                .inputPercent(percent)
                                .inputPpm(ppm)
                                .operator(rule.getOperator())
                                .thresholdPercent(rule.getThresholdPercent())
                                .thresholdPpm(rule.getThresholdPpm())
                                .precautionType(rule.getPrecautionType())
                                .precautionTitle(rule.getPrecautionTitle())
                                .precautionContent(rule.getPrecautionContent())
                                .regulationSource(rule.getRegulationSource())
                                .build());
                    }
                }
            }

            // 중복 제거 (ruleId + 성분명 기준)
            List<IngredientPrecautionDto.PrecautionItem> distinctItems = evaluatedItems.stream()
                    .collect(Collectors.toMap(
                            item -> (item.getRuleId() != null ? item.getRuleId() : 0L) + "_" + item.getIngredientName(),
                            item -> item,
                            (existing, replacement) -> existing
                    ))
                    .values()
                    .stream()
                    .collect(Collectors.toList());

            // 3. '성분 안정성 검토' (RegulatoryIngredient) 기준정보 일괄 매칭 및 DTO 생성
            List<IngredientPrecautionDto.IngredientUpdateItem> updateItems = new ArrayList<>();
            List<String> namesToQuery = new ArrayList<>();
            for (IngredientPrecautionDto.IngredientInput ing : ingredients) {
                if (ing.getKorName() != null && !ing.getKorName().trim().isEmpty()) {
                    namesToQuery.add(ing.getKorName().trim().toLowerCase());
                }
                if (ing.getInciName() != null && !ing.getInciName().trim().isEmpty()) {
                    namesToQuery.add(ing.getInciName().trim().toLowerCase());
                }
                if (ing.getEngName() != null && !ing.getEngName().trim().isEmpty()) {
                    namesToQuery.add(ing.getEngName().trim().toLowerCase());
                }
            }

            Map<String, com.example.ims.entity.RegulatoryIngredient> regMap = new HashMap<>();
            if (!namesToQuery.isEmpty()) {
                List<com.example.ims.entity.RegulatoryIngredient> matchedRegs = regulatoryIngredientRepository.findByNames(namesToQuery);
                for (com.example.ims.entity.RegulatoryIngredient reg : matchedRegs) {
                    if (reg.getKoreanName() != null) {
                        regMap.put(reg.getKoreanName().trim().toLowerCase(), reg);
                    }
                    if (reg.getInciName() != null) {
                        regMap.put(reg.getInciName().trim().toLowerCase(), reg);
                    }
                }
            }

            for (IngredientPrecautionDto.IngredientInput ing : ingredients) {
                String kor = ing.getKorName() != null ? ing.getKorName().trim().toLowerCase() : "";
                String inci = ing.getInciName() != null ? ing.getInciName().trim().toLowerCase() : "";
                String eng = ing.getEngName() != null ? ing.getEngName().trim().toLowerCase() : "";

                com.example.ims.entity.RegulatoryIngredient reg = regMap.get(kor);
                if (reg == null && !inci.isEmpty()) reg = regMap.get(inci);
                if (reg == null && !eng.isEmpty()) reg = regMap.get(eng);

                String limitClass = "정상 (배합가능)";
                String krStatus = "ALLOWED";
                Double krLimit = null;
                String matchedKor = null;
                String matchedInci = null;
                String cas = null;
                String remarks = null;

                if (reg != null) {
                    matchedKor = reg.getKoreanName();
                    matchedInci = reg.getInciName();
                    cas = reg.getCasNumber();
                    krStatus = reg.getKrStatus() != null ? reg.getKrStatus() : "ALLOWED";
                    krLimit = reg.getKrLimit();
                    remarks = reg.getRemarks();

                    if ("PROHIBITED".equalsIgnoreCase(krStatus)) {
                        limitClass = "배합금지";
                    } else if ("RESTRICTED".equalsIgnoreCase(krStatus) || krLimit != null) {
                        limitClass = krLimit != null ? "배합한도 (" + krLimit + "%)" : "배합한도 제한";
                    } else if (reg.getLimitDetails() != null && !reg.getLimitDetails().isEmpty()) {
                        limitClass = "배합한도 성분";
                    }
                }

                updateItems.add(IngredientPrecautionDto.IngredientUpdateItem.builder()
                        .inputKorName(ing.getKorName())
                        .inputEngName(ing.getEngName())
                        .inputInciName(ing.getInciName())
                        .matchedKoreanName(matchedKor)
                        .matchedInciName(matchedInci)
                        .casNumber(cas)
                        .krStatus(krStatus)
                        .krLimit(krLimit)
                        .limitClass(limitClass)
                        .remarks(remarks)
                        .build());
            }

            return IngredientPrecautionDto.EvaluateResponse.builder()
                    .totalIngredients(ingredients.size())
                    .matchedPrecautionCount(distinctItems.size())
                    .hasMandatoryWarnings(hasMandatory)
                    .precautions(distinctItems)
                    .ingredientUpdates(updateItems)
                    .build();

        } catch (Exception e) {
            log.error("[IngredientPrecautionService] Evaluation failed:", e);
            return IngredientPrecautionDto.EvaluateResponse.builder()
                    .totalIngredients(request.getIngredients().size())
                    .matchedPrecautionCount(0)
                    .hasMandatoryWarnings(false)
                    .precautions(Collections.emptyList())
                    .ingredientUpdates(Collections.emptyList())
                    .build();
        }
    }

    /**
     * 단일 룰의 비교 연산자(GT/GTE/LT/LTE/EQ/ALWAYS)와 임계치(% 또는 ppm)를 기준으로 성분 함량 조건 충족 여부를 판정합니다.
     *
     * @param operator         비교 연산자 문자열
     * @param inputPercent     입력 함량(%)
     * @param inputPpm         입력 함량(ppm)
     * @param thresholdPercent 룰 임계치(%)
     * @param thresholdPpm     룰 임계치(ppm)
     * @return 조건 충족 여부
     */
    private boolean evaluateCondition(String operator, Double inputPercent, Double inputPpm, Double thresholdPercent, Double thresholdPpm) {
        if (operator == null || "ALWAYS".equalsIgnoreCase(operator)) {
            return true;
        }

        // percent 기준 비교 우선
        if (thresholdPercent != null && inputPercent != null) {
            switch (operator.toUpperCase()) {
                case "GT":
                    return inputPercent > thresholdPercent;
                case "GTE":
                    return inputPercent >= thresholdPercent;
                case "LT":
                    return inputPercent < thresholdPercent;
                case "LTE":
                    return inputPercent <= thresholdPercent;
                case "EQ":
                    return Math.abs(inputPercent - thresholdPercent) < 0.00001;
                default:
                    return inputPercent >= thresholdPercent;
            }
        }

        // ppm 기준 비교
        if (thresholdPpm != null && inputPpm != null) {
            switch (operator.toUpperCase()) {
                case "GT":
                    return inputPpm > thresholdPpm;
                case "GTE":
                    return inputPpm >= thresholdPpm;
                case "LT":
                    return inputPpm < thresholdPpm;
                case "LTE":
                    return inputPpm <= thresholdPpm;
                case "EQ":
                    return Math.abs(inputPpm - thresholdPpm) < 0.00001;
                default:
                    return inputPpm >= thresholdPpm;
            }
        }

        // 함량 정보가 없으나 룰이 존재하는 경우 경고성으로 매칭
        return true;
    }
}
