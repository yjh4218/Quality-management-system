package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 화면별 사용자 가이드 및 도움말 콘텐츠 엔티티
 * [매핑 테이블명] system_page_guides
 * [주요 연관관계(FK)] 독립 설정 테이블 (pageKey 유니크)
 * [감사/동시성 정책] @UpdateTimestamp / @CreationTimestamp 기반 수정 이력 관리
 */
@Entity
@Table(name = "system_page_guides")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SystemPageGuide {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String pageKey;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String sectionsJson;

    @Column(columnDefinition = "TEXT")
    private String content;

    private String updatedBy;

    @org.hibernate.annotations.UpdateTimestamp
    private LocalDateTime updatedAt;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
