package com.example.ims.repository;

import com.example.ims.entity.DocumentRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 협력사 필수서류 요청 메일 발송 및 업로드 토큰({@link DocumentRequestLog}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DocumentRequestLog} (`document_request_logs`)
 * [주요 조회 패턴] 비회원 업로드 보안 토큰 조회, 요구조건 ID별 이력 조회, 미회신 리마인드 대상 조회
 */
public interface DocumentRequestLogRepository extends JpaRepository<DocumentRequestLog, Long> {
    
    Optional<DocumentRequestLog> findByUploadToken(String uploadToken);
    
    List<DocumentRequestLog> findByRequirementId(Long requirementId);
    
    // 리마인드 대상 조회용 (요청일로부터 7일 이상 경과하고 reminderCount가 0인 로그들)
    List<DocumentRequestLog> findByRequestedAtBeforeAndReminderCount(LocalDateTime dateTime, int reminderCount);
}
