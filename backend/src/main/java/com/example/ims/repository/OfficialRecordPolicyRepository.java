package com.example.ims.repository;

import com.example.ims.entity.OfficialOriginalType;
import com.example.ims.entity.OfficialRecordPolicy;
import com.example.ims.entity.RecordCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 21 CFR Part 11 공식 기록(Official Record) 및 원본 보존 정책({@link OfficialRecordPolicy}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link OfficialRecordPolicy} (`official_record_policies`)
 * [주요 조회 정책] 정책 코드/기록 분류별 조회 및 활성·원본 유형별 건수 집계
 */
@Repository
public interface OfficialRecordPolicyRepository extends JpaRepository<OfficialRecordPolicy, Long> {

    /**
     * 정책 코드로 21 CFR Part 11 공식 기록 정책을 단건 조회합니다.
     *
     * @param policyCode 공식 기록 정책 코드
     * @return 공식 기록 정책 Optional
     */
    Optional<OfficialRecordPolicy> findByPolicyCode(String policyCode);

    /**
     * 기록 분류(`RecordCategory`)별 공식 기록 정책 목록을 조회합니다.
     *
     * @param recordCategory 기록 분류 enum
     * @return 해당 분류의 공식 기록 정책 목록
     */
    List<OfficialRecordPolicy> findByRecordCategory(RecordCategory recordCategory);

    /**
     * 전체 공식 기록 정책을 정책 코드 오름차순으로 조회합니다.
     *
     * @return 정책 코드 오름차순 정렬된 공식 기록 정책 목록
     */
    List<OfficialRecordPolicy> findAllByOrderByPolicyCodeAsc();

    /**
     * 활성화된(`isActive = true`) 공식 기록 정책 건수를 집계합니다.
     *
     * @return 활성 정책 건수
     */
    long countByIsActiveTrue();

    /**
     * 공식 원본 유형(`OfficialOriginalType`)별 정책 건수를 집계합니다.
     *
     * @param officialOriginalType 공식 원본 유형 enum
     * @return 해당 원본 유형의 정책 건수
     */
    long countByOfficialOriginalType(OfficialOriginalType officialOriginalType);
}
