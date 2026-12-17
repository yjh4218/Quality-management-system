package com.example.ims.repository;

import com.example.ims.entity.SystemSetting;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * [기능 정의] 시스템 전역 동적 설정(Resend API 키·SMTP 등, {@link SystemSetting}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link SystemSetting} (`system_settings`)
 * [주요 조회 정책] 설정 키(String PK) 기반 {@link JpaRepository} 기본 단건 조회 및 저장
 */
public interface SystemSettingRepository extends JpaRepository<SystemSetting, String> {
}
