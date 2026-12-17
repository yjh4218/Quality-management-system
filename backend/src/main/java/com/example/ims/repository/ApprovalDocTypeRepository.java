package com.example.ims.repository;

import com.example.ims.entity.ApprovalDocType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 전자결재 문서 유형({@link ApprovalDocType}) 마스터 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ApprovalDocType} (`approval_doc_types`)
 * [주요 조회 정책] 문서 유형 코드 단건 조회, 활성 문서 유형 이름순 조회, 코드 중복 여부 확인
 */
@Repository
public interface ApprovalDocTypeRepository extends JpaRepository<ApprovalDocType, Long> {
    /**
     * 문서 유형 코드로 결재 문서 유형을 단건 조회합니다.
     *
     * @param code 문서 유형 코드
     * @return 조회된 {@link ApprovalDocType} Optional
     */
    Optional<ApprovalDocType> findByCode(String code);

    /**
     * 활성 상태(`isActive = true`)인 결재 문서 유형을 이름(`name`) 오름차순으로 조회합니다.
     *
     * @return 활성 결재 문서 유형 목록 (이름 오름차순)
     */
    List<ApprovalDocType> findByIsActiveTrueOrderByNameAsc();

    /**
     * 지정된 문서 유형 코드의 존재 여부를 확인합니다.
     *
     * @param code 문서 유형 코드
     * @return 존재 여부 (`true`: 이미 존재)
     */
    boolean existsByCode(String code);
}
