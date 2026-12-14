package com.example.ims.repository;

import com.example.ims.entity.DynamicAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 노코드 동적 화면 첨부파일({@link DynamicAttachment}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DynamicAttachment} (`dynamic_attachments`)
 * [주요 조회 패턴] 동적 화면 ID 및 레코드 ID·필드 키 기반 첨부파일 목록 조회
 */
@Repository
public interface DynamicAttachmentRepository extends JpaRepository<DynamicAttachment, Long> {
    List<DynamicAttachment> findByScreenIdAndRecordId(Long screenId, Long recordId);
    List<DynamicAttachment> findByScreenIdAndRecordIdAndFieldKey(Long screenId, Long recordId, String fieldKey);
}
