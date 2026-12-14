package com.example.ims.service;

import com.example.ims.entity.MedicalDeviceProduct;
import com.example.ims.entity.User;
import com.example.ims.event.EntityChangeEvent;
import com.example.ims.repository.MedicalDeviceProductRepository;
import com.example.ims.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 의료기기 품목 마스터 서비스.
 *
 * <p>[기능 정의]
 * ISO 13485 및 의료기기법 준수를 위한 의료기기 품목 CRUD, UDI 관리, 감사 추적(Audit Trail), Soft Delete 및 요약 통계를 제공한다.</p>
 *
 * <p>[주요 역할]
 * - 키워드/등급별 의료기기 품목 페이징 검색 및 제조사 소속 계정 격리(IDOR 방지)
 * - 품목코드 중복 검사, 신규 등록, 수정(변경 전 스냅샷 직렬화), 논리 삭제
 * - 대시보드용 등급별 분포 및 UDI 등록률 요약 통계 산출
 * - 모든 변경 작업에 대한 {@link EntityChangeEvent} 감사 이벤트 발행</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 조회 메서드에 {@code @Transactional(readOnly = true)} 적용 및 페이지 크기 최대 100건 제한
 * - {@code ROLE_MANUFACTURER} 계정은 본인 소속 제조사 품목만 조회 가능하도록 강제 필터링</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link MedicalDeviceProductRepository}, {@link UserRepository}, {@link ApplicationEventPublisher}, {@link ObjectMapper}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MedicalDeviceProductService {

    private final MedicalDeviceProductRepository repository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    /**
     * 의료기기 품목 목록을 키워드 및 등급 조건으로 페이징 검색한다.
     *
     * @param keyword     검색 키워드
     * @param deviceClass 의료기기 등급 필터
     * @param page        페이지 번호(0부터 시작)
     * @param size        페이지 크기(1~100 범위로 보정)
     * @return 페이징된 의료기기 품목 목록
     */
    @Transactional(readOnly = true)
    public Page<MedicalDeviceProduct> getDevicesPaginated(String keyword, String deviceClass, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        return repository.searchDevices(keyword, deviceClass, pageable);
    }

    /**
     * 사용자 권한을 반영하여 의료기기 품목 목록을 페이징 검색한다.
     * 제조사 권한 계정은 본인 소속 제조사 품목만 조회되도록 필터링한다.
     *
     * @param keyword     검색 키워드
     * @param deviceClass 의료기기 등급 필터
     * @param page        페이지 번호(0부터 시작)
     * @param size        페이지 크기(1~100 범위로 보정)
     * @param username    요청 사용자 계정명
     * @return 페이징된 의료기기 품목 목록
     */
    @Transactional(readOnly = true)
    public Page<MedicalDeviceProduct> getDevicesPaginated(String keyword, String deviceClass, int page, int size, String username) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        // 1. 제조사 계정인 경우 소속 제조사명 추출 후 타사 품목 격리 필터 적용 (미배정 계정은 빈 페이지 반환)
        String mfrFilter = null;
        if (username != null && !username.trim().isEmpty() && !username.equalsIgnoreCase("anonymousUser")) {
            User user = userRepository.findByUsername(username).orElse(null);
            if (user != null && user.getRole() != null && user.getRole().contains("ROLE_MANUFACTURER")) {
                mfrFilter = (user.getManufacturer() != null && user.getManufacturer().getName() != null)
                        ? user.getManufacturer().getName().trim()
                        : (user.getCompanyName() != null ? user.getCompanyName().trim() : null);
                if (mfrFilter == null || mfrFilter.isEmpty()) {
                    return Page.empty(pageable);
                }
            }
        }
        // 2. 키워드·등급·제조사 필터 기반 페이징 조회
        return repository.searchDevices(keyword, deviceClass, mfrFilter, pageable);
    }

    /**
     * 의료기기 품목 단건을 ID로 조회한다(사용자 필터 미적용).
     *
     * @param id 의료기기 품목 ID
     * @return 조회된 의료기기 품목 Optional
     */
    @Transactional(readOnly = true)
    public Optional<MedicalDeviceProduct> getDeviceById(Long id) {
        return getDeviceById(id, null);
    }

    /**
     * 의료기기 품목 단건을 조회하며 제조사 계정에 대한 IDOR 접근 통제를 수행한다.
     *
     * @param id       의료기기 품목 ID
     * @param username 요청 사용자 계정명 (null 가능)
     * @return 조회된 의료기기 품목 Optional (타사 접근 차단 시 empty)
     */
    @Transactional(readOnly = true)
    public Optional<MedicalDeviceProduct> getDeviceById(Long id, String username) {
        // 1. 의료기기 단건 조회 (미존재 시 조기 반환)
        Optional<MedicalDeviceProduct> opt = repository.findById(id);
        if (opt.isEmpty()) return opt;
        // 2. 제조사 계정의 경우 타사 의료기기 IDOR 접근 여부 검증 후 차단
        if (username != null && !username.trim().isEmpty() && !username.equalsIgnoreCase("anonymousUser")) {
            User user = userRepository.findByUsername(username).orElse(null);
            if (user != null && user.getRole() != null && user.getRole().contains("ROLE_MANUFACTURER")) {
                String mfrFilter = (user.getManufacturer() != null && user.getManufacturer().getName() != null)
                        ? user.getManufacturer().getName().trim()
                        : (user.getCompanyName() != null ? user.getCompanyName().trim() : "");
                String devMfr = opt.get().getManufacturer() != null ? opt.get().getManufacturer().trim() : "";
                if (mfrFilter.isEmpty() || devMfr.isEmpty() || (!mfrFilter.equalsIgnoreCase(devMfr) && !mfrFilter.contains(devMfr) && !devMfr.contains(mfrFilter))) {
                    log.warn("[SECURITY] Manufacturer {} attempted to access medical device {} of manufacturer {}", username, id, devMfr);
                    return Optional.empty();
                }
            }
        }
        return opt;
    }

    /**
     * 품목코드의 중복 등록 여부를 검사한다.
     *
     * @param itemCode 검사할 품목코드
     * @return 이미 존재하면 {@code true}, 공백이거나 미등록이면 {@code false}
     */
    @Transactional(readOnly = true)
    public boolean checkItemCodeDuplicate(String itemCode) {
        if (itemCode == null || itemCode.trim().isEmpty()) {
            return false;
        }
        return repository.existsByItemCode(itemCode.trim());
    }

    /**
     * 신규 의료기기 품목을 등록하고 생성 감사 이벤트를 발행한다.
     *
     * @param device   등록할 의료기기 엔티티
     * @param username 등록자 계정명
     * @return 저장된 의료기기 엔티티
     * @throws IllegalArgumentException 품목코드가 누락되었거나 중복된 경우
     */
    @Transactional
    public MedicalDeviceProduct createDevice(MedicalDeviceProduct device, String username) {
        // 1. 품목코드 필수 입력 및 중복 등록 검증
        if (device.getItemCode() == null || device.getItemCode().trim().isEmpty()) {
            throw new IllegalArgumentException("품목코드는 필수 항목입니다.");
        }
        if (checkItemCodeDuplicate(device.getItemCode().trim())) {
            throw new IllegalArgumentException("이미 등록된 품목코드입니다: " + device.getItemCode());
        }

        // 2. 활성/미삭제 기본 상태 초기화 후 저장 및 감사 이벤트 발행
        device.setItemCode(device.getItemCode().trim());
        device.setActive(true);
        device.setDeleted(false);

        MedicalDeviceProduct saved = repository.save(device);

        publishAudit(saved.getId(), "CREATE", username, null, saved, "의료기기 품목 등록: " + saved.getItemCode());
        log.info("[MEDICAL_DEVICE] Created device: id={}, itemCode={}, by={}", saved.getId(), saved.getItemCode(), username);
        return saved;
    }

    /**
     * 기존 의료기기 품목 정보를 수정하고 변경 전/후 감사 이벤트를 발행한다.
     *
     * @param id       수정할 의료기기 품목 ID
     * @param updated  수정할 필드 값이 담긴 엔티티
     * @param username 수정자 계정명
     * @return 수정된 의료기기 엔티티
     * @throws IllegalArgumentException 대상 품목이 없거나 변경하려는 품목코드가 중복된 경우
     */
    @Transactional
    public MedicalDeviceProduct updateDevice(Long id, MedicalDeviceProduct updated, String username) {
        MedicalDeviceProduct existing = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 의료기기 품목을 찾을 수 없습니다. (ID: " + id + ")"));

        // 품목코드가 변경되었을 경우 중복 검사
        if (!existing.getItemCode().equalsIgnoreCase(updated.getItemCode().trim())) {
            if (checkItemCodeDuplicate(updated.getItemCode().trim())) {
                throw new IllegalArgumentException("이미 등록된 품목코드입니다: " + updated.getItemCode());
            }
            existing.setItemCode(updated.getItemCode().trim());
        }

        String oldSnapshot = serialize(existing);

        existing.setProductName(updated.getProductName());
        existing.setEnglishProductName(updated.getEnglishProductName());
        existing.setModelName(updated.getModelName());
        existing.setDeviceClassification(updated.getDeviceClassification());
        existing.setIntendedUse(updated.getIntendedUse());
        existing.setLicenseNumber(updated.getLicenseNumber());
        existing.setUdiDi(updated.getUdiDi());
        existing.setUdiPiType(updated.getUdiPiType());
        existing.setSoftware(updated.isSoftware());
        existing.setSoftwareVersion(updated.getSoftwareVersion());
        existing.setSterile(updated.isSterile());
        existing.setSterilizationMethod(updated.getSterilizationMethod());
        existing.setStorageConditions(updated.getStorageConditions());
        existing.setShelfLifeMonths(updated.getShelfLifeMonths());
        existing.setManufacturer(updated.getManufacturer());
        existing.setRemarks(updated.getRemarks());
        existing.setActive(updated.isActive());

        MedicalDeviceProduct saved = repository.save(existing);

        publishAudit(saved.getId(), "UPDATE", username, oldSnapshot, saved, "의료기기 품목 수정: " + saved.getItemCode());
        log.info("[MEDICAL_DEVICE] Updated device: id={}, itemCode={}, by={}", saved.getId(), saved.getItemCode(), username);
        return saved;
    }

    /**
     * 의료기기 품목을 논리 삭제(Soft Delete) 처리하고 감사 로그를 남긴다.
     *
     * @param id       삭제할 의료기기 품목 ID
     * @param username 삭제자 계정명
     * @throws IllegalArgumentException 대상 의료기기 품목을 찾을 수 없는 경우
     */
    @Transactional
    public void deleteDevice(Long id, String username) {
        MedicalDeviceProduct existing = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 의료기기 품목을 찾을 수 없습니다. (ID: " + id + ")"));

        existing.setDeleted(true);
        existing.setActive(false);
        existing.setDeletedAt(LocalDateTime.now());
        repository.save(existing);

        publishAudit(id, "DELETE", username, existing, null, "의료기기 품목 소프트 삭제: " + existing.getItemCode());
        log.info("[MEDICAL_DEVICE] Soft-deleted device: id={}, itemCode={}, by={}", id, existing.getItemCode(), username);
    }

    /**
     * 대시보드 및 헤더 표시용 의료기기 요약 통계(총 건수, 등급별 건수, UDI 등록 건수 및 등록률)를 산출한다.
     *
     * @return 통계 지표 맵
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getSummaryMetrics() {
        Map<String, Object> metrics = new HashMap<>();
        long total = repository.count();
        metrics.put("totalCount", total);

        List<Object[]> classCounts = repository.countByClassificationGroup();
        Map<String, Long> classMap = new HashMap<>();
        for (Object[] row : classCounts) {
            String classification = (String) row[0];
            Long count = (Long) row[1];
            if (classification != null) {
                classMap.put(classification, count);
            }
        }
        metrics.put("classificationCounts", classMap);

        long udiRegistered = repository.countByUdiDiIsNotNullAndUdiDiNot("");
        metrics.put("udiRegisteredCount", udiRegistered);
        metrics.put("udiRate", total > 0 ? Math.round(((double) udiRegistered / total) * 100.0) : 0);

        return metrics;
    }

    /**
     * 의료기기 품목 변경 이력에 대한 감사 이벤트를 발행한다.
     *
     * @param entityId    대상 엔티티 ID
     * @param action      수행 작업(CREATE, UPDATE, DELETE)
     * @param username    작업자 계정명
     * @param oldEntity   변경 전 스냅샷
     * @param newEntity   변경 후 엔티티
     * @param description 변경 설명
     */
    private void publishAudit(Long entityId, String action, String username, Object oldEntity, Object newEntity, String description) {
        User user = null;
        if (username != null) {
            user = userRepository.findByUsername(username).orElse(null);
        }

        EntityChangeEvent event = EntityChangeEvent.builder()
                .entityType("MedicalDeviceProduct")
                .entityId(entityId)
                .action(action)
                .modifier(username)
                .modifierId(user != null ? user.getId() : null)
                .modifierUsername(username)
                .modifierName(user != null ? user.getName() : username)
                .modifierCompany(user != null ? user.getCompanyName() : null)
                .description(description)
                .oldEntity(oldEntity)
                .newEntity(newEntity)
                .build();

        eventPublisher.publishEvent(event);
    }

    /**
     * 감사 스냅샷 기록을 위해 객체를 JSON 문자열로 직렬화한다.
     *
     * @param obj 직렬화할 객체
     * @return JSON 문자열 (직렬화 실패 시 {@code String.valueOf(obj)})
     */
    private String serialize(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return String.valueOf(obj);
        }
    }
}
