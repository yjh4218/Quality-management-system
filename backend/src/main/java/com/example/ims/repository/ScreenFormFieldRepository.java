package com.example.ims.repository;

import com.example.ims.entity.ScreenFormField;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * [기능 정의] 노코드 동적 화면 하위 페이지 폼 필드({@link ScreenFormField}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ScreenFormField} (`screen_form_fields`)
 * [주요 조회 정책] 하위 페이지 ID 기준 표시순서(`displayOrder`) 오름차순 조회
 */
@Repository
public interface ScreenFormFieldRepository extends JpaRepository<ScreenFormField, Long> {
    /**
     * 특정 하위 페이지 ID(`subPageId`)에 속한 폼 필드 목록을 표시순서(`displayOrder`) 오름차순으로 조회합니다.
     *
     * @param subPageId 하위 페이지 ID
     * @return 표시순서 오름차순 정렬된 폼 필드 목록
     */
    List<ScreenFormField> findBySubPageIdOrderByDisplayOrderAsc(Long subPageId);
}
