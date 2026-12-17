package com.example.ims.repository;

import com.example.ims.entity.PackagingMethodImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * [기능 정의] 포장사양서 포장방법/적재 예시 이미지({@link PackagingMethodImage}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link PackagingMethodImage} (`packaging_method_images`)
 * [주요 조회 정책] 논리 삭제(`deletedAt IS NULL`) 제외 사양서 ID 단건/일괄 표시순서 오름차순 조회
 */
public interface PackagingMethodImageRepository extends JpaRepository<PackagingMethodImage, Long> {

    // 논리 삭제(deletedAt IS NULL) 제외 후 displayOrder 오름차순 정렬
    /**
     * 특정 포장사양서 ID에 속하며 논리 삭제되지 않은(`deletedAt IS NULL`) 포장방법/적재 예시 이미지를
     * 표시순서(`displayOrder`) 오름차순으로 조회합니다.
     *
     * @param specId 포장사양서 ID
     * @return 표시순서 오름차순 정렬된 활성 이미지 목록
     */
    @Query("SELECT p FROM PackagingMethodImage p WHERE p.packagingSpecId = :specId AND (p.deletedAt IS NULL) ORDER BY p.displayOrder ASC")
    List<PackagingMethodImage> findActiveBySpecId(@Param("specId") Long specId);

    /**
     * 여러 포장사양서 ID 목록에 속하며 논리 삭제되지 않은(`deletedAt IS NULL`) 포장방법/적재 예시 이미지를
     * 표시순서(`displayOrder`) 오름차순으로 일괄 조회합니다.
     *
     * @param specIds 포장사양서 ID 목록
     * @return 표시순서 오름차순 정렬된 활성 이미지 목록
     */
    @Query("SELECT p FROM PackagingMethodImage p WHERE p.packagingSpecId IN :specIds AND (p.deletedAt IS NULL) ORDER BY p.displayOrder ASC")
    List<PackagingMethodImage> findActiveBySpecIds(@Param("specIds") List<Long> specIds);
}

