package com.example.ims.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * [기능 정의] 엔티티 생성/수정/삭제 시 감사 로그(AuditLog) 기록을 위해 발행되는 도메인 이벤트 DTO.
 * [주요 역할]
 * - 비즈니스 서비스와 감사 로그 서비스(`AuditLogService`) 간의 직접 결합을 제거(Decoupling)합니다.
 * - 변경 전/후 엔티티 스냅샷, 변경 상세 내역, 수정자 식별 정보를 이벤트 리스너로 전달합니다.
 * [트랜잭션/보안/성능 정책]
 * - 불변 필드(`final`)와 `@Builder`로 구성되어 비동기 이벤트 리스너 간 스레드 안전성을 보장합니다.
 * [연관 컴포넌트] {@link org.springframework.context.ApplicationEventPublisher}
 */
@Getter
@AllArgsConstructor
@Builder
public class EntityChangeEvent {
    private final String entityType;
    private final Long entityId;
    private final String action;
    private final String modifier; // Login ID (Backward compatibility)
    private final Long modifierId;
    private final String modifierUsername;
    private final String modifierName;
    private final String modifierCompany;
    private final String description;
    private final Object oldEntity;
    private final Object newEntity;
    private final String changeDetail;
}
