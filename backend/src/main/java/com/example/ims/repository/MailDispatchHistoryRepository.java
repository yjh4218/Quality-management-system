package com.example.ims.repository;

import com.example.ims.entity.MailDispatchHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * [기능 정의] 메일 발송·회신 리드타임 추적 이력({@link MailDispatchHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link MailDispatchHistory} (`mail_dispatch_histories`)
 * [주요 조회 정책] 도메인/원본 ID별 발송 이력, 기간별 조회, 리마인드 대상 조회, 제조사별 회신 리드타임 통계 프로젝션
 */
@Repository
public interface MailDispatchHistoryRepository extends JpaRepository<MailDispatchHistory, Long> {

    /**
     * 도메인과 원본 레코드 ID로 메일 발송 이력을 발송일시 역순(최신순)으로 조회합니다.
     *
     * @param domain 업무 도메인 구분
     * @param sourceId 원본 레코드 ID
     * @return 발송일시 내림차순 정렬된 발송 이력 목록
     */
    List<MailDispatchHistory> findByDomainAndSourceIdOrderBySentAtDesc(String domain, Long sourceId);

    /**
     * 도메인과 원본 레코드 ID로 메일 발송 이력을 발송일시 오름차순(시간순)으로 조회합니다.
     *
     * @param domain 업무 도메인 구분
     * @param sourceId 원본 레코드 ID
     * @return 발송일시 오름차순 정렬된 발송 이력 목록
     */
    List<MailDispatchHistory> findByDomainAndSourceIdOrderBySentAtAsc(String domain, Long sourceId);

    /**
     * 발송/회신 상태별 메일 발송 이력을 조회합니다.
     *
     * @param status 발송/회신 상태(예: PENDING, REPLIED, OVERDUE)
     * @return 해당 상태의 발송 이력 목록
     */
    List<MailDispatchHistory> findByStatus(String status);

    /**
     * 지정된 기간 내에 발송된 메일 이력을 발송일시 역순으로 조회합니다.
     *
     * @param startDt 조회 시작 일시
     * @param endDt 조회 종료 일시
     * @return 기간 내 발송일시 내림차순 정렬된 발송 이력 목록
     */
    List<MailDispatchHistory> findBySentAtBetweenOrderBySentAtDesc(LocalDateTime startDt, LocalDateTime endDt);

    /**
     * 특정 상태이면서 기준 일시 이전에 발송된 메일 이력을 조회합니다(리마인드/지연 판정 대상).
     *
     * @param status 발송/회신 상태
     * @param threshold 기준 발송 일시 상한
     * @return 조건에 일치하는 발송 이력 목록
     */
    List<MailDispatchHistory> findByStatusAndSentAtBefore(String status, LocalDateTime threshold);

    // 제조사명이 존재하는 발송 이력을 기준으로 상태별 건수 및 리드타임/리마인드 평균 집계
    /**
     * 제조사별 메일 발송 건수, 회신/대기/지연 건수, 회신 리드타임(평균/최소/최대) 및 평균 리마인드 횟수 통계를 조회합니다.
     *
     * @return 제조사별 리드타임 통계 프로젝션 목록
     */
    @Query("SELECT m.manufacturer AS manufacturer, " +
           "COUNT(m) AS totalDispatches, " +
           "SUM(CASE WHEN m.status = 'REPLIED' THEN 1L ELSE 0L END) AS repliedCount, " +
           "SUM(CASE WHEN m.status = 'PENDING' THEN 1L ELSE 0L END) AS pendingCount, " +
           "SUM(CASE WHEN m.status = 'OVERDUE' THEN 1L ELSE 0L END) AS overdueCount, " +
           "AVG(m.leadTimeHours) AS avgLeadTimeHours, " +
           "MIN(m.leadTimeHours) AS minLeadTimeHours, " +
           "MAX(m.leadTimeHours) AS maxLeadTimeHours, " +
           "AVG(CAST(m.reminderCount AS double)) AS avgReminderCount " +
           "FROM MailDispatchHistory m " +
           "WHERE m.manufacturer IS NOT NULL AND m.manufacturer <> '' " +
           "GROUP BY m.manufacturer")
    List<ManufacturerLeadTimeStatsProjection> getManufacturerLeadTimeStats();

    /**
     * [기능 정의] 제조사별 메일 발송 및 회신 리드타임 통계 집계 결과를 매핑하는 프로젝션 인터페이스입니다.
     * [대상 엔티티/테이블] {@link MailDispatchHistory} (`mail_dispatch_histories`)
     * [주요 조회 정책] 제조사명 기준 `GROUP BY` 집계 컬럼(총 발송수, 상태별 건수, 리드타임 통계, 평균 리마인드 횟수) 반환
     */
    interface ManufacturerLeadTimeStatsProjection {
        /** @return 제조사명 */
        String getManufacturer();
        /** @return 총 발송 건수 */
        Long getTotalDispatches();
        /** @return 회신 완료(REPLIED) 건수 */
        Long getRepliedCount();
        /** @return 회신 대기(PENDING) 건수 */
        Long getPendingCount();
        /** @return 기한 초과(OVERDUE) 건수 */
        Long getOverdueCount();
        /** @return 평균 회신 리드타임(시간) */
        Double getAvgLeadTimeHours();
        /** @return 최소 회신 리드타임(시간) */
        Double getMinLeadTimeHours();
        /** @return 최대 회신 리드타임(시간) */
        Double getMaxLeadTimeHours();
        /** @return 평균 리마인드 발송 횟수 */
        Double getAvgReminderCount();
    }
}
