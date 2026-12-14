package com.example.ims.service.packaging.spaceratio;

import com.example.ims.entity.PackagingSpaceRule;
import com.example.ims.repository.PackagingSpaceRuleRepository;
import com.example.ims.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 다국가 포장공간비율 법규 기준 마스터 관리 서비스.
 *
 * <p>[기능 정의]
 * 한국, EU, 중국, 미국, 일본의 포장공간비율 및 과대포장 법규 기준({@link PackagingSpaceRule})을 DB로 관리하고 동적 개정을 지원한다.</p>
 *
 * <p>[주요 역할]
 * - 전체 법규 기준 목록 및 규칙 코드({@code ruleKey}) 기반 맵 조회
 * - 법규 기준 개정({@code updateRule}) 및 변경 전/후 요약 감사 로그({@link AuditLogService}) 기록
 * - 초기 9개 국가별 기본 법규 기준 자동 시딩({@code ensureDefaultRules})</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 조회 시 기본 규칙 시딩을 포함하므로 {@code @Transactional} 적용
 * - 법규 기준 변경 시 {@code SPACE_RATIO_RULE_UPDATE} 감사 로그 필수 적재</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link PackagingSpaceRuleRepository}, {@link AuditLogService}, {@link SpaceRatioService}</p>
 */
@Service
@RequiredArgsConstructor
public class SpaceRatioRuleService {

    public static final String KR_GENERAL = "KR_GENERAL";
    public static final String KR_CLEANSING = "KR_CLEANSING";
    public static final String KR_SET_STANDARD = "KR_SET_STANDARD";
    public static final String KR_SET_PVC = "KR_SET_PVC";
    public static final String KR_PARCEL = "KR_PARCEL";
    public static final String EU_TRANSPORT = "EU_TRANSPORT";
    public static final String CN_GB23350 = "CN_GB23350";
    public static final String US_FPLA = "US_FPLA";
    public static final String JP_VOLUNTARY = "JP_VOLUNTARY";

    private final PackagingSpaceRuleRepository ruleRepository;
    private final AuditLogService auditLogService;

    /**
     * 등록된 모든 포장공간비율 법규 기준을 ID 오름차순으로 조회한다. 기본 규칙이 누락된 경우 자동 시딩한다.
     *
     * @return {@link PackagingSpaceRule} 전체 목록
     */
    @Transactional
    public List<PackagingSpaceRule> getAllRules() {
        // 1. 누락된 국가별 기본 법규 기준이 있으면 자동 시딩
        ensureDefaultRules();
        // 2. ID 오름차순으로 전체 법규 기준 반환
        return ruleRepository.findAllByOrderByIdAsc();
    }

    /**
     * 전체 법규 기준을 {@code ruleKey}를 키로 하는 순서 유지 맵으로 반환한다.
     *
     * @return 규칙 코드별 {@link PackagingSpaceRule} 맵
     */
    @Transactional
    public Map<String, PackagingSpaceRule> getRuleMap() {
        // 등록 순서를 유지하는 LinkedHashMap에 ruleKey 기준으로 적재
        List<PackagingSpaceRule> all = getAllRules();
        Map<String, PackagingSpaceRule> map = new LinkedHashMap<>();
        for (PackagingSpaceRule r : all) {
            map.put(r.getRuleKey(), r);
        }
        return map;
    }

    /**
     * 특정 포장공간비율 법규 기준을 개정하고 변경 전/후 내역을 감사 로그에 기록한다.
     *
     * @param id       개정할 법규 기준 ID
     * @param req      개정할 기준 값이 담긴 엔티티
     * @param username 개정자 계정명
     * @return 저장된 {@link PackagingSpaceRule} 엔티티
     * @throws IllegalArgumentException 대상 법규 기준을 찾을 수 없는 경우
     */
    @Transactional
    public PackagingSpaceRule updateRule(Long id, PackagingSpaceRule req, String username) {
        // 1. 대상 법규 기준 존재 여부 확인 및 개정 전 스냅샷 문자열 생성
        PackagingSpaceRule existing = ruleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("포장공간비율 법규 기준을 찾을 수 없습니다. ID: " + id));

