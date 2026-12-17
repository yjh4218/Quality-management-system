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
 * [주요 조회 정책] 소프트 삭제(`isDeleted = false`) 제외, 프로젝트·밸리데이션 단계별 표시순서 오름차순 조회 및 결과 상태별 집계
 */
@Repository
public interface CsvTestProtocolRepository extends JpaRepository<CsvTestProtocol, Long> {
    /**
     * 프로토콜 번호로 활성(`isDeleted = false`) CSV 테스트 프로토콜을 단건 조회합니다.
     *
     * @param protocolNumber 테스트 프로토콜 번호
     * @return 활성 테스트 프로토콜(없으면 빈 Optional)
     */
    Optional<CsvTestProtocol> findByProtocolNumberAndIsDeletedFalse(String protocolNumber);

    /**
     * 특정 CSV 프로젝트의 활성(`isDeleted = false`) 테스트 프로토콜을 표시순서(`displayOrder`) 오름차순으로 조회합니다.
     *
     * @param projectId CSV 프로젝트 식별자
     * @return 표시순서 오름차순으로 정렬된 테스트 프로토콜 목록
     */
    List<CsvTestProtocol> findByProjectIdAndIsDeletedFalseOrderByDisplayOrderAsc(Long projectId);

    /**
     * 특정 CSV 프로젝트와 밸리데이션 단계(IQ/OQ/PQ)에 해당하는 활성(`isDeleted = false`) 테스트 프로토콜을 표시순서 오름차순으로 조회합니다.
     *
     * @param projectId CSV 프로젝트 식별자
     * @param testPhase 밸리데이션 테스트 단계
     * @return 단계별 표시순서 오름차순 테스트 프로토콜 목록
     */
    List<CsvTestProtocol> findByProjectIdAndTestPhaseAndIsDeletedFalseOrderByDisplayOrderAsc(Long projectId, ValidationTestPhase testPhase);

    /**
     * 전체 활성(`isDeleted = false`) 테스트 프로토콜을 프로젝트 ID 및 표시순서(`displayOrder`) 오름차순으로 조회합니다.
     *
     * @return 프로젝트 및 표시순서 오름차순 전체 테스트 프로토콜 목록
     */
    List<CsvTestProtocol> findByIsDeletedFalseOrderByProjectIdAscDisplayOrderAsc();

    /**
     * 특정 CSV 프로젝트에 속한 활성(`isDeleted = false`) 테스트 프로토콜 건수를 집계합니다.
     *
     * @param projectId CSV 프로젝트 식별자
     * @return 프로젝트별 활성 테스트 프로토콜 건수
     */
    long countByProjectIdAndIsDeletedFalse(Long projectId);

    /**
     * 특정 CSV 프로젝트에서 지정된 결과 상태의 활성(`isDeleted = false`) 테스트 프로토콜 건수를 집계합니다.
     *
     * @param projectId    CSV 프로젝트 식별자
     * @param resultStatus 테스트 결과 상태
     * @return 해당 결과 상태의 프로젝트별 테스트 프로토콜 건수
     */
    long countByProjectIdAndResultStatusAndIsDeletedFalse(Long projectId, TestResultStatus resultStatus);

    /**
     * 활성(`isDeleted = false`) 테스트 프로토콜 전체 건수를 집계합니다.
     *
     * @return 활성 테스트 프로토콜 건수
     */
    long countByIsDeletedFalse();

    /**
     * 전체 프로젝트에서 특정 결과 상태의 활성(`isDeleted = false`) 테스트 프로토콜 건수를 집계합니다.
     *
     * @param resultStatus 테스트 결과 상태
     * @return 해당 결과 상태의 테스트 프로토콜 건수
     */
    long countByResultStatusAndIsDeletedFalse(TestResultStatus resultStatus);
}
