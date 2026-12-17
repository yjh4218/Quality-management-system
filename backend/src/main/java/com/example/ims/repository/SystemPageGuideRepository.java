package com.example.ims.repository;

import com.example.ims.entity.SystemPageGuide;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * [기능 정의] 화면별 사용자 도움말 가이드({@link SystemPageGuide}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link SystemPageGuide} (`system_page_guides`)
 * [주요 조회 정책] 페이지 식별 키(`pageKey`) 기준 단건 조회
 */
public interface SystemPageGuideRepository extends JpaRepository<SystemPageGuide, Long> {

    /**
     * 페이지 식별 키(`pageKey`)로 화면 도움말 가이드를 단건 조회합니다.
     *
     * @param pageKey 페이지 식별 키
     * @return 화면 도움말 가이드 엔티티(Optional)
     */
    Optional<SystemPageGuide> findByPageKey(String pageKey);
}
