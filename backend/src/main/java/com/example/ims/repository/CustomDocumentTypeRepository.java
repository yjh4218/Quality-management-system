package com.example.ims.repository;

import com.example.ims.entity.CustomDocumentType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 협력사 필수서류 사용자 정의 유형({@link CustomDocumentType}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CustomDocumentType} (`custom_document_types`)
 * [주요 조회 정책] 활성 상태(`isActive = true`) 서류 유형 목록 조회
 */
public interface CustomDocumentTypeRepository extends JpaRepository<CustomDocumentType, Long> {
    /**
     * 활성 상태(`isActive = true`)인 사용자 정의 필수서류 유형 목록을 조회합니다.
     *
     * @return 활성 사용자 정의 서류 유형 목록
     */
    List<CustomDocumentType> findByIsActiveTrue();
}
