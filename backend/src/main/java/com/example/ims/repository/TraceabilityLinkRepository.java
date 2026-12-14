package com.example.ims.repository;

import com.example.ims.entity.TraceabilityLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] LOT 간 투입-산출(Parent-Child) 양방향 추적 연결({@link TraceabilityLink}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link TraceabilityLink} (`traceability_links`)
 * [주요 조회 패턴] 정방향(부모→자식)/역방향(자식→부모) 단건 및 다건 IN 조회, 중복 연결 검증
 */
@Repository
public interface TraceabilityLinkRepository extends JpaRepository<TraceabilityLink, Long> {

    // 역방향 탐색: 자식 LOT 번호로 투입된 부모 LOT들 조회
    List<TraceabilityLink> findByChildBatchNumber(String childBatchNumber);

    // 정방향 탐색: 부모 LOT 번호로 산출된 자식 LOT들 조회
    List<TraceabilityLink> findByParentBatchNumber(String parentBatchNumber);

    List<TraceabilityLink> findByChildBatchNumberIn(List<String> childBatchNumbers);

    List<TraceabilityLink> findByParentBatchNumberIn(List<String> parentBatchNumbers);

    boolean existsByParentBatchNumberAndChildBatchNumber(String parentBatchNumber, String childBatchNumber);
}
