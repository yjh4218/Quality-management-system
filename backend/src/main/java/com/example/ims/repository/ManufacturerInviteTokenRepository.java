package com.example.ims.repository;

import com.example.ims.entity.ManufacturerInviteToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * [기능 정의] 협력 제조사 회원가입 초대 토큰({@link ManufacturerInviteToken}) 데이터 접근 리포지토리입니다.
 * [대상 엔티티/테이블] {@link ManufacturerInviteToken} (`manufacturer_invite_tokens`)
 * [주요 조회 패턴] UUID 초대 토큰 단건 조회
 */
public interface ManufacturerInviteTokenRepository extends JpaRepository<ManufacturerInviteToken, Long> {
    Optional<ManufacturerInviteToken> findByToken(String token);
}
