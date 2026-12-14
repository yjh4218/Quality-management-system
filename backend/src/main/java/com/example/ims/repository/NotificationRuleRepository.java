package com.example.ims.repository;

import com.example.ims.entity.NotificationRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 전자결재·업무 이벤트 알림 규칙({@link NotificationRule}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link NotificationRule} (`notification_rules`)
 * [주요 조회 패턴] 활성 규칙 전체 조회 및 이벤트 유형별 활성 규칙 조회
 */
@Repository
public interface NotificationRuleRepository extends JpaRepository<NotificationRule, Long> {
    List<NotificationRule> findByIsActiveTrue();
    List<NotificationRule> findByEventTypeAndIsActiveTrue(String eventType);
}
