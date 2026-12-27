package com.example.ims.service;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.ims.dto.PackagingSpecFullDto;
import com.example.ims.dto.ProductBomSummaryDto;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Objects;
import java.util.Comparator;
import java.util.stream.Collectors;

/**
 * 포장사양서 핵심 비즈니스 로직 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * 제품별 포장사양서(인박스, 아웃박스, 팔레트, 라벨/마킹, BOM 구성품, 포장방법 이미지 등)의 생성, 조회, 수정, 마스터 복사 및 유통채널 규칙 동기화를 처리합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>포장사양서 신규 생성 및 기본 공정 템플릿/유통채널 규칙 자동 적용</li>
 *   <li>마스터 상품 포장사양서 복사 및 품목코드 기반 포장방법 이미지 복제</li>
 *   <li>전체 사양서 저장({@link #saveFullSpec}) 시 수치 보정, 낙관적 락 검증, 개정 이력/구성품/이미지 갱신</li>
 *   <li>기획세트 구성품 BOM 취합 및 EU PPWR/규제 대응용 제품별 포장재 BOM 통합 조회</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)}, 변경 메서드는 {@code @Transactional}을 적용합니다.</li>
 *   <li>{@code saveFullSpec} 실행 시 {@code optLockVersion}을 비교하여 동시 편집 충돌(409)을 방어하며, {@code spec_excel}/{@code spec_pdf} 캐시를 무효화합니다.</li>
 *   <li>개정 이력/구성품 저장 시 {@code deleteBySpecId} 후 {@code flush()} 및 ID 초기화를 통해 detached 엔티티 자가 충돌을 차단합니다.</li>
 *   <li>BOM 통합 조회 시 {@code findBySpecIdIn} 배치 조회를 사용하여 N+1 쿼리를 방지합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link PackagingSpecificationRepository}, {@link ProductRepository}, {@link MasterDataService},
 * {@link SalesChannelService}, {@link AuditLogService}
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PackagingSpecService {

    private final PackagingSpecificationRepository specRepository;
    private final ProductRepository productRepository;
    private final MasterDataService masterDataService;
    private final PackagingSpecBomItemRepository bomItemRepository;
    private final PackagingSpecRevisionRepository revisionRepository;
    private final PackagingSpecComponentRepository componentRepository;
    private final MasterPackagingMaterialRepository masterMaterialRepository;
    private final PackagingMethodImageRepository methodImageRepository;
    private final AuditLogService auditLogService;
    private final com.example.ims.repository.ChannelSpecialNoteRepository specialNoteRepository;
    private final com.example.ims.repository.SalesChannelRepository salesChannelRepository;
    private final SalesChannelService salesChannelService;

    /**
     * KPP 또는 아주팔레트 규격 여부를 판별합니다.
     *
     * @param palletStr 팔레트 규격/유형 문자열
     * @return KPP 또는 아주팔레트 해당 여부
     */
    private boolean isKppOrAjuPallet(String palletStr) {
        if (palletStr == null || palletStr.isBlank()) return false;
        String clean = palletStr.toLowerCase().replaceAll("[\\s_\\-]", "");
        return clean.contains("kpp") || clean.contains("아주") || clean.contains("aju") || clean.contains("한국파렛") || clean.contains("한국팔렛");
    }

    /**
     * 특정 제품 ID에 속한 포장사양서 목록을 조회합니다.
     *
     * @param productId 제품 ID
     * @return 포장사양서 엔티티 목록
     */
    @Transactional(readOnly = true)
    public List<PackagingSpecification> getSpecsByProductId(Long productId) {
        return specRepository.findByProductId(productId);
    }

    /**
     * 제품 정보를 기반으로 신규 포장사양서를 생성하고 기본 템플릿 및 유통채널 규칙을 적용합니다.
     *
     * @param productId 대상 제품 ID
     * @param username  생성자 사용자명
     * @return 저장된 포장사양서 엔티티
     * @throws RuntimeException 제품을 찾을 수 없는 경우
     */
    @Transactional
    public PackagingSpecification createSpec(Long productId, String username) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        PackagingSpecification spec = PackagingSpecification.builder()
                .product(product)
                .barcode(product.getProductBarcode())
                .version(getNextVersion(productId))
                .applyChannelSticker(shouldApplySticker(product))
                .lastModifiedBy(username)
                .build();

        // 기본 포장공정 템플릿 적용
        masterDataService.getTemplateByType(product.getProductType())
                .ifPresent(template -> {
                    String summary = template.getSteps().stream()
                            .map(step -> String.format("Step %d: %s", step.getStepNumber(), step.getInstruction()))
                            .collect(Collectors.joining("\n"));
                    spec.setPackagingMethodText(summary);
                });

        // 채널별 규칙 적용 및 디폴트 팔레트 산출
        spec.setPalletType(calculateDefaultPalette(product));
        
        // 채널 공통 규칙 적용
        if (product.getChannels() != null) {
            boolean hasNonGeneral = product.getChannels().stream()
                    .anyMatch(ch -> !"일반(GENERAL)".equals(ch.getName()));
            
            if (product.getChannels().size() > 1 && hasNonGeneral) {
                long nonGeneralCount = product.getChannels().stream()
                        .filter(ch -> !"일반(GENERAL)".equals(ch.getName()))
                        .count();
                if (nonGeneralCount > 1) {
                    spec.setRemarks("[SYSTEM] 복수 채널 감지: 담당자 확인 필요");
                }
            }
            
            for (SalesChannel channel : product.getChannels()) {
                applyChannelRulesToSpec(spec, channel);
            }
        }

        PackagingSpecification savedSpec = specRepository.save(spec);

        try {
            auditLogService.logAction(
                    username != null ? username : "SYSTEM",
                    "CREATE_PACKAGING_SPEC",
                    "PACKAGING_SPEC",
                    String.format("포장사양서 신규 생성 [ID: %d, 품목: %s, 버전: %s]", savedSpec.getId(), product.getProductName(), savedSpec.getVersion())
            );
        } catch (Exception e) {
            log.error("Audit log failed for createSpec", e);
        }

        return savedSpec;
    }

    /**
     * 마스터 상품의 포장사양서, 포장방법 이미지 및 BOM 항목을 대상 상품으로 복사합니다.
     * 채널 종속 필드(팔레트 유형, 스티커 부착 여부 등)는 대상 상품 기준으로 재계산합니다.
     *
     * @param productId       대상 제품 ID
     * @param masterProductId 원본 마스터 제품 ID
     * @param username        작업자 사용자명
     * @return 새로 생성 및 저장된 포장사양서 엔티티
     * @throws RuntimeException 마스터 사양서 또는 대상 제품을 찾을 수 없는 경우
     */
    @Transactional
    public PackagingSpecification copyFromMaster(Long productId, Long masterProductId, String username) {
        PackagingSpecification masterSpec = specRepository.findByProductId(masterProductId).stream()
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Master specification not found"));

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        PackagingSpecification newSpec = PackagingSpecification.builder()
                .product(product)
                .version(getNextVersion(productId))
                .packagingMethodText(masterSpec.getPackagingMethodText())
                .packagingMethodImage(masterSpec.getPackagingMethodImage())
                .inboxSpec(masterSpec.getInboxSpec())
                .zipperBagSpec(masterSpec.getZipperBagSpec())
                .outboxSpec(masterSpec.getOutboxSpec())
                .palletStackingSpec(masterSpec.getPalletStackingSpec())
                .inboxViewConfig(masterSpec.getInboxViewConfig())
                .outboxViewConfig(masterSpec.getOutboxViewConfig())
                .palletViewConfig(masterSpec.getPalletViewConfig())
                .lastModifiedBy(username)
                .build();

        // [복사 규칙 개선] 채널 종속 필드들은 복사하지 않고 신규 상품 기준 재계산
        newSpec.setPalletType(calculateDefaultPalette(product));
        newSpec.setApplyChannelSticker(shouldApplySticker(product));
        
        // 채널 공통 규칙 반영
        if (product.getChannels() != null) {
            boolean hasNonGeneral = product.getChannels().stream()
                    .anyMatch(ch -> !"일반(GENERAL)".equals(ch.getName()));
            
            if (product.getChannels().size() > 1 && hasNonGeneral) {
                long nonGeneralCount = product.getChannels().stream()
                        .filter(ch -> !"일반(GENERAL)".equals(ch.getName()))
                        .count();
                if (nonGeneralCount > 1) {
                    newSpec.setRemarks("[SYSTEM] 복수 채널 감지: 담당자 확인 필요");
                }
            }
            
            for (SalesChannel channel : product.getChannels()) {
                applyChannelRulesToSpec(newSpec, channel);
            }
        }

        PackagingSpecification saved = specRepository.save(newSpec);

        // [추가] 포장 이미지 및 주석 정보 전체 복제 (새로운 별개 row로 복제)
        List<com.example.ims.entity.PackagingMethodImage> masterImages = methodImageRepository.findActiveBySpecId(masterSpec.getId());
        if (masterImages != null) {
            List<com.example.ims.entity.PackagingMethodImage> newImages = masterImages.stream()
                    .map(img -> com.example.ims.entity.PackagingMethodImage.builder()
                            .packagingSpecId(saved.getId())
                            .imageUrl(img.getImageUrl())
                            .displayOrder(img.getDisplayOrder())
                            .layoutWidthPx(img.getLayoutWidthPx())
                            .layoutHeightPx(img.getLayoutHeightPx())
                            .annotationsJson(img.getAnnotationsJson())
                            .captionText(img.getCaptionText())
                            .thumbnailUrl(img.getThumbnailUrl())
                            .build())
                    .collect(Collectors.toList());
            methodImageRepository.saveAll(newImages);
        }

        // BOM 항목 복사
        if (masterSpec.getBomItems() != null) {
            List<PackagingSpecBomItem> newBomItems = masterSpec.getBomItems().stream()
                    .map(item -> PackagingSpecBomItem.builder()
                            .packagingSpec(saved)
                            .masterMaterial(item.getMasterMaterial())
                            .specification(item.getSpecification())
                            .usageCount(item.getUsageCount())
                            .sortOrder(item.getSortOrder())
                            .build())
                    .collect(Collectors.toList());
            bomItemRepository.saveAll(newBomItems);
        }

        return saved;
    }

    /**
     * 포장사양서 엔티티 및 하위 BOM 항목을 저장합니다.
     *
     * @param spec 저장할 포장사양서 엔티티
     * @return 저장된 포장사양서 엔티티
     */
    @Transactional
    public PackagingSpecification saveSpec(PackagingSpecification spec) {
        if (spec.getBomItems() != null) {
            spec.getBomItems().forEach(item -> item.setPackagingSpec(spec));
        }
        return specRepository.save(spec);
    }

    /**
     * 특정 유통채널에 연결된 모든 제품의 포장사양서에 채널 공통 규칙을 일괄 동기화합니다.
     *
     * @param channel 동기화할 유통채널 엔티티
     */
    @Transactional
    public void syncRulesForChannel(SalesChannel channel) {
        log.info("Starting rule synchronization for channel: {}", channel.getName());
        
        List<Product> products = productRepository.findByChannel(channel);

        for (Product product : products) {
            List<PackagingSpecification> specs = specRepository.findByProductId(product.getId());
            for (PackagingSpecification spec : specs) {
                applyChannelRulesToSpec(spec, channel);
                spec.setRevisionNotes(spec.getRevisionNotes() != null ? spec.getRevisionNotes() + "\n[SYSTEM] " + channel.getName() + " 채널 공통 규칙 적용됨." : "[SYSTEM] " + channel.getName() + " 채널 공통 규칙 적용됨.");
                specRepository.save(spec);
            }
        }
        log.info("Rule synchronization completed for {} products in channel {}.", products.size(), channel.getName());
    }

    /**
     * 유통채널의 팔레트/스티커/적재높이/표기법 및 특이사항 규칙을 포장사양서에 반영합니다.
     *
     * @param spec    대상 포장사양서
     * @param channel 적용할 유통채널
     */
    private void applyChannelRulesToSpec(PackagingSpecification spec, SalesChannel channel) {
        if (channel == null) return;
        boolean isSet = spec.getProduct() != null && spec.getProduct().isPlanningSet();

        if (channel.getPalletType() != null && !channel.getPalletType().isEmpty()) {
            spec.setPalletTypeStr(channel.getPalletType());
        }
        if (channel.getPalletSpec() != null && !channel.getPalletSpec().isEmpty()) {
            spec.setPalletSize(channel.getPalletSpec());
        }
        if (channel.getChannelStickerRequired() != null) {
            spec.setApplyChannelSticker(channel.getChannelStickerRequired());
        }
        if (isSet && channel.getSetPalletHeightLimit() != null && !channel.getSetPalletHeightLimit().isEmpty()) {
            spec.setPalletHeightLimit(channel.getSetPalletHeightLimit());
        } else if (channel.getMaxStackHeightMm() != null) {
            spec.setPalletHeightLimit(channel.getMaxStackHeightMm() + "mm 이하");
        }
        if (channel.getExpDateFormat() != null && !channel.getExpDateFormat().isEmpty()) {
            spec.setLotAndExpiryFormat("EXP " + channel.getExpDateFormat());
        }

        String pType = channel.getPalletType();
        boolean isKppAju = isKppOrAjuPallet(pType);
        boolean requiresCornerPost = (channel.getPadAndFrameRequired() != null && channel.getPadAndFrameRequired())
                || (pType != null && !pType.isBlank() && !isKppAju);

        if (requiresCornerPost) {
            spec.setCornerPostUseYn("O");
        }

        // [특이사항 자동 생성 예외 처리]
        if (spec.getId() == null && (spec.getRemarks() == null || spec.getRemarks().trim().isEmpty())) {
            StringBuilder remarksBuilder = new StringBuilder();
            if (channel.getPadAndFrameRequired() != null && channel.getPadAndFrameRequired()) {
                remarksBuilder.append("[적재사항] 패드 및 각대 부착 필수 채널");
            } else if (pType != null && !pType.isBlank() && !isKppAju) {
                remarksBuilder.append("[적재사항] 모서리 각대 사용 필수 (KPP, 아주팔레트 외 규격 팔레트 적용)");
            }
            if (channel.getSpecialNotes() != null && !channel.getSpecialNotes().trim().isEmpty()) {
                if (remarksBuilder.length() > 0) remarksBuilder.append("\n");
                remarksBuilder.append("• ").append(channel.getSpecialNotes().trim());
            }

            if (spec.getProduct() != null && spec.getProduct().getChannels() != null) {
                for (SalesChannel ch : spec.getProduct().getChannels()) {
                    var notes = specialNoteRepository.findByChannelId(ch.getId());
                    notes.stream()
                            .filter(n -> n.getCategory() != null && Boolean.TRUE.equals(n.getCategory().getIsActive()))
                            .filter(n -> n.getNoteContent() != null && !n.getNoteContent().trim().isEmpty())
                            .sorted(Comparator.comparingInt(n -> n.getCategory().getDisplayOrder()))
                            .forEach(n -> {
                                if (remarksBuilder.length() > 0) remarksBuilder.append("\n");
                                remarksBuilder.append(String.format("[%s] %s", n.getCategory().getCategoryLabel(), n.getNoteContent().trim()));
                            });
                }
            }

            if (remarksBuilder.length() > 0) {
                spec.setRemarks(remarksBuilder.toString());
            }
        }

        spec.setPalletType(calculateDefaultPalette(spec.getProduct()));
    }

    private Integer getNextVersion(Long productId) {
        return specRepository.findByProductId(productId).size() + 1;
    }

    private PaletteType calculateDefaultPalette(Product product) {
        if (product == null || product.getChannels() == null || product.getChannels().isEmpty()) {
            return PaletteType.DISPOSABLE_EXPORT;
        }

        for (SalesChannel channel : product.getChannels()) {
            String specVal = channel.getPalletSpec() != null ? channel.getPalletSpec() : channel.getPalletType();
            if (specVal != null) {
                if (specVal.contains("아주팔레트") || specVal.contains("1,100") || specVal.contains("1100")) {
                    return PaletteType.AJU;
                }
                if (specVal.contains("목재") || specVal.contains("GMA") || specVal.contains("1219")) {
                    return PaletteType.WOODEN_FUMIGATED;
                }
            }
        }
        
        return PaletteType.DISPOSABLE_EXPORT;
    }

    private boolean shouldApplySticker(Product product) {
        if (product == null || product.getChannels() == null) return false;
        
        for (SalesChannel channel : product.getChannels()) {
            if (Boolean.TRUE.equals(channel.getChannelStickerRequired())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 포장사양서 전체 정보(기본 사양, 개정 이력, 구성품, 포장방법 이미지)를 저장/업데이트합니다.
     * 낙관적 락 검증 후 엔티티를 갱신하며, Excel/PDF 내보내기 캐시를 전체 무효화합니다.
     *
     * @param dto      저장할 전체 포장사양서 DTO
     * @param username 수정자 사용자명
     * @return 저장된 전체 포장사양서 DTO
     * @throws RuntimeException 상품 정보가 없거나 조회되지 않는 경우
     * @throws org.springframework.orm.ObjectOptimisticLockingFailureException 동시 편집 버전 충돌 시
     */
    @Transactional
    @org.springframework.cache.annotation.Caching(evict = {
        @org.springframework.cache.annotation.CacheEvict(value = "spec_excel", allEntries = true),
        @org.springframework.cache.annotation.CacheEvict(value = "spec_pdf", allEntries = true)
    })
    public PackagingSpecFullDto saveFullSpec(PackagingSpecFullDto dto, String username) {
        PackagingSpecification spec = dto.getSpec();
        Product managedProduct = null;
        if (spec.getProduct() != null && spec.getProduct().getId() != null) {
            managedProduct = productRepository.findById(spec.getProduct().getId())
                    .orElseThrow(() -> new RuntimeException("상품 정보를 찾을 수 없습니다. (ID: " + spec.getProduct().getId() + ")"));
            spec.setProduct(managedProduct);
        } else {
            throw new RuntimeException("사양서 저장을 위한 상품 ID가 전달되지 않았습니다.");
        }

        // [자동 동기화] palletTypeStr 입력값을 기반으로 ENUM palletType 자동 매핑
        if (spec.getPalletTypeStr() != null) {
            String pStr = spec.getPalletTypeStr().toUpperCase();
            if (pStr.contains("아주") || pStr.contains("AJU")) {
                spec.setPalletType(PaletteType.AJU);
            } else if (pStr.contains("일회용") || pStr.contains("DISPOSABLE") || pStr.contains("검은색")) {
                spec.setPalletType(PaletteType.DISPOSABLE_EXPORT);
            } else if (pStr.contains("목재") || pStr.contains("WOOD")) {
                spec.setPalletType(PaletteType.WOODEN_FUMIGATED);
            }
        }
        
        // [검증 로직] 각 채널별 포장 사양 규칙 동적 검사 (선택된 채널이 있으면 선택 채널 대상, 없으면 제품 연동 채널 전체)
        List<SalesChannel> channelsToValidate = new java.util.ArrayList<>();
        if (dto.getSelectedChannels() != null && !dto.getSelectedChannels().isEmpty()) {
            List<SalesChannel> activeChannels = salesChannelService.getActiveChannels();
            java.util.Map<Long, SalesChannel> idMap = new java.util.HashMap<>();
            java.util.Map<String, SalesChannel> nameMap = new java.util.HashMap<>();
            if (activeChannels != null) {
                for (SalesChannel sc : activeChannels) {
                    if (sc.getId() != null) idMap.put(sc.getId(), sc);
                    if (sc.getName() != null && !sc.getName().trim().isEmpty()) nameMap.put(sc.getName().trim(), sc);
                }
            }
            for (SalesChannel ch : dto.getSelectedChannels()) {
                SalesChannel matched = null;
                if (ch.getId() != null) matched = idMap.get(ch.getId());
                if (matched == null && ch.getName() != null) matched = nameMap.get(ch.getName().trim());
                if (matched != null && !channelsToValidate.contains(matched)) {
                    channelsToValidate.add(matched);
                }
            }
        }
        if (channelsToValidate.isEmpty() && spec.getProduct() != null && spec.getProduct().getChannels() != null) {
            channelsToValidate.addAll(spec.getProduct().getChannels());
        }

        if (!channelsToValidate.isEmpty()) {
            for (SalesChannel channel : channelsToValidate) {
                // 1. 팔레트 종류 일치 검사 및 자동 보정
                if (channel.getPalletType() != null && !channel.getPalletType().trim().isEmpty()) {
                    String reqPalette = channel.getPalletType();
                    PaletteType selectedPalette = spec.getPalletType();
                    boolean isMatch = false;
                    
                    if (selectedPalette != null) {
                        if (reqPalette.contains("아주") && selectedPalette == PaletteType.AJU) {
                            isMatch = true;
                        } else if ((reqPalette.contains("일회용") || reqPalette.contains("검은색")) && selectedPalette == PaletteType.DISPOSABLE_EXPORT) {
                            isMatch = true;
                        } else if (reqPalette.contains("목재") && selectedPalette == PaletteType.WOODEN_FUMIGATED) {
                            isMatch = true;
                        }
                    }
                    
                    if (!isMatch && spec.getPalletTypeStr() != null) {
                        String userP = spec.getPalletTypeStr();
                        if (reqPalette.contains("아주") && (userP.contains("아주") || userP.contains("AJU"))) isMatch = true;
                        else if ((reqPalette.contains("일회용") || reqPalette.contains("검은색")) && (userP.contains("일회용") || userP.contains("DISPOSABLE") || userP.contains("검은색"))) isMatch = true;
                        else if (reqPalette.contains("목재") && (userP.contains("목재") || userP.contains("WOOD"))) isMatch = true;
                    }
                    
                    if (!isMatch) {
                        log.warn("Pallet type mismatch with channel requirement. Channel requires: {}, Selected: {}", reqPalette, selectedPalette);
                    }
                }
                
                // 2. 적재 높이 제한 준수 검사
                if (channel.getMaxStackHeightMm() != null && channel.getMaxStackHeightMm() > 0) {
                    int maxHeight = channel.getMaxStackHeightMm();
                    Integer effHeight = null;
                    if (spec.getOnePalletHeight() != null && spec.getOnePalletHeight() > 0) {
                        effHeight = spec.getOnePalletHeight().intValue();
                    } else if (spec.getPalletHeightLimit() != null && !spec.getPalletHeightLimit().trim().isEmpty()) {
                        try {
                            String numOnly = spec.getPalletHeightLimit().replaceAll("[^0-9]", "");
                            if (!numOnly.isEmpty()) effHeight = Integer.parseInt(numOnly);
                        } catch (Exception ignored) {}
                    }
                    
                    if (effHeight != null && effHeight > maxHeight) {
                        log.warn("Pallet stack height exceeds channel limit! Limit: {}mm, Configured: {}mm", maxHeight, effHeight);
                    }
                }
                
                // 3. 인박스/아웃박스 현품표 필수 기재/착인 기준 검사
                if (channel.getInboxLabelMarkingRule() != null && !channel.getInboxLabelMarkingRule().trim().isEmpty()) {
                    if (spec.getInboxLabelMarkingRule() == null || spec.getInboxLabelMarkingRule().trim().isEmpty()) {
                        spec.setInboxLabelMarkingRule(channel.getInboxLabelMarkingRule());
                    }
                }
                if (channel.getOutboxLabelMarkingRule() != null && !channel.getOutboxLabelMarkingRule().trim().isEmpty()) {
                    if (spec.getOutboxLabelMarkingRule() == null || spec.getOutboxLabelMarkingRule().trim().isEmpty()) {
                        spec.setOutboxLabelMarkingRule(channel.getOutboxLabelMarkingRule());
                    }
                }
                if (channel.getPalletLabelMarkingRule() != null && !channel.getPalletLabelMarkingRule().trim().isEmpty()) {
                    if (spec.getPalletLabelMarkingRule() == null || spec.getPalletLabelMarkingRule().trim().isEmpty()) {
                        spec.setPalletLabelMarkingRule(channel.getPalletLabelMarkingRule());
                    }
                }
            }
        }

        spec.setLastModifiedBy(username);
        
        // 마스터 바코드 자동 동기화 (SSOT 보장)
        if ((spec.getBarcode() == null || spec.getBarcode().isBlank()) && managedProduct.getProductBarcode() != null) {
            spec.setBarcode(managedProduct.getProductBarcode());
        }

        // 수치 및 필드 타입 안전 보정 (1 팔레트 중량 자동 산출: 아웃박스 중량 × 팔레트 적재 박스 수)
        double boxWeight = spec.getOneOutboxWeight() != null ? spec.getOneOutboxWeight() : 0.0;
        if (boxWeight == 0.0 && spec.getProduct() != null && spec.getProduct().getOutboxInfo() != null && spec.getProduct().getOutboxInfo().getOutboxWeight() != null) {
            boxWeight = spec.getProduct().getOutboxInfo().getOutboxWeight();
        }

        int totBoxes = spec.getPalletTotalOutboxQty() != null ? spec.getPalletTotalOutboxQty() : 0;
        if (totBoxes == 0 && spec.getPalletTierQty() != null && spec.getPalletTierCount() != null) {
            totBoxes = spec.getPalletTierQty() * spec.getPalletTierCount();
        }
        if (totBoxes == 0 && spec.getProduct() != null && spec.getProduct().getPalletInfo() != null && spec.getProduct().getPalletInfo().getPalletQuantity() != null) {
            totBoxes = spec.getProduct().getPalletInfo().getPalletQuantity();
        }

        if (boxWeight > 0.0 && totBoxes > 0) {
            double calcWeight = Math.round(boxWeight * totBoxes * 10.0) / 10.0;
            spec.setOnePalletWeight(calcWeight);
        }

        if (spec.getPalletHeightLimit() == null && spec.getOnePalletHeight() != null) {
            spec.setPalletHeightLimit(String.valueOf(spec.getOnePalletHeight().intValue()));
        } else if (spec.getPalletHeightLimit() != null) {
            String cleanLimit = String.valueOf(spec.getPalletHeightLimit()).replaceAll("[^0-9]", "");
            if (!cleanLimit.isEmpty()) {
                spec.setPalletHeightLimit(cleanLimit);
            }
        }

        // 버전 계산 및 개정 노트 세팅
        List<PackagingSpecification> existingSpecs = specRepository.findByProductId(spec.getProduct().getId());
        PackagingSpecification latestSpec = null;
        int maxVersion = 0;
        for (PackagingSpecification existing : existingSpecs) {
            if (existing.getVersion() != null && existing.getVersion() > maxVersion) {
                if (spec.getId() == null || !existing.getId().equals(spec.getId())) {
                    maxVersion = existing.getVersion();
                    latestSpec = existing;
                }
            }
        }
        
        if (spec.getVersion() == null) {
            spec.setVersion(maxVersion + 1);
        }
        
        if (latestSpec == null && spec.getId() == null) {
            spec.setRevisionNotes("최초 등록");
        } else if (spec.getRevisionNotes() == null || spec.getRevisionNotes().isEmpty()) {
            spec.setRevisionNotes("포장사양 업데이트");
        }
        
        PackagingSpecification targetSpec = spec;
        PackagingSpecification existingToUpdate = null;
        if (spec.getId() != null) {
            existingToUpdate = specRepository.findById(spec.getId()).orElse(null);
        } else if (!existingSpecs.isEmpty()) {
            existingToUpdate = existingSpecs.stream()
                    .max(Comparator.comparingInt(s -> s.getVersion() != null ? s.getVersion() : 0))
                    .orElse(existingSpecs.get(0));
        }

        if (existingToUpdate != null) {
            // [동시 편집 방어] 낙관적 락(@Version) 정합성 검증: 클라이언트의 optLockVersion과 DB 최신 버전 비교
            if (spec.getOptLockVersion() != null && existingToUpdate.getOptLockVersion() != null
                    && !spec.getOptLockVersion().equals(existingToUpdate.getOptLockVersion())) {
                throw new org.springframework.orm.ObjectOptimisticLockingFailureException(
                        PackagingSpecification.class, existingToUpdate.getId());
            }

            // Update managed entity fields
            existingToUpdate.setBarcode(spec.getBarcode());
            existingToUpdate.setLabNumber(spec.getLabNumber());
            existingToUpdate.setPlannerName(spec.getPlannerName());
            existingToUpdate.setDesignerName(spec.getDesignerName());
            existingToUpdate.setQcName(spec.getQcName());
            existingToUpdate.setManagementType(spec.getManagementType());
            existingToUpdate.setBarcodeManager(spec.getBarcodeManager());
            existingToUpdate.setApprovalChainJson(spec.getApprovalChainJson());
            
            existingToUpdate.setMarkingMethod(spec.getMarkingMethod());
            existingToUpdate.setMarkingStandard(spec.getMarkingStandard());
            existingToUpdate.setContainerMarkingType(spec.getContainerMarkingType());
            existingToUpdate.setContainerMarkingStandard(spec.getContainerMarkingStandard());
            existingToUpdate.setUnitBoxMarkingType(spec.getUnitBoxMarkingType());
            existingToUpdate.setUnitBoxMarkingStandard(spec.getUnitBoxMarkingStandard());
            existingToUpdate.setOutboxLayoutImage(spec.getOutboxLayoutImage());
            existingToUpdate.setPackagingMethodText(spec.getPackagingMethodText());
            existingToUpdate.setMarkingLocationImage(spec.getMarkingLocationImage());
            
            existingToUpdate.setInboxType(spec.getInboxType());
            existingToUpdate.setInboxQty(spec.getInboxQty());
            existingToUpdate.setInboxSize(spec.getInboxSize());
            existingToUpdate.setInboxTapeBanding(spec.getInboxTapeBanding());
            existingToUpdate.setInboxInterlayerSheet(spec.getInboxInterlayerSheet());
            existingToUpdate.setInboxMaterial(spec.getInboxMaterial());
            existingToUpdate.setInboxRemarks(spec.getInboxRemarks());
            existingToUpdate.setInboxUseYn(spec.getInboxUseYn());
            existingToUpdate.setInboxCategory(spec.getInboxCategory());
            
            existingToUpdate.setOutboxType(spec.getOutboxType());
            existingToUpdate.setOutboxQty(spec.getOutboxQty());
            existingToUpdate.setOutboxSize(spec.getOutboxSize());
            existingToUpdate.setOutboxTapeBanding(spec.getOutboxTapeBanding());
            existingToUpdate.setOutboxInterlayerSheet(spec.getOutboxInterlayerSheet());
            existingToUpdate.setOutboxMaterial(spec.getOutboxMaterial());
            existingToUpdate.setOutboxRemarks(spec.getOutboxRemarks());
            existingToUpdate.setOutboxBarcodeStickerStandard(spec.getOutboxBarcodeStickerStandard());
            existingToUpdate.setOutboxChannelStickerStandard(spec.getOutboxChannelStickerStandard());
            existingToUpdate.setOutboxCushioningStandard(spec.getOutboxCushioningStandard());
            existingToUpdate.setPopRequiredStandard(spec.getPopRequiredStandard());

            existingToUpdate.setContainerMarkingDisplay(spec.getContainerMarkingDisplay());
            existingToUpdate.setContainerMarkingLocation(spec.getContainerMarkingLocation());
            existingToUpdate.setContainerMarkingText(spec.getContainerMarkingText());
            existingToUpdate.setContainerMarkingLotFormat(spec.getContainerMarkingLotFormat());
            existingToUpdate.setContainerMarkingExpiryFormat(spec.getContainerMarkingExpiryFormat());

            existingToUpdate.setUnitBoxMarkingDisplay(spec.getUnitBoxMarkingDisplay());
            existingToUpdate.setUnitBoxMarkingLocation(spec.getUnitBoxMarkingLocation());
            existingToUpdate.setUnitBoxMarkingText(spec.getUnitBoxMarkingText());
            existingToUpdate.setUnitBoxMarkingLotFormat(spec.getUnitBoxMarkingLotFormat());
            existingToUpdate.setUnitBoxMarkingExpiryFormat(spec.getUnitBoxMarkingExpiryFormat());

            existingToUpdate.setInboxPackagingType(spec.getInboxPackagingType());
            existingToUpdate.setInboxTapeMethod(spec.getInboxTapeMethod());
            existingToUpdate.setInboxDateFormat(spec.getInboxDateFormat());
            existingToUpdate.setInboxLabelMarkingRule(spec.getInboxLabelMarkingRule());

            existingToUpdate.setOutboxTotalQty(spec.getOutboxTotalQty());
            existingToUpdate.setOutboxInboxQty(spec.getOutboxInboxQty());
            existingToUpdate.setOutboxDateFormat(spec.getOutboxDateFormat());
            existingToUpdate.setOutboxLabelMarkingRule(spec.getOutboxLabelMarkingRule());
            
            existingToUpdate.setPalletSpec(spec.getPalletSpec());
            existingToUpdate.setPalletTotalProductQty(spec.getPalletTotalProductQty());
            existingToUpdate.setPalletDateFormat(spec.getPalletDateFormat());
            existingToUpdate.setPalletLabelMarkingRule(spec.getPalletLabelMarkingRule());
            
            existingToUpdate.setPalletTypeStr(spec.getPalletTypeStr());
            existingToUpdate.setPalletStackingMethod(spec.getPalletStackingMethod());
            existingToUpdate.setPalletSize(spec.getPalletSize());
            existingToUpdate.setPalletHeightLimit(spec.getPalletHeightLimit());
            existingToUpdate.setPalletPrecautions(spec.getPalletPrecautions());
            existingToUpdate.setPalletTierQty(spec.getPalletTierQty());
            existingToUpdate.setPalletTierCount(spec.getPalletTierCount());
            existingToUpdate.setPalletTotalOutboxQty(spec.getPalletTotalOutboxQty());
            existingToUpdate.setPalletTotalQuantity(spec.getPalletTotalQuantity());
            
            existingToUpdate.setOneOutboxWeight(spec.getOneOutboxWeight());
            existingToUpdate.setOnePalletWeight(spec.getOnePalletWeight());
            existingToUpdate.setOnePalletHeight(spec.getOnePalletHeight());
            existingToUpdate.setRemarks(spec.getRemarks());

            // [규정] KPP, 아주팔레트 외 팔레트 사용 시 모서리 각대 사용 자동 반영
            String effPalletForSave = existingToUpdate.getPalletTypeStr() != null ? existingToUpdate.getPalletTypeStr() : spec.getPalletTypeStr();
            if (effPalletForSave != null && !effPalletForSave.isBlank() && !isKppOrAjuPallet(effPalletForSave)) {
                existingToUpdate.setCornerPostUseYn("O");
                String curPrec = existingToUpdate.getPalletPrecautions();
                if (curPrec == null || (!curPrec.contains("모서리 각대") && !curPrec.contains("각대"))) {
                    existingToUpdate.setPalletPrecautions(curPrec == null || curPrec.isBlank() ? "모서리 각대 사용" : (curPrec + " / 모서리 각대 사용"));
                }
            }
            
            existingToUpdate.setPalletType(spec.getPalletType());
            existingToUpdate.setInboxPackingPattern(spec.getInboxPackingPattern());
            existingToUpdate.setOutboxPackingPattern(spec.getOutboxPackingPattern());
            existingToUpdate.setPalletStackingPattern(spec.getPalletStackingPattern());
            existingToUpdate.setPopUseYn(spec.getPopUseYn());
            existingToUpdate.setPopHeight(spec.getPopHeight());
            existingToUpdate.setAirCapUseYn(spec.getAirCapUseYn());
            existingToUpdate.setCornerPostUseYn(spec.getCornerPostUseYn());
            existingToUpdate.setInboxPackingCols(spec.getInboxPackingCols());
            existingToUpdate.setInboxPackingRows(spec.getInboxPackingRows());
            existingToUpdate.setInboxPackingLayers(spec.getInboxPackingLayers());
            existingToUpdate.setOutboxPackingCols(spec.getOutboxPackingCols());
            existingToUpdate.setOutboxPackingRows(spec.getOutboxPackingRows());
            existingToUpdate.setOutboxPackingLayers(spec.getOutboxPackingLayers());

            existingToUpdate.setInboxViewConfig(spec.getInboxViewConfig());
            existingToUpdate.setOutboxViewConfig(spec.getOutboxViewConfig());
            existingToUpdate.setPalletViewConfig(spec.getPalletViewConfig());
            existingToUpdate.setPalletWrappedViewConfig(spec.getPalletWrappedViewConfig());

            // 3D 도면 캡처/확정 이미지 필드 보존 및 반영
            if (spec.getInboxLayoutImage() != null) existingToUpdate.setInboxLayoutImage(spec.getInboxLayoutImage());
            if (spec.getOutboxLayoutImageFile() != null) existingToUpdate.setOutboxLayoutImageFile(spec.getOutboxLayoutImageFile());
            if (spec.getPalletLayoutImage() != null) existingToUpdate.setPalletLayoutImage(spec.getPalletLayoutImage());
            if (spec.getPalletWrappedLayoutImage() != null) existingToUpdate.setPalletWrappedLayoutImage(spec.getPalletWrappedLayoutImage());

            // 3D 현품표 & 유통채널 스티커 부착 선택 및 이미지 URL 연동
            if (spec.getApplyChannelSticker() != null) existingToUpdate.setApplyChannelSticker(spec.getApplyChannelSticker());
            if (spec.getApplyShippingLabel() != null) existingToUpdate.setApplyShippingLabel(spec.getApplyShippingLabel());
            if (spec.getOutboxLabelImage() != null) existingToUpdate.setOutboxLabelImage(spec.getOutboxLabelImage());
            if (spec.getChannelStickerImageUrl() != null) existingToUpdate.setChannelStickerImageUrl(spec.getChannelStickerImageUrl());
            if (spec.getInboxLabelImage() != null) existingToUpdate.setInboxLabelImage(spec.getInboxLabelImage());
            if (spec.getZipperBagLabelImage() != null) existingToUpdate.setZipperBagLabelImage(spec.getZipperBagLabelImage());
            if (spec.getPalletLabelImage() != null) existingToUpdate.setPalletLabelImage(spec.getPalletLabelImage());

            targetSpec = existingToUpdate;
        } else {
            // New spec entity: ensure managed product association and clear transient bomItems
            if (spec.getProduct() != null && spec.getProduct().getId() != null) {
                Product managedProd = productRepository.findById(spec.getProduct().getId()).orElse(spec.getProduct());
                targetSpec.setProduct(managedProd);
            }
            if (targetSpec.getBomItems() != null) {
                targetSpec.getBomItems().clear();
            }
        }
        
        PackagingSpecification savedSpec = specRepository.save(targetSpec);
        Long specId = savedSpec.getId();
        
        // 1. 개정 이력 저장 (delete 후 flush + id 초기화로 orphan/detached 409 낙관적 락 자가 충돌 원천 차단)
        revisionRepository.deleteBySpecId(specId);
        revisionRepository.flush();
        List<PackagingSpecRevision> savedRevisions = new java.util.ArrayList<>();
        List<PackagingSpecRevision> revisions = dto.getRevisions();
        if (revisions != null && !revisions.isEmpty()) {
            revisions.forEach(r -> {
                r.setId(null);
                r.setSpecId(specId);
                if (r.getRevisionDate() == null) {
                    r.setRevisionDate(LocalDate.now());
                }
            });
            savedRevisions = revisionRepository.saveAll(revisions);
        }
        
        // 2. 구성품 리스트 저장 (delete 후 flush + id 초기화로 PackagingSpecComponent 409 자가 충돌 차단)
        // 업체명을 볼 수 없는 계정의 저장은 기존 업체명을 유지한다.
        java.util.Map<String, String> keptSuppliers = new java.util.HashMap<>();
        java.util.Map<Long, String> keptSuppliersById = new java.util.HashMap<>();
        if (!com.example.ims.config.VendorVisibility.allowed()) {
            componentRepository.findBySpecId(specId).stream()
                    .filter(c -> c.getSupplier() != null)
                    .forEach(c -> {
                        keptSuppliers.put(supplierKey(c), c.getSupplier());
                        keptSuppliersById.put(c.getId(), c.getSupplier());
                    });
        }
        componentRepository.deleteBySpecId(specId);
        componentRepository.flush();
        List<PackagingSpecComponent> savedComponents = new java.util.ArrayList<>();
        List<PackagingSpecComponent> components = dto.getComponents();
        if (components != null && !components.isEmpty()) {
            components.forEach(c -> {
                Long previousId = c.getId();
                c.setId(null);
                c.setSpecId(specId);
                if (c.getSupplier() == null || c.getSupplier().isBlank()) {
                    // 구성품명을 바꿔도 같은 행이면 업체명을 유지한다. id 가 없는 요청만 이름으로 찾는다.
                    String kept = keptSuppliersById.containsKey(previousId)
                            ? keptSuppliersById.get(previousId)
                            : keptSuppliers.get(supplierKey(c));
                    if (kept != null) c.setSupplier(kept);
                }
            });
            savedComponents = componentRepository.saveAll(components);
        }

        // 3. 포장 이미지/주석 정보 복원/저장 (dto.getMethodImages()가 명시적으로 전달된 경우에만 처리)
        List<com.example.ims.entity.PackagingMethodImage> methodImages = dto.getMethodImages();
        if (methodImages != null) {
            List<com.example.ims.entity.PackagingMethodImage> currentImages = methodImageRepository.findActiveBySpecId(specId);
            if (currentImages != null && !currentImages.isEmpty()) {
                currentImages.forEach(img -> {
                    img.setDeletedAt(LocalDateTime.now());
                });
                methodImageRepository.saveAll(currentImages);
            }
            methodImages.forEach(img -> {
                img.setId(null);
                img.setPackagingSpecId(specId);
                img.setDeletedAt(null);
            });
            methodImageRepository.saveAll(methodImages);
        }
        
        List<com.example.ims.entity.PackagingMethodImage> activeImages = methodImageRepository.findActiveBySpecId(specId);

        try {
            auditLogService.logAction(
                    username != null ? username : "SYSTEM",
                    "SAVE_PACKAGING_SPEC",
                    "PACKAGING_SPEC",
                    String.format("포장사양서 전체 저장/업데이트 [ID: %d, 품목: %s, 버전: %s]", specId, savedSpec.getProduct() != null ? savedSpec.getProduct().getProductName() : "-", savedSpec.getVersion())
            );
        } catch (Exception e) {
            log.error("Audit log failed for saveFullSpec", e);
        }
        
        return new PackagingSpecFullDto(savedSpec, savedRevisions, savedComponents, activeImages);
    }

    /**
     * 제품 ID 기준으로 최신 버전의 전체 포장사양서 DTO(개정 이력, 구성품, 포장방법 이미지 포함)를 조회합니다.
     * 등록된 사양서가 없으면 제품 마스터 및 채널 규칙이 반영된 초기 사양서 DTO를 반환합니다.
     *
     * @param productId 제품 ID
     * @return 전체 포장사양서 DTO
     */
    @Transactional(readOnly = true)
    public PackagingSpecFullDto getFullSpecByProductId(Long productId) {
        List<PackagingSpecification> specs = specRepository.findByProductId(productId);
        
        if (specs.isEmpty()) {
            Product prod = productRepository.findById(productId).orElse(null);
            if (prod == null) {
                return new PackagingSpecFullDto();
            }
            
            PackagingSpecification newSpec = PackagingSpecification.builder()
                    .product(prod)
                    .barcode(prod.getProductBarcode())
                    .version(1)
                    .applyChannelSticker(shouldApplySticker(prod))
                    .palletType(calculateDefaultPalette(prod))
                    .build();
            
            // 제품 유형별 기본 포장방법 자동 지정
            masterDataService.getTemplateByType(prod.getProductType())
                    .ifPresent(template -> {
                        String summary = template.getSteps().stream()
                                .map(step -> String.format("Step %d: %s", step.getStepNumber(), step.getInstruction()))
                                .collect(Collectors.joining("\n"));
                        newSpec.setPackagingMethodText(summary);
                    });
            
            // 복수 채널 감지 경고
            if (prod.getChannels() != null) {
                boolean hasNonGeneral = prod.getChannels().stream()
                        .anyMatch(ch -> !"일반(GENERAL)".equals(ch.getName()));
                
                if (prod.getChannels().size() > 1 && hasNonGeneral) {
                    long nonGeneralCount = prod.getChannels().stream()
                            .filter(ch -> !"일반(GENERAL)".equals(ch.getName()))
                            .count();
                    if (nonGeneralCount > 1) {
                        newSpec.setRemarks("[SYSTEM] 복수 채널 감지: 담당자 확인 필요");
                    }
                }
                
                for (SalesChannel channel : prod.getChannels()) {
                    applyChannelRulesToSpec(newSpec, channel);
                }
            }
            
            return new PackagingSpecFullDto(newSpec, new java.util.ArrayList<>(), new java.util.ArrayList<>(), new java.util.ArrayList<>());
        }
        
        PackagingSpecification latestSpec = specs.stream()
                .max((a, b) -> Integer.compare(
                        a.getVersion() != null ? a.getVersion() : 0, 
                        b.getVersion() != null ? b.getVersion() : 0))
                .orElse(specs.get(0));
        
        // [제품 마스터 -> 사양서 동기화]
        syncSpecWithProduct(latestSpec, latestSpec.getProduct());
        
        List<PackagingSpecRevision> revisions = revisionRepository.findBySpecId(latestSpec.getId());
        List<PackagingSpecComponent> components = componentRepository.findBySpecId(latestSpec.getId());
        List<com.example.ims.entity.PackagingMethodImage> activeImages = methodImageRepository.findActiveBySpecId(latestSpec.getId());
        if (activeImages.isEmpty() && !specs.isEmpty()) {
            List<Long> allSpecIds = specs.stream()
                    .map(PackagingSpecification::getId)
                    .filter(java.util.Objects::nonNull)
                    .collect(java.util.stream.Collectors.toList());
            if (!allSpecIds.isEmpty()) {
                activeImages = methodImageRepository.findActiveBySpecIds(allSpecIds);
            }
        }
        
        return new PackagingSpecFullDto(latestSpec, revisions, components, activeImages);
    }

    private boolean hasAllDimensions(Double len, Double width, Double height) {
        if (len == null) return false;
        if (width == null) return false;
        return true;
    }

    /**
     * 제품 마스터의 바코드, 인/아웃박스, 팔레트, 사용기한 및 채널 정보를 사양서에 동기화합니다.
     *
     * @param spec 대상 포장사양서
     * @param prod 연관 제품 마스터 엔티티
     */
    private void syncSpecWithProduct(PackagingSpecification spec, Product prod) {
        if (prod == null || spec == null) return;

        // 0. 바코드 동기화
        if ((spec.getBarcode() == null || spec.getBarcode().isBlank()) && prod.getProductBarcode() != null) {
            spec.setBarcode(prod.getProductBarcode());
        }

        // 1. 인박스 동기화
        if (prod.getInboxInfo() != null) {
            if (prod.getInboxInfo().getInboxQuantity() != null) {
                spec.setInboxQty(prod.getInboxInfo().getInboxQuantity());
            }
            if (hasAllDimensions(prod.getInboxInfo().getInboxLength(), 
                                prod.getInboxInfo().getInboxWidth(), 
                                prod.getInboxInfo().getInboxHeight())) {
                spec.setInboxSize(prod.getInboxInfo().getInboxLength() + "x" 
                    + prod.getInboxInfo().getInboxWidth() + "x" 
                    + prod.getInboxInfo().getInboxHeight());
            }
        }

        // 2. 아웃박스 동기화
        if (prod.getOutboxInfo() != null) {
            if (prod.getOutboxInfo().getOutboxQuantity() != null) {
                spec.setOutboxQty(prod.getOutboxInfo().getOutboxQuantity());
            }
            if (hasAllDimensions(prod.getOutboxInfo().getOutboxLength(), 
                                prod.getOutboxInfo().getOutboxWidth(), 
                                prod.getOutboxInfo().getOutboxHeight())) {
                spec.setOutboxSize(prod.getOutboxInfo().getOutboxLength() + "x" 
                    + prod.getOutboxInfo().getOutboxWidth() + "x" 
                    + prod.getOutboxInfo().getOutboxHeight());
            }
            if (prod.getOutboxInfo().getOutboxWeight() != null) {
                spec.setOneOutboxWeight(prod.getOutboxInfo().getOutboxWeight());
            }
        }

        // 3. 팔레트 동기화
        if (prod.getPalletInfo() != null) {
            if (hasAllDimensions(prod.getPalletInfo().getPalletLength(), 
                                prod.getPalletInfo().getPalletWidth(), null)) {
                spec.setPalletSize(prod.getPalletInfo().getPalletLength() + "x" 
                    + prod.getPalletInfo().getPalletWidth());
            }
            if (prod.getPalletInfo().getPalletHeight() != null) {
                spec.setOnePalletHeight(prod.getPalletInfo().getPalletHeight());
            }
            // 1팔레트 중량 계산 (아웃박스중량 × 팔레트입수량)
            if (prod.getOutboxInfo() != null && prod.getOutboxInfo().getOutboxWeight() != null
                && prod.getPalletInfo().getPalletQuantity() != null) {
                double w = prod.getOutboxInfo().getOutboxWeight();
                int q = prod.getPalletInfo().getPalletQuantity();
                spec.setOnePalletWeight(Math.round(w * q * 10.0) / 10.0);
            }
        }

        // 4. 사용기한 정보
        if (prod.getShelfLifeMonths() != null || prod.getOpenedShelfLifeMonths() != null) {
            String shelf = prod.getShelfLifeMonths() != null 
                ? "제조일로부터 " + prod.getShelfLifeMonths() + "개월" : "";
            String opened = prod.getOpenedShelfLifeMonths() != null 
                ? "개봉 후 " + prod.getOpenedShelfLifeMonths() + "개월" : "";
            String combined = java.util.stream.Stream.of(shelf, opened).filter(s -> !s.isEmpty())
                .collect(Collectors.joining(" / "));
            if (!combined.isEmpty()) {
                spec.setMarkingStandard(combined);
            }
        }

        // 5. 유통채널 규칙 동기화 (기존 저장된 사양서의 부착 여부 설정 보존)
        if (prod.getChannels() != null && !prod.getChannels().isEmpty()) {
            if (spec.getId() == null) {
                spec.setApplyChannelSticker(shouldApplySticker(prod));
                for (com.example.ims.entity.SalesChannel channel : prod.getChannels()) {
                    applyChannelRulesToSpec(spec, channel);
                }
            }
        }
    }

    /**
     * 특정 품목코드(Item Code)의 최신 포장사양서로부터 포장방법 사진 및 주석 정보를 복사합니다.
     *
     * @param targetSpecId   복사 대상 포장사양서 ID
     * @param sourceItemCode 원본 품목코드
     * @param username       작업자 사용자명
     * @return 복사되어 저장된 포장방법 이미지 목록
     * @throws IllegalArgumentException 원본 품목코드가 비어있는 경우
     * @throws RuntimeException         원본 제품을 찾을 수 없는 경우
     */
    @Transactional
    public List<PackagingMethodImage> copyMethodImagesByItemCode(Long targetSpecId, String sourceItemCode, String username) {
        log.info(">>>> [METHOD-IMAGES] COPY-FROM-ITEM-CODE targetSpecId={}, sourceItemCode={}", targetSpecId, sourceItemCode);
        if (sourceItemCode == null || sourceItemCode.trim().isEmpty()) {
            throw new IllegalArgumentException("Source item code must not be empty");
        }

        Product sourceProduct = productRepository.findByItemCode(sourceItemCode.trim())
                .orElseThrow(() -> new RuntimeException("Source product not found: " + sourceItemCode));

        List<PackagingSpecification> sourceSpecs = specRepository.findByProductId(sourceProduct.getId());
        if (sourceSpecs.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        // 최신 버전 사양서 선택
        PackagingSpecification latestSourceSpec = sourceSpecs.stream()
                .max(Comparator.comparingInt(s -> s.getVersion() != null ? s.getVersion() : 0))
                .orElse(sourceSpecs.get(0));

        List<PackagingMethodImage> sourceImages = methodImageRepository.findActiveBySpecId(latestSourceSpec.getId());
        if (sourceImages.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        String currentUsername = username != null ? username : "admin";
        List<PackagingMethodImage> copiedList = new java.util.ArrayList<>();
        for (PackagingMethodImage src : sourceImages) {
            PackagingMethodImage copy = PackagingMethodImage.builder()
                    .packagingSpecId(targetSpecId)
                    .imageUrl(src.getImageUrl())
                    .imagePath(src.getImagePath())
                    .thumbnailUrl(src.getThumbnailUrl())
                    .displayOrder(src.getDisplayOrder())
                    .layoutWidthPx(src.getLayoutWidthPx())
                    .layoutHeightPx(src.getLayoutHeightPx())
                    .annotationsJson(src.getAnnotationsJson())
                    .captionText(src.getCaptionText())
                    .createdBy(currentUsername)
                    .build();
            copiedList.add(methodImageRepository.save(copy));
        }

        return copiedList;
    }

    /**
     * 기획세트 구성품 목록으로부터 각 구성품의 BOM 정보를 우선순위(구성품 -> BOM 아이템 -> 제품 포장재)에 따라 취합 반환합니다.
     *
     * @param components 기획세트 구성품 정보 목록(itemCode, productName, quantity 포함)
     * @param visible 요청자가 볼 수 있는 품목인지. 아니면 없는 품목처럼 건너뛴다.
     * @return 수량이 반영된 취합 BOM 맵 목록
     */
    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> aggregateBomByComponents(List<java.util.Map<String, Object>> components,
            java.util.function.Predicate<Product> visible,
            java.util.function.Function<Product, java.util.function.Predicate<PackagingSpecComponent>> rowsOf) {
        if (components == null || components.isEmpty()) {
            return java.util.Collections.emptyList();
        }

        List<java.util.Map<String, Object>> result = new java.util.ArrayList<>();
        int sortIndex = 1;

        for (java.util.Map<String, Object> comp : components) {
            String itemCode = (String) comp.get("itemCode");
            String compName = (String) comp.get("productName");
            Number qtyNum = (Number) comp.get("quantity");
            int quantity = qtyNum != null ? qtyNum.intValue() : 1;

            if (itemCode == null || itemCode.trim().isEmpty()) continue;

            Product product = productRepository.findByItemCode(itemCode.trim()).orElse(null);
            if (product == null || !visible.test(product)) continue;

            java.util.function.Predicate<PackagingSpecComponent> rows = rowsOf.apply(product);
            List<PackagingSpecification> specs = specRepository.findByProductId(product.getId());
            PackagingSpecification latestSpec = specs.stream()
                    .max(Comparator.comparingInt(s -> s.getVersion() != null ? s.getVersion() : 0))
                    .orElse(null);

            List<PackagingSpecComponent> savedComponents = latestSpec != null 
                    ? componentRepository.findBySpecId(latestSpec.getId()) 
                    : java.util.Collections.emptyList();

            if (savedComponents != null && !savedComponents.isEmpty()) {
                // 1순위: 단품 사양서에 등록된 실제 부자재 목록 (PackagingSpecComponent)
                for (PackagingSpecComponent compItem : savedComponents) {
                    if (rows != null && !rows.test(compItem)) continue;
                    double baseUsage = compItem.getQuantity() != null ? compItem.getQuantity().doubleValue() : 1.0;
                    double totalUsage = baseUsage * quantity;

                    java.util.Map<String, Object> itemMap = new java.util.HashMap<>();
                    itemMap.put("id", null);
                    itemMap.put("sortOrder", sortIndex++);
                    itemMap.put("bomCode", compItem.getBomCode() != null ? compItem.getBomCode() : "");
                    itemMap.put("componentName", String.format("[%s] %s", compName != null ? compName : product.getProductName(), compItem.getComponentName() != null ? compItem.getComponentName() : "부자재"));
                    itemMap.put("specDetails", compItem.getSpecDetails() != null ? compItem.getSpecDetails() : "");
                    itemMap.put("sizeDimension", compItem.getSizeDimension() != null ? compItem.getSizeDimension() : "");
                    itemMap.put("weight", compItem.getWeight() != null ? compItem.getWeight() : 0.0);
                    itemMap.put("quantity", (int) Math.round(totalUsage));
                    itemMap.put("usageCount", totalUsage);
                    itemMap.put("supplier", compItem.getSupplier() != null ? compItem.getSupplier() : "");
                    itemMap.put("imagePath", compItem.getImagePath() != null ? compItem.getImagePath() : "");
                    itemMap.put("remarks", compItem.getRemarks() != null ? compItem.getRemarks() : "");
                    itemMap.put("parentComponentCode", itemCode);
                    itemMap.put("parentComponentName", compName != null ? compName : product.getProductName());

                    result.add(itemMap);
                }
            } else if (latestSpec != null && latestSpec.getBomItems() != null && !latestSpec.getBomItems().isEmpty()) {
                if (rows != null) continue;
                // 2순위: 사양서 BOM 아이템 (PackagingSpecBomItem)
                for (PackagingSpecBomItem bomItem : latestSpec.getBomItems()) {
                    MasterPackagingMaterial mat = bomItem.getMasterMaterial();
                    double baseUsage = bomItem.getUsageCount() != null ? bomItem.getUsageCount() : 1.0;
                    double totalUsage = baseUsage * quantity;

                    java.util.Map<String, Object> itemMap = new java.util.HashMap<>();
                    itemMap.put("id", null);
                    itemMap.put("sortOrder", sortIndex++);
                    itemMap.put("bomCode", mat != null ? mat.getBomCode() : (itemCode + "-" + sortIndex));
                    itemMap.put("componentName", String.format("[%s] %s", compName != null ? compName : product.getProductName(), mat != null && mat.getComponentName() != null ? mat.getComponentName() : (bomItem.getSpecification() != null ? bomItem.getSpecification() : "부자재")));
                    itemMap.put("specDetails", mat != null && mat.getMaterial() != null ? mat.getMaterial() : (bomItem.getSpecification() != null ? bomItem.getSpecification() : ""));
                    itemMap.put("sizeDimension", mat != null && mat.getSpecification() != null ? mat.getSpecification() : "");
                    itemMap.put("weight", mat != null && mat.getWeight() != null ? mat.getWeight() : 0.0);
                    itemMap.put("quantity", (int) Math.round(totalUsage));
                    itemMap.put("usageCount", totalUsage);
                    itemMap.put("supplier", mat != null && mat.getManufacturer() != null ? mat.getManufacturer() : "");
                    itemMap.put("imagePath", mat != null && mat.getImagePath() != null ? mat.getImagePath() : "");
                    itemMap.put("remarks", "");
                    itemMap.put("parentComponentCode", itemCode);
                    itemMap.put("parentComponentName", compName != null ? compName : product.getProductName());

                    result.add(itemMap);
                }
            } else if (product.getPackagingMaterial() != null) {
                // 3순위: 제품 마스터 포장재 정보로부터 기본 부자재 구성
                PackagingMaterial pm = product.getPackagingMaterial();
                String[] types = {"용기(본체)", "캡(뚜껑)", "단상자", "라벨", "펌프"};
                String[] materials = {pm.getMaterialBody(), pm.getMaterialCap(), pm.getMaterialOuterBox(), pm.getMaterialLabel(), pm.getMaterialPump()};
                String[] manufacturers = {pm.getManufacturerContainer(), pm.getManufacturerOuterBox(), pm.getManufacturerOuterBox(), pm.getManufacturerLabel(), pm.getManufacturerContainer()};

                for (int i = 0; i < types.length; i++) {
                    if (materials[i] != null && !materials[i].trim().isEmpty()) {
                        java.util.Map<String, Object> itemMap = new java.util.HashMap<>();
                        itemMap.put("id", null);
                        itemMap.put("sortOrder", sortIndex++);
                        itemMap.put("bomCode", itemCode + "-" + (i + 1));
                        itemMap.put("componentName", String.format("[%s] %s", compName != null ? compName : product.getProductName(), types[i]));
                        itemMap.put("specDetails", materials[i]);
                        itemMap.put("sizeDimension", "");
                        itemMap.put("weight", 0.0);
                        itemMap.put("quantity", quantity);
                        itemMap.put("usageCount", (double) quantity);
                        itemMap.put("supplier", manufacturers[i] != null ? manufacturers[i] : "");
                        itemMap.put("imagePath", "");
                        itemMap.put("remarks", "");
                        itemMap.put("parentComponentCode", itemCode);
                        itemMap.put("parentComponentName", compName != null ? compName : product.getProductName());

                        result.add(itemMap);
                    }
                }
            }
        }

        return result;
    }

    /**
     * 제품코드별 포장재 BOM 리스트를 통합 조회합니다. (EU PPWR / 규제 대응용 플랫 조회)
     *
     * @param productId  제품 ID 필터 (선택)
     * @param itemCode   품목코드 부분 일치 필터 (선택)
     * @param keyword    통합 키워드 필터 (선택)
     * @param bomType    자재 유형 필터 (선택)
     * @param latestOnly 최신 버전 사양서만 포함할지 여부
     * @return 포장재 BOM 요약 DTO 목록
     */
    @Transactional(readOnly = true)
    public List<ProductBomSummaryDto> getProductBomSummaries(Long productId, String itemCode, String keyword, String bomType, Boolean latestOnly) {
        return getProductBomSummaries(productId, itemCode, keyword, bomType, latestOnly, null);
    }

    /** @param allowedIds 조회할 수 있는 품목 id. null 이면 제한 없음. */
    @Transactional(readOnly = true)
    public List<ProductBomSummaryDto> getProductBomSummaries(Long productId, String itemCode, String keyword, String bomType,
            Boolean latestOnly, Set<Long> allowedIds) {
        List<ProductBomSummaryDto> result = new java.util.ArrayList<>();
        if (allowedIds != null && (allowedIds.isEmpty() || (productId != null && !allowedIds.contains(productId)))) {
            return result;
        }

        // 1. PackagingSpecBomItem 경로 조회 (PostgreSQL/H2 상호 호환 페치 및 필터링)
        List<PackagingSpecBomItem> items = (productId != null)
                ? bomItemRepository.findAllByProductIdWithProduct(productId)
                : allowedIds != null ? bomItemRepository.findAllByProductIdsWithProduct(allowedIds)
                : bomItemRepository.findAllWithProduct();

        if (items == null) {
            items = java.util.Collections.emptyList();
        }

        // 제품코드 조건 필터링
        if (itemCode != null && !itemCode.trim().isEmpty()) {
            String ic = itemCode.trim().toLowerCase();
            items = items.stream()
                    .filter(b -> {
                        PackagingSpecification s = b.getPackagingSpec();
                        Product p = s != null ? s.getProduct() : null;
                        return p != null && p.getItemCode() != null && p.getItemCode().toLowerCase().contains(ic);
                    })
                    .collect(Collectors.toList());
        }

        // BOM 유형 조건 필터링
        if (bomType != null && !bomType.trim().isEmpty()) {
            String bt = bomType.trim();
            items = items.stream()
                    .filter(b -> b.getMasterMaterial() != null && b.getMasterMaterial().getType() != null &&
                            b.getMasterMaterial().getType().equalsIgnoreCase(bt))
                    .collect(Collectors.toList());
        }

        // 키워드 조건 필터링
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim().toLowerCase();
            items = items.stream()
                    .filter(b -> {
                        PackagingSpecification s = b.getPackagingSpec();
                        Product p = s != null ? s.getProduct() : null;
                        MasterPackagingMaterial mm = b.getMasterMaterial();
                        return (p != null && p.getItemCode() != null && p.getItemCode().toLowerCase().contains(kw))
                                || (p != null && p.getProductName() != null && p.getProductName().toLowerCase().contains(kw))
                                || (p != null && p.getBrand() != null && p.getBrand().getName() != null && p.getBrand().getName().toLowerCase().contains(kw))
                                || (mm != null && mm.getBomCode() != null && mm.getBomCode().toLowerCase().contains(kw))
                                || (mm != null && mm.getComponentName() != null && mm.getComponentName().toLowerCase().contains(kw))
                                || (mm != null && mm.getType() != null && mm.getType().toLowerCase().contains(kw))
                                || (mm != null && mm.getMaterial() != null && mm.getMaterial().toLowerCase().contains(kw));
                    })
                    .collect(Collectors.toList());
        }

        if (Boolean.TRUE.equals(latestOnly)) {
            // 제품별 최신 packagingSpec의 version 구하기
            Map<Long, Integer> maxVersionMap = items.stream()
                    .map(PackagingSpecBomItem::getPackagingSpec)
                    .filter(Objects::nonNull)
                    .filter(s -> s.getProduct() != null && s.getProduct().getId() != null)
                    .collect(Collectors.groupingBy(
                            s -> s.getProduct().getId(),
                            Collectors.collectingAndThen(
                                    Collectors.maxBy(Comparator.comparingInt(s -> s.getVersion() != null ? s.getVersion() : 0)),
                                    opt -> opt.map(s -> s.getVersion() != null ? s.getVersion() : 0).orElse(0)
                            )
                    ));

            items = items.stream()
                    .filter(b -> {
                        PackagingSpecification s = b.getPackagingSpec();
                        if (s == null || s.getProduct() == null) return false;
                        Integer maxVer = maxVersionMap.get(s.getProduct().getId());
                        int currentVer = s.getVersion() != null ? s.getVersion() : 0;
                        return maxVer != null && maxVer.equals(currentVer);
                    })
                    .collect(Collectors.toList());
        }

        for (PackagingSpecBomItem item : items) {
            result.add(convertToProductBomSummaryDto(item));
        }

        // 2. PackagingSpecComponent 경로 조회 (사양서 시트1 구성품 탭 데이터)
        List<PackagingSpecification> allSpecs = (productId != null)
                ? specRepository.findByProductId(productId)
                : allowedIds != null ? specRepository.findByProductIdIn(allowedIds)
                : specRepository.findAll();

        if (allSpecs != null && !allSpecs.isEmpty()) {
            Map<Long, List<PackagingSpecification>> specsByProd = allSpecs.stream()
                    .filter(s -> s.getProduct() != null && s.getProduct().getId() != null)
                    .collect(Collectors.groupingBy(s -> s.getProduct().getId()));

            List<MasterPackagingMaterial> allMaterials = masterMaterialRepository != null ? masterMaterialRepository.findAll() : java.util.Collections.emptyList();
            Map<String, MasterPackagingMaterial> matCodeMap = allMaterials.stream()
                    .filter(m -> m.getBomCode() != null && !m.getBomCode().trim().isEmpty())
                    .collect(Collectors.toMap(MasterPackagingMaterial::getBomCode, m -> m, (a, b) -> a));

            Set<String> alreadyAddedKeys = result.stream()
                    .map(r -> (r.getProductId() + "_" + r.getSpecVersion() + "_" + r.getBomCode()))
                    .collect(Collectors.toSet());

            // [성능 최적화] 대상 사양서 목록을 사전 취합하고, N+1 쿼리 방지를 위해 배치 조회 수행
            List<PackagingSpecification> allTargetSpecs = new java.util.ArrayList<>();
            for (Map.Entry<Long, List<PackagingSpecification>> entry : specsByProd.entrySet()) {
                List<PackagingSpecification> pSpecs = entry.getValue();
                if (pSpecs == null || pSpecs.isEmpty()) continue;

                if (Boolean.TRUE.equals(latestOnly)) {
                    PackagingSpecification latest = pSpecs.stream()
                            .max(Comparator.comparingInt(s -> s.getVersion() != null ? s.getVersion() : 0))
                            .orElse(pSpecs.get(0));
                    allTargetSpecs.add(latest);
                } else {
                    allTargetSpecs.addAll(pSpecs);
                }
            }

            List<Long> targetSpecIds = allTargetSpecs.stream()
                    .map(PackagingSpecification::getId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
            Map<Long, List<PackagingSpecComponent>> compsBySpecId = targetSpecIds.isEmpty()
                    ? java.util.Collections.emptyMap()
                    : componentRepository.findBySpecIdIn(targetSpecIds).stream()
                            .collect(Collectors.groupingBy(PackagingSpecComponent::getSpecId));

            for (PackagingSpecification s : allTargetSpecs) {
                Product prod = s.getProduct();
                if (prod == null) continue;

                // 제품코드 조건
                if (itemCode != null && !itemCode.trim().isEmpty() && (prod.getItemCode() == null || !prod.getItemCode().toLowerCase().contains(itemCode.trim().toLowerCase()))) {
                    continue;
                }

                List<PackagingSpecComponent> comps = compsBySpecId.getOrDefault(s.getId(), java.util.Collections.emptyList());
                if (comps.isEmpty()) continue;

                    for (PackagingSpecComponent comp : comps) {
                        String bCode = comp.getBomCode();
                        MasterPackagingMaterial matchedMat = (bCode != null) ? matCodeMap.get(bCode) : null;

                        String cType = (matchedMat != null && matchedMat.getType() != null) ? matchedMat.getType() : "기타";
                        if (bomType != null && !bomType.trim().isEmpty() && !cType.equalsIgnoreCase(bomType.trim())) {
                            continue;
                        }

                        // 키워드 검색 필터링
                        if (keyword != null && !keyword.trim().isEmpty()) {
                            String kw = keyword.trim().toLowerCase();
                            boolean match = (prod.getItemCode() != null && prod.getItemCode().toLowerCase().contains(kw))
                                    || (prod.getProductName() != null && prod.getProductName().toLowerCase().contains(kw))
                                    || (prod.getBrand() != null && prod.getBrand().getName() != null && prod.getBrand().getName().toLowerCase().contains(kw))
                                    || (comp.getBomCode() != null && comp.getBomCode().toLowerCase().contains(kw))
                                    || (comp.getComponentName() != null && comp.getComponentName().toLowerCase().contains(kw))
                                    || (comp.getSpecDetails() != null && comp.getSpecDetails().toLowerCase().contains(kw))
                                    || (cType.toLowerCase().contains(kw));
                            if (!match) continue;
                        }

                        String dupKey = prod.getId() + "_" + s.getVersion() + "_" + bCode;
                        if (bCode != null && alreadyAddedKeys.contains(dupKey)) {
                            continue;
                        }

                        ProductBomSummaryDto dto = ProductBomSummaryDto.builder()
                                .productId(prod.getId())
                                .itemCode(prod.getItemCode())
                                .productName(prod.getProductName())
                                .englishProductName(prod.getEnglishProductName())
                                .brandName(prod.getBrand() != null ? prod.getBrand().getName() : null)
                                .productManufacturer(prod.getManufacturerInfo() != null ? prod.getManufacturerInfo().getName() : null)
                                .packagingSpecId(s.getId())
                                .specVersion(s.getVersion())
                                .inboxQty(s.getInboxQty())
                                .outboxQty(s.getOutboxQty())
                                .inboxSize(s.getInboxSize())
                                .outboxSize(s.getOutboxSize())
                                .inboxType(s.getInboxType())
                                .outboxType(s.getOutboxType())
                                .palletTotalProductQty(s.getPalletTotalProductQty())
                                .bomItemId(comp.getId())
                                .masterMaterialId(matchedMat != null ? matchedMat.getId() : null)
                                .bomCode(comp.getBomCode())
                                .componentName(comp.getComponentName())
                                .type(cType)
                                .detailedType(matchedMat != null ? matchedMat.getDetailedType() : null)
                                .detailedMaterial(matchedMat != null && matchedMat.getDetailedMaterial() != null ? matchedMat.getDetailedMaterial() : comp.getSpecDetails())
                                .material(matchedMat != null && matchedMat.getMaterial() != null ? matchedMat.getMaterial() : comp.getSpecDetails())
                                .weight(comp.getWeight() != null ? comp.getWeight() : (matchedMat != null ? matchedMat.getWeight() : null))
                                .thickness(matchedMat != null ? matchedMat.getThickness() : null)
                                .specification(comp.getSizeDimension() != null && !comp.getSizeDimension().trim().isEmpty() ? comp.getSizeDimension() : (matchedMat != null ? matchedMat.getSpecification() : null))
                                .usageCount(comp.getQuantity() != null ? comp.getQuantity().doubleValue() : 1.0)
                                .bomManufacturer(comp.getSupplier() != null ? comp.getSupplier() : (matchedMat != null ? matchedMat.getManufacturer() : null))
                                .sortOrder(comp.getId() != null ? comp.getId().intValue() : 0)
                                .isMultiLayer(matchedMat != null && matchedMat.getIsMultiLayer() != null ? matchedMat.getIsMultiLayer() : false)
                                .imagePath(comp.getImagePath() != null ? comp.getImagePath() : (matchedMat != null ? matchedMat.getImagePath() : null))
                                .coatingSpec(comp.getCoatingSpec() != null ? comp.getCoatingSpec() : (matchedMat != null ? matchedMat.getCoatingSpec() : null))
                                .printingSpec(comp.getPrintingSpec() != null ? comp.getPrintingSpec() : (matchedMat != null ? matchedMat.getPrintingSpec() : null))
                                .adhesiveSpec(comp.getAdhesiveSpec() != null ? comp.getAdhesiveSpec() : (matchedMat != null ? matchedMat.getAdhesiveSpec() : null))
                                .postProcessingSpec(comp.getPostProcessingSpec() != null ? comp.getPostProcessingSpec() : (matchedMat != null ? matchedMat.getPostProcessingSpec() : null))
                                .build();

                        result.add(dto);
                    }
                }
            }

        return result;
    }

    private ProductBomSummaryDto convertToProductBomSummaryDto(PackagingSpecBomItem item) {
        PackagingSpecification spec = item.getPackagingSpec();
        Product prod = spec != null ? spec.getProduct() : null;
        MasterPackagingMaterial mat = item.getMasterMaterial();

        return ProductBomSummaryDto.builder()
                .productId(prod != null ? prod.getId() : null)
                .itemCode(prod != null ? prod.getItemCode() : null)
                .productName(prod != null ? prod.getProductName() : null)
                .englishProductName(prod != null ? prod.getEnglishProductName() : null)
                .brandName(prod != null && prod.getBrand() != null ? prod.getBrand().getName() : null)
                .productManufacturer(prod != null && prod.getManufacturerInfo() != null ? prod.getManufacturerInfo().getName() : null)
                .packagingSpecId(spec != null ? spec.getId() : null)
                .specVersion(spec != null ? spec.getVersion() : null)
                .inboxQty(spec != null ? spec.getInboxQty() : null)
                .outboxQty(spec != null ? spec.getOutboxQty() : null)
                .inboxSize(spec != null ? spec.getInboxSize() : null)
                .outboxSize(spec != null ? spec.getOutboxSize() : null)
                .inboxType(spec != null ? spec.getInboxType() : null)
                .outboxType(spec != null ? spec.getOutboxType() : null)
                .palletTotalProductQty(spec != null ? spec.getPalletTotalProductQty() : null)
                .bomItemId(item.getId())
                .masterMaterialId(mat != null ? mat.getId() : null)
                .bomCode(mat != null ? mat.getBomCode() : null)
                .componentName(mat != null ? mat.getComponentName() : null)
                .type(mat != null ? mat.getType() : null)
                .detailedType(mat != null ? mat.getDetailedType() : null)
                .detailedMaterial(mat != null ? mat.getDetailedMaterial() : null)
                .material(mat != null ? mat.getMaterial() : null)
                .weight(mat != null ? mat.getWeight() : null)
                .thickness(mat != null ? mat.getThickness() : null)
                .specification(item.getSpecification() != null && !item.getSpecification().trim().isEmpty()
                        ? item.getSpecification()
                        : (mat != null ? mat.getSpecification() : null))
                .usageCount(item.getUsageCount())
                .bomManufacturer(mat != null ? mat.getManufacturer() : null)
                .sortOrder(item.getSortOrder())
                .isMultiLayer(mat != null ? mat.getIsMultiLayer() : false)
                .imagePath(mat != null ? mat.getImagePath() : null)
                .coatingSpec(mat != null ? mat.getCoatingSpec() : null)
                .printingSpec(mat != null ? mat.getPrintingSpec() : null)
                .adhesiveSpec(mat != null ? mat.getAdhesiveSpec() : null)
                .postProcessingSpec(mat != null ? mat.getPostProcessingSpec() : null)
                .build();
    }
    private static String supplierKey(PackagingSpecComponent c) {
        return c.getBomCode() + "|" + c.getComponentName();
    }

}
