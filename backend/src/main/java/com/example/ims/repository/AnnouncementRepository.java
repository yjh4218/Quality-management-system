package com.example.ims.repository;

import com.example.ims.entity.Announcement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 전체공지사항({@link Announcement}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Announcement} (`announcements`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외 최신순 조회, Specification 동적 검색, 시퀀스 일련번호 채번, 카테고리 일괄 해제
 * [정렬 규칙] 기본 정렬은 날짜(최신순) > 코드 > 명칭 순서를 준수합니다.
 */
public interface AnnouncementRepository extends JpaRepository<Announcement, Long>, JpaSpecificationExecutor<Announcement> {

    /**
     * 공지사항 번호로 단건 공지사항을 조회합니다.
     *
     * @param announcementNumber 공지사항 번호
     * @return 조회된 {@link Announcement} Optional
     */
    Optional<Announcement> findByAnnouncementNumber(String announcementNumber);

    /**
     * 소프트 삭제되지 않은(`isDeleted = false`) 전체 공지사항을 생성일시 및 공지번호 내림차순으로 조회합니다.
     *
     * @return 미삭제 공지사항 목록 (`createdAt` DESC, `announcementNumber` DESC)
     */
    List<Announcement> findByIsDeletedFalseOrderByCreatedAtDescAnnouncementNumberDesc();

    /**
     * PostgreSQL/H2 시퀀스(`announcement_number_seq`) 기반 전체공지 일련번호를 채번합니다.
     *
     * @return 다음 시퀀스 번호
     */
    @Query(value = "SELECT nextval('announcement_number_seq')", nativeQuery = true)
    Long getNextAnnouncementSequence();

    /**
     * 삭제된 공지 카테고리를 참조하는 공지사항의 `categoryId`를 일괄 null로 초기화합니다.
     *
     * @param categoryId 삭제된 카테고리 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE Announcement a SET a.categoryId = null WHERE a.categoryId = :categoryId")
    void clearCategoryId(@org.springframework.data.repository.query.Param("categoryId") Long categoryId);
}
