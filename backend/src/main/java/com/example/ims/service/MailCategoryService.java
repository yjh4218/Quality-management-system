package com.example.ims.service;

import com.example.ims.entity.MailCategory;
import com.example.ims.repository.MailCategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * <p>메일 카테고리(MailCategory) 및 사용 가능 치환 변수 메타데이터 관리 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 메일 발송 도메인별 카테고리(CLAIM, PRODUCTION_AUDIT 등)의 기본 시드 초기화, 목록/코드 조회, 저장 및 논리 삭제를 제공합니다.</li>
 *   <li>[주요 역할] 카테고리별 템플릿 치환 가능 변수({@code availableVariables}) 관리 및 중복 코드 검증을 수행합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 저장 및 논리 삭제({@code deleted = true}) 메서드는 {@code @Transactional}로 실행되며, 삭제되지 않은 카테고리만 조회합니다.</li>
 *   <li>[연관 컴포넌트] {@link MailCategoryRepository}</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class MailCategoryService {

    private final MailCategoryRepository repository;

    /**
     * 기본 메일 카테고리(CLAIM, PRODUCTION_AUDIT)가 존재하지 않을 경우 초기 데이터를 생성합니다.
     */
    public void initDefaultCategories() {
        // 1. 클레임 관리 기본 카테고리 시드 생성
        if (repository.findByCategoryCodeAndDeletedFalse("CLAIM").isEmpty()) {
            MailCategory claimCategory = MailCategory.builder()
                    .categoryCode("CLAIM")
                    .categoryName("클레임 관리")
                    .availableVariables("claimNumber:클레임 문서번호, productName:제품명, itemCode:품목코드, lotNumber:로트번호, occurrenceQty:접수수량, claimContent:클레임 내용, claimPhotos:클레임 사진들, claimLink:상세 보기 링크")
                    .build();
            repository.save(claimCategory);
        }

        // 2. 신제품 생산감리 기본 카테고리 시드 생성
        if (repository.findByCategoryCodeAndDeletedFalse("PRODUCTION_AUDIT").isEmpty()) {
            MailCategory auditCategory = MailCategory.builder()
                    .categoryCode("PRODUCTION_AUDIT")
                    .categoryName("신제품 생산감리")
                    .availableVariables("itemCode:품목코드, productName:제품명, productionAuditLink:생산감리 링크")
                    .build();
            repository.save(auditCategory);
        }
    }

    /**
     * 삭제되지 않은 모든 메일 카테고리를 코드 오름차순으로 조회합니다.
     *
     * @return 활성 메일 카테고리 목록
     */
    public List<MailCategory> getAllCategories() {
        return repository.findByDeletedFalseOrderByCategoryCodeAsc();
    }

    /**
     * 카테고리 코드로 활성 메일 카테고리를 조회합니다.
     *
     * @param code 카테고리 코드
     * @return 메일 카테고리 엔티티 (없으면 null)
     */
    public MailCategory getCategoryByCode(String code) {
        return repository.findByCategoryCodeAndDeletedFalse(code).orElse(null);
    }

    /**
     * 메일 카테고리를 신규 등록하거나 기존 카테고리명/변수 정보를 수정합니다.
     *
     * @param category 저장할 메일 카테고리 엔티티
     * @return 저장된 메일 카테고리 엔티티
     * @throws IllegalArgumentException 수정 대상이 없거나 신규 코드가 중복된 경우
     */
    @Transactional
    public MailCategory saveCategory(MailCategory category) {
        if (category.getId() != null) {
            MailCategory existing = repository.findById(category.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Category not found"));
            existing.setCategoryName(category.getCategoryName());
            existing.setAvailableVariables(category.getAvailableVariables());
            return repository.save(existing);
        }
        
        // If not duplicate, save it
        if (repository.findByCategoryCodeAndDeletedFalse(category.getCategoryCode()).isPresent()) {
            throw new IllegalArgumentException("이미 존재하는 카테고리 코드입니다.");
        }
        return repository.save(category);
    }

    /**
     * 메일 카테고리를 논리 삭제(deleted = true) 처리합니다.
     *
     * @param id 삭제할 메일 카테고리 ID
     */
    @Transactional
    public void deleteCategory(Long id) {
        MailCategory category = repository.findById(id).orElse(null);
        if (category != null) {
            category.setDeleted(true);
            repository.save(category);
        }
    }
}
