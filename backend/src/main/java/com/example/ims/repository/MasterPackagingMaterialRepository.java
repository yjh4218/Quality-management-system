package com.example.ims.repository;

import com.example.ims.entity.MasterPackagingMaterial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * [기능 정의] 포장재 재질 및 제조사 정보 마스터({@link MasterPackagingMaterial}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link MasterPackagingMaterial} (`master_packaging_materials`)
 * [주요 조회 정책] BOM 코드 접두사 최대값 채번, 제조사 격리(`companyFilter`) 및 다중 속성 동적 검색
 */
public interface MasterPackagingMaterialRepository extends JpaRepository<MasterPackagingMaterial, Long> {
    
    /**
     * BOM 코드의 존재 여부를 확인합니다.
     *
     * @param bomCode 포장재 BOM 코드
     * @return 존재하면 true, 아니면 false
     */
    boolean existsByBomCode(String bomCode);

    /**
     * 특정 제조사의 포장재 마스터 목록을 조회합니다.
     *
     * @param manufacturer 제조사명
     * @return 해당 제조사의 포장재 목록
     */
    List<MasterPackagingMaterial> findByManufacturer(String manufacturer);

    /**
     * 지정된 접두사로 시작하는 BOM 코드를 가진 포장재 목록을 조회합니다.
     *
     * @param prefix BOM 코드 접두사
     * @return 접두사 일치 포장재 목록
     */
    List<MasterPackagingMaterial> findByBomCodeStartingWith(String prefix);

    // BOM 코드 접두사 기준 최대 코드 조회 (신규 순번 채번용)
    /**
     * 지정된 접두사로 시작하는 BOM 코드 중 사전순 최대값을 조회합니다.
     *
     * @param prefix BOM 코드 접두사
     * @return 최대 BOM 코드 문자열(없으면 null)
     */
    @org.springframework.data.jpa.repository.Query("SELECT MAX(m.bomCode) FROM MasterPackagingMaterial m WHERE m.bomCode LIKE CONCAT(:prefix, '%')")
    String findMaxBomCodeByPrefix(@org.springframework.data.repository.query.Param("prefix") String prefix);

    /**
     * BOM 코드에 검색어가 포함된 포장재 목록을 조회합니다.
     *
     * @param bomCode BOM 코드 부분 일치 검색어
     * @return 검색된 포장재 목록
     */
    List<MasterPackagingMaterial> findByBomCodeContaining(String bomCode);

    /**
     * 구성품명에 검색어가 포함된 포장재 목록을 조회합니다.
     *
     * @param componentName 구성품명 부분 일치 검색어
     * @return 검색된 포장재 목록
     */
    List<MasterPackagingMaterial> findByComponentNameContaining(String componentName);

    // 제조사 격리(companyFilter) 및 BOM 코드·구성품명·유형·세부재질·제조사 다중 조건 검색
    /**
     * 제조사 데이터 격리(`companyFilter`)와 다중 속성 조건으로 포장재 마스터를 검색합니다.
     *
     * @param companyFilter 테넌트/제조사 격리 필터(null 허용)
     * @param bomCode BOM 코드 부분 일치 검색어(null/빈 문자열 허용)
     * @param componentName 구성품명 부분 일치 검색어(null/빈 문자열 허용)
     * @param type 포장 유형 정확 일치 필터(null/빈 문자열 허용)
     * @param detailedType 세부 유형 정확 일치 필터(null/빈 문자열 허용)
     * @param detailedMaterial 세부 재질 부분 일치 검색어(null/빈 문자열 허용)
     * @param manufacturer 제조사명 부분 일치 검색어(null/빈 문자열 허용)
     * @return 조건에 일치하는 포장재 마스터 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT m FROM MasterPackagingMaterial m WHERE " +
            "(:companyFilter IS NULL OR m.manufacturer = :companyFilter) AND " +
            "(:bomCode IS NULL OR :bomCode = '' OR m.bomCode LIKE CONCAT('%', :bomCode, '%')) AND " +
            "(:componentName IS NULL OR :componentName = '' OR m.componentName LIKE CONCAT('%', :componentName, '%')) AND " +
            "(:type IS NULL OR :type = '' OR m.type = :type) AND " +
            "(:detailedType IS NULL OR :detailedType = '' OR m.detailedType = :detailedType) AND " +
            "(:detailedMaterial IS NULL OR :detailedMaterial = '' OR m.detailedMaterial LIKE CONCAT('%', :detailedMaterial, '%')) AND " +
            "(:manufacturer IS NULL OR :manufacturer = '' OR m.manufacturer LIKE CONCAT('%', :manufacturer, '%'))")
    List<MasterPackagingMaterial> searchMaterials(
            @org.springframework.data.repository.query.Param("companyFilter") String companyFilter,
            @org.springframework.data.repository.query.Param("bomCode") String bomCode,
            @org.springframework.data.repository.query.Param("componentName") String componentName,
            @org.springframework.data.repository.query.Param("type") String type,
            @org.springframework.data.repository.query.Param("detailedType") String detailedType,
            @org.springframework.data.repository.query.Param("detailedMaterial") String detailedMaterial,
            @org.springframework.data.repository.query.Param("manufacturer") String manufacturer);

    /** 삭제 자료를 포함해 이미 쓴 번호. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT bom_code FROM master_packaging_materials WHERE bom_code LIKE CONCAT(:prefix, '%')", nativeQuery = true)
    java.util.List<String> findUsedBomCodes(@org.springframework.data.repository.query.Param("prefix") String prefix);
}
