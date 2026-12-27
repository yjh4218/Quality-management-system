package com.example.ims.config;

import com.example.ims.controller.DocumentRequestManagementController;
import com.example.ims.controller.MasterDataController;
import com.example.ims.controller.PackagingSpecificationController;
import com.example.ims.controller.ProductController;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** 업체명 권한이 없으면 제품·포장사양·BOM 자재·서류 요청 응답에서 업체명 항목을 뺀다. 저장된 값은 건드리지 않는다. */
@ControllerAdvice(assignableTypes = {PackagingSpecificationController.class, MasterDataController.class,
        ProductController.class, DocumentRequestManagementController.class})
public class VendorNameResponseAdvice implements ResponseBodyAdvice<Object> {

    private final ObjectMapper objectMapper;

    public VendorNameResponseAdvice(ObjectMapper objectMapper) {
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
        boolean materials = returnType.getContainingClass() == MasterDataController.class;
        if (body == null || body instanceof String || body instanceof byte[] || body instanceof Resource
                || (materials && !request.getURI().getPath().contains("/materials"))
                || VendorVisibility.allowed()) {
            return body;
        }
        JsonNode tree = objectMapper.valueToTree(body);
        strip(tree, materials);
        return tree;
    }

    private void strip(JsonNode node, boolean materials) {
        if (node instanceof ObjectNode object) {
            object.remove("supplier");
            object.remove("bomManufacturer");
            // 제품의 부자재 업체명
            object.remove("manufacturerContainer");
            object.remove("manufacturerLabel");
            object.remove("manufacturerOuterBox");
            object.remove("manufacturerEtc");
            // 자재 마스터의 manufacturer 는 부자재 업체명이다.
            if (materials) {
                object.remove("manufacturer");
            }
        }
        node.forEach(child -> strip(child, materials));
    }
}
