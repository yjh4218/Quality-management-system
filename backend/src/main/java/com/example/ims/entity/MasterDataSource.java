package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 노코드 동적 화면 빌더에서 사용하는 관계형 마스터 데이터 소스 정의 엔티티입니다.
 * [매핑 테이블명] `master_data_source`
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] `source_key` 유니크 제약 및 검색 API 엔드포인트 메타데이터 관리
 */
@Entity
@Table(name = "master_data_source", indexes = {
    @Index(name = "idx_master_data_source_key", columnList = "source_key", unique = true)
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MasterDataSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_key", unique = true, nullable = false, length = 50)
    private String sourceKey;

    @Column(name = "source_table", nullable = false, length = 100)
    private String sourceTable;

    @Column(name = "value_field", nullable = false, length = 50)
    private String valueField;

    @Column(name = "display_field", nullable = false, length = 50)
    private String displayField;

    @Column(name = "search_api_endpoint", nullable = false, length = 200)
    private String searchApiEndpoint;

    @Column(length = 200)
    private String description;
}
