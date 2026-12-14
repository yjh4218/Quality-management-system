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
 * [주요 조회 패턴] 정책 코드/기록 분류별 조회 및 활성·원본 유형별 건수 집계
 */
@Repository
public interface OfficialRecordPolicyRepository extends JpaRepository<OfficialRecordPolicy, Long> {

    Optional<OfficialRecordPolicy> findByPolicyCode(String policyCode);

    List<OfficialRecordPolicy> findByRecordCategory(RecordCategory recordCategory);

    List<OfficialRecordPolicy> findAllByOrderByPolicyCodeAsc();

    long countByIsActiveTrue();

    long countByOfficialOriginalType(OfficialOriginalType officialOriginalType);
}
