package com.example.ims.service;

import com.example.ims.entity.AnnouncementCategory;
import com.example.ims.repository.AnnouncementCategoryRepository;
import com.example.ims.repository.AnnouncementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 전체공지사항 카테고리(AnnouncementCategory)를 관리하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 공지사항 분류용 카테고리의 조회, 등록, 수정 및 소프트 삭제를 처리합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>활성 카테고리 정렬 순서 기반 목록 및 단건 조회</li>
 *   <li>카테고리 생성 시 명칭 필수 검증</li>
 *   <li>카테고리 수정(이름, 색상, 굵기, 정렬 순서)</li>
 *   <li>소프트 삭제 및 기존 공지사항의 참조 카테고리 ID 정리</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)} 적용</li>
 *   <li>변경 메서드는 {@code @Transactional} 적용</li>
 *   <li>물리 삭제 대신 {@code deleted = true} 소프트 삭제 정책 적용</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link AnnouncementCategoryRepository}, {@link AnnouncementRepository}</p>
 */
@Service
@RequiredArgsConstructor
public class AnnouncementCategoryService {

    private final AnnouncementCategoryRepository categoryRepository;
    private final AnnouncementRepository announcementRepository;

    /**
     * 삭제되지 않은 모든 공지 카테고리를 정렬 순서(sortOrder) 오름차순으로 조회합니다.
     *
     * @return 활성 공지 카테고리 목록
     */
    @Transactional(readOnly = true)
    public List<AnnouncementCategory> getAllCategories() {
        return categoryRepository.findByIsDeletedFalseOrderBySortOrderAsc();
    }

    /**
     * ID로 활성 공지 카테고리를 단건 조회합니다.
     *
     * @param id 카테고리 ID
     * @return 조회된 카테고리 엔티티
     * @throws IllegalArgumentException 존재하지 않거나 삭제된 카테고리인 경우
     */
    @Transactional(readOnly = true)
    public AnnouncementCategory getCategoryById(Long id) {
        return categoryRepository.findById(id)
                .filter(c -> !c.isDeleted())
                .orElseThrow(() -> new IllegalArgumentException("Category not found or deleted with ID: " + id));
    }

    /**
     * 신규 공지 카테고리를 생성합니다.
     *
     * @param category 생성할 카테고리 정보
     * @return 저장된 카테고리 엔티티
     * @throws IllegalArgumentException 카테고리명이 비어 있는 경우
     */
    @Transactional
    public AnnouncementCategory createCategory(AnnouncementCategory category) {
        // 1. 카테고리 명칭 필수 입력 검증
        if (category.getName() == null || category.getName().trim().isEmpty()) {
            throw new IllegalArgumentException("Category name cannot be empty");
        }
        // 2. 신규 카테고리 저장
        return categoryRepository.save(category);
    }

    /**
     * 기존 공지 카테고리의 표시 속성 및 정렬 순서를 수정합니다.
     *
     * @param id      수정할 카테고리 ID
     * @param details 수정할 카테고리 세부 정보
     * @return 수정된 카테고리 엔티티
     */
    @Transactional
    public AnnouncementCategory updateCategory(Long id, AnnouncementCategory details) {
        // 1. 활성 카테고리 존재 여부 확인
        AnnouncementCategory category = getCategoryById(id);
        
        // 2. 유효한 명칭·색상·굵기·정렬 순서 반영
        if (details.getName() != null && !details.getName().trim().isEmpty()) {
            category.setName(details.getName());
        }
        if (details.getColor() != null && !details.getColor().trim().isEmpty()) {
            category.setColor(details.getColor());
        }
        category.setBold(details.isBold());
        category.setSortOrder(details.getSortOrder());
        
        // 3. 수정 내용 저장
        return categoryRepository.save(category);
    }

    /**
     * 공지 카테고리를 소프트 삭제하고, 해당 카테고리를 참조하던 공지사항의 카테고리 ID를 초기화합니다.
     *
     * @param id 삭제할 카테고리 ID
     */
    @Transactional
    public void deleteCategory(Long id) {
        // 1. 카테고리 논리 삭제(deleted = true) 플래그 처리
        AnnouncementCategory category = getCategoryById(id);
        category.setDeleted(true);
        categoryRepository.save(category);
        
        // 2. 해당 카테고리를 참조하던 공지사항의 category_id 일괄 null 정리
        // Clean up referenced announcements
        announcementRepository.clearCategoryId(id);
    }
}
