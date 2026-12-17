package com.example.ims.repository;

import com.example.ims.entity.NotificationRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 전자결재·업무 이벤트 알림 규칙({@link NotificationRule}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link NotificationRule} (`notification_rules`)
 * [주요 조회 정책] 활성 규칙 전체 조회 및 이벤트 유형별 활성 규칙 조회
 */
@Repository
public interface NotificationRuleRepository extends JpaRepository<NotificationRule, Long> {
    /**
     * 활성화된(`isActive = true`) 모든 알림 규칙을 조회합니다.
     *
     * @return 활성 알림 규칙 목록
     */
    List<NotificationRule> findByIsActiveTrue();

    /**
     * 특정 이벤트 유형에 해당하며 활성화된(`isActive = true`) 알림 규칙을 조회합니다.
     *
     * @param eventType 업무 이벤트 유형 코드
     * @return 해당 이벤트의 활성 알림 규칙 목록
     */
    List<NotificationRule> findByEventTypeAndIsActiveTrue(String eventType);
}
