package com.example.ims.repository;

import com.example.ims.entity.SalesChannel;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * [기능 정의] 유통채널 마스터({@link SalesChannel}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link SalesChannel} (`sales_channels`)
 * [주요 조회 패턴] 채널명 단건 조회(소프트 삭제 제외 포함), 중복 확인 및 활성 채널 목록 조회
 */
public interface SalesChannelRepository extends JpaRepository<SalesChannel, Long> {
    Optional<SalesChannel> findByName(String name);
    Optional<SalesChannel> findByNameAndIsDeletedFalse(String name);
    boolean existsByName(String name);
    java.util.List<SalesChannel> findByActiveTrue();
}
