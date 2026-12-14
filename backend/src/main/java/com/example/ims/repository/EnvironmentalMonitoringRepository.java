package com.example.ims.repository;

import com.example.ims.entity.EnvironmentalArea;
import com.example.ims.entity.EnvironmentalMonitoring;
import com.example.ims.entity.EnvironmentalStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 청정실·작업환경 모니터링({@link EnvironmentalMonitoring}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link EnvironmentalMonitoring} (`environmental_monitorings`)
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외, 구역별 최신순 조회, 일탈 상태 건수 집계 및 Specification 동적 검색
 */
@Repository
public interface EnvironmentalMonitoringRepository extends JpaRepository<EnvironmentalMonitoring, Long>, JpaSpecificationExecutor<EnvironmentalMonitoring> {

    Optional<EnvironmentalMonitoring> findByMonitoringNumber(String monitoringNumber);

    Optional<EnvironmentalMonitoring> findTopByMonitoringNumberStartingWithOrderByMonitoringNumberDesc(String prefix);

    List<EnvironmentalMonitoring> findAllByIsDeletedFalseOrderByMonitoringDateDesc();

    List<EnvironmentalMonitoring> findAllByAreaAndIsDeletedFalseOrderByMonitoringDateDesc(EnvironmentalArea area);

    long countByStatusAndIsDeletedFalse(EnvironmentalStatus status);

    long countByStatusInAndMonitoringDateAfterAndIsDeletedFalse(List<EnvironmentalStatus> statuses, LocalDateTime afterDate);
}
