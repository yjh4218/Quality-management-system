package com.example.ims.repository;

import com.example.ims.entity.PackagingSpecRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * [기능 정의] 포장사양서 개정 이력({@link PackagingSpecRevision}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingSpecRevision} (`packaging_spec_revisions`)
 * [주요 조회 정책] 사양서 ID별 개정 이력 조회 및 사양서별 일괄 삭제
 */
public interface PackagingSpecRevisionRepository extends JpaRepository<PackagingSpecRevision, Long> {
    /**
     * 특정 포장사양서 ID에 속한 개정 이력 목록을 조회합니다.
     *
     * @param specId 포장사양서 ID
     * @return 해당 사양서의 개정 이력 목록
     */
    List<PackagingSpecRevision> findBySpecId(Long specId);

    /**
     * 특정 포장사양서 ID에 속한 모든 개정 이력을 삭제합니다.
     *
     * @param specId 삭제할 대상 포장사양서 ID
     */
    void deleteBySpecId(Long specId);
}
