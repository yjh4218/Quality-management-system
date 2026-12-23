package com.example.ims.repository;

import com.example.ims.entity.Manufacturer;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * [기능 정의] 협력 제조사 마스터({@link Manufacturer}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link Manufacturer} (`manufacturers`)
 * [주요 조회 정책] 활성·미삭제 제조사 조회, 회사 식별코드 대소문자 무시 인증 조회, 휴지통 조회 및 복구
 */
public interface ManufacturerRepository extends JpaRepository<Manufacturer, Long> {
    /**
     * 제조사명으로 제조사 정보를 단건 조회합니다.
     * DB 에 이름 유니크 제약이 없어 동명 행이 있을 수 있으므로 미삭제 → 활성 → 먼저 등록된 순으로 하나를 고릅니다.
     *
     * @param name 제조사명
     * @return 제조사 Optional
     */
    default Optional<Manufacturer> findByName(String name) {
        return findFirstByNameOrderByDeletedAscActiveDescIdAsc(name);
    }

    Optional<Manufacturer> findFirstByNameOrderByDeletedAscActiveDescIdAsc(String name);

    /**
     * 활성 상태(`active = true`)인 제조사 목록을 조회합니다.
     *
     * @return 활성 제조사 목록
     */
    java.util.List<Manufacturer> findByActiveTrue();

    /**
     * 업종 카테고리별 제조사 목록을 조회합니다.
     *
     * @param category 제조사 업종 카테고리명
     * @return 해당 카테고리의 제조사 목록
     */
    java.util.List<Manufacturer> findByCategory(String category);

    /**
     * 활성 상태(`active = true`)이면서 논리 삭제되지 않은(`deleted = false`) 제조사 목록을 조회합니다.
     *
     * @return 활성·미삭제 제조사 목록
     */
    java.util.List<Manufacturer> findByActiveTrueAndDeletedFalse();

    /**
     * 활성·미삭제 상태이면서 지정된 제조사명과 일치하는 제조사 목록을 조회합니다.
     *
     * @param name 제조사명
     * @return 일치하는 활성·미삭제 제조사 목록
     */
    java.util.List<Manufacturer> findByActiveTrueAndDeletedFalseAndName(String name);

    /**
     * 활성 상태(`active = true`)이며 소프트 삭제되지 않은(`isDeleted = false`) 제조사를 페이징 조회합니다.
     *
     * @param pageable 페이징 및 정렬 정보
     * @return 활성·미삭제 제조사 페이지
     */
    org.springframework.data.domain.Page<Manufacturer> findByActiveTrueAndIsDeletedFalse(org.springframework.data.domain.Pageable pageable);

    /**
     * 활성·미삭제 상태이면서 지정된 제조사명과 일치하는 제조사를 페이징 조회합니다.
     *
     * @param name 제조사명
     * @param pageable 페이징 및 정렬 정보
     * @return 일치하는 활성·미삭제 제조사 페이지
     */
    org.springframework.data.domain.Page<Manufacturer> findByActiveTrueAndDeletedFalseAndName(String name, org.springframework.data.domain.Pageable pageable);

    // 식별코드(identificationCode) 또는 제조사코드(manufacturerCode) 대소문자·앞뒤 공백 무시 매칭
    /**
     * 회사 식별코드 또는 제조사코드를 대소문자·공백을 무시하고 조회하여 활성·미삭제(`deleted = false OR deleted IS NULL`) 제조사를 찾습니다.
     *
     * @param code 회사 식별코드 또는 제조사코드
     * @return 일치하는 활성 제조사 목록
     */
    @org.springframework.data.jpa.repository.Query("SELECT m FROM Manufacturer m WHERE (m.deleted = false OR m.deleted IS NULL) AND m.active = true AND (" +
            "(m.identificationCode IS NOT NULL AND LOWER(TRIM(m.identificationCode)) = LOWER(TRIM(:code))) OR " +
            "(m.manufacturerCode IS NOT NULL AND LOWER(TRIM(m.manufacturerCode)) = LOWER(TRIM(:code))))")
    java.util.List<Manufacturer> findActiveByCompanyCode(@org.springframework.data.repository.query.Param("code") String code);

    // [휴지통] 삭제되거나 비활성화된 항목 조회 (Native Query로 @SQLRestriction 우회)
    /**
     * 소프트 삭제(`is_deleted = true`)되었거나 비활성(`active = false`) 상태인 제조사 목록을 수정일시 역순으로 조회합니다.
     *
     * @return 휴지통 제조사 목록
     */
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM manufacturers WHERE is_deleted = true OR active = false ORDER BY updated_at DESC", nativeQuery = true)
    java.util.List<Manufacturer> findDeletedManufacturers();

    /**
     * 삭제 또는 비활성 상태의 제조사를 정상 활성 상태(`is_deleted = false, active = true`)로 복구합니다.
     *
     * @param id 복구할 제조사 ID
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "UPDATE manufacturers SET is_deleted = false, active = true WHERE id = :id", nativeQuery = true)
    void restoreManufacturer(Long id);
}
