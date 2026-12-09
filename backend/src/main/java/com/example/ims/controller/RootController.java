package com.example.ims.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * Global Root Controller to handle the base URL.
 * Essential for Render Health Checks pointing to the domain root.
 */
/**
 * [기능 정의] 서비스 루트(/) 헬스 체크 및 기본 안내 응답을 제공합니다.
 * [주요 역할] 프록시/컨테이너 기본 상태 확인 응답
 * [접근 권한/격리 정책] 공개 허용 (SecurityConfig permitAll)
 * [연관 서비스/화면] 인프라 헬스체크
 */
@Tag(name = "05-루트 헬스·엔트리", description = "백엔드 루트 경로 상태 응답 엔드포인트")
@RestController
public class RootController {

    /**
     * 루트 헬스·엔트리 조회 (root)
     * - 주요 처리 흐름: 루트 헬스·엔트리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "루트 헬스·엔트리 조회 (root)", description = "루트 헬스·엔트리 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/")
    public ResponseEntity<String> root() {
        return ResponseEntity.ok("IMS-API-v6-LIVE");
    }
}
