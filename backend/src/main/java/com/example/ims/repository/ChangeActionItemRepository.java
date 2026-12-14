package com.example.ims.repository;

import com.example.ims.entity.ChangeActionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 변경관리(Change Control) 실행 조치항목({@link ChangeActionItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ChangeActionItem} (`change_action_items`)
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외, 변경요청 ID별 실행 순서(`actionOrder`) 오름차순 조회 및 상태별 건수 집계
 */
@Repository
public interface ChangeActionItemRepository extends JpaRepository<ChangeActionItem, Long> {

    List<ChangeActionItem> findByChangeRequestIdAndIsDeletedFalseOrderByActionOrderAsc(Long changeRequestId);

    Optional<ChangeActionItem> findByIdAndIsDeletedFalse(Long id);

    long countByChangeRequestIdAndIsDeletedFalse(Long changeRequestId);

    long countByChangeRequestIdAndStatusAndIsDeletedFalse(Long changeRequestId, String status);
}
