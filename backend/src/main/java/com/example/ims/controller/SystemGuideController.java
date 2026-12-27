package com.example.ims.controller;

import com.example.ims.entity.SystemPageGuide;
import com.example.ims.repository.SystemPageGuideRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * Public controller for fetching system page guides on the frontend.
 */
/**
 * [기능 정의] 메뉴별 사용자 가이드 및 규제 매뉴얼 배너 콘텐츠를 조회·편집하는 컨트롤러입니다.
 * [주요 역할] 화면 키별 가이드 조회(GET 공개) 및 관리자 가이드 작성/수정
 * [접근 권한/격리 정책] GET /api/guides/** 공개 열람 허용, 등록/수정/삭제는 ROLE_ADMIN 전용
 * [연관 서비스/화면] SystemPageGuideRepository / GuideManagementPage.jsx, RegulatoryManualBanner.jsx
 */
@Tag(name = "01-화면 도움말·매뉴얼 관리", description = "각 화면별 운영 가이드 및 규제 안내 문구 관리 API")
@RestController
@RequestMapping("/api/guides")
@RequiredArgsConstructor
public class SystemGuideController {

    private final SystemPageGuideRepository systemPageGuideRepository;

    /**
     * 화면 도움말·매뉴얼 관리 목록/상세 조회 (getAllGuides)
     * - 주요 처리 흐름: 화면 도움말·매뉴얼 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "화면 도움말·매뉴얼 관리 목록/상세 조회 (getAllGuides)", description = "화면 도움말·매뉴얼 관리 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping
    public ResponseEntity<List<SystemPageGuide>> getAllGuides() {
        return ResponseEntity.ok(systemPageGuideRepository.findAll());
    }

    /**
     * 화면 도움말·매뉴얼 관리 목록/상세 조회 (getGuideByKey)
     * - 주요 처리 흐름: 화면 도움말·매뉴얼 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "화면 도움말·매뉴얼 관리 목록/상세 조회 (getGuideByKey)", description = "화면 도움말·매뉴얼 관리 GET 엔드포인트(/{pageKey}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/{pageKey}")
    public ResponseEntity<SystemPageGuide> getGuideByKey(@PathVariable String pageKey) {
        return systemPageGuideRepository.findByPageKey(pageKey)
                .map(ResponseEntity::ok)
                .orElseGet(() -> {
                    SystemPageGuide defaultGuide = SystemPageGuide.builder()
                            .pageKey(pageKey)
                            .title(pageKey)
                            .content("시스템 표준 운영 가이드입니다.")
                            .sectionsJson("[]")
                            .updatedBy("SYSTEM_DEFAULT")
                            .build();
                    return ResponseEntity.ok(defaultGuide);
                });
    }

    /**
     * 화면 도움말·매뉴얼 관리 신규 등록/제출 (saveGuide)
     * - 주요 처리 흐름: 화면 도움말·매뉴얼 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('guideManagement', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "화면 도움말·매뉴얼 관리 신규 등록/제출 (saveGuide)", description = "화면 도움말·매뉴얼 관리 POST 엔드포인트(/) - 권한: @perm.can('guideManagement', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping
    @PreAuthorize("@perm.can('guideManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<SystemPageGuide> saveGuide(@RequestBody SystemPageGuide guide) {
        // [수정] ID가 있으면 기존 가이드 업데이트, 없으면 신규 생성
        SystemPageGuide existing = systemPageGuideRepository.findByPageKey(guide.getPageKey()).orElse(null);
        if (existing != null) {
            existing.setTitle(guide.getTitle());
            existing.setContent(guide.getContent());
            existing.setSectionsJson(guide.getSectionsJson());
            existing.setUpdatedBy(guide.getUpdatedBy());
            return ResponseEntity.ok(systemPageGuideRepository.save(existing));
        }
        guide.setId(null);
        return ResponseEntity.ok(systemPageGuideRepository.save(guide));
    }

    /**
     * 화면 도움말·매뉴얼 관리 삭제/복구 (deleteGuide)
     * - 주요 처리 흐름: 화면 도움말·매뉴얼 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('guideManagement', 'DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "화면 도움말·매뉴얼 관리 삭제/복구 (deleteGuide)", description = "화면 도움말·매뉴얼 관리 DELETE 엔드포인트(/{id}) - 권한: @perm.can('guideManagement', 'DELETE')")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('guideManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteGuide(@PathVariable Long id) {
        systemPageGuideRepository.deleteById(id);
        return ResponseEntity.ok().build();
    }
}
