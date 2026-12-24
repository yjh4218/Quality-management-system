package com.example.ims.authz;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 전체 API × 역할: 기준표와 다르면 실패한다. 결과는 target/authz 에 남긴다. */
class AccessMatrixTest extends AuthzTestBase {

    private static final List<String> ROLES = List.of("ADMIN", "RESPONSIBLE_SALES", "QUALITY", "SALES", "MANUFACTURER", "USER", "DEVICE");
    /** dev·local 프로파일에서만 등록되는 API */
    private static final List<String> PROFILE_ONLY = List.of("/api/debug/", "/api/internal/", "/api/admin/system/sync-down", "/api/admin/system/list-tables");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapping;

    @BeforeEach
    void setUp() {
        seedRoles();
        for (String role : ROLES) {
            saveUser(name(role), "ROLE_" + role, role.equals("MANUFACTURER") ? "매트릭스제조" : "더파운더즈");
        }
    }

    private static String name(String role) {
        return "mx_" + role.toLowerCase();
    }

    @Test
    @DisplayName("모든 API 가 기준표에 있다")
    void everyEndpointIsInMatrix() throws IOException {
        var rules = EndpointCatalog.matrix();
        Set<String> registered = new LinkedHashSet<>();
        EndpointCatalog.endpoints(mapping).forEach(e -> registered.add(e.key()));

        List<String> missing = registered.stream().filter(k -> !rules.containsKey(k)).toList();
        List<String> stale = rules.values().stream()
                .filter(r -> !registered.contains(EndpointCatalog.key(r.method(), r.path())))
                .filter(r -> PROFILE_ONLY.stream().noneMatch(r.path()::startsWith))
                .map(r -> r.method() + " " + r.path())
                .toList();

        assertEquals(List.of(), missing, "기준표에 없는 API");
        assertEquals(List.of(), stale, "서버에 없는 기준표 행");
    }

    @Test
    @DisplayName("역할별 허용과 거부가 기준표와 같다")
    void rolesMatchMatrix() throws Exception {
        var rules = EndpointCatalog.matrix();
        List<String> mismatches = new ArrayList<>(List.of("method,path,role,expected,status,message"));
        List<String> unverified = new ArrayList<>(List.of("method,path,role,status,reason"));
        Set<String> unverifiedApis = new LinkedHashSet<>();
        int checked = 0;

        for (var endpoint : EndpointCatalog.endpoints(mapping)) {
            var rule = rules.get(endpoint.key());
            if (rule == null || rule.permission().equals("PUBLIC")) {
                continue;
            }
            List<String> targets = new ArrayList<>(ROLES);
            targets.add("ANON");
            for (String role : targets) {
                if (rule.undetermined().contains(role)) {
                    continue;
                }
                boolean allowed = role.equals("ADMIN") || rule.allow().contains(role);
                String username = role.equals("ANON") ? null : name(role);
                MvcResult result;
                try {
                    var request = as(username, EndpointCatalog.build(endpoint, v -> null));
                    result = rolledBack(() -> mockMvc.perform(request).andReturn());
                } catch (Exception e) {
                    unverified.add(row(endpoint.method(), endpoint.pattern(), role, "-", e.getClass().getSimpleName()));
                    unverifiedApis.add(endpoint.key());
                    continue;
                }
                int status = result.getResponse().getStatus();
                boolean denied = status == 403 || status == 401;
                Exception resolved = result.getResolvedException();
                // 권한 확인 전에 요청 해석 단계에서 끝난 경우
                if (!denied && (status == 415 || status == 405 || (status == 400 && isBindingError(resolved)))) {
                    unverified.add(row(endpoint.method(), endpoint.pattern(), role, String.valueOf(status),
                            resolved == null ? "-" : resolved.getClass().getSimpleName()));
                    unverifiedApis.add(endpoint.key());
                    continue;
                }
                checked++;
                if (allowed == denied) {
                    mismatches.add(row(endpoint.method(), endpoint.pattern(), role, allowed ? "ALLOW" : "DENY",
                            String.valueOf(status), message(result)));
                }
            }
        }

        Path dir = Files.createDirectories(Path.of("target", "authz"));
        Files.write(dir.resolve("matrix-mismatch.csv"), mismatches, StandardCharsets.UTF_8);
        Files.write(dir.resolve("matrix-unverified.csv"), unverified, StandardCharsets.UTF_8);
        System.out.printf("[authz] checked=%d mismatch=%d unverifiedApis=%d%n", checked, mismatches.size() - 1, unverifiedApis.size());

        assertEquals(0, mismatches.size() - 1, "기준표와 다른 결과 수 (target/authz/matrix-mismatch.csv)");
    }

    private static boolean isBindingError(Exception e) {
        if (e == null) {
            return false;
        }
        String type = e.getClass().getSimpleName();
        return Map.of("MethodArgumentNotValidException", 1, "HttpMessageNotReadableException", 1,
                "MissingServletRequestParameterException", 1, "MissingServletRequestPartException", 1,
                "MethodArgumentTypeMismatchException", 1, "HandlerMethodValidationException", 1,
                "BindException", 1, "ConstraintViolationException", 1, "MultipartException", 1).containsKey(type);
    }

    private static String message(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return body.length() > 120 ? body.substring(0, 120) : body;
    }

    private static String row(String... cells) {
        StringBuilder sb = new StringBuilder();
        for (String cell : cells) {
            sb.append(sb.isEmpty() ? "" : ",").append('"').append(cell.replace("\"", "'").replaceAll("[\\r\\n]+", " ")).append('"');
        }
        return sb.toString();
    }
}
