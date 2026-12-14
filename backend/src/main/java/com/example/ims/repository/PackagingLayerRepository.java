package com.example.ims.repository;

import com.example.ims.entity.PackagingLayer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 포장 구성품 계층(1차/2차/3차 포장 레이어 치수, {@link PackagingLayer}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingLayer} (`packaging_layers`)
 * [주요 조회 패턴] 구성품 ID 기준 포장 차수(`layerOrder`) 오름차순 조회
 */
public interface PackagingLayerRepository extends JpaRepository<PackagingLayer, Long> {
    List<PackagingLayer> findByComponentIdOrderByLayerOrderAsc(Long componentId);
}
