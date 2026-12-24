package com.example.ims.repository;

import com.example.ims.entity.ProductSharedManufacturer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductSharedManufacturerRepository extends JpaRepository<ProductSharedManufacturer, Long> {

    List<ProductSharedManufacturer> findByProductId(Long productId);

    List<ProductSharedManufacturer> findByManufacturerId(Long manufacturerId);

    boolean existsByProductIdAndManufacturerId(Long productId, Long manufacturerId);
}
