package com.example.ims.repository;

import com.example.ims.entity.ControlledDocStatus;
import com.example.ims.entity.ControlledDocType;
import com.example.ims.entity.ControlledDocument;
import com.example.ims.entity.ProductFamily;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] QMS/eQMS 관리문서(DMS, {@link ControlledDocument}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ControlledDocument} (`controlled_documents`)
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외, 키워드(`CAST(:keyword AS string)`으로 PostgreSQL `lower(bytea)` 회피)·유형·상태·제품군 페이징 검색, 개정 이력 및 유효(EFFECTIVE) 문서 조회
 */
@Repository
public interface ControlledDocumentRepository extends JpaRepository<ControlledDocument, Long> {

    /**
     * 키워드, 문서유형, 상태, 대상 제품군 조건으로 활성(`isDeleted = false`) 관리문서를 페이징 검색합니다.
     * PostgreSQL 17의 {@code lower(bytea)} 오류를 회피하기 위해 {@code CAST(:keyword AS string)}을 사용합니다.
     *
     * @param keyword      문서번호·제목·작성자·부서 부분일치 키워드 (null 또는 빈 문자열 허용)
     * @param docType      문서 유형 (null 허용)
     * @param status       문서 상태 (null 허용)
     * @param targetFamily 대상 제품군 (null 허용)
     * @param pageable     페이징 및 정렬 정보
     * @return 조건에 일치하는 활성 관리문서 페이지
     */
    @Query("SELECT d FROM ControlledDocument d WHERE d.isDeleted = false " +
            "AND (CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
            "     LOWER(d.docNo) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
            "     LOWER(d.title) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
            "     LOWER(d.authorName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
            "     LOWER(d.department) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) " +
            "AND (:docType IS NULL OR d.docType = :docType) " +
            "AND (:status IS NULL OR d.status = :status) " +
            "AND (:targetFamily IS NULL OR d.targetFamily = :targetFamily)")
    Page<ControlledDocument> findDocumentsPaged(
            @Param("keyword") String keyword,
            @Param("docType") ControlledDocType docType,
            @Param("status") ControlledDocStatus status,
            @Param("targetFamily") ProductFamily targetFamily,
            Pageable pageable);

    /**
     * 특정 문서 번호의 활성(`isDeleted = false`) 전체 개정 이력을 개정 정수(`revisionInt`) 역순(최신순)으로 조회합니다.
     *
     * @param docNo 문서 번호
     * @return 최신순으로 정렬된 개정 이력 목록
     */
    List<ControlledDocument> findByDocNoAndIsDeletedFalseOrderByRevisionIntDesc(String docNo);

    /**
     * 특정 문서 번호와 리비전 번호 조합의 활성(`isDeleted = false`) 문서 중복 여부를 확인합니다.
     *
     * @param docNo      문서 번호
     * @param revisionNo 리비전 번호
     * @return 중복 존재 여부
     */
    boolean existsByDocNoAndRevisionNoAndIsDeletedFalse(String docNo, String revisionNo);

    /**
     * 특정 문서 번호에서 지정된 상태(예: EFFECTIVE)의 활성(`isDeleted = false`) 첫 번째 버전을 조회합니다.
     *
     * @param docNo  문서 번호
     * @param status 문서 상태
     * @return 해당 상태의 관리문서(없으면 빈 Optional)
     */
    Optional<ControlledDocument> findFirstByDocNoAndStatusAndIsDeletedFalse(String docNo, ControlledDocStatus status);

    // 메트릭 집계
    /**
     * 활성(`isDeleted = false`) 관리문서 전체 건수를 집계합니다.
     *
     * @return 활성 관리문서 건수
     */
    long countByIsDeletedFalse();

    /**
     * 특정 상태의 활성(`isDeleted = false`) 관리문서 건수를 집계합니다.
     *
     * @param status 문서 상태
     * @return 해당 상태의 활성 관리문서 건수
     */
    long countByStatusAndIsDeletedFalse(ControlledDocStatus status);

    /**
     * 특정 문서 유형의 활성(`isDeleted = false`) 관리문서 건수를 집계합니다.
     *
     * @param docType 문서 유형
     * @return 해당 유형의 활성 관리문서 건수
     */
    long countByDocTypeAndIsDeletedFalse(ControlledDocType docType);

    /**
     * 특정 대상 제품군의 활성(`isDeleted = false`) 관리문서 건수를 집계합니다.
     *
     * @param targetFamily 대상 제품군
     * @return 해당 제품군의 활성 관리문서 건수
     */
    long countByTargetFamilyAndIsDeletedFalse(ProductFamily targetFamily);
}
