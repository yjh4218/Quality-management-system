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
 * [주요 조회 패턴] 서명 번호 조회, 문서유형·대상 ID별 서명 이력 최신순 조회, 서명 의미 및 유효 서명 건수 집계
 */
@Repository
public interface ElectronicSignatureRepository extends JpaRepository<ElectronicSignature, Long> {

    Optional<ElectronicSignature> findBySignatureNumber(String signatureNumber);

    List<ElectronicSignature> findByDocumentTypeAndTargetIdOrderBySignedAtDesc(String documentType, Long targetId);

    List<ElectronicSignature> findAllByOrderBySignedAtDesc();

    long countBySignatureMeaning(SignatureMeaning signatureMeaning);

    long countByIsRevokedFalse();
}
