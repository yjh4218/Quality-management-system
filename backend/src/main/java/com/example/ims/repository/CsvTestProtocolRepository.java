package com.example.ims.repository;

import com.example.ims.entity.CsvTestProtocol;
import com.example.ims.entity.TestResultStatus;
import com.example.ims.entity.ValidationTestPhase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] CSV 테스트 프로토콜(IQ/OQ/PQ, {@link CsvTestProtocol}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link CsvTestProtocol} (`csv_test_protocols`)
 * [주요 조회 패턴] 소프트 삭제(`isDeleted = false`) 제외, 프로젝트·밸리데이션 단계별 표시순서 오름차순 조회 및 결과 상태별 집계
 */
@Repository
public interface CsvTestProtocolRepository extends JpaRepository<CsvTestProtocol, Long> {
    Optional<CsvTestProtocol> findByProtocolNumberAndIsDeletedFalse(String protocolNumber);
    List<CsvTestProtocol> findByProjectIdAndIsDeletedFalseOrderByDisplayOrderAsc(Long projectId);
    List<CsvTestProtocol> findByProjectIdAndTestPhaseAndIsDeletedFalseOrderByDisplayOrderAsc(Long projectId, ValidationTestPhase testPhase);
    List<CsvTestProtocol> findByIsDeletedFalseOrderByProjectIdAscDisplayOrderAsc();
    long countByProjectIdAndIsDeletedFalse(Long projectId);
    long countByProjectIdAndResultStatusAndIsDeletedFalse(Long projectId, TestResultStatus resultStatus);
    long countByIsDeletedFalse();
    long countByResultStatusAndIsDeletedFalse(TestResultStatus resultStatus);
}
