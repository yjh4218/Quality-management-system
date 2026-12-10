package com.example.ims.repository;

import com.example.ims.entity.Manufacturer;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ManufacturerRepository extends JpaRepository<Manufacturer, Long> {
    Optional<Manufacturer> findByName(String name);

    java.util.List<Manufacturer> findByActiveTrue();

    java.util.List<Manufacturer> findByCategory(String category);

    java.util.List<Manufacturer> findByActiveTrueAndDeletedFalse();

    java.util.List<Manufacturer> findByActiveTrueAndDeletedFalseAndName(String name);

    org.springframework.data.domain.Page<Manufacturer> findByActiveTrueAndIsDeletedFalse(org.springframework.data.domain.Pageable pageable);

    org.springframework.data.domain.Page<Manufacturer> findByActiveTrueAndDeletedFalseAndName(String name, org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Query("SELECT m FROM Manufacturer m WHERE (m.deleted = false OR m.deleted IS NULL) AND m.active = true AND (" +
            "(m.identificationCode IS NOT NULL AND LOWER(TRIM(m.identificationCode)) = LOWER(TRIM(:code))) OR " +
            "(m.manufacturerCode IS NOT NULL AND LOWER(TRIM(m.manufacturerCode)) = LOWER(TRIM(:code))))")
    java.util.List<Manufacturer> findActiveByCompanyCode(@org.springframework.data.repository.query.Param("code") String code);

    // [휴지통] 삭제된 항목 조회
    @org.springframework.data.jpa.repository.Query(value = "SELECT * FROM manufacturers WHERE is_deleted = true OR active = false ORDER BY updated_at DESC", nativeQuery = true)
    java.util.List<Manufacturer> findDeletedManufacturers();

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "UPDATE manufacturers SET is_deleted = false, active = true WHERE id = :id", nativeQuery = true)
    void restoreManufacturer(Long id);
}
