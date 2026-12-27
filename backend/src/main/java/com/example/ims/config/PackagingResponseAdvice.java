package com.example.ims.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 포장 정보 조회 권한이 없으면 응답에서 제품의 포장 항목을 뺀다. 저장된 값은 건드리지 않는다.
 * 제품이 다른 응답에 포함되어 나가는 경우가 있어 모든 업무 컨트롤러에 적용한다.
 */
@ControllerAdvice(basePackages = "com.example.ims.controller")
@Order(1)
public class PackagingResponseAdvice implements ResponseBodyAdvice<Object> {

    /** 제품 목록처럼 포장 항목을 한 단계에 펼쳐 내보내는 응답의 항목 이름 */
    private static final java.util.List<String> FIELDS = java.util.stream.Stream.concat(
            java.util.stream.Stream.of("packagingMaterial", "packagingMaterialType", "packagingCertificates",
                    "materialRemarks"),
            java.util.stream.Stream.of("Body", "Label", "Cap", "Sealing", "Pump", "OuterBox", "Tool", "Packing", "Etc")
                    .flatMap(part -> java.util.stream.Stream.of("material" + part, "weight" + part)))
            .toList();

    private final ObjectMapper objectMapper;

    public PackagingResponseAdvice(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request,
            ServerHttpResponse response) {
        if (body == null || body instanceof String || body instanceof byte[] || body instanceof Resource
                || PackagingVisibility.allowed()) {
            return body;
        }
        JsonNode tree = objectMapper.valueToTree(body);
        strip(tree);
        return tree;
    }

    private void strip(JsonNode node) {
        if (node instanceof ObjectNode object) {
            object.remove(FIELDS);
            object.remove("manufacturerContainer");
            object.remove("manufacturerLabel");
            object.remove("manufacturerOuterBox");
            object.remove("manufacturerEtc");
        }
        node.forEach(this::strip);
    }
}
