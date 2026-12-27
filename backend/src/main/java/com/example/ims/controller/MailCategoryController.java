package com.example.ims.controller;

import com.example.ims.entity.MailCategory;
import com.example.ims.service.MailCategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 메일 템플릿 및 발송 분류(클레임, 감리, 성적서 등) 카테고리를 관리합니다.
 * [주요 역할] 메일 카테고리 목록 조회, 등록, 수정, 삭제
 * [접근 권한/격리 정책] 사내 메일/공지 관리 권한자 전용
 * [연관 서비스/화면] MailCategoryService / MailTemplatePage.jsx
 */
@Tag(name = "05-메일 분류 관리", description = "제조사 안내 메일 카테고리 마스터 관리 API")
@RestController
@RequestMapping("/api/mail-categories")
@PreAuthorize("!hasRole('MANUFACTURER')")
@RequiredArgsConstructor
public class MailCategoryController {

    private final MailCategoryService service;

    /**
     * 메일 분류 관리 목록/상세 조회 (getAllCategories)
     * - 주요 처리 흐름: 메일 분류 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 분류 관리 목록/상세 조회 (getAllCategories)", description = "메일 분류 관리 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping
    public ResponseEntity<List<MailCategory>> getAllCategories() {
        return ResponseEntity.ok(service.getAllCategories());
    }

    /**
     * 메일 분류 관리 신규 등록/제출 (createCategory)
     * - 주요 처리 흐름: 메일 분류 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 분류 관리 신규 등록/제출 (createCategory)", description = "메일 분류 관리 POST 엔드포인트(/) - 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')")
    @PostMapping
    @PreAuthorize("@perm.can('mailTemplates', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> createCategory(@jakarta.validation.Valid @RequestBody MailCategory category) {
        try {
            category.setId(null);
            category.setDeleted(false);
            return ResponseEntity.ok(service.saveCategory(category));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", e.getMessage()));
        }
    }

    /**
     * 메일 분류 관리 수정/상태 전이 (updateCategory)
     * - 주요 처리 흐름: 메일 분류 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 분류 관리 수정/상태 전이 (updateCategory)", description = "메일 분류 관리 PUT 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('mailTemplates', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> updateCategory(@PathVariable Long id, @jakarta.validation.Valid @RequestBody MailCategory category) {
        try {
            category.setId(id);
            return ResponseEntity.ok(service.saveCategory(category));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", e.getMessage()));
        }
    }

    /**
     * 메일 분류 관리 삭제/복구 (deleteCategory)
     * - 주요 처리 흐름: 메일 분류 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 분류 관리 삭제/복구 (deleteCategory)", description = "메일 분류 관리 DELETE 엔드포인트(/{id}) - 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('mailTemplates', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteCategory(@PathVariable Long id) {
        service.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }
}
