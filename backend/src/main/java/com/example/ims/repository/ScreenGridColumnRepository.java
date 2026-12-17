package com.example.ims.repository;

import com.example.ims.entity.ScreenGridColumn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * [기능 정의] 노코드 동적 화면 그리드 컬럼 정의({@link ScreenGridColumn}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ScreenGridColumn} (`screen_grid_columns`)
 * [주요 조회 정책] 화면 ID 기준 표시 순서(`displayOrder`) 오름차순 조회 및 화면 재구성 시 기존 컬럼 일괄 삭제
 */
@Repository
public interface ScreenGridColumnRepository extends JpaRepository<ScreenGridColumn, Long> {

    /**
     * 특정 동적 화면에 속한 그리드 컬럼 목록을 표시 순서 오름차순으로 조회합니다.
     *
     * @param screenId 동적 화면 ID
     * @return 표시 순서대로 정렬된 그리드 컬럼 목록
     */
    List<ScreenGridColumn> findByScreenIdOrderByDisplayOrderAsc(Long screenId);

    /**
     * 특정 동적 화면의 모든 그리드 컬럼 정의를 일괄 삭제합니다.
     *
     * @param screenId 동적 화면 ID
     */
    @Modifying
    @Transactional
    void deleteByScreenId(Long screenId);
}
