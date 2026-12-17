package com.example.ims.repository;

import com.example.ims.entity.MedicalDeviceProduct;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * [기능 정의] 의료기기 품목 마스터({@link MedicalDeviceProduct}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link MedicalDeviceProduct} (`medical_device_products`)
 * [주요 조회 정책] 제조사 격리·키워드(`CAST(:keyword AS string)` 적용)·등급 페이징 검색, 등급별 통계 및 UDI 등록 건수 집계
 */
@Repository
public interface MedicalDeviceProductRepository extends JpaRepository<MedicalDeviceProduct, Long> {

    /**
     * 품목코드(`itemCode`)로 의료기기 품목 마스터를 단건 조회합니다.
     *
     * @param itemCode 품목코드
     * @return 의료기기 품목 Optional
     */
    Optional<MedicalDeviceProduct> findByItemCode(String itemCode);

    /**
     * 품목코드(`itemCode`)의 중복 등록 여부를 확인합니다.
     *
     * @param itemCode 품목코드
     * @return 존재하면 true, 아니면 false
     */
    boolean existsByItemCode(String itemCode);

    // PostgreSQL 17 lower(bytea) 오류 회피를 위해 문자열 파라미터에 CAST(... AS string) 적용
    /**
     * 검색 키워드, 등급, 제조사 조건으로 의료기기 품목 목록을 등록일시 역순으로 페이징 검색합니다.
     * <p>PostgreSQL 17의 `lower(bytea)` 타입 추론 오류를 방지하기 위해 `CAST(:keyword AS string)` 및 `CAST(:manufacturer AS string)`를 사용합니다.</p>
     *
     * @param keyword 품목코드/품목명/모델명/허가번호/UDI-DI 통합 검색어(null/빈 문자열 허용)
     * @param deviceClass 의료기기 등급 필터(null/빈 문자열 허용)
     * @param manufacturer 제조사명 부분 일치 필터(null/빈 문자열 허용)
     * @param pageable 페이징 정보
     * @return 등록일시 내림차순 정렬된 의료기기 품목 페이지
     */
    @Query("SELECT m FROM MedicalDeviceProduct m WHERE " +
           "(CAST(:manufacturer AS string) IS NULL OR CAST(:manufacturer AS string) = '' OR LOWER(m.manufacturer) LIKE LOWER(CONCAT('%', CAST(:manufacturer AS string), '%'))) AND " +
           "(CAST(:keyword AS string) IS NULL OR CAST(:keyword AS string) = '' OR " +
           "LOWER(m.itemCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(m.productName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(m.modelName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(m.licenseNumber) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')) OR " +
           "LOWER(m.udiDi) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))) AND " +
           "(:deviceClass IS NULL OR :deviceClass = '' OR m.deviceClassification = :deviceClass) " +
           "ORDER BY m.createdAt DESC")
    Page<MedicalDeviceProduct> searchDevices(@Param("keyword") String keyword,
                                            @Param("deviceClass") String deviceClass,
                                            @Param("manufacturer") String manufacturer,
                                            Pageable pageable);

    /**
     * 제조사 필터 없이 키워드와 등급만으로 의료기기 품목을 페이징 검색하는 편의 메서드입니다.
     *
     * @param keyword 통합 검색 키워드
     * @param deviceClass 의료기기 등급 필터
     * @param pageable 페이징 정보
     * @return 의료기기 품목 페이지
     */
    default Page<MedicalDeviceProduct> searchDevices(String keyword, String deviceClass, Pageable pageable) {
        return searchDevices(keyword, deviceClass, null, pageable);
    }

    /**
     * 의료기기 등급(`deviceClassification`)별 등록 품목 건수를 집계합니다.
     *
     * @return `[등급, 건수]` 배열 목록
     */
    @Query("SELECT m.deviceClassification, COUNT(m) FROM MedicalDeviceProduct m GROUP BY m.deviceClassification")
    List<Object[]> countByClassificationGroup();

    /**
     * UDI-DI가 NULL이 아니고 지정된 빈 문자열과 다른 품목(즉, UDI-DI가 등록된 품목) 건수를 집계합니다.
     *
     * @param empty 제외할 빈 문자열(예: `""`)
     * @return UDI-DI 등록 품목 건수
     */
    long countByUdiDiIsNotNullAndUdiDiNot(String empty);
}
