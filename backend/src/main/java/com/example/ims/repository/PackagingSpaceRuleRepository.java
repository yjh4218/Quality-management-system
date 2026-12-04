package com.example.ims.repository;

import com.example.ims.entity.PackagingSpaceRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PackagingSpaceRuleRepository extends JpaRepository<PackagingSpaceRule, Long> {
    List<PackagingSpaceRule> findAllByOrderByIdAsc();
    Optional<PackagingSpaceRule> findByRuleKey(String ruleKey);
}
