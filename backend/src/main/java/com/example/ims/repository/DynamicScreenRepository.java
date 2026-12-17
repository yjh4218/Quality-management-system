package com.example.ims.repository;

import com.example.ims.entity.DynamicScreen;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 노코드 동적 화면 메타데이터({@link DynamicScreen}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DynamicScreen} (`dynamic_screens`)
 * [주요 조회 정책] 화면 코드(`screenCode`) 단건 조회 및 활성 화면 최신순 조회
 */
@Repository
public interface DynamicScreenRepository extends JpaRepository<DynamicScreen, Long> {
    /**
     * 화면 코드로 동적 화면 메타데이터를 단건 조회합니다.
     *
     * @param screenCode 화면 고유 코드
     * @return 동적 화면 (Optional)
     */
    Optional<DynamicScreen> findByScreenCode(String screenCode);

    /**
     * 현재 활성화된 모든 동적 화면 목록을 조회합니다.
     *
     * @return 활성 동적 화면 목록
     */
    List<DynamicScreen> findByIsActiveTrue();

    /**
     * 현재 활성화된 동적 화면 목록을 생성일시 최신순으로 조회합니다.
     *
     * @return 생성일시 내림차순 활성 동적 화면 목록
     */
    List<DynamicScreen> findByIsActiveTrueOrderByCreatedAtDesc();
}
