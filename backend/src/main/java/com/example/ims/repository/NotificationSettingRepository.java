package com.example.ims.repository;

import com.example.ims.entity.NotificationSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * [기능 정의] 이벤트 유형별 역할 알림 수신 설정({@link NotificationSetting}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link NotificationSetting} (`notification_settings`)
 * [주요 조회 패턴] 이벤트 유형 단건 조회/중복 확인, 도메인·액션별 설정 목록 조회
 */
public interface NotificationSettingRepository extends JpaRepository<NotificationSetting, Long> {
    Optional<NotificationSetting> findByEventType(String eventType);
    boolean existsByEventType(String eventType);
    java.util.List<NotificationSetting> findBySourceDomain(String sourceDomain);
    java.util.List<NotificationSetting> findBySourceDomainAndSourceAction(String sourceDomain, String sourceAction);
}
