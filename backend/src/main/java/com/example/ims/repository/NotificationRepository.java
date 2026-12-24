package com.example.ims.repository;

import com.example.ims.entity.Notification;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 사용자/역할/회사 대상 실시간 알림({@link Notification}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Notification} (`notifications`)
 * [주요 조회 정책] 시퀀스 채번, 수신자(계정·역할·회사) 매칭 활성 알림 페이징/기간 조회 및 미읽음 알림 건수 집계
 */
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /**
     * 알림 번호로 알림 엔티티를 단건 조회합니다.
     *
     * @param notificationNumber 알림 고유 번호
     * @return 알림 Optional
     */
    Optional<Notification> findByNotificationNumber(String notificationNumber);

    /**
     * PostgreSQL/H2 시퀀스(`notification_number_seq`) 기반 알림 일련번호를 채번합니다.
     *
     * @return 다음 시퀀스 값
     */
    @Query(value = "SELECT nextval('notification_number_seq')", nativeQuery = true)
    Long getNextSequence();
    @Query("SELECT DISTINCT n.targetCompanyName FROM Notification n WHERE n.targetCompanyName IS NOT NULL")
    List<String> findTargetCompanyNames();


    // 소프트 삭제(isDeleted = false) 제외 및 대상 계정·역할·회사 조건이 맞는 활성 알림 조회
    /**
     * 특정 사용자(계정명, 역할 목록, 회사명 기준)에게 매핑된 미삭제(`isDeleted = false`) 알림 목록을
     * 생성일시·알림번호 역순으로 페이징 조회합니다.
     *
     * @param username 대상 사용자 계정명
     * @param roleList 대상 역할 목록(null 허용)
     * @param companyNames 사용자 회사와 같은 것으로 확인한 대상 회사명
     * @param pageable 페이징 정보
     * @return 최신순 정렬된 활성 알림 목록
     */
    @Query("SELECT n FROM Notification n WHERE n.isDeleted = false AND (" +
            "n.targetUsername = :username OR " +
            "(n.targetUsername IS NULL AND n.targetRole IN :roleList AND " +
            "(n.targetCompanyName IN :companyNames OR (n.targetCompanyName IS NULL AND " +
            "(n.targetRole <> 'ROLE_MANUFACTURER' OR n.type = 'ANNOUNCEMENT')))) OR " +
            "(n.targetUsername IS NULL AND n.targetRole IS NULL AND n.targetCompanyName IN :companyNames)" +
            ") ORDER BY n.createdAt DESC, n.notificationNumber DESC")
    List<Notification> findActiveNotificationsForUser(
            @Param("username") String username, 
            @Param("roleList") List<String> roleList, 
            @Param("companyNames") List<String> companyNames,
            Pageable pageable
    );

    /**
     * 특정 사용자(계정명, 역할 목록, 회사명 기준)에게 매핑된 지정 기간 내 미삭제(`isDeleted = false`) 알림 목록을
     * 생성일시·알림번호 역순으로 페이징 조회합니다.
     *
     * @param username 대상 사용자 계정명
     * @param roleList 대상 역할 목록(null 허용)
     * @param companyNames 사용자 회사와 같은 것으로 확인한 대상 회사명
     * @param startDt 조회 시작 일시
     * @param endDt 조회 종료 일시
     * @param pageable 페이징 정보
     * @return 기간 내 최신순 정렬된 활성 알림 목록
     */
    @Query("SELECT n FROM Notification n WHERE n.isDeleted = false AND n.createdAt BETWEEN :startDt AND :endDt AND (" +
            "n.targetUsername = :username OR " +
            "(n.targetUsername IS NULL AND n.targetRole IN :roleList AND " +
            "(n.targetCompanyName IN :companyNames OR (n.targetCompanyName IS NULL AND " +
            "(n.targetRole <> 'ROLE_MANUFACTURER' OR n.type = 'ANNOUNCEMENT')))) OR " +
            "(n.targetUsername IS NULL AND n.targetRole IS NULL AND n.targetCompanyName IN :companyNames)" +
            ") ORDER BY n.createdAt DESC, n.notificationNumber DESC")
    List<Notification> findActiveNotificationsForUserInRange(
            @Param("username") String username,
            @Param("roleList") List<String> roleList,
            @Param("companyNames") List<String> companyNames,
            @Param("startDt") LocalDateTime startDt,
            @Param("endDt") LocalDateTime endDt,
            Pageable pageable
    );

    /**
     * 특정 사용자(계정명, 역할 목록, 회사명 기준)의 미삭제(`isDeleted = false`)·미읽음(`isRead = false`) 알림 건수를 집계합니다.
     *
     * @param username 대상 사용자 계정명
     * @param roleList 대상 역할 목록(null 허용)
     * @param companyNames 사용자 회사와 같은 것으로 확인한 대상 회사명
     * @return 읽지 않은 알림 건수
     */
    @Query("SELECT COUNT(n) FROM Notification n WHERE n.isDeleted = false AND n.isRead = false AND (" +
            "n.targetUsername = :username OR " +
            "(n.targetUsername IS NULL AND n.targetRole IN :roleList AND " +
            "(n.targetCompanyName IN :companyNames OR (n.targetCompanyName IS NULL AND " +
            "(n.targetRole <> 'ROLE_MANUFACTURER' OR n.type = 'ANNOUNCEMENT')))) OR " +
            "(n.targetUsername IS NULL AND n.targetRole IS NULL AND n.targetCompanyName IN :companyNames)" +
            ")")
    long countUnreadNotificationsForUser(
            @Param("username") String username, 
            @Param("roleList") List<String> roleList, 
            @Param("companyNames") List<String> companyNames
    );
}
