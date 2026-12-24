package com.example.ims.authz;

import org.springframework.core.MethodParameter;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** 서버에 등록된 API 목록과 기준표(authz/access-matrix.csv)를 읽고 요청을 만든다. */
final class EndpointCatalog {

    static final String MISSING_ID = "999999999";
    private static final Pattern VARIABLE = Pattern.compile("\\{\\*?(\\w+)(?::[^}]*)?}");

    record Endpoint(String method, String pattern, HandlerMethod handler) {
        String key() {
            return EndpointCatalog.key(method, pattern);
        }
    }

    record Rule(String method, String path, String permission, Set<String> allow, Set<String> undetermined) {
        /** 시스템 관리자는 기본 허용이며, allow 에 !ADMIN 이 있는 행만 거부다. */
        boolean allows(String role) {
            return role.equals("ADMIN") ? !allow.contains("!ADMIN") : allow.contains(role);
        }
    }

    static String key(String method, String path) {
        return method + " " + VARIABLE.matcher(path).replaceAll("{*}");
    }

    static List<Endpoint> endpoints(RequestMappingHandlerMapping mapping) {
        List<Endpoint> result = new ArrayList<>();
        for (var entry : mapping.getHandlerMethods().entrySet()) {
            HandlerMethod handler = entry.getValue();
            if (!handler.getBeanType().getName().startsWith("com.example.ims")) {
                continue;
            }
            RequestMappingInfo info = entry.getKey();
            for (String pattern : info.getPatternValues()) {
                for (var method : info.getMethodsCondition().getMethods()) {
                    result.add(new Endpoint(method.name(), pattern, handler));
                }
            }
        }
        result.sort((a, b) -> a.key().compareTo(b.key()));
        return result;
    }

    static Map<String, Rule> matrix() throws IOException {
        Map<String, Rule> rules = new LinkedHashMap<>();
        try (var reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource("authz/access-matrix.csv").getInputStream(), StandardCharsets.UTF_8))) {
            reader.readLine();
            String line;
            while ((line = reader.readLine()) != null) {
                List<String> c = cells(line);
                Rule rule = new Rule(c.get(0), c.get(1), c.get(2), set(c.get(3)), set(c.get(4)));
                rules.put(key(rule.method(), rule.path()), rule);
            }
        }
        return rules;
    }

    private static Set<String> set(String value) {
        return value.isEmpty() ? Set.of() : Set.of(value.split("\\|"));
    }

    private static List<String> cells(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (char ch : line.toCharArray()) {
            if (ch == '"') {
                quoted = !quoted;
            } else if (ch == ',' && !quoted) {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        cells.add(current.toString());
        return cells;
    }

    /**
     * 요청을 만든다. ids 는 경로 변수 이름을 받아 값을 돌려주며, null 이면 없는 번호를 쓴다.
     */
    static MockHttpServletRequestBuilder build(Endpoint endpoint, Function<String, String> ids) {
        Map<String, Class<?>> pathTypes = new LinkedHashMap<>();
        for (MethodParameter parameter : endpoint.handler().getMethodParameters()) {
            PathVariable annotation = parameter.getParameterAnnotation(PathVariable.class);
            if (annotation != null) {
                parameter.initParameterNameDiscovery(new org.springframework.core.DefaultParameterNameDiscoverer());
                String name = !annotation.value().isEmpty() ? annotation.value()
                        : !annotation.name().isEmpty() ? annotation.name() : parameter.getParameterName();
                pathTypes.put(name, parameter.getParameterType());
            }
        }

        Matcher matcher = VARIABLE.matcher(endpoint.pattern());
        StringBuilder path = new StringBuilder();
        while (matcher.find()) {
            String value = ids.apply(matcher.group(1));
            if (value == null) {
                value = dummy(pathTypes.getOrDefault(matcher.group(1), String.class), MISSING_ID, "NONE-0000");
            }
            matcher.appendReplacement(path, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(path);
        String url = path.toString().replace("/**", "/none.txt");

        List<String> fileParts = new ArrayList<>();
        Map<String, String> params = new LinkedHashMap<>();
        Class<?> body = null;
        for (MethodParameter parameter : endpoint.handler().getMethodParameters()) {
            parameter.initParameterNameDiscovery(new org.springframework.core.DefaultParameterNameDiscoverer());
            RequestParam param = parameter.getParameterAnnotation(RequestParam.class);
            RequestPart part = parameter.getParameterAnnotation(RequestPart.class);
            Class<?> type = parameter.getParameterType();
            if (parameter.hasParameterAnnotation(RequestBody.class)) {
                body = type;
            } else if (MultipartFile.class.isAssignableFrom(type) || MultipartFile[].class.isAssignableFrom(type) || part != null) {
                String name = part != null && !part.value().isEmpty() ? part.value()
                        : param != null && !param.value().isEmpty() ? param.value()
                        : param != null && !param.name().isEmpty() ? param.name() : parameter.getParameterName();
                fileParts.add(name);
            } else if (param != null && param.required() && param.defaultValue().equals(org.springframework.web.bind.annotation.ValueConstants.DEFAULT_NONE)) {
                String name = !param.value().isEmpty() ? param.value()
                        : !param.name().isEmpty() ? param.name() : parameter.getParameterName();
                params.put(name, dummy(type, "1", "x"));
            }
        }

        MockHttpServletRequestBuilder builder;
        if (!fileParts.isEmpty()) {
            var files = multipart(HttpMethod.valueOf(endpoint.method()), url);
            fileParts.forEach(name -> files.file(new MockMultipartFile(name, "a.txt", "text/plain", "a".getBytes())));
            builder = files;
        } else {
            builder = request(HttpMethod.valueOf(endpoint.method()), url);
            if (body != null) {
                builder.contentType("application/json")
                        .content(body.isArray() || java.util.Collection.class.isAssignableFrom(body) ? "[]" : "{}");
            }
        }
        params.forEach(builder::param);
        return builder;
    }

    private static String dummy(Class<?> type, String number, String text) {
        if (type == Long.class || type == long.class || type == Integer.class || type == int.class) {
            return number;
        }
        if (type == Boolean.class || type == boolean.class) {
            return "false";
        }
        if (type == java.time.LocalDate.class) {
            return "2026-01-01";
        }
        if (type == java.time.LocalDateTime.class) {
            return "2026-01-01T00:00:00";
        }
        if (type.isEnum()) {
            return ((Enum<?>) type.getEnumConstants()[0]).name();
        }
        return text;
    }
}
