package com.example.ims.controller;

import com.example.ims.dto.PackagingSpecFullDto;
import com.example.ims.entity.AccessLog;
import com.example.ims.entity.PackagingSpecification;
import com.example.ims.exception.GlobalExceptionHandler;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.AccessLogService;
import com.example.ims.service.AuditLogService;
import com.example.ims.service.PackagingSpecService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
public class OptimisticLockAndLogPagingIntegrationTest {

    private MockMvc specMockMvc;
    private MockMvc accessLogMockMvc;
    private MockMvc pageLogMockMvc;

    @Mock
    private PackagingSpecService specService;

    @Mock
    private AccessLogService accessLogService;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private com.example.ims.service.BugReportService bugReportService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private com.example.ims.repository.PackagingSpecificationRepository specRepository;

    @Mock
    private com.example.ims.service.PlanningSetSharing sharing;

    @InjectMocks
    private PackagingSpecificationController specController;

    @InjectMocks
    private AccessLogController accessLogController;

    @InjectMocks
    private PageLogController pageLogController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        specMockMvc = MockMvcBuilders.standaloneSetup(specController)
                .setCustomArgumentResolvers(new org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler(bugReportService))
                .build();

        accessLogMockMvc = MockMvcBuilders.standaloneSetup(accessLogController)
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver(), new org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler(bugReportService))
                .build();

        pageLogMockMvc = MockMvcBuilders.standaloneSetup(pageLogController)
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver(), new org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler(bugReportService))
                .build();
    }

    @Test
    @DisplayName("포장사양서 동시 수정 충돌 시 HTTP 409 Conflict 및 한글 안내 메시지 응답 검증")
    void saveFullSpec_conflict_returns409WithKoreanMessage() throws Exception {
        // Given: specService throws ObjectOptimisticLockingFailureException
        given(specService.saveFullSpec(any(), any()))
                .willThrow(new ObjectOptimisticLockingFailureException(PackagingSpecification.class, 100L));

        PackagingSpecFullDto dto = PackagingSpecFullDto.builder()
                .spec(PackagingSpecification.builder().id(100L).optLockVersion(1L).build())
                .build();

        org.springframework.security.core.userdetails.User adminUser = new org.springframework.security.core.userdetails.User("admin", "pass", Collections.emptyList());
        org.springframework.security.core.Authentication auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(adminUser, "pass", adminUser.getAuthorities());

        // When & Then
        specMockMvc.perform(post("/api/packaging-specs/save-full")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("OptimisticLockingFailure"))
                .andExpect(jsonPath("$.message").value("다른 사용자가 먼저 수정했습니다. 새로고침 후 다시 시도해 주세요."));
    }

    @Test
    @DisplayName("포장사양서 정상 수정 시 200 OK 응답 및 최신 optLockVersion 반환 검증")
    void saveFullSpec_success_returns200() throws Exception {
        // Given: 정상 저장 성공
        PackagingSpecification savedSpec = PackagingSpecification.builder()
                .id(100L)
                .optLockVersion(2L)
                .barcode("8801234567890")
                .build();
        PackagingSpecFullDto savedDto = PackagingSpecFullDto.builder().spec(savedSpec).build();

        given(specService.saveFullSpec(any(), any())).willReturn(savedDto);

        PackagingSpecFullDto requestDto = PackagingSpecFullDto.builder()
                .spec(PackagingSpecification.builder().id(100L).optLockVersion(1L).build())
                .build();

        org.springframework.security.core.userdetails.User adminUser = new org.springframework.security.core.userdetails.User("admin", "pass", Collections.emptyList());
        org.springframework.security.core.Authentication auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(adminUser, "pass", adminUser.getAuthorities());

        // When & Then
        specMockMvc.perform(post("/api/packaging-specs/save-full")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spec.optLockVersion").value(2));
    }

    @Test
    @DisplayName("AccessLogController 키워드/페이징 검색 엔드포인트 200 OK 검증")
    void getAccessLogs_withPagingAndKeyword_returns200() throws Exception {
        AccessLog log = AccessLog.builder().id(1L).username("admin").action("PAGE_VIEW").build();
        given(accessLogService.searchLogs(eq("admin"), any(), any(), any()))
                .willReturn(new PageImpl<>(Collections.singletonList(log), PageRequest.of(0, 50), 1));

        accessLogMockMvc.perform(get("/api/logs/access")
                        .param("keyword", "admin")
                        .param("page", "0")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].username").value("admin"));
    }

    @Test
    @DisplayName("PageLogController GET /api/logs 페이징 및 키워드 검색 엔드포인트 200 OK 검증")
    void getPageLogs_withPaging_returns200() throws Exception {
        AccessLog log = AccessLog.builder().id(2L).username("operator").pageName("대시보드").build();
        given(accessLogService.searchLogs(eq("대시보드"), any(), any(), any()))
                .willReturn(new PageImpl<>(Collections.singletonList(log), PageRequest.of(0, 50), 1));

        pageLogMockMvc.perform(get("/api/logs")
                        .param("keyword", "대시보드")
                        .param("page", "0")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].username").value("operator"));
    }
}
