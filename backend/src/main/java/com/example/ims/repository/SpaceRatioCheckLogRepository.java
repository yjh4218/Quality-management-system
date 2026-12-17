package com.example.ims.repository;

import com.example.ims.entity.SpaceRatioCheckLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * [기능 정의] 포장공간비율 검증 이력 로그({@link SpaceRatioCheckLog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link SpaceRatioCheckLog} (`space_ratio_check_logs`)
 * [주요 조회 정책] 품목코드별 페이징 조회 및 전체 검증 이력 검증 일시(`checkedAt`) 내림차순 페이징 조회
 */
public interface SpaceRatioCheckLogRepository extends JpaRepository<SpaceRatioCheckLog, Long> {

    /**
     * 특정 품목코드에 대한 포장공간비율 검증 이력을 페이징 조회합니다.
     *
     * @param itemCode 품목코드
     * @param pageable 페이징 및 정렬 정보
     * @return 해당 품목의 검증 이력 페이지
     */
    Page<SpaceRatioCheckLog> findByItemCode(String itemCode, Pageable pageable);

    /**
     * 전체 포장공간비율 검증 이력을 검증 일시(`checkedAt`) 내림차순(최신순)으로 페이징 조회합니다.
     *
     * @param pageable 페이징 정보
     * @return 최신순으로 정렬된 전체 검증 이력 페이지
     */
    Page<SpaceRatioCheckLog> findAllByOrderByCheckedAtDesc(Pageable pageable);
}
