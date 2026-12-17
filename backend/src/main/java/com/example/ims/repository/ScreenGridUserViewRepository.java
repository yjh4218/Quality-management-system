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
 * [주요 조회 정책] 화면 및 사용자별 컬럼 순서(`columnOrder`) 오름차순 조회, 개인화 뷰 초기화 및 화면 삭제 시 일괄 정리
 */
@Repository
public interface ScreenGridUserViewRepository extends JpaRepository<ScreenGridUserView, Long> {

    /**
     * 특정 화면에 대한 사용자의 개인화 컬럼 설정 목록을 컬럼 순서 오름차순으로 조회합니다.
     *
     * @param screenId 동적 화면 ID
     * @param userId   사용자 ID
     * @return 컬럼 순서대로 정렬된 사용자 뷰 설정 목록
     */
    List<ScreenGridUserView> findByScreenIdAndUserIdOrderByColumnOrderAsc(Long screenId, Long userId);

    /**
     * 특정 화면과 사용자에 대한 개별 컬럼 개인화 설정을 단건 조회합니다.
     *
     * @param screenId 동적 화면 ID
     * @param userId   사용자 ID
     * @param columnId 그리드 컬럼 ID
     * @return 해당 컬럼의 사용자 뷰 설정(Optional)
     */
    Optional<ScreenGridUserView> findByScreenIdAndUserIdAndColumnId(Long screenId, Long userId, Long columnId);

    /**
     * 특정 화면에 대한 사용자의 모든 개인화 컬럼 설정을 삭제(초기화)합니다.
     *
     * @param screenId 동적 화면 ID
     * @param userId   사용자 ID
     */
    void deleteByScreenIdAndUserId(Long screenId, Long userId);

    /**
     * 특정 동적 화면이 삭제될 때 연관된 모든 사용자 개인화 뷰 설정을 일괄 삭제합니다.
     *
     * @param screenId 동적 화면 ID
     */
    @Modifying
    @Transactional
    void deleteByScreenId(Long screenId);
}
