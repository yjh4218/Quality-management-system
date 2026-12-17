package com.example.ims.repository;

import com.example.ims.entity.ElectronicSignature;
import com.example.ims.entity.SignatureMeaning;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 21 CFR Part 11 전자서명 기록({@link ElectronicSignature}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ElectronicSignature} (`electronic_signatures`)
 * [주요 조회 정책] 서명 번호 조회, 문서유형·대상 ID별 서명 이력 최신순 조회, 서명 의미 및 유효 서명 건수 집계
 */
@Repository
public interface ElectronicSignatureRepository extends JpaRepository<ElectronicSignature, Long> {

    /**
     * 전자서명 고유 번호로 서명 기록을 단건 조회합니다.
     *
     * @param signatureNumber 전자서명 번호
     * @return 전자서명 기록 (Optional)
     */
    Optional<ElectronicSignature> findBySignatureNumber(String signatureNumber);

    /**
     * 특정 문서 유형과 대상 ID에 연결된 전자서명 이력을 서명일시 최신순으로 조회합니다.
     *
     * @param documentType 문서 유형
     * @param targetId 대상 문서 ID
     * @return 서명일시 내림차순 전자서명 이력 목록
     */
    List<ElectronicSignature> findByDocumentTypeAndTargetIdOrderBySignedAtDesc(String documentType, Long targetId);

    /**
     * 전체 전자서명 이력을 서명일시 최신순으로 조회합니다.
     *
     * @return 서명일시 내림차순 전체 전자서명 목록
     */
    List<ElectronicSignature> findAllByOrderBySignedAtDesc();

    /**
     * 특정 서명 의미(승인, 검토, 작성 등)에 해당하는 전자서명 건수를 집계합니다.
     *
     * @param signatureMeaning 서명 의미
     * @return 해당 서명 의미의 건수
     */
    long countBySignatureMeaning(SignatureMeaning signatureMeaning);

    /**
     * 철회(Revoked)되지 않은 유효 전자서명 건수를 집계합니다.
     *
     * @return 유효 전자서명 건수
     */
    long countByIsRevokedFalse();
}
