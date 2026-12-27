package com.example.ims.controller;

import com.example.ims.entity.ManufacturerCategory;
import com.example.ims.repository.ManufacturerCategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 제조사 및 공지사항/감사 템플릿 타겟팅에 사용되는 제조사 업종 구분을 관리합니다.
 * [주요 역할] 구분 목록 조회, 생성, 수정, 삭제
 * [접근 권한/격리 정책] 인증 사용자 조회 및 @perm.can('manufacturerCategories', 'EDIT') 통제
 * [연관 서비스/화면] ManufacturerCategoryRepository / ManufacturerCategoryPage.jsx
 */
@Tag(name = "02-제조사 구분 관리", description = "제조사 업종 구분(화장품, 부자재, 공산품, 반려동물 등) 마스터 관리 API")
@RestController
@RequestMapping("/api/manufacturer-categories")
@RequiredArgsConstructor
public class ManufacturerCategoryController {

    private final ManufacturerCategoryRepository repository;

    /**
     * 제조사 구분 관리 목록/상세 조회 (getAll)
     * - 주요 처리 흐름: 제조사 구분 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 구분 관리 목록/상세 조회 (getAll)", description = "제조사 구분 관리 GET 엔드포인트(/) - 권한: isAuthenticated()")
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @org.springframework.cache.annotation.Cacheable(value = "mfrCategories", key = "'all'")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<ManufacturerCategory> getAll() {
        return repository.findByActiveTrueOrderByNameAsc();
    }

    /**
     * 제조사 구분 관리 신규 등록/제출 (create)
     * - 주요 처리 흐름: 제조사 구분 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 구분 관리 신규 등록/제출 (create)", description = "제조사 구분 관리 POST 엔드포인트(/) - 권한: @perm.can('manufacturerCategories', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping
    @PreAuthorize("@perm.can('manufacturerCategories', 'EDIT') and !@perm.isManufacturer()")
    @org.springframework.cache.annotation.CacheEvict(value = "mfrCategories", allEntries = true)
    @org.springframework.transaction.annotation.Transactional
    public ManufacturerCategory create(@jakarta.validation.Valid @RequestBody ManufacturerCategory category) {
        category.setId(null);
        return repository.save(category);
    }

    /**
     * 제조사 구분 관리 수정/상태 전이 (update)
     * - 주요 처리 흐름: 제조사 구분 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 구분 관리 수정/상태 전이 (update)", description = "제조사 구분 관리 PUT 엔드포인트(/{id}) - 권한: @perm.can('manufacturerCategories', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('manufacturerCategories', 'EDIT') and !@perm.isManufacturer()")
    @org.springframework.cache.annotation.CacheEvict(value = "mfrCategories", allEntries = true)
    @org.springframework.transaction.annotation.Transactional
    public ManufacturerCategory update(@PathVariable Long id, @jakarta.validation.Valid @RequestBody ManufacturerCategory category) {
        ManufacturerCategory existing = repository.findById(id).orElseThrow();
        existing.setName(category.getName());
        existing.setActive(category.isActive());
        return repository.save(existing);
    }

    /**
     * 제조사 구분 관리 삭제/복구 (delete)
     * - 주요 처리 흐름: 제조사 구분 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "제조사 구분 관리 삭제/복구 (delete)", description = "제조사 구분 관리 DELETE 엔드포인트(/{id}) - 권한: @perm.can('manufacturerCategories', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('manufacturerCategories', 'DELETE') and !@perm.isManufacturer()")
    @org.springframework.cache.annotation.CacheEvict(value = "mfrCategories", allEntries = true)
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<?> delete(@PathVariable Long id) {
        ManufacturerCategory existing = repository.findById(id).orElseThrow();
        existing.setActive(false);
        repository.save(existing);
        return ResponseEntity.ok().build();
    }
}
