package com.example.ims.repository;

import com.example.ims.entity.PackagingSpaceRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 다국가 포장공간비율 법규 기준({@link PackagingSpaceRule}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingSpaceRule} (`packaging_space_rules`)
 * [주요 조회 정책] ID 오름차순 전체 규칙 조회 및 규칙 코드(`ruleKey`) 단건 조회
 */
public interface PackagingSpaceRuleRepository extends JpaRepository<PackagingSpaceRule, Long> {
    /**
     * 등록된 모든 포장공간비율 법규 기준을 ID 오름차순으로 조회합니다.
     *
     * @return ID 오름차순 정렬된 포장공간비율 규칙 목록
     */
    List<PackagingSpaceRule> findAllByOrderByIdAsc();

    /**
     * 고유 규칙 키(`ruleKey`)로 포장공간비율 법규 기준을 단건 조회합니다.
     *
     * @param ruleKey 법규 규칙 식별 키
     * @return 일치하는 포장공간비율 규칙 Optional
     */
    Optional<PackagingSpaceRule> findByRuleKey(String ruleKey);
}
