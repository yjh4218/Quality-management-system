package com.example.ims.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * [기능 정의] 페이지네이션 요청 크기를 상한선 내로 제한하여 대용량 조회로 인한 OOM을 방지하는 유틸리티 클래스.
 * [주요 역할]
 * - 기존 {@link Pageable} 객체의 페이지 크기가 {@link #MAX_PAGE_SIZE}(100)를 초과하면 상한값으로 보정합니다.
 * - 음수 페이지 번호나 범위 밖의 페이지 크기를 안전하게 보정하여 {@link PageRequest}를 생성합니다.
 * [트랜잭션/보안/성능 정책]
 * - 인스턴스화를 차단한 정적 유틸리티 클래스이며, 최대 페이지 크기 100 / 기본 크기 20 정책을 강제합니다.
 * [연관 컴포넌트] {@link Pageable}, {@link PageRequest}, {@link Sort}
 */
public final class PageableUtils {
    public static final int MAX_PAGE_SIZE = 100;
    public static final int DEFAULT_PAGE_SIZE = 20;

    private PageableUtils() {}

    /**
     * 전달된 Pageable이 null이면 기본 PageRequest(0, 20)를 반환하고, 페이지 크기가 최대치(100)를 초과하면 100으로 제한합니다.
     *
     * @param pageable 원본 페이지네이션 정보
     * @return 페이지 크기가 보정된 {@link Pageable}
     */
    public static Pageable clamp(Pageable pageable) {
        // 1. null 입력 시 기본 페이지 요청(0, 20) 반환
        if (pageable == null) {
            return PageRequest.of(0, DEFAULT_PAGE_SIZE);
        }
        // 2. 페이지 크기가 최대 상한(100)을 초과하면 정렬 조건을 유지한 채 100으로 제한
        if (pageable.getPageSize() > MAX_PAGE_SIZE) {
            return PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort());
        }
        return pageable;
    }

    /**
     * 페이지 번호(0 이상)와 크기(1~100)를 안전하게 보정하여 Pageable을 생성합니다.
     *
     * @param page 요청 페이지 번호 (0부터 시작)
     * @param size 요청 페이지 크기
     * @return 보정된 {@link Pageable}
     */
    public static Pageable of(int page, int size) {
        // 음수 페이지 번호 및 1~MAX_PAGE_SIZE 범위 밖 크기 보정
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        return PageRequest.of(safePage, safeSize);
    }

    /**
     * 페이지 번호(0 이상), 크기(1~100), 정렬 조건을 적용하여 Pageable을 생성합니다.
     *
     * @param page 요청 페이지 번호 (0부터 시작)
     * @param size 요청 페이지 크기
     * @param sort 정렬 조건
     * @return 보정된 {@link Pageable}
     */
    public static Pageable of(int page, int size, Sort sort) {
        // 음수 페이지 번호 및 1~MAX_PAGE_SIZE 범위 밖 크기 보정 후 정렬 조건 적용
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        return PageRequest.of(safePage, safeSize, sort);
    }
}
