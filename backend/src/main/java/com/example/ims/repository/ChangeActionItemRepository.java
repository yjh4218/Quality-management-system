package com.example.ims.repository;

import com.example.ims.entity.ChangeActionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 변경관리(Change Control) 실행 조치항목({@link ChangeActionItem}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ChangeActionItem} (`change_action_items`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외, 변경요청 ID별 실행 순서(`actionOrder`) 오름차순 조회 및 상태별 건수 집계
 */
@Repository
public interface ChangeActionItemRepository extends JpaRepository<ChangeActionItem, Long> {

    /**
     * 변경요청 ID에 속한 활성(`isDeleted = false`) 실행 조치항목을 실행 순서(`actionOrder`) 오름차순으로 조회합니다.
     *
     * @param changeRequestId 변경요청 식별자
     * @return 실행 순서 오름차순으로 정렬된 활성 조치항목 목록
     */
    List<ChangeActionItem> findByChangeRequestIdAndIsDeletedFalseOrderByActionOrderAsc(Long changeRequestId);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 변경관리 조치항목을 ID로 단건 조회합니다.
     *
     * @param id 조치항목 식별자
     * @return 활성 조치항목(없으면 빈 Optional)
     */
    Optional<ChangeActionItem> findByIdAndIsDeletedFalse(Long id);

    /**
     * 변경요청 ID에 속한 활성(`isDeleted = false`) 조치항목 전체 건수를 집계합니다.
     *
     * @param changeRequestId 변경요청 식별자
     * @return 활성 조치항목 건수
     */
    long countByChangeRequestIdAndIsDeletedFalse(Long changeRequestId);

    /**
     * 변경요청 ID와 상태 기준으로 활성(`isDeleted = false`) 조치항목 건수를 집계합니다.
     *
     * @param changeRequestId 변경요청 식별자
     * @param status          조치항목 상태
     * @return 해당 상태의 활성 조치항목 건수
     */
    long countByChangeRequestIdAndStatusAndIsDeletedFalse(Long changeRequestId, String status);
}
