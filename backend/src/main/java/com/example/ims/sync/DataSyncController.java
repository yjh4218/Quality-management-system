package com.example.ims.sync;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * [기능 정의] Supabase 운영 데이터를 로컬 H2 데이터베이스로 동기화(Sync-Down)하고 테이블 목록을 조회하는 관리자용 컨트롤러.
 * [주요 역할]
 * - `POST /api/admin/system/sync-down`: Supabase의 전체 테이블 데이터를 로컬 H2 DB로 일괄 동기화합니다.
 * - `GET /api/admin/system/list-tables`: H2 및 Supabase의 테이블 목록을 비교 조회합니다.
 * [트랜잭션/보안/성능 정책]
 * - 클래스 내 모든 엔드포인트는 `@PreAuthorize("hasRole('ADMIN')")`로 관리자 권한을 엄격히 제한합니다.
 * [연관 컴포넌트] {@link DataSyncDownService}
 */
// 운영 DB를 로컬 H2로 내려받는 개발용 기능이라 운영 프로파일에서는 등록하지 않는다.
@org.springframework.context.annotation.Profile({"local", "dev"})
@RestController
@RequestMapping("/api/admin/system")
@RequiredArgsConstructor
@Slf4j
public class DataSyncController {

    private final DataSyncDownService syncService;

    /**
     * Supabase 데이터베이스의 전체 데이터를 로컬 H2 데이터베이스로 동기화(Sync-Down)합니다.
     *
     * @return 동기화 성공 메시지 또는 500 오류 응답
     */
    @PostMapping("/sync-down")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> syncDown() {
        try {
            // 1. Supabase -> H2 전체 테이블 동기화 실행
            syncService.syncDownAll();
            return ResponseEntity.ok(Map.of("message", "Data sync from Supabase to H2 completed successfully."));
        } catch (Exception e) {
            // 2. 동기화 실패 시 원인 로깅 및 500 에러 반환
            log.error("Sync-down API failed", e);
            return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 로컬 H2 및 원격 Supabase 데이터베이스의 공개(PUBLIC) 테이블 목록을 조회합니다.
     *
     * @return `h2`, `supabase` 키에 각각의 테이블 이름 목록을 담은 응답
     */
    @GetMapping("/list-tables")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> listTables() {
        // H2 및 Supabase 공개 스키마 테이블 목록을 각각 조회해 비교 맵으로 반환
        List<String> h2Tables = syncService.getH2Tables();
        List<String> supabaseTables = syncService.getSupabaseTables();
        return ResponseEntity.ok(Map.of("h2", h2Tables, "supabase", supabaseTables));
    }
}
