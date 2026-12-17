package com.example.ims.repository;

import com.example.ims.entity.ManufacturerInviteToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * [기능 정의] 협력 제조사 회원가입 초대 토큰({@link ManufacturerInviteToken}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ManufacturerInviteToken} (`manufacturer_invite_tokens`)
 * [주요 조회 정책] UUID 초대 토큰 단건 조회
 */
public interface ManufacturerInviteTokenRepository extends JpaRepository<ManufacturerInviteToken, Long> {
    /**
     * 초대 토큰 문자열로 제조사 회원가입 초대 토큰 정보를 단건 조회합니다.
     *
     * @param token 초대 토큰 문자열(UUID)
     * @return 초대 토큰 Optional
     */
    Optional<ManufacturerInviteToken> findByToken(String token);
}
