package com.example.ims.repository;

import com.example.ims.entity.DynamicAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 노코드 동적 화면 첨부파일({@link DynamicAttachment}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link DynamicAttachment} (`dynamic_attachments`)
 * [주요 조회 정책] 동적 화면 ID 및 레코드 ID·필드 키 기반 첨부파일 목록 조회
 */
@Repository
public interface DynamicAttachmentRepository extends JpaRepository<DynamicAttachment, Long> {
    /**
     * 특정 동적 화면과 레코드에 속한 모든 첨부파일 목록을 조회합니다.
     *
     * @param screenId 동적 화면 ID
     * @param recordId 데이터 레코드 ID
     * @return 첨부파일 목록
     */
    List<DynamicAttachment> findByScreenIdAndRecordId(Long screenId, Long recordId);

    /**
     * 특정 동적 화면, 레코드 및 필드 키에 해당하는 첨부파일 목록을 조회합니다.
     *
     * @param screenId 동적 화면 ID
     * @param recordId 데이터 레코드 ID
     * @param fieldKey 첨부파일 필드 키
     * @return 해당 필드의 첨부파일 목록
     */
    List<DynamicAttachment> findByScreenIdAndRecordIdAndFieldKey(Long screenId, Long recordId, String fieldKey);
}
