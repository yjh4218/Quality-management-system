package com.example.ims.repository;

import com.example.ims.entity.ApprovalDocType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 전자결재 문서 유형({@link ApprovalDocType}) 마스터 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalDocType} (`approval_doc_types`)
 * [주요 조회 패턴] 문서 유형 코드 단건 조회, 활성 문서 유형 이름순 조회, 코드 중복 여부 확인
 */
@Repository
public interface ApprovalDocTypeRepository extends JpaRepository<ApprovalDocType, Long> {
    Optional<ApprovalDocType> findByCode(String code);
    List<ApprovalDocType> findByIsActiveTrueOrderByNameAsc();
    boolean existsByCode(String code);
}
