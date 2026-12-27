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
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외, 구역별 최신순 조회, 일탈 상태 건수 집계 및 Specification 동적 검색
 */
@Repository
public interface EnvironmentalMonitoringRepository extends JpaRepository<EnvironmentalMonitoring, Long>, JpaSpecificationExecutor<EnvironmentalMonitoring> {

    /**
     * 모니터링 번호로 환경 모니터링 기록을 단건 조회합니다.
     *
     * @param monitoringNumber 모니터링 번호
     * @return 환경 모니터링 기록 (Optional)
     */
    Optional<EnvironmentalMonitoring> findByMonitoringNumber(String monitoringNumber);

    /**
     * 지정된 접두사로 시작하는 모니터링 번호 중 가장 큰(최신) 번호의 기록을 조회합니다.
     *
     * @param prefix 모니터링 번호 접두사
     * @return 최신 번호의 환경 모니터링 기록 (Optional)
     */
    Optional<EnvironmentalMonitoring> findTopByMonitoringNumberStartingWithOrderByMonitoringNumberDesc(String prefix);

    /**
     * 삭제되지 않은 전체 환경 모니터링 기록을 모니터링 일시 최신순으로 조회합니다.
     *
     * @return 모니터링 일시 내림차순 기록 목록
     */
    List<EnvironmentalMonitoring> findAllByIsDeletedFalseOrderByMonitoringDateDesc();

    /**
     * 특정 청정실/작업 구역의 삭제되지 않은 모니터링 기록을 모니터링 일시 최신순으로 조회합니다.
     *
     * @param area 환경 모니터링 구역
     * @return 구역별 모니터링 기록 목록
     */
    List<EnvironmentalMonitoring> findAllByAreaAndIsDeletedFalseOrderByMonitoringDateDesc(EnvironmentalArea area);

    /**
     * 삭제되지 않은 기록 중 지정된 판정 상태(정상/경고/일탈 등)에 해당하는 건수를 집계합니다.
     *
     * @param status 환경 모니터링 상태
     * @return 해당 상태의 건수
     */
    long countByStatusAndIsDeletedFalse(EnvironmentalStatus status);

    /**
     * 지정된 기준 일시 이후에 발생한 특정 상태 목록(예: 경고/일탈)의 건수를 집계합니다.
     *
     * @param statuses 집계할 상태 목록
     * @param afterDate 기준 모니터링 일시
     * @return 조건에 일치하는 건수
     */
    long countByStatusInAndMonitoringDateAfterAndIsDeletedFalse(List<EnvironmentalStatus> statuses, LocalDateTime afterDate);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT monitoring_number FROM environmental_monitorings WHERE monitoring_number LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedMonitoringNumbers(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
