package com.example.ims.repository;

import com.example.ims.entity.CapaActionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 시정·예방조치(CAPA) 세부 실행 항목({@link CapaActionItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CapaActionItem} (`capa_action_items`)
 * [주요 조회 패턴] 상위 CAPA ID 기준 조치 항목 조회 및 미완료 건수(`status != ...`) 집계
 */
@Repository
public interface CapaActionItemRepository extends JpaRepository<CapaActionItem, Long> {

    List<CapaActionItem> findByCapaRecordId(Long capaId);

    long countByCapaRecordIdAndStatusNot(Long capaId, String status);
}
