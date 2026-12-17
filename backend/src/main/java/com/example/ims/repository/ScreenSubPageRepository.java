package com.example.ims.repository;

import com.example.ims.entity.ScreenSubPage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 노코드 동적 화면 상세/등록 하위 페이지({@link ScreenSubPage}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ScreenSubPage} (`screen_sub_pages`)
 * [주요 조회 정책] 상위 동적 화면 ID(`parentScreenId`) 기준 하위 페이지 목록 조회
 */
@Repository
public interface ScreenSubPageRepository extends JpaRepository<ScreenSubPage, Long> {

    /**
     * 상위 동적 화면에 연결된 하위 페이지 목록을 조회합니다.
     *
     * @param parentScreenId 상위 동적 화면 ID
     * @return 해당 상위 화면에 속한 하위 페이지 목록
     */
    List<ScreenSubPage> findByParentScreenId(Long parentScreenId);
}
