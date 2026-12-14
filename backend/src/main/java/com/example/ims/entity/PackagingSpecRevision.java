package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

/**
 * [기능 정의] 포장사양서 개정 이력(Sheet 1 개정 내역) 엔티티
 * [매핑 테이블명] packaging_spec_revisions
 * [주요 연관관계(FK)] PackagingSpecification(packaging_spec_id)
 * [감사/동시성 정책] 개정 차수별 변경 내역 불변 이력 관리
 */
@Entity
@Table(name = "packaging_spec_revisions")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PackagingSpecRevision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "spec_id", nullable = false)
    private Long specId; // 연관 포장사양 ID

    private Integer revisionNo;         // NO. (개정 번호)
    private String content;             // 개정 내용
    private LocalDate revisionDate;     // 개정일
    private String revisionAuthor;      // 개정자
}
