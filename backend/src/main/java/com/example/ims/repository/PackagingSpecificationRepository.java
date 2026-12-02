package com.example.ims.repository;

import com.example.ims.entity.PackagingSpecification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface PackagingSpecificationRepository extends JpaRepository<PackagingSpecification, Long> {
    @EntityGraph(attributePaths = {"product"})
    List<PackagingSpecification> findByProductId(Long productId);
    boolean existsByProductId(Long productId);

    @Query("SELECT DISTINCT ps FROM PackagingSpecification ps " +
           "LEFT JOIN FETCH ps.product p " +
           "LEFT JOIN FETCH ps.bomItems b " +
           "LEFT JOIN FETCH b.masterMaterial m " +
           "WHERE p.id IN :productIds")
    List<PackagingSpecification> findByProductIdsWithBom(@Param("productIds") Collection<Long> productIds);
}
