package com.example.ims.service;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

/**
 * 전역 설정 및 마스터 데이터 관리 서비스 (Feature 2, 3, 4, 8, 11).
 *
 * <p>[기능 정의]
 * 포장공정 템플릿, 마스터 포장 자재(BOM 마스터), 판매 채널별 스티커 이미지 등 시스템 전역 마스터 데이터를 관리한다.</p>
 *
 * <p>[주요 역할]
 * - 제품 유형별 포장공정 템플릿 및 단계(Step) 조회/저장
 * - 마스터 포장 자재(BOM) 조회, 다중 조건 검색, 유형별 BOM 코드 자동 채번 및 중복 검증
 * - 다층(Multi-layer) 구조 자재의 레이어별 중량/두께 합산 검증 및 포장사양서 구성품 동기화
 * - 판매 채널별 스티커 이미지 조회 및 업로드</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 조회 메서드에 {@code @Transactional(readOnly = true)} 적용 및 {@code packagingTemplates}, {@code packagingMaterials}, {@code stickers} 캐시 활용
 * - 제조사 계정은 본인 소속 회사 자재만 조회/저장 가능하도록 격리(IDOR 방지)
 * - 변경 작업 시 {@code EntityChangeEvent}를 발행하여 감사 로그 비동기 적재</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link PackagingMethodTemplateRepository}, {@link MasterPackagingMaterialRepository}, {@link ChannelStickerImageRepository}, {@link PackagingSpecComponentRepository}, {@link UserRepository}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MasterDataService {

    private final PackagingMethodTemplateRepository templateRepository;
    private final MasterPackagingMaterialRepository materialRepository;
    private final ChannelStickerImageRepository stickerRepository;
    private final com.example.ims.repository.UserRepository userRepository;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final com.example.ims.repository.PackagingSpecComponentRepository packagingSpecComponentRepository;

    // --- Packaging Method Template (Feature 2) ---
    /**
     * 전체 포장공정 템플릿 목록을 조회한다(캐시 적용).
     *
     * @return 포장공정 템플릿 목록
     */
    @org.springframework.cache.annotation.Cacheable(value = "packagingTemplates", key = "'all'")
    @Transactional(readOnly = true)
    public List<PackagingMethodTemplate> getAllTemplates() {
        return templateRepository.findAll();
    }

    /**
     * 제품 유형에 해당하는 포장공정 템플릿을 조회한다.
     *
     * @param type 제품 유형({@link ProductType})
     * @return 조회된 포장공정 템플릿 Optional
     */
    @Transactional(readOnly = true)
    public Optional<PackagingMethodTemplate> getTemplateByType(ProductType type) {
        return templateRepository.findByProductType(type);
    }

    /**
     * 포장공정 템플릿을 저장(신규/수정)하고 변경 감사 이벤트를 발행한다.
     *
     * @param template 저장할 포장공정 템플릿 엔티티
     * @param username 작업 수행자 계정명
     * @return 저장된 포장공정 템플릿 엔티티
     */
    @org.springframework.cache.annotation.CacheEvict(value = "packagingTemplates", allEntries = true)
    @Transactional
    public PackagingMethodTemplate saveTemplate(PackagingMethodTemplate template, String username) {
        com.example.ims.entity.User user = userRepository.findByUsername(username).orElseThrow();
        String modifierName = user.getName() + " (" + (user.getCompanyName() != null ? user.getCompanyName() : "시스템") + ")";
        
        boolean isNew = template.getId() == null;
        PackagingMethodTemplate stored = isNew ? null : templateRepository.findById(template.getId()).orElse(null);
        Object oldState = stored;
        ChildIds.keepOwn(template.getSteps(), stored != null ? stored.getSteps() : null,
                PackagingMethodTemplateStep::getId, PackagingMethodTemplateStep::setId);

        template.setUpdatedBy(username);
        // [수정] 단계별(Steps) 관계 설정 보장
        if (template.getSteps() != null) {
            for (PackagingMethodTemplateStep step : template.getSteps()) {
                step.setTemplate(template);
            }
        }
        PackagingMethodTemplate saved = templateRepository.save(template);

        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("PACKAGING_TEMPLATE")
                .entityId(saved.getId())
                .action(isNew ? "CREATE" : "UPDATE")
                .modifier(modifierName)
                .description((isNew ? "포장공정 템플릿 신규 등록: " : "포장공정 템플릿 수정: ") + saved.getProductType())
                .oldEntity(oldState)
                .newEntity(saved)
                .build());

        return saved;
    }

    // --- Master Packaging Material (Feature 11) ---
    /**
     * 사용자 권한에 따라 마스터 포장 자재 전체 목록을 조회한다(캐시 적용).
     * 제조사 사용자는 본인 회사 자재만 조회된다.
     *
     * @param username 요청 사용자 계정명
     * @return 마스터 포장 자재 목록
     */
    @org.springframework.cache.annotation.Cacheable(value = "packagingMaterials", key = "#username != null ? #username : 'all'")
    @Transactional(readOnly = true)
    public List<MasterPackagingMaterial> getAllMaterials(String username) {
        User user = userRepository.findByUsername(username).orElseThrow();
        boolean isManufacturer = ManufacturerScope.isManufacturer(user);
        
        if (isManufacturer) {
            return materialRepository.findByManufacturer(companyFilterOf(user));
        }
        return materialRepository.findAll();
    }

    /**
     * 자재 유형 문자열에 매핑되는 BOM 코드 접두사(CNT, CAP, BOX, SHP, ETC, MAT)를 반환한다.
     *
     * @param type 자재 유형명
     * @return 3자리 영문 접두사
     */
    public String getPrefixForType(String type) {
        if (type == null) return "MAT";
        String t = type.trim();
        if (t.contains("용기")) return "CNT";
        if (t.contains("캡") || t.contains("펌프")) return "CAP";
        if (t.contains("단상자") || t.contains("라벨")) return "BOX";
        if (t.contains("인박스") || t.contains("아웃박스") || t.contains("포장재")) return "SHP";
        if (t.contains("부속품") || t.contains("잡자재") || t.contains("기타")) return "ETC";
        return "MAT";
    }

    /**
     * 자재 유형에 따른 다음 순번의 BOM 코드({@code MAT-<PREFIX>-XXXX})를 생성한다.
     *
     * @param type 자재 유형명
     * @return 자동 채번된 신규 BOM 코드
     */
    @Transactional(readOnly = true)
    public String generateNextBomCode(String type) {
        String subPrefix = getPrefixForType(type);
        String fullPrefix = "MAT-" + subPrefix + "-";
        
        String maxCode = materialRepository.findMaxBomCodeByPrefix(fullPrefix);
        int maxSeq = 0;
        if (maxCode != null && maxCode.startsWith(fullPrefix)) {
            String numPart = maxCode.substring(fullPrefix.length()).replaceAll("\\D.*", "");
            try {
                maxSeq = Integer.parseInt(numPart);
            } catch (NumberFormatException ignored) {}
        }
        return String.format("%s%04d", fullPrefix, maxSeq + 1);
    }

    /**
     * 마스터 포장 자재를 등록 또는 수정한다.
     * BOM 코드 자동 생성/중복 검증, 다층 구조 합산 검증, 제조사 권한 검증, 연관 포장사양서 구성품 동기화 및 감사 이벤트를 처리한다.
     *
     * @param material 저장할 마스터 포장 자재 엔티티
     * @param username 작업 수행자 계정명
     * @return 저장된 마스터 포장 자재 엔티티
     * @throws RuntimeException BOM 코드 중복, 필수 중량/두께 누락, 또는 타사 자재 수정 권한 위반 시
     */
    @org.springframework.cache.annotation.CacheEvict(value = "packagingMaterials", allEntries = true)
    @Transactional
    public MasterPackagingMaterial saveMaterial(MasterPackagingMaterial material, String username) {
        // [수정] BOM 코드 자동 생성 지원
        if (material.getBomCode() == null || material.getBomCode().trim().isEmpty()) {
            material.setBomCode(generateNextBomCode(material.getType()));
        }

        // [수정] BOM 코드 중복 검사 (신규 등록 또는 기존 코드 변경 시 무결성 검증)
        if (material.getId() == null) {
            if (materialRepository.existsByBomCode(material.getBomCode())) {
                throw new RuntimeException("이미 존재하는 BOM 코드입니다: " + material.getBomCode());
            }
        } else {
            MasterPackagingMaterial existing = materialRepository.findById(material.getId()).orElse(null);
            if (existing != null && existing.getBomCode() != null
                    && !existing.getBomCode().equalsIgnoreCase(material.getBomCode().trim())) {
                if (materialRepository.existsByBomCode(material.getBomCode().trim())) {
                    throw new RuntimeException("이미 존재하는 BOM 코드입니다: " + material.getBomCode());
                }
            }
        }

        // [수정] 다층 구조(Multi-layer) 처리
        if (Boolean.TRUE.equals(material.getIsMultiLayer()) && material.getLayers() != null && !material.getLayers().isEmpty()) {
            double totalWeight = 0;
            double totalThickness = 0;
            int seq = 1;
            
            for (MasterPackagingMaterialLayer layer : material.getLayers()) {
                if (layer.getWeight() == null || layer.getWeight() <= 0) {
                    throw new RuntimeException("각 레이어의 중량 정보(g)는 필수이며 0보다 커야 합니다.");
                }
                if (layer.getThickness() == null || layer.getThickness() <= 0) {
                    throw new RuntimeException("각 레이어의 두께 정보(um)는 필수이며 0보다 커야 합니다.");
                }
                layer.setLayerSeq(seq++);
                layer.setMasterMaterial(material); // 관계 설정
                totalWeight += layer.getWeight();
                totalThickness += layer.getThickness();
            }
            // 레이어 합계로 자동 고정
            material.setWeight(totalWeight);
            material.setThickness(totalThickness);
        } else {
            // 단일 구조인 경우 기존 필수값 검증
            if (material.getWeight() == null || material.getWeight() <= 0) {
                throw new RuntimeException("중량 정보(g)를 반드시 기재해야 합니다.");
            }
            if (material.getThickness() == null || material.getThickness() <= 0) {
                throw new RuntimeException("두께 정보(um)를 반드시 기재해야 합니다.");
            }
        }

        com.example.ims.entity.User user = userRepository.findByUsername(username).orElseThrow();
        String modifierName = user.getName() + " (" + (user.getCompanyName() != null ? user.getCompanyName() : "시스템") + ")";
        
        boolean isNew = material.getId() == null;
        Object oldState = isNew ? null : materialRepository.findById(material.getId()).orElse(null);
        ChildIds.keepOwn(material.getLayers(),
                oldState instanceof MasterPackagingMaterial stored ? stored.getLayers() : null,
                MasterPackagingMaterialLayer::getId, MasterPackagingMaterialLayer::setId);

        // 업체명을 볼 수 없는 계정의 수정은 기존 업체명을 유지한다.
        if (!com.example.ims.config.VendorVisibility.allowed()
                && oldState instanceof MasterPackagingMaterial previous
                && (material.getManufacturer() == null || material.getManufacturer().isBlank())) {
            material.setManufacturer(previous.getManufacturer());
        }

        // updatedBy는 이벤트 로그의 modifier 필드로 기록됨
        
        // [보안] 제조사 권한은 본인 회사 정보만 저장 가능
        boolean isManufacturer = ManufacturerScope.isManufacturer(user);
        if (isManufacturer && !java.util.Objects.equals(ManufacturerScope.companyName(user), material.getManufacturer())) {
            throw new RuntimeException("해당 제조사 정보를 등록/수정할 권한이 없습니다.");
        }

        MasterPackagingMaterial saved = materialRepository.save(material);

        // [연동 동기화] 동일한 BOM 코드를 사용하는 포장사양서 구성품(PackagingSpecComponent) 세부사양 동시 갱신
        if (saved.getBomCode() != null && !saved.getBomCode().trim().isEmpty() && packagingSpecComponentRepository != null) {
            try {
                List<com.example.ims.entity.PackagingSpecComponent> linkedComps = packagingSpecComponentRepository.findByBomCode(saved.getBomCode().trim());
                if (linkedComps != null && !linkedComps.isEmpty()) {
                    for (com.example.ims.entity.PackagingSpecComponent comp : linkedComps) {
                        if (saved.getComponentName() != null) comp.setComponentName(saved.getComponentName());
                        if (saved.getSpecification() != null) comp.setSizeDimension(saved.getSpecification());
                        if (saved.getWeight() != null) comp.setWeight(saved.getWeight());
                        if (saved.getManufacturer() != null) comp.setSupplier(saved.getManufacturer());
                        if (saved.getImagePath() != null) comp.setImagePath(saved.getImagePath());
                        comp.setCoatingSpec(saved.getCoatingSpec());
                        comp.setPrintingSpec(saved.getPrintingSpec());
                        comp.setAdhesiveSpec(saved.getAdhesiveSpec());
                        comp.setPostProcessingSpec(saved.getPostProcessingSpec());
                    }
                    packagingSpecComponentRepository.saveAll(linkedComps);
                }
            } catch (Exception e) {
                log.warn("Failed to sync linked PackagingSpecComponent: {}", e.getMessage());
            }
        }

        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("BOM_MASTER")
                .entityId(saved.getId())
                .action(isNew ? "CREATE" : "UPDATE")
                .modifier(modifierName)
                .description((isNew ? "BOM 마스터 신규 등록: " : "BOM 마스터 정보 수정: ") + saved.getBomCode() + " (" + saved.getComponentName() + ")")
                .oldEntity(oldState)
                .newEntity(saved)
                .build());

        return saved;
    }

    /**
     * 다중 조건으로 마스터 포장 자재를 검색한다. 제조사 계정은 본인 회사 자재로 자동 필터링된다.
     *
     * @param username         요청 사용자 계정명
     * @param bomCode          BOM 코드 검색어
     * @param componentName    구성품명 검색어
     * @param type             자재 유형
     * @param detailedType     세부 유형
     * @param detailedMaterial 세부 재질
     * @param manufacturer     제조사명
     * @return 조건에 일치하는 마스터 포장 자재 목록
     */
    @Transactional(readOnly = true)
    public List<MasterPackagingMaterial> searchMaterials(String username, String bomCode, String componentName, String type, String detailedType, String detailedMaterial, String manufacturer) {
        User user = userRepository.findByUsername(username).orElseThrow();
        boolean isManufacturer = ManufacturerScope.isManufacturer(user);
        String companyFilter = isManufacturer ? companyFilterOf(user) : null;

        // 업체명을 볼 수 없는 계정의 업체명 검색 조건은 쓰지 않는다.
        if (!com.example.ims.config.VendorVisibility.allowed()) {
            manufacturer = null;
        }
        return materialRepository.searchMaterials(companyFilter, bomCode, componentName, type, detailedType, detailedMaterial, manufacturer);
    }

    /**
     * BOM 코드의 기존 등록 여부를 확인한다.
     *
     * @param bomCode 확인할 BOM 코드
     * @return 이미 존재하면 {@code true}, 아니면 {@code false}
     */
    @Transactional(readOnly = true)
    public boolean checkBomCodeExists(String bomCode) {
        return materialRepository.existsByBomCode(bomCode);
    }

    // --- Channel Sticker Image (Feature 8) ---
    /**
     * 등록된 모든 판매 채널 스티커 이미지 목록을 조회한다(캐시 적용).
     *
     * @return 채널 스티커 이미지 목록
     */
    @org.springframework.cache.annotation.Cacheable(value = "stickers", key = "'all'")
    @Transactional(readOnly = true)
    public List<ChannelStickerImage> getAllStickers() {
        return stickerRepository.findAll();
    }

    /**
     * 특정 판매 채널의 스티커 이미지를 조회한다.
     *
     * @param channel 판매 채널({@link SalesChannel})
     * @return 조회된 채널 스티커 이미지 Optional
     */
    @Transactional(readOnly = true)
    public Optional<ChannelStickerImage> getStickerByChannel(SalesChannel channel) {
        return stickerRepository.findByChannel(channel);
    }

    /**
     * 판매 채널 스티커 이미지를 저장하고 {@code stickers} 캐시를 무효화한다.
     *
     * @param sticker  저장할 스티커 이미지 엔티티
     * @param username 업로더 계정명
     * @return 저장된 채널 스티커 이미지 엔티티
     */
    @org.springframework.cache.annotation.CacheEvict(value = "stickers", allEntries = true)
    @Transactional
    public ChannelStickerImage saveSticker(ChannelStickerImage sticker, String username) {
        sticker.setUploadedBy(username);
        return stickerRepository.save(sticker);
    }

    private static String companyFilterOf(User user) {
        return ManufacturerScope.filterName(ManufacturerScope.companyName(user));
    }
}
