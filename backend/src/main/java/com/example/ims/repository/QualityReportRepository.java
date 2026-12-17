package com.example.ims.repository;

import com.example.ims.entity.QualityReport;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * [기능 정의] 입고 품질 검사 성적서 리포트({@link QualityReport}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link QualityReport} (`quality_reports`)
 * [주요 조회 정책] WMS 입고 ID 기준 품질 리포트 단건 조회
 */
public interface QualityReportRepository extends JpaRepository<QualityReport, Long> {
    /**
     * WMS 입고 ID(`wmsInboundId`)에 연결된 입고 품질 검사 리포트를 단건 조회합니다.
     *
     * @param wmsInboundId WMS 입고 식별 ID
     * @return 일치하는 품질 리포트 Optional
     */
    Optional<QualityReport> findByWmsInboundId(Long wmsInboundId);
}
