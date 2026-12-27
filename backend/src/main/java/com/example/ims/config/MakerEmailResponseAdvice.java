package com.example.ims.config;

import com.example.ims.controller.DocumentRequestManagementController;
import com.example.ims.service.MakerEmailAccess;
import com.example.ims.service.PermissionService;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.function.BooleanSupplier;

/** 다른 응답 가공보다 먼저, 이 요청에서 제조사 메일 주소를 가릴지 표시한다. 판정은 주소가 실제로 나갈 때 한 번만 한다. */
@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MakerEmailResponseAdvice implements ResponseBodyAdvice<Object> {

    private final MakerEmailAccess access;
    private final PermissionService permissionService;

    public MakerEmailResponseAdvice(MakerEmailAccess access, PermissionService permissionService) {
        this.access = access;
        this.permissionService = permissionService;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request,
            ServerHttpResponse response) {
        if (request instanceof ServletServerHttpRequest servlet) {
            // 서류 재요청 메일은 서류 관리 편집 칸으로 보내므로, 그 화면에서는 편집 칸도 그대로 받는다.
            boolean documents = returnType.getContainingClass() == DocumentRequestManagementController.class;
            servlet.getServletRequest().setAttribute(MakerEmailSerializer.HIDE, new BooleanSupplier() {
                private Boolean hide;

                @Override
                public boolean getAsBoolean() {
                    if (hide == null) {
                        hide = !access.visible() && !(documents && permissionService.can("documentRequests", "EDIT"));
                    }
                    return hide;
                }
            });
        }
        return body;
    }
}
