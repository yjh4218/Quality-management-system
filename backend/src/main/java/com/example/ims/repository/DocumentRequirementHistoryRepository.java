package com.example.ims.repository;

import com.example.ims.entity.DocumentRequirementHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 협력사 필수서류 업로드 이력({@link DocumentRequirementHistory}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DocumentRequirementHistory} (`document_requirement_histories`)
 * [주요 조회 정책] 서류 요구조건 ID별 업로드 일시 역순(최신순) 이력 조회
 */
public interface DocumentRequirementHistoryRepository extends JpaRepository<DocumentRequirementHistory, Long> {
    /**
     * 특정 서류 요구조건 ID의 업로드 이력을 업로드 일시 최신순으로 조회합니다.
     *
     * @param requirementId 서류 요구조건 ID
     * @return 업로드 일시 내림차순 이력 목록
     */
    List<DocumentRequirementHistory> findByRequirementIdOrderByUploadedAtDesc(Long requirementId);
}
