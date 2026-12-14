package com.example.ims.repository;

import com.example.ims.entity.MasterDataSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * [기능 정의] 동적 화면 관계형 마스터 데이터 소스({@link MasterDataSource}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link MasterDataSource} (`master_data_sources`)
 * [주요 조회 패턴] 소스 키(`sourceKey`) 단건 조회
 */
@Repository
public interface MasterDataSourceRepository extends JpaRepository<MasterDataSource, Long> {
    Optional<MasterDataSource> findBySourceKey(String sourceKey);
}
