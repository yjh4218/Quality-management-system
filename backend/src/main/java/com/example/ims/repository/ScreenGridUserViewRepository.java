package com.example.ims.repository;

import com.example.ims.entity.ScreenGridUserView;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 동적 화면 사용자별 개인화 컬럼 뷰({@link ScreenGridUserView}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ScreenGridUserView} (`screen_grid_user_views`)
 * [주요 조회 패턴] 화면+사용자별 컬럼 순서 조회, 초기화 삭제 및 화면 삭제 시 일괄 정리
 */
@Repository
public interface ScreenGridUserViewRepository extends JpaRepository<ScreenGridUserView, Long> {
    List<ScreenGridUserView> findByScreenIdAndUserIdOrderByColumnOrderAsc(Long screenId, Long userId);
    Optional<ScreenGridUserView> findByScreenIdAndUserIdAndColumnId(Long screenId, Long userId, Long columnId);
    void deleteByScreenIdAndUserId(Long screenId, Long userId);

    @Modifying
    @Transactional
    void deleteByScreenId(Long screenId);
}
