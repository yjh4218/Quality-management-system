package com.example.ims.repository;

import com.example.ims.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * [기능 정의] 비밀번호 재설정 일회용 토큰 해시 조회 리포지토리.
 * [대상 엔티티/테이블] PasswordResetToken / password_reset_tokens
 */
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    /** 같은 토큰을 동시에 두 번 쓰지 못하게 행을 잠근다. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    /** 비밀번호가 바뀌면 남은 링크를 모두 못 쓰게 한다. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update PasswordResetToken t set t.used = true where t.username = ?1")
    void invalidateAll(String username);
}
