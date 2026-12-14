package com.example.ims.service;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.ManufacturerInviteToken;
import com.example.ims.repository.ManufacturerInviteTokenRepository;
import com.example.ims.repository.ManufacturerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 제조사 초대 토큰 관리 서비스.
 *
 * <p>[기능 정의]
 * 신규 제조사 회원가입 시 사용할 1회성 초대 링크(토큰)를 생성, 검증 및 사용 처리한다.</p>
 *
 * <p>[주요 역할]
 * - 특정 제조사에 귀속된 7일 유효 UUID 기반 초대 토큰 발급 및 감사 로그 기록
 * - 초대 토큰의 존재 여부, 만료 여부, 기사용 여부 유효성 검증
 * - 회원가입 완료 시 토큰 사용 시각 기록 및 사용 완료 감사 로그 적재</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 클래스 레벨 {@code @Transactional} 적용, 조회성 검증 메서드는 {@code @Transactional(readOnly = true)}로 분리
 * - 감사 로그 기록 실패가 핵심 토큰 트랜잭션을 롤백하지 않도록 예외 격리 처리</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link ManufacturerInviteTokenRepository}, {@link ManufacturerRepository}, {@link AuditLogService}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class ManufacturerInviteService {

    private final ManufacturerInviteTokenRepository inviteTokenRepository;
    private final ManufacturerRepository manufacturerRepository;
    private final AuditLogService auditLogService;

    /**
     * 특정 제조사에 대한 7일 유효 초대 토큰을 생성하고 감사 로그를 기록한다.
     *
     * @param manufacturerId 초대 토큰을 발급할 제조사 ID
     * @param createdBy      토큰을 생성한 관리자/사용자 계정명
     * @return 생성 및 저장된 {@link ManufacturerInviteToken} 엔티티
     * @throws IllegalArgumentException 대상 제조사를 찾을 수 없는 경우
     */
    public ManufacturerInviteToken createInviteToken(Long manufacturerId, String createdBy) {
        // 1. 대상 제조사 존재 여부 검증
        Manufacturer manufacturer = manufacturerRepository.findById(manufacturerId)
                .orElseThrow(() -> new IllegalArgumentException("해당 제조사를 찾을 수 없습니다."));

        // 2. 7일 유효기간의 1회성 UUID 초대 토큰 생성 및 저장
        String token = UUID.randomUUID().toString();
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(7);

        ManufacturerInviteToken inviteToken = ManufacturerInviteToken.builder()
                .manufacturer(manufacturer)
                .token(token)
                .createdBy(createdBy)
                .expiresAt(expiresAt)
                .build();

        log.info("[INVITE] Created invite token for manufacturer '{}' (ID: {}) by {}", manufacturer.getName(), manufacturerId, createdBy);
        ManufacturerInviteToken savedToken = inviteTokenRepository.save(inviteToken);

        // 3. 초대 링크 발급 감사 로그 적재 (로그 저장 실패가 발급 트랜잭션을 롤백하지 않도록 격리)
        // AuditLog 적재
        try {
            auditLogService.logAction(
                createdBy != null ? createdBy : "SYSTEM",
                "MANUFACTURER_INVITE_CREATE",
                "제조사 초대 링크 생성",
                String.format("제조사 [%s] (ID: %d) 초대 링크 발급 (만료: %s)", manufacturer.getName(), manufacturerId, expiresAt.toString())
            );
        } catch (Exception e) {
            log.error("Failed to log audit for invite token creation", e);
        }

        return savedToken;
    }

    /**
     * 초대 토큰의 유효성(존재 여부, 미사용 여부, 만료 기한)을 검증한다.
     *
     * @param token 검증할 초대 토큰 문자열
     * @return 유효성이 확인된 {@link ManufacturerInviteToken} 엔티티
     * @throws IllegalArgumentException 존재하지 않거나 유효하지 않은 토큰인 경우
     * @throws IllegalStateException    이미 사용되었거나 만료된 토큰인 경우
     */
    @Transactional(readOnly = true)
    public ManufacturerInviteToken validateToken(String token) {
        // 1. 토큰 문자열로 초대 엔티티 조회
        ManufacturerInviteToken inviteToken = inviteTokenRepository.findByToken(token)
                .orElseThrow(() -> new IllegalArgumentException("유효하지 않거나 존재하지 않는 초대 링크입니다."));

        // 2. 기사용 여부 및 만료 기한 검증
        if (!inviteToken.isValid()) {
            if (inviteToken.getUsedAt() != null) {
                throw new IllegalStateException("이미 사용된 초대 링크입니다.");
            }
            throw new IllegalStateException("만료된 초대 링크입니다.");
        }

        return inviteToken;
    }

    /**
     * 초대 토큰을 사용 완료 상태로 전환하고 사용 시각 및 감사 로그를 기록한다.
     *
     * @param inviteToken 사용 처리할 초대 토큰 엔티티
     */
    public void consumeToken(ManufacturerInviteToken inviteToken) {
        // 1. 사용 일시 기록으로 1회성 토큰 재사용 차단
        inviteToken.setUsedAt(LocalDateTime.now());
        inviteTokenRepository.save(inviteToken);
        log.info("[INVITE] Consumed invite token for manufacturer '{}'", inviteToken.getManufacturer().getName());

        // 2. 초대 링크 사용 완료 감사 로그 기록
        try {
            auditLogService.logAction(
                "SYSTEM_INVITE",
                "MANUFACTURER_INVITE_CONSUME",
                "제조사 초대 링크 사용 완료",
                String.format("제조사 [%s] 회원가입 초대 링크 사용 처리 완료", inviteToken.getManufacturer().getName())
            );
        } catch (Exception e) {
            log.error("Failed to log audit for invite token consume", e);
        }
    }
}
