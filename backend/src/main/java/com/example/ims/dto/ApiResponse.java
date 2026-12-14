package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * [기능 정의] REST API 공통 표준 응답 래퍼 DTO
 * [사용 위치] 전 컨트롤러 엔드포인트 및 프론트엔드 api.jsx 인터셉터
 * [주의사항] success 여부와 함께 data, message, timestamp를 일관된 포맷으로 반환
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApiResponse<T> {
    /** 요청 처리 성공 여부 */
    private boolean success;
    /** 사용자 안내 또는 오류 메시지 */
    private String message;
    /** 실제 응답 페이로드 데이터 */
    private T data;
    /** 응답 생성 시각 (기본값: 현재 시각) */
    @Builder.Default
    private LocalDateTime timestamp = LocalDateTime.now();

    /**
     * 기본 성공 메시지를 포함한 성공 응답을 생성합니다.
     * @param data 응답 데이터
     * @return 성공 ApiResponse 객체
     */
    public static <T> ApiResponse<T> success(T data) {
        // 기본 성공 메시지("Operation successful")와 데이터를 래핑하여 반환
        return ApiResponse.<T>builder()
                .success(true)
                .message("Operation successful")
                .data(data)
                .build();
    }

    /**
     * 사용자 지정 메시지를 포함한 성공 응답을 생성합니다.
     * @param message 성공 안내 메시지
     * @param data 응답 데이터
     * @return 성공 ApiResponse 객체
     */
    public static <T> ApiResponse<T> success(String message, T data) {
        // 지정된 메시지와 데이터를 래핑하여 반환
        return ApiResponse.<T>builder()
                .success(true)
                .message(message)
                .data(data)
                .build();
    }

    /**
     * 실패 응답을 생성합니다.
     * @param message 오류 설명 메시지
     * @return 실패 ApiResponse 객체 (data=null)
     */
    public static <T> ApiResponse<T> error(String message) {
        // success=false 및 오류 메시지를 담아 반환
        return ApiResponse.<T>builder()
                .success(false)
                .message(message)
                .build();
    }
}
