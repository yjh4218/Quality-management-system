package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 사용자 로그인·로그아웃·페이지 이동 이력을 저장하는 접속 로그 엔티티입니다.
 * [매핑 테이블명] `access_logs`
 * [주요 연관관계(FK)] 없음 (`username` 문자열 기반 조회)
 * [감사/동시성 정책] 불변 적재형 트래픽 로그 (보존기간 만료 시 스케줄러에 의해 배치 정리)
 */
@Entity
@Table(name = "access_logs")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccessLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String username;

    private String name;

    @Column(nullable = false)
    private String action; // LOGIN, LOGOUT, PAGE_MOVE

    private String pageUrl;
    private String pageName;

    private String ipAddress;
    private String userAgent;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
