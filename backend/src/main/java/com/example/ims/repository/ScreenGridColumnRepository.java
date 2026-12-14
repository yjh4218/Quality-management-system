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
 * [주요 조회 패턴] 화면 ID 기준 표시순서 오름차순 조회 및 화면 수정 시 기존 컬럼 일괄 삭제
 */
@Repository
public interface ScreenGridColumnRepository extends JpaRepository<ScreenGridColumn, Long> {
    List<ScreenGridColumn> findByScreenIdOrderByDisplayOrderAsc(Long screenId);

    @Modifying
    @Transactional
    void deleteByScreenId(Long screenId);
}
