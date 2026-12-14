package com.example.ims.service;

import com.example.ims.entity.BomCategory;
import com.example.ims.repository.BomCategoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * BOM 분류 카테고리(BomCategory)의 조회, 등록, 수정 및 삭제를 담당하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 자재/부품 BOM 대분류·소분류 마스터 데이터를 캐시 기반으로 조회하고 변경 이력을 관리합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>활성 BOM 카테고리 및 전체 BOM 카테고리 목록 조회</li>
 *   <li>BOM 카테고리 신규 등록 및 수정</li>
 *   <li>BOM 카테고리 소프트 삭제(비활성화) 및 완전 삭제</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>{@code @Cacheable(value = "bomCategories")}로 조회 성능 최적화</li>
 *   <li>저장/삭제 시 {@code @CacheEvict(value = "bomCategories", allEntries = true)}로 캐시 일관성 유지</li>
 *   <li>모든 변경 작업에 대해 {@link com.example.ims.event.EntityChangeEvent} 발행</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link BomCategoryRepository}, {@link com.example.ims.repository.UserRepository}, {@link org.springframework.context.ApplicationEventPublisher}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BomCategoryService {

    private final BomCategoryRepository repository;
    private final com.example.ims.repository.UserRepository userRepository;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;

    /**
     * 활성 상태({@code active = true})인 BOM 카테고리 목록을 캐시하여 조회합니다.
     *
     * @return 활성 BOM 카테고리 목록
     */
    @org.springframework.cache.annotation.Cacheable(value = "bomCategories", key = "'active'")
    @Transactional(readOnly = true)
    public List<BomCategory> getAllActiveCategories() {
        return repository.findByActiveTrue();
    }

    /**
     * 비활성 항목을 포함한 전체 BOM 카테고리 목록을 캐시하여 조회합니다.
     *
     * @return 전체 BOM 카테고리 목록
     */
    @org.springframework.cache.annotation.Cacheable(value = "bomCategories", key = "'all'")
    @Transactional(readOnly = true)
    public List<BomCategory> getAllCategories() {
        return repository.findAll();
    }

    /**
     * BOM 카테고리를 등록하거나 수정하고 캐시를 무효화하며 변경 이벤트를 발행합니다.
     *
     * @param category 저장할 BOM 카테고리 엔티티
     * @param username 작업자 계정명
     * @return 저장된 BOM 카테고리 엔티티
     */
    @org.springframework.cache.annotation.CacheEvict(value = "bomCategories", allEntries = true)
    @Transactional
    public BomCategory saveCategory(BomCategory category, String username) {
        // 1. 작업자 정보 조회 및 감사 로그용 변경자 표기 생성
        com.example.ims.entity.User user = userRepository.findByUsername(username).orElseThrow();
        String modifierName = user.getName() + " (" + (user.getCompanyName() != null ? user.getCompanyName() : "시스템") + ")";
        
        // 2. 신규 등록 여부 판별 및 수정 전 스냅샷 확보
        boolean isNew = category.getId() == null;
        Object oldState = isNew ? null : repository.findById(category.getId()).orElse(null);
        
        // 3. BOM 카테고리 저장 및 변경 감사 이벤트 발행
        category.setUpdatedBy(username);
        BomCategory saved = repository.save(category);
        
        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("BOM_CATEGORY")
                .entityId(saved.getId())
                .action(isNew ? "CREATE" : "UPDATE")
                .modifier(modifierName)
                .description((isNew ? "BOM 유형 신규 등록: " : "BOM 유형 정보 수정: ") + saved.getMainType() + " > " + saved.getSubType())
                .oldEntity(oldState)
                .newEntity(saved)
                .build());
        
        return saved;
    }

    /**
     * BOM 카테고리를 비활성화(소프트 삭제)하고 캐시를 무효화합니다.
     *
     * @param id       비활성화할 카테고리 ID
     * @param username 작업자 계정명
     */
    @org.springframework.cache.annotation.CacheEvict(value = "bomCategories", allEntries = true)
    @Transactional
    public void softDelete(Long id, String username) {
        // 대상 카테고리가 존재하는 경우에만 비활성화(active = false) 및 DELETE 감사 이벤트 발행
        repository.findById(id).ifPresent(cat -> {
            com.example.ims.entity.User user = userRepository.findByUsername(username).orElseThrow();
            String modifierName = user.getName() + " (" + (user.getCompanyName() != null ? user.getCompanyName() : "시스템") + ")";
            
            cat.setActive(false);
            cat.setUpdatedBy(username);
            repository.save(cat);
            
            eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                    .entityType("BOM_CATEGORY")
                    .entityId(id)
                    .action("DELETE")
                    .modifier(modifierName)
                    .description("BOM 유형 비활성화: " + cat.getMainType() + " > " + cat.getSubType())
                    .oldEntity(cat)
                    .newEntity("-")
                    .build());
            
            log.info("BOM Category Soft Deleted: ID={}, By={}", id, username);
        });
    }

    /**
     * BOM 카테고리를 DB에서 영구 삭제하고 캐시를 무효화합니다.
     *
     * @param id       삭제할 카테고리 ID
     * @param username 작업자 계정명
     */
    @org.springframework.cache.annotation.CacheEvict(value = "bomCategories", allEntries = true)
    @Transactional
    public void hardDelete(Long id, String username) {
        // 1. 작업자 정보 조회
        com.example.ims.entity.User user = userRepository.findByUsername(username).orElseThrow();
        String modifierName = user.getName() + " (" + (user.getCompanyName() != null ? user.getCompanyName() : "시스템") + ")";
        
        // 2. 대상 존재 시 물리 삭제 및 HARD_DELETE 감사 이벤트 발행
        BomCategory category = repository.findById(id).orElse(null);
        if (category != null) {
            repository.delete(category);
            
            eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                    .entityType("BOM_CATEGORY")
                    .entityId(id)
                    .action("HARD_DELETE")
                    .modifier(modifierName)
                    .description("BOM 유형 완전 삭제: " + category.getMainType() + " > " + category.getSubType())
                    .oldEntity(category)
                    .newEntity("-")
                    .build());
            
            log.warn("BOM Category HARD Deleted: ID={}, By={}", id, username);
        }
    }
}
