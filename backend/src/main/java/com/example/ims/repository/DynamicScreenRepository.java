package com.example.ims.repository;

import com.example.ims.entity.DynamicScreen;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 노코드 동적 화면 메타데이터({@link DynamicScreen}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DynamicScreen} (`dynamic_screens`)
 * [주요 조회 패턴] 화면 코드(`screenCode`) 단건 조회 및 활성 화면 최신순 조회
 */
@Repository
public interface DynamicScreenRepository extends JpaRepository<DynamicScreen, Long> {
    Optional<DynamicScreen> findByScreenCode(String screenCode);
    List<DynamicScreen> findByIsActiveTrue();
    List<DynamicScreen> findByIsActiveTrueOrderByCreatedAtDesc();
}
