package com.example.ims.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * [기능 정의] QMS 공통 비동기 알림 발송을 위해 발행되는 도메인 이벤트 DTO.
 * [주요 역할]
 * - 이벤트 유형(`eventType`) 또는 도메인/액션(`sourceDomain`, `sourceAction`) 정보를 담아 알림 리스너로 전달합니다.
 * - 알림 제목, 본문, 카테고리, 대상 제조사명(`companyName`), 이동 링크(`linkUrl`)를 포함합니다.
 * [트랜잭션/보안/성능 정책]
 * - 불변 필드(`final`) 기반의 경량 이벤트 객체로 비동기 스레드 풀 전달에 적합합니다.
 * [연관 컴포넌트] {@link NotificationEventListener}
 */
@Getter
@AllArgsConstructor
@Builder
public class NotificationEvent {
    private final String eventType;
    private final String sourceDomain;
    private final String sourceAction;
    private final String title;
    private final String message;
    private final String category;
    private final String companyName;
    private final String linkUrl;
    /** 제조사 역할 알림을 회사 구분 없이 보낸다(전체 공지). */
    private final boolean allManufacturers;
    /** 제조사 역할 알림을 업체별로 보낼 때의 회사명. 없으면 companyName 을 쓴다. */
    private final java.util.List<String> manufacturerNames;
}
