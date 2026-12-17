package com.example.ims.repository;

import com.example.ims.entity.DocumentRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 협력사 필수서류 요청 메일 발송 및 업로드 토큰({@link DocumentRequestLog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DocumentRequestLog} (`document_request_logs`)
 * [주요 조회 정책] 비회원 업로드 보안 토큰 조회, 요구조건 ID별 이력 조회, 미회신 리마인드 대상 조회
 */
public interface DocumentRequestLogRepository extends JpaRepository<DocumentRequestLog, Long> {
    
    /**
     * 비회원 서류 업로드용 보안 토큰으로 요청 로그를 단건 조회합니다.
     *
     * @param uploadToken 업로드 보안 토큰
     * @return 서류 요청 로그 (Optional)
     */
    Optional<DocumentRequestLog> findByUploadToken(String uploadToken);
    
    /**
     * 특정 서류 요구조건 ID에 대해 발송된 요청 로그 목록을 조회합니다.
     *
     * @param requirementId 서류 요구조건 ID
     * @return 서류 요청 로그 목록
     */
    List<DocumentRequestLog> findByRequirementId(Long requirementId);
    
    /**
     * 지정된 기준 일시 이전에 요청되었고 리마인드 발송 횟수가 일치하는 미회신 로그 목록을 조회합니다.
     *
     * @param dateTime 기준 요청 일시 (예: 7일 전)
     * @param reminderCount 리마인드 발송 횟수
     * @return 리마인드 발송 대상 요청 로그 목록
     */
    // 리마인드 대상 조회용 (요청일로부터 7일 이상 경과하고 reminderCount가 0인 로그들)
    List<DocumentRequestLog> findByRequestedAtBeforeAndReminderCount(LocalDateTime dateTime, int reminderCount);
}
