package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 동적 화면 하위 모달/드로어 서브페이지 정의 엔티티
 * [매핑 테이블명] screen_sub_page
 * [주요 연관관계(FK)] DynamicScreen(parent_screen_id)
 * [감사/동시성 정책] 부모 동적 화면 구성 메타데이터
 */
@Entity
@Table(name = "screen_sub_page")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScreenSubPage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_screen_id", nullable = false)
    private DynamicScreen parentScreen;

    @Builder.Default
    @Column(name = "page_type", length = 20)
    private String pageType = "MODAL";

    @Column(name = "button_label", length = 50)
    private String buttonLabel;
}
