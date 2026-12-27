package com.example.ims.service;

import com.example.ims.entity.SalesChannel;
import com.example.ims.repository.SalesChannelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/**
 * 유통채널(Sales Channel) 마스터 관리 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * 제품 및 포장사양서에서 참조하는 유통채널(올리브영, 다이소, 자사몰 등)의 조회, 등록, 수정, 논리 삭제 및 활성화 전환을 처리합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>전체 및 활성 유통채널 목록 캐시 조회({@link #getAllChannels}, {@link #getActiveChannels})</li>
 *   <li>유통채널 신규 등록/수정 및 채널명 중복 검증({@link #saveChannel})</li>
 *   <li>유통채널 논리 삭제({@link #deleteChannel}) 및 활성화 토글({@link #toggleActive})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)} 및 {@code salesChannels} 캐시를 적용합니다.</li>
 *   <li>변경 메서드({@code saveChannel}, {@code deleteChannel}, {@code toggleActive})는 {@code salesChannels} 캐시를 전체 무효화하고 {@link AuditLogService}에 이력을 기록합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link SalesChannelRepository}, {@link AuditLogService}
 */
@Service
@RequiredArgsConstructor
public class SalesChannelService {

    private final SalesChannelRepository repository;
    private final AuditLogService auditLogService;

    /**
     * 등록된 전체 유통채널 목록을 캐시에서 조회합니다.
     *
     * @return 전체 유통채널 목록
     */
    @org.springframework.cache.annotation.Cacheable(value = "salesChannels", key = "'all'")
    @Transactional(readOnly = true)
    public List<SalesChannel> getAllChannels() {
        return repository.findAll();
    }

    /**
     * 활성 상태인 유통채널 목록을 캐시에서 조회합니다.
     *
     * @return 활성 유통채널 목록
     */
    @org.springframework.cache.annotation.Cacheable(value = "salesChannels", key = "'active'")
    @Transactional(readOnly = true)
    public List<SalesChannel> getActiveChannels() {
        return repository.findByActiveTrue();
    }

    /**
     * 유통채널 정보를 신규 등록하거나 수정합니다. 신규 등록 시 채널명 중복 여부를 검증합니다.
     *
     * @param channel  저장할 유통채널 엔티티
     * @param username 작업자 사용자명
     * @return 저장된 유통채널 엔티티
     * @throws RuntimeException 신규 등록 시 동일한 채널명이 이미 존재하는 경우
     */
    @org.springframework.cache.annotation.CacheEvict(value = "salesChannels", allEntries = true)
    @Transactional
    public SalesChannel saveChannel(SalesChannel channel, String username) {
        // 1. 신규 등록 시 채널명 중복 검사
        boolean isNew = channel.getId() == null;
        if (isNew && repository.existsByName(channel.getName())) {
            throw new RuntimeException("이미 존재하는 채널명입니다: " + channel.getName());
        }
        // 삭제 표시는 본문에서 받지 않는다.
        channel.setIsDeleted(!isNew && repository.findById(channel.getId())
                .map(stored -> Boolean.TRUE.equals(stored.getIsDeleted())).orElse(false));
        // 2. 수정자 기록 후 엔티티 저장 및 캐시 무효화
        channel.setUpdatedBy(username);
        SalesChannel saved = repository.save(channel);

        // 3. 감사 로그 기록
        auditLogService.logAction(username, isNew ? "SALES_CHANNEL_CREATE" : "SALES_CHANNEL_UPDATE", 
                "유통채널 " + (isNew ? "신규 등록" : "정보 수정"), 
                String.format("유통채널 [ID: %d, 채널명: %s]", saved.getId(), saved.getName()));
        return saved;
    }

    /**
     * 유통채널을 논리 삭제(Soft Delete) 처리합니다.
     *
     * @param id 삭제할 유통채널 ID
     */
    @org.springframework.cache.annotation.CacheEvict(value = "salesChannels", allEntries = true)
    @Transactional
    public void deleteChannel(Long id) {
        // 대상 채널 존재 시 논리 삭제 플래그(isDeleted = true) 설정 및 감사 로그 기록
        repository.findById(id).ifPresent(ch -> {
            ch.setIsDeleted(true);
            repository.save(ch);
            auditLogService.logAction(ch.getUpdatedBy() != null ? ch.getUpdatedBy() : "SYSTEM", "SALES_CHANNEL_DELETE",
                    "유통채널 삭제", String.format("유통채널 [ID: %d, 채널명: %s] 삭제", id, ch.getName()));
        });
    }

    /**
     * 유통채널의 활성화 상태를 반전(토글)하고 감사 로그를 기록합니다.
     *
     * @param id 대상 유통채널 ID
     */
    @org.springframework.cache.annotation.CacheEvict(value = "salesChannels", allEntries = true)
    @Transactional
    public void toggleActive(Long id) {
        // 활성 상태 반전 저장 후 변경 이력 기록
        repository.findById(id).ifPresent(ch -> {
            ch.setActive(!ch.isActive());
            SalesChannel saved = repository.save(ch);
            auditLogService.logAction(ch.getUpdatedBy() != null ? ch.getUpdatedBy() : "SYSTEM", "SALES_CHANNEL_TOGGLE",
                    "유통채널 상태 변경", String.format("유통채널 [ID: %d, 채널명: %s] 활성화 상태 -> %b", id, ch.getName(), saved.isActive()));
        });
    }
}
