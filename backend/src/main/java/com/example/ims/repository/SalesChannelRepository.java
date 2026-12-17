package com.example.ims.repository;

import com.example.ims.entity.SalesChannel;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * [기능 정의] 유통채널 마스터({@link SalesChannel}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link SalesChannel} (`sales_channels`)
 * [주요 조회 정책] 채널명 단건 조회(소프트 삭제 `isDeleted = false` 제외 포함), 중복 확인 및 활성 채널 목록 조회
 */
public interface SalesChannelRepository extends JpaRepository<SalesChannel, Long> {
    /**
     * 유통채널명으로 채널 엔티티를 단건 조회합니다.
     *
     * @param name 유통채널명
     * @return 일치하는 유통채널 Optional
     */
    Optional<SalesChannel> findByName(String name);

    /**
     * 소프트 삭제(`isDeleted = false`)되지 않은 유통채널을 채널명으로 단건 조회합니다.
     *
     * @param name 유통채널명
     * @return 활성(미삭제) 유통채널 Optional
     */
    Optional<SalesChannel> findByNameAndIsDeletedFalse(String name);

    /**
     * 동일한 유통채널명의 존재 여부를 확인합니다.
     *
     * @param name 유통채널명
     * @return 존재 여부
     */
    boolean existsByName(String name);

    /**
     * 활성 상태(`active = true`)인 전체 유통채널 목록을 조회합니다.
     *
     * @return 활성 유통채널 목록
     */
    java.util.List<SalesChannel> findByActiveTrue();
}