        String beforeSummary = String.format("maxRatioPct=%s, exemptMl=%s, cushionMm=%s, voidFill=%s, maxLayers=%s, effectiveDate=%s",
                existing.getMaxRatioPct(), existing.getExemptVolumeMl(), existing.getCushionAllowanceMm(),
                existing.getCountVoidFillAsEmpty(), existing.getMaxLayers(), existing.getEffectiveDate());

        // 2. 개정 수치/법규명/시행일 반영 후 DB 저장
        if (req.getRuleName() != null && !req.getRuleName().isBlank()) existing.setRuleName(req.getRuleName().trim());
        existing.setMaxRatioPct(req.getMaxRatioPct());
        existing.setExemptVolumeMl(req.getExemptVolumeMl());
        existing.setCushionAllowanceMm(req.getCushionAllowanceMm());
        if (req.getCountVoidFillAsEmpty() != null) existing.setCountVoidFillAsEmpty(req.getCountVoidFillAsEmpty());
        existing.setMaxLayers(req.getMaxLayers());
        if (req.getLawName() != null) existing.setLawName(req.getLawName().trim());
        if (req.getEffectiveDate() != null) existing.setEffectiveDate(req.getEffectiveDate().trim());
        if (req.getNotes() != null) existing.setNotes(req.getNotes().trim());
        existing.setUpdatedBy(username);
        existing.setUpdatedAt(LocalDateTime.now());

        PackagingSpaceRule saved = ruleRepository.save(existing);

        // 3. 개정 전/후 비교 요약과 함께 감사 로그 기록
        String afterSummary = String.format("maxRatioPct=%s, exemptMl=%s, cushionMm=%s, voidFill=%s, maxLayers=%s, effectiveDate=%s",
                saved.getMaxRatioPct(), saved.getExemptVolumeMl(), saved.getCushionAllowanceMm(),
                saved.getCountVoidFillAsEmpty(), saved.getMaxLayers(), saved.getEffectiveDate());

