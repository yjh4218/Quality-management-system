package com.example.ims.repository;

import com.example.ims.entity.NotificationSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * [기능 정의] 이벤트 유형별 역할 알림 수신 설정({@link NotificationSetting}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link NotificationSetting} (`notification_settings`)
 * [주요 조회 정책] 이벤트 유형 단건 조회/중복 확인, 도메인·액션별 설정 목록 조회
 */
public interface NotificationSettingRepository extends JpaRepository<NotificationSetting, Long> {
    /**
     * 이벤트 유형 코드로 알림 수신 설정을 단건 조회합니다.
     *
     * @param eventType 이벤트 유형 코드
     * @return 알림 수신 설정 Optional
     */
    Optional<NotificationSetting> findByEventType(String eventType);

    /**
     * 지정된 이벤트 유형 코드의 알림 설정 존재 여부를 확인합니다.
     *
     * @param eventType 이벤트 유형 코드
     * @return 존재하면 true, 아니면 false
     */
    boolean existsByEventType(String eventType);

    /**
     * 원본 도메인별 알림 수신 설정 목록을 조회합니다.
     *
     * @param sourceDomain 원본 업무 도메인명
     * @return 해당 도메인의 알림 수신 설정 목록
     */
    java.util.List<NotificationSetting> findBySourceDomain(String sourceDomain);

    /**
     * 원본 도메인 및 액션 조합으로 알림 수신 설정 목록을 조회합니다.
     *
     * @param sourceDomain 원본 업무 도메인명
     * @param sourceAction 원본 업무 액션명
     * @return 조건에 일치하는 알림 수신 설정 목록
     */
    java.util.List<NotificationSetting> findBySourceDomainAndSourceAction(String sourceDomain, String sourceAction);
}
