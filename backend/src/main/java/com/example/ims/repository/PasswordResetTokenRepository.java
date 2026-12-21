package com.example.ims.repository;

import com.example.ims.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * [기능 정의] 비밀번호 재설정 일회용 토큰 해시 조회 리포지토리.
 * [대상 엔티티/테이블] PasswordResetToken / password_reset_tokens
 */
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);
}
