package com.example.ims.repository;

import com.example.ims.entity.MailCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 동적 메일 발송 카테고리({@link MailCategory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link MailCategory} (`mail_categories`)
 * [주요 조회 정책] 논리 삭제(`deleted = false`) 제외 카테고리 코드 오름차순 목록 및 코드 단건 조회
 */
public interface MailCategoryRepository extends JpaRepository<MailCategory, Long> {
    /**
     * 논리 삭제되지 않은 전체 메일 카테고리 목록을 카테고리 코드 오름차순으로 조회합니다.
     *
     * @return 활성 메일 카테고리 목록
     */
    List<MailCategory> findByDeletedFalseOrderByCategoryCodeAsc();

    /**
     * 카테고리 코드로 논리 삭제되지 않은 메일 카테고리를 단건 조회합니다.
     *
     * @param categoryCode 메일 카테고리 코드
     * @return 메일 카테고리 (Optional)
     */
    Optional<MailCategory> findByCategoryCodeAndDeletedFalse(String categoryCode);
}
