package com.example.ims.authz;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Constraint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 빈 본문으로는 입력 검사에서 끝나는 API 를, 검사를 통과하는 본문으로 역할별 확인한다. */
class ValidBodyAccessMatrixTest extends AuthzTestBase {

    private static final List<String> ROLES = List.of("ADMIN", "RESPONSIBLE_SALES", "QUALITY", "SALES",
            "MANUFACTURER", "USER", "DEVICE");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapping;
    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        seedRoles();
        for (String role : ROLES) {
            String username = "vb_" + role.toLowerCase();
            if (users.findByUsername(username).isEmpty()) {
                saveUser(username, "ROLE_" + role, role.equals("MANUFACTURER") ? "ZQVENDOR" : "더파운더즈");
            }
        }
    }

    @Test
    @DisplayName("본문이 필요한 API 의 역할별 허용과 거부가 기준표와 같다")
    void rolesMatchMatrixWithValidBody() throws Exception {
        var rules = EndpointCatalog.matrix();
        List<String> mismatches = new ArrayList<>(List.of("method,path,role,expected,status,message"));
        List<String> unverified = new ArrayList<>(List.of("method,path,role,status,reason"));
        Set<String> targets = new LinkedHashSet<>();
        Set<String> unverifiedApis = new LinkedHashSet<>();
        int checked = 0;

        for (var endpoint : EndpointCatalog.endpoints(mapping)) {
            var rule = rules.get(endpoint.key());
            MethodParameter bodyParameter = bodyParameter(endpoint);
            if (rule == null || rule.permission().equals("PUBLIC") || bodyParameter == null) {
                continue;
            }
            Type type = bodyParameter.getGenericParameterType();
            Object body = sample(type, 0);
            MvcResult probe = send("vb_admin", endpoint, null);
            if (!(probe.getResolvedException() instanceof MethodArgumentNotValidException)) {
                continue;
            }
            targets.add(endpoint.key());
            // 검사 오류가 남으면 지적된 항목의 값을 바꿔 다시 보낸다
            for (int attempt = 0; attempt < 6 && body != null; attempt++) {
                MvcResult result = send("vb_admin", endpoint, objectMapper.writeValueAsString(body));
                if (!(result.getResolvedException() instanceof MethodArgumentNotValidException invalid)) {
                    break;
                }
                repair(body, type, invalid.getBindingResult(), attempt);
            }
            String json = objectMapper.writeValueAsString(body);

            List<String> roles = new ArrayList<>(ROLES);
            roles.add("ANON");
            for (String role : roles) {
                if (rule.undetermined().contains(role)) {
                    continue;
                }
                boolean allowed = role.equals("ADMIN") || rule.allow().contains(role);
                MvcResult result = send(role.equals("ANON") ? null : "vb_" + role.toLowerCase(), endpoint, json);
                int status = result.getResponse().getStatus();
                boolean denied = status == 403 || status == 401;
                Exception resolved = result.getResolvedException();
                if (!denied && (status == 415 || status == 405 || resolved instanceof MethodArgumentNotValidException
                        || resolved instanceof org.springframework.http.converter.HttpMessageNotReadableException)) {
                    unverified.add(row(endpoint.method(), endpoint.pattern(), role, String.valueOf(status),
                            resolved == null ? "-" : resolved.getMessage()));
                    unverifiedApis.add(endpoint.key());
                    continue;
                }
                checked++;
                if (allowed == denied) {
                    mismatches.add(row(endpoint.method(), endpoint.pattern(), role, allowed ? "ALLOW" : "DENY",
                            String.valueOf(status), result.getResponse().getContentAsString(StandardCharsets.UTF_8)));
                }
            }
        }

        Path dir = Files.createDirectories(Path.of("target", "authz"));
        Files.write(dir.resolve("body-mismatch.csv"), mismatches, StandardCharsets.UTF_8);
        Files.write(dir.resolve("body-unverified.csv"), unverified, StandardCharsets.UTF_8);
        System.out.printf("[authz] bodyApis=%d checked=%d mismatch=%d unverifiedApis=%d%n",
                targets.size(), checked, mismatches.size() - 1, unverifiedApis.size());

        assertEquals(0, mismatches.size() - 1, "기준표와 다른 결과 수 (target/authz/body-mismatch.csv)");
    }

    private MvcResult send(String username, EndpointCatalog.Endpoint endpoint, String json) {
        var builder = EndpointCatalog.build(endpoint, v -> null);
        if (json != null) {
            builder.content(json);
        }
        var request = as(username, builder);
        return rolledBack(() -> mockMvc.perform(request).andReturn());
    }

    private static MethodParameter bodyParameter(EndpointCatalog.Endpoint endpoint) {
        for (MethodParameter parameter : endpoint.handler().getMethodParameters()) {
            if (parameter.hasParameterAnnotation(RequestBody.class)) {
                return parameter;
            }
        }
        return null;
    }

    /** 검사 조건이 붙은 항목만 채운 본문을 만든다. */
    private Object sample(Type type, int depth) {
        if (type instanceof ParameterizedType generic && generic.getRawType() instanceof Class<?> raw
                && java.util.Collection.class.isAssignableFrom(raw)) {
            return new ArrayList<>(List.of(value(generic.getActualTypeArguments()[0], null, depth)));
        }
        Map<String, Object> map = new LinkedHashMap<>();
        if (type instanceof Class<?> bean && bean.getName().startsWith("com.example.ims")) {
            for (Class<?> c = bean; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field field : c.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers()) && constrained(field)) {
                        map.put(jsonName(field), value(field.getGenericType(), field, depth));
                    }
                }
            }
        }
        return map;
    }

    private static boolean constrained(Field field) {
        for (Annotation annotation : field.getAnnotations()) {
            Class<? extends Annotation> kind = annotation.annotationType();
            if (kind.isAnnotationPresent(Constraint.class) || kind == jakarta.validation.Valid.class) {
                return true;
            }
        }
        return false;
    }

    private static String jsonName(Field field) {
        JsonProperty property = field.getAnnotation(JsonProperty.class);
        return property != null && !property.value().isEmpty() ? property.value() : field.getName();
    }

    private Object value(Type type, Field field, int depth) {
        if (type instanceof ParameterizedType) {
            return depth > 2 ? List.of() : sample(type, depth + 1);
        }
        Class<?> c = (Class<?>) type;
        if (c == String.class) {
            return field != null && field.isAnnotationPresent(jakarta.validation.constraints.Email.class)
                    ? "a@example.com" : "x";
        }
        if (Number.class.isAssignableFrom(c) || (c.isPrimitive() && c != boolean.class) || c == BigDecimal.class) {
            return 1;
        }
        if (c == Boolean.class || c == boolean.class) {
            return true;
        }
        if (c == LocalDate.class) {
            return "2026-01-01";
        }
        if (c == LocalDateTime.class) {
            return "2026-01-01T00:00:00";
        }
        if (c.isEnum()) {
            return ((Enum<?>) c.getEnumConstants()[0]).name();
        }
        return depth > 2 ? Map.of() : sample(c, depth + 1);
    }

    @SuppressWarnings("unchecked")
    private void repair(Object body, Type type, BindingResult errors, int attempt) {
        if (!(body instanceof Map<?, ?> map) || !(type instanceof Class<?> bean)) {
            return;
        }
        List<Object> candidates = List.of("x", "2026-01-01", "a@example.com", "ROLE_USER", "Abcd-1234!", 1);
        errors.getFieldErrors().forEach(error -> {
            String name = error.getField().split("[.\\[]")[0];
            for (Class<?> c = bean; c != null && c != Object.class; c = c.getSuperclass()) {
                try {
                    Field field = c.getDeclaredField(name);
                    Object next = field.getType() == String.class
                            ? candidates.get(attempt % candidates.size()) : value(field.getGenericType(), field, 0);
                    ((Map<String, Object>) map).put(jsonName(field), next);
                    return;
                } catch (NoSuchFieldException ignored) {
                    // 상위 클래스에서 찾는다
                }
            }
        });
    }

    private static String row(String... cells) {
        StringBuilder sb = new StringBuilder();
        for (String cell : cells) {
            String text = String.valueOf(cell).replace("\"", "'").replaceAll("[\\r\\n]+", " ");
            sb.append(sb.isEmpty() ? "" : ",").append('"')
                    .append(text.length() > 200 ? text.substring(0, 200) : text).append('"');
        }
        return sb.toString();
    }
}
