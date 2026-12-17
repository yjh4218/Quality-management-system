package com.example.ims.repository;

import com.example.ims.entity.BugReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * [기능 정의] 사용자/시스템 자동 버그 리포트 및 개선 제안({@link BugReport}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link BugReport} (`bug_reports`)
 * [주요 조회 정책] 수정·생성 시각 최신순 정렬, 리포트 유형·기간별 조회, 중복 장애 감지를 위한 최근 이력 조회, 미확인 건수 집계
 */
public interface BugReportRepository extends JpaRepository<BugReport, Long> {
    /**
     * 전체 버그 리포트를 수정일시(없을 경우 생성일시) 내림차순, ID 내림차순으로 조회합니다.
     *
     * @return 정렬된 전체 버그 리포트 목록
     */
    @Query("SELECT b FROM BugReport b ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findAllCustomOrdered();

    /**
     * 리포트 유형(대소문자 무시, null 시 `'BUG'` 기본값)별 버그 리포트를 수정·생성일시 및 ID 내림차순으로 조회합니다.
     *
     * @param reportType 리포트 유형 (예: `BUG`, `SUGGESTION`)
     * @return 해당 유형의 정렬된 버그 리포트 목록
     */
    @Query("SELECT b FROM BugReport b WHERE UPPER(COALESCE(b.reportType, 'BUG')) = UPPER(:reportType) ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findByReportTypeCustomOrdered(@org.springframework.data.repository.query.Param("reportType") String reportType);

    /**
     * 지정된 생성일시(`createdAt`) 범위 내의 전체 버그 리포트를 수정·생성일시 및 ID 내림차순으로 조회합니다.
     *
     * @param startDt 조회 시작 일시
     * @param endDt   조회 종료 일시
     * @return 기간 내 정렬된 버그 리포트 목록
     */
    @Query("SELECT b FROM BugReport b WHERE b.createdAt BETWEEN :startDt AND :endDt ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findAllInRangeCustomOrdered(
            @org.springframework.data.repository.query.Param("startDt") LocalDateTime startDt,
            @org.springframework.data.repository.query.Param("endDt") LocalDateTime endDt
    );

    /**
     * 리포트 유형과 생성일시 범위 조건으로 버그 리포트를 수정·생성일시 및 ID 내림차순으로 조회합니다.
     *
     * @param reportType 리포트 유형 (null 시 `'BUG'`로 비교)
     * @param startDt    조회 시작 일시
     * @param endDt      조회 종료 일시
     * @return 조건에 일치하는 정렬된 버그 리포트 목록
     */
    @Query("SELECT b FROM BugReport b WHERE UPPER(COALESCE(b.reportType, 'BUG')) = UPPER(:reportType) AND b.createdAt BETWEEN :startDt AND :endDt ORDER BY COALESCE(b.updatedAt, b.createdAt) DESC, b.id DESC")
    List<BugReport> findByReportTypeInRangeCustomOrdered(
            @org.springframework.data.repository.query.Param("reportType") String reportType,
            @org.springframework.data.repository.query.Param("startDt") LocalDateTime startDt,
            @org.springframework.data.repository.query.Param("endDt") LocalDateTime endDt
    );

    /**
     * 전체 버그 리포트를 생성일시(`createdAt`) 내림차순으로 조회합니다.
     *
     * @return 전체 버그 리포트 목록 (생성일시 최신순)
     */
    List<BugReport> findAllByOrderByCreatedAtDesc();

    /**
     * 화면명과 상세 설명이 일치하는 지정 시각 이후의 가장 최근 버그 리포트 1건을 조회합니다(중복 신고 감지용).
     *
     * @param screenName  화면명
     * @param description 오류/신고 상세 설명
     * @param since       조회 기준 일시
     * @return 가장 최근 {@link BugReport} Optional (`createdAt` 내림차순)
     */
    Optional<BugReport> findFirstByScreenNameAndDescriptionAndCreatedAtAfterOrderByCreatedAtDesc(
        String screenName, String description, LocalDateTime since
    );

    /**
     * 화면명과 오류 분류가 일치하는 지정 시각 이후의 가장 최근 버그 리포트 1건을 조회합니다.
     *
     * @param screenName    화면명
     * @param errorCategory 오류 분류
     * @param since         조회 기준 일시
     * @return 가장 최근 {@link BugReport} Optional (`createdAt` 내림차순)
     */
    Optional<BugReport> findFirstByScreenNameAndErrorCategoryAndCreatedAtAfterOrderByCreatedAtDesc(
        String screenName, String errorCategory, LocalDateTime since
    );

    /**
     * 화면명과 오류 분류가 일치하는 지정 시각 이후의 버그 리포트 목록을 조회합니다.
     *
     * @param screenName    화면명
     * @param errorCategory 오류 분류
     * @param since         조회 기준 일시
     * @return 조건에 일치하는 버그 리포트 목록
     */
    List<BugReport> findByScreenNameAndErrorCategoryAndCreatedAtAfter(
        String screenName, String errorCategory, LocalDateTime since
    );

    /**
     * 특정 처리 상태(`status`)에 해당하는 버그 리포트 건수를 집계합니다.
     *
     * @param status 처리 상태
     * @return 해당 상태의 버그 리포트 건수
     */
    long countByStatus(String status);

    /**
     * 읽음 처리되지 않은(`isRead = false`) 버그 리포트 목록을 조회합니다.
     *
     * @return 미확인 버그 리포트 목록
     */
    List<BugReport> findByIsReadFalse();

    /**
     * 미확인(`isRead = false` 또는 `NULL`) 상태의 버그 리포트 총 건수를 집계합니다.
     *
     * @return 미확인 버그 리포트 건수
     */
    @Query("SELECT COUNT(b) FROM BugReport b WHERE b.isRead = false OR b.isRead IS NULL")
    long countUnread();
}
