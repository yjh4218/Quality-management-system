package com.example.ims.service;

import com.example.ims.entity.AccessLog;
import com.example.ims.repository.AccessLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 사용자 시스템 접속 및 페이지 뷰 이력(AccessLog)을 기록·조회·정리하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 사용자 로그인/접속 액션 및 SPA 페이지 열람(PAGE_VIEW) 로그를 비동기로 적재하고,
 * 관리자 모니터링을 위한 페이징/키워드 검색 및 만료 로그 배치 정리를 제공합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>요청 정보(IP, User-Agent) 추출 후 비동기 접속 로그 저장</li>
 *   <li>SPA 페이지 뷰 이력 비동기 적재</li>
 *   <li>최근 200건 조회, 페이징 조회, 키워드/기간별 검색</li>
 *   <li>보존 기간이 경과한 단순 접속 로그 배치 삭제</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>로그 저장은 {@code @Async("auditExecutor")}로 분리하여 HTTP 응답 스레드 블로킹 방지</li>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)} 적용</li>
 *   <li>법적 보존 대상인 {@code AuditLog}는 삭제하지 않고 {@code AccessLog}만 정리하여 DB 용량 보호</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link AccessLogRepository}, {@link com.example.ims.repository.UserRepository}</p>
 */
@Service
@RequiredArgsConstructor
public class AccessLogService {

    private final AccessLogRepository accessLogRepository;

    private final com.example.ims.repository.UserRepository userRepository;

    /**
     * HttpServletRequest에서 IP와 User-Agent를 추출하여 접속 로그를 비동기 저장합니다.
     *
     * @param username 사용자 계정명
     * @param name     사용자 표시 이름
     * @param action   수행 액션명
     * @param pageUrl  요청 URL 또는 페이지 경로
     * @param pageName 페이지명
     * @param request  HTTP 요청 객체 (null 허용)
     */
    public void log(String username, String name, String action, String pageUrl, String pageName, HttpServletRequest request) {
        // 1. 요청 객체가 존재하는 경우 클라이언트 IP와 User-Agent 추출 (미존재 시 기본값 사용)
        String ipAddress = "127.0.0.1";
        String userAgent = "System";
        try {
            if (request != null) {
                ipAddress = request.getRemoteAddr();
                userAgent = request.getHeader("User-Agent");
            }
        } catch (Exception ignored) {}
        // 2. HTTP 스레드 블로킹 방지를 위해 비동기 로그 저장 위임
        saveLogAsync(username, name, action, pageUrl, pageName, ipAddress, userAgent);
    }

    /**
     * 접속 로그를 전용 스레드 풀({@code auditExecutor})에서 비동기 저장합니다.
     *
     * @param username  사용자 계정명
     * @param name      사용자 이름 (미지정 시 DB에서 조회 보완)
     * @param action    수행 액션
     * @param pageUrl   페이지 URL
     * @param pageName  페이지명
     * @param ipAddress 클라이언트 IP 주소
     * @param userAgent 클라이언트 User-Agent 헤더
     */
    @org.springframework.scheduling.annotation.Async("auditExecutor")
    @Transactional
    public void saveLogAsync(String username, String name, String action, String pageUrl, String pageName, String ipAddress, String userAgent) {
        // 1. 표시 이름이 비어 있거나 계정명과 같으면 사용자 테이블에서 실명 보완 조회
        String resolvedName = name;
        if (resolvedName == null || resolvedName.equals(username)) {
            try {
                resolvedName = userRepository.findByUsername(username)
                        .map(u -> u.getName())
                        .orElse(username);
            } catch (Exception ignored) {}
        }

        // 2. AccessLog 엔티티 생성 및 DB 영속화
        AccessLog log = AccessLog.builder()
                .username(username)
                .name(resolvedName)
                .action(action)
                .pageUrl(pageUrl)
                .pageName(pageName)
                .ipAddress(ipAddress != null ? ipAddress : "127.0.0.1")
                .userAgent(userAgent != null ? userAgent : "System")
                .build();

        accessLogRepository.save(log);
    }

    /**
     * SPA 페이지 열람(PAGE_VIEW) 이력을 비동기 기록합니다.
     *
     * @param username  사용자 계정명 (미지정 시 anonymous)
     * @param pageKey   페이지 식별 키(URL)
     * @param pageTitle 페이지 제목
     * @param now       기록 시각 (null이면 현재 시각 사용)
     */
    @org.springframework.scheduling.annotation.Async("auditExecutor")
    @Transactional
    public void recordPageView(String username, String pageKey, String pageTitle, java.time.LocalDateTime now) {
        // 1. 비로그인/공백 계정명은 anonymous로 정규화
        if (username == null || username.trim().isEmpty()) {
            username = "anonymous";
        }
        
        // 2. 등록 사용자의 실명 조회 (조회 실패 시 계정명 유지)
        String name = username;
        try {
            var userOpt = userRepository.findByUsername(username);
            if (userOpt.isPresent()) {
                name = userOpt.get().getName();
            }
        } catch (Exception e) {
            // ignore
        }

        // 3. PAGE_VIEW 접속 로그 빌드 및 저장
        AccessLog log = AccessLog.builder()
                .username(username)
                .name(name)
                .action("PAGE_VIEW")
                .pageUrl(pageKey)
                .pageName(pageTitle)
                .ipAddress("127.0.0.1")
                .userAgent("Web Client / Single Page App")
                .createdAt(now != null ? now : java.time.LocalDateTime.now())
                .build();

        accessLogRepository.save(log);
    }

    /**
     * 최근 접속 로그 최대 200건을 최신순으로 조회합니다.
     *
     * @return 최근 접속 로그 목록
     */
    @Transactional(readOnly = true)
    public List<AccessLog> getAllLogs() {
        return accessLogRepository.findTop200ByOrderByCreatedAtDesc();
    }

    /**
     * 전체 접속 로그를 최신순으로 페이징 조회합니다.
     *
     * @param pageable 페이징 및 정렬 정보
     * @return 페이징된 접속 로그 목록
     */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<AccessLog> getLogsPaged(org.springframework.data.domain.Pageable pageable) {
        return accessLogRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    /**
     * 키워드 및 기간 조건으로 접속 로그를 검색합니다.
     *
     * @param keyword   검색 키워드 (사용자명, URL, 액션 등)
     * @param startDate 조회 시작 일시
     * @param endDate   조회 종료 일시
     * @param pageable  페이징 정보
     * @return 검색 조건에 일치하는 페이징된 접속 로그
     */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<AccessLog> searchLogs(
            String keyword,
            java.time.LocalDateTime startDate,
            java.time.LocalDateTime endDate,
            org.springframework.data.domain.Pageable pageable) {
        String cleanKeyword = (keyword != null && !keyword.trim().isEmpty()) ? keyword.trim() : null;
        return accessLogRepository.searchLogs(cleanKeyword, startDate, endDate, pageable);
    }

    /**
     * [Supabase 500MB 용량 보호] 90일(설정값) 경과한 단순 트래픽성 접속/페이지뷰 로그 정리.
     * 법적 보존 대상인 AuditLog는 절대 삭제하지 않으며, AccessLog만 배치 삭제합니다.
     *
     * @param cutoffDate 삭제 기준 일시 (이 시각 이전 데이터 삭제)
     * @return 삭제된 로그 건수
     */
    @Transactional
    public int purgeExpiredLogs(java.time.LocalDateTime cutoffDate) {
        return accessLogRepository.deleteByCreatedAtBefore(cutoffDate);
    }
}
