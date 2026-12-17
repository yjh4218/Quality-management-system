package com.example.ims.repository;

import com.example.ims.entity.TraceabilityLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] LOT 간 투입-산출(Parent-Child) 양방향 추적 연결({@link TraceabilityLink}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link TraceabilityLink} (`traceability_links`)
 * [주요 조회 정책] 정방향(부모→자식)/역방향(자식→부모) 단건 및 다건 IN 조회, 부모-자식 연결 중복 여부 검증
 */
@Repository
public interface TraceabilityLinkRepository extends JpaRepository<TraceabilityLink, Long> {

    /**
     * 역방향 탐색: 자식 LOT 번호로 투입된 부모 LOT 연결 목록을 조회합니다.
     *
     * @param childBatchNumber 자식 배치번호
     * @return 해당 자식 LOT에 연결된 추적 링크 목록
     */
    // 역방향 탐색: 자식 LOT 번호로 투입된 부모 LOT들 조회
    List<TraceabilityLink> findByChildBatchNumber(String childBatchNumber);

    /**
     * 정방향 탐색: 부모 LOT 번호로 산출된 자식 LOT 연결 목록을 조회합니다.
     *
     * @param parentBatchNumber 부모 배치번호
     * @return 해당 부모 LOT에서 파생된 추적 링크 목록
     */
    // 정방향 탐색: 부모 LOT 번호로 산출된 자식 LOT들 조회
    List<TraceabilityLink> findByParentBatchNumber(String parentBatchNumber);

    /**
     * 여러 자식 LOT 번호 목록에 연결된 부모 LOT 추적 링크를 일괄(IN) 조회합니다.
     *
     * @param childBatchNumbers 자식 배치번호 목록
     * @return 조회된 추적 링크 목록
     */
    List<TraceabilityLink> findByChildBatchNumberIn(List<String> childBatchNumbers);

    /**
     * 여러 부모 LOT 번호 목록에 연결된 자식 LOT 추적 링크를 일괄(IN) 조회합니다.
     *
     * @param parentBatchNumbers 부모 배치번호 목록
     * @return 조회된 추적 링크 목록
     */
    List<TraceabilityLink> findByParentBatchNumberIn(List<String> parentBatchNumbers);

    /**
     * 특정 부모 LOT와 자식 LOT 간의 추적 연결이 이미 존재하는지 확인합니다.
     *
     * @param parentBatchNumber 부모 배치번호
     * @param childBatchNumber  자식 배치번호
     * @return 연결이 존재하면 true, 아니면 false
     */
    boolean existsByParentBatchNumberAndChildBatchNumber(String parentBatchNumber, String childBatchNumber);
}