        auditLogService.logAction(
                username,
                "SPACE_RATIO_RULE_UPDATE",
                String.format("[%s] %s 법규 기준 개정", saved.getRuleKey(), saved.getRuleName()),
                String.format("before: %s | after: %s", beforeSummary, afterSummary)
        );
        return saved;
    }

    /**
     * 한국(5종), EU, 중국, 미국, 일본 등 9개 기본 법규 기준이 DB에 존재하지 않을 경우 초기 적재한다.
     */
    @Transactional
    public void ensureDefaultRules() {
        List<PackagingSpaceRule> defaults = List.of(
                PackagingSpaceRule.builder()
                        .ruleKey(KR_GENERAL).countryCode("KR").ruleName("한국 단위 일반 화장품 (향수 제외)")
                        .maxRatioPct(10.0).exemptVolumeMl(30.0).cushionAllowanceMm(5.0).countVoidFillAsEmpty(false).maxLayers(2)
                        .lawName("제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1 / KS T 1303")
                        .effectiveDate("2024-04-30")
                        .notes("내용량 30mL/30g 이하 단위 화장품 제외, 고정·완충재 가산 여유치 5mm(2.5mm×2), 2차 이내 포장")
                        .build(),
                PackagingSpaceRule.builder()
                        .ruleKey(KR_CLEANSING).countryCode("KR").ruleName("한국 인체·두발 세정용 화장품")
                        .maxRatioPct(15.0).exemptVolumeMl(30.0).cushionAllowanceMm(5.0).countVoidFillAsEmpty(false).maxLayers(2)
                        .lawName("제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1")
                        .effectiveDate("2024-04-30")
                        .notes("샴푸·바디워시·클렌징 등 세정용 15% 이하, 내용량 30mL/30g 이하 제외")
                        .build(),
                PackagingSpaceRule.builder()
                        .ruleKey(KR_SET_STANDARD).countryCode("KR").ruleName("한국 종합제품(기획세트) 일반 완충재")
                        .maxRatioPct(25.0).exemptVolumeMl(null).cushionAllowanceMm(5.0).countVoidFillAsEmpty(false).maxLayers(2)
                        .lawName("제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1")
                        .effectiveDate("2024-04-30")
                        .notes("종합제품 25% 이하 (고정·완충재 5mm 가산)")
                        .build(),
                PackagingSpaceRule.builder()
                        .ruleKey(KR_SET_PVC).countryCode("KR").ruleName("한국 종합제품(복합합성수지/PVC 받침·완충재)")
                        .maxRatioPct(20.0).exemptVolumeMl(null).cushionAllowanceMm(5.0).countVoidFillAsEmpty(false).maxLayers(2)
                        .lawName("제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1")
                        .effectiveDate("2024-04-30")
                        .notes("복합합성수지 또는 PVC 재질 받침·완충재 사용 시 20% 이하")
                        .build(),
                PackagingSpaceRule.builder()
                        .ruleKey(KR_PARCEL).countryCode("KR").ruleName("한국 수송용 택배 포장")
                        .maxRatioPct(50.0).exemptVolumeMl(null).cushionAllowanceMm(5.0).countVoidFillAsEmpty(false).maxLayers(1)
                        .lawName("제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 (일회용 수송포장)")
                        .effectiveDate("2024-04-30")
                        .notes("일회용 수송포장 공간비율 50% 이하 (1차 이내)")
                        .build(),
                PackagingSpaceRule.builder()
                        .ruleKey(EU_TRANSPORT).countryCode("EU").ruleName("EU PPWR 집합·운송·이커머스 포장")
                        .maxRatioPct(50.0).exemptVolumeMl(null).cushionAllowanceMm(0.0).countVoidFillAsEmpty(true).maxLayers(null)
                        .lawName("Regulation (EU) 2025/40 (PPWR) Article 24")
                        .effectiveDate("2026-08-12")
                        .notes("최대 공극률 50% 이하 (에어캡·종이 등 Void fill도 빈 공간으로 산입). 판매포장은 기능상 최소한 축소 의무(이중벽·가짜 바닥 금지)")
                        .build(),
                PackagingSpaceRule.builder()
                        .ruleKey(CN_GB23350).countryCode("CN").ruleName("중국 GB 23350-2021 화장품 과대포장 제한")
                        .maxRatioPct(30.0).exemptVolumeMl(null).cushionAllowanceMm(0.0).countVoidFillAsEmpty(false).maxLayers(4)
                        .lawName("GB 23350-2021 限制商品过度包装要求 食品和化妆品")
                        .effectiveDate("2023-09-01")
                        .notes("순함량 구간별 상한(<=1:85%, 1~5:70%, 5~15:60%, 15~30:50%, 30~50:40%, >50:30%), 필요공간계수 k(액체 9.0 등), 포장층수 4층 이하")
                        .build(),
                PackagingSpaceRule.builder()
                        .ruleKey(US_FPLA).countryCode("US").ruleName("미국 FDA FPLA / 캘리포니아 Slack-fill")
                        .maxRatioPct(null).exemptVolumeMl(null).cushionAllowanceMm(0.0).countVoidFillAsEmpty(false).maxLayers(null)
                        .lawName("FDA FDCA §362(d) / FPLA / California B&P §12606")
                        .effectiveDate("2024-01-01")
                        .notes("고정 % 상한 대신 비기능적 빈 공간(Non-functional Slack-fill) 오도 금지 정성 평가")
                        .build(),
                PackagingSpaceRule.builder()
                        .ruleKey(JP_VOLUNTARY).countryCode("JP").ruleName("일본 화장품 적정포장규칙 (업계 자율)")
                        .maxRatioPct(null).exemptVolumeMl(30.0).cushionAllowanceMm(5.0).countVoidFillAsEmpty(false).maxLayers(null)
                        .lawName("일본화장품공업회 적정포장규칙")
                        .effectiveDate("2024-01-01")
                        .notes("고정 % 상한 대신 과도한 여백·이중포장 지양 (30mL/30g 이하 및 향수/메이크업류 면제)")
                        .build()
        );

        for (PackagingSpaceRule d : defaults) {
            if (ruleRepository.findByRuleKey(d.getRuleKey()).isEmpty()) {
                ruleRepository.save(d);
            }
        }
    }
}
