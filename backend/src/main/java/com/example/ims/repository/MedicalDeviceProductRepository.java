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

@Repository
public interface MedicalDeviceProductRepository extends JpaRepository<MedicalDeviceProduct, Long> {

    Optional<MedicalDeviceProduct> findByItemCode(String itemCode);

    boolean existsByItemCode(String itemCode);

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

    default Page<MedicalDeviceProduct> searchDevices(String keyword, String deviceClass, Pageable pageable) {
        return searchDevices(keyword, deviceClass, null, pageable);
    }

    @Query("SELECT m.deviceClassification, COUNT(m) FROM MedicalDeviceProduct m GROUP BY m.deviceClassification")
    List<Object[]> countByClassificationGroup();

    long countByUdiDiIsNotNullAndUdiDiNot(String empty);
}
