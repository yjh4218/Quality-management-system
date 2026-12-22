package com.example.ims.repository;

import com.example.ims.entity.CapaActionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 시정·예방조치(CAPA) 세부 실행 항목({@link CapaActionItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CapaActionItem} (`capa_action_items`)
 * [주요 조회 정책] 상위 CAPA ID 기준 조치 항목 조회 및 미완료 건수(`status != ...`) 집계
 */
@Repository
public interface CapaActionItemRepository extends JpaRepository<CapaActionItem, Long> {

    /**
     * 상위 CAPA ID에 속한 세부 실행 항목 목록을 조회합니다.
     *
     * @param capaId 상위 CAPA 식별자
     * @return CAPA 실행 항목 목록
     */
    List<CapaActionItem> findByCapaRecordId(Long capaId);

    /**
     * 상위 CAPA ID 기준으로 특정 상태가 아닌(예: 미완료) 실행 항목 건수를 집계합니다.
     *
     * @param capaId 상위 CAPA 식별자
     * @param status 제외할 상태 코드
     * @return 해당 상태가 아닌 실행 항목 건수
     */
    long countByCapaRecordIdAndStatusNotIn(Long capaId, java.util.Collection<String> statuses);
}
