package com.example.ims.service;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.ProductionAuditDTO;
import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.entity.ProductionAuditHistory;
import com.example.ims.event.EntityChangeEvent;
import com.example.ims.repository.ProductionAuditHistoryRepository;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 신제품 생산감리(사진감리) 비즈니스 로직 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * 제조사의 생산감리 사진(용기, 단상자, 인박스, 아웃박스, 팔레트/적재) 업로드, 품질팀 승인/반려, 공개 상태 전환, 메일 발송 및 엑셀 내보내기를 처리합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>권한(관리자/제조사) 및 기간(기본 3개월) 기준 생산감리 목록 및 미진행 품목 조회</li>
 *   <li>생산감리 신규 등록, 수정(이미지 정리 포함), 논리 삭제 및 상세 변경 이력({@link ProductionAuditHistory}) 기록</li>
 *   <li>품목별 포장사양서·BOM·유통채널 기준({@link PackagingAuditContext}) 배치 산출 및 연동</li>
 *   <li>생산감리 요청 메일 미리보기/발송 및 알림·발송이력 연동</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)}, 변경 메서드는 {@code @Transactional} 및 대시보드 캐시 무효화를 적용합니다.</li>
 *   <li>제조사 계정은 타 제조사 데이터 접근/수정/삭제를 차단하는 수평·수직 격리({@link #validateManufacturerOwnership})와 미공개 건 접근 제한이 적용됩니다.</li>
 *   <li>승인 완료({@code APPROVED}) 문서는 관리자 또는 예외 권한자 외 수정·삭제를 차단합니다.</li>
 *   <li>포장 컨텍스트 산출 시 {@code findByItemCodeInWithDetails} 및 {@code findByProductIdsWithBom} 배치 조회로 N+1 쿼리를 방지합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link ProductionAuditRepository}, {@link ProductionAuditHistoryRepository}, {@link ProductRepository},
 * {@link RoleService}, {@link EmailService}, {@link MailDispatchHistoryService}, {@link NotificationService}
 */
@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class ProductionAuditService {
    private final RecipientGuard recipientGuard;
    private final ProductionAuditRepository repository;
    private final ProductionAuditHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final RoleService roleService;
    private final PermissionService permissionService;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final FileStorageService fileStorageService;
    private final ExcelExportService excelExportService;
    private final EmailService emailService;
    private final com.example.ims.repository.ChannelStickerImageRepository channelStickerImageRepository;
    private final com.example.ims.repository.ManufacturerRepository manufacturerRepository;
    private final MailTemplateService mailTemplateService;
    private final NotificationService notificationService;
    private final MailDispatchHistoryService mailDispatchHistoryService;
    private final com.example.ims.repository.PackagingSpecificationRepository packagingSpecificationRepository;

    @org.springframework.beans.factory.annotation.Value("${app.frontend.url:http://localhost:5173}")
    private String frontendUrl;

    @org.springframework.beans.factory.annotation.Value("${app.production-audit.default-months:3}")
    private int defaultMonths = 3;

    /**
     * 기본 기간(3개월) 정책을 적용하여 권한에 맞는 생산감리 목록을 조회합니다.
     *
     * @param username         요청 사용자명
     * @param manufacturerName 제조사 필터명 (관리자용, 선택)
     * @return 생산감리 DTO 목록
     */
    @Transactional(readOnly = true)
    public List<ProductionAuditDTO> getAllAudits(String username, String manufacturerName) {
        return getAllAudits(username, manufacturerName, null, null, false);
    }

    /**
     * 사용자 권한, 제조사 필터 및 업로드 일자 범위 조건에 따라 생산감리 목록을 조회합니다.
     *
     * @param username         요청 사용자명
     * @param manufacturerName 제조사 필터명
     * @param startDate        조회 시작일(yyyy-MM-dd, 선택)
     * @param endDate          조회 종료일(yyyy-MM-dd, 선택)
     * @param includeAll       전체 기간 조회 여부
     * @return 포장 컨텍스트가 포함된 생산감리 DTO 목록
     * @throws UsernameNotFoundException 사용자를 찾을 수 없는 경우
     */
    @Transactional(readOnly = true)
    public List<ProductionAuditDTO> getAllAudits(String username, String manufacturerName, String startDate, String endDate, boolean includeAll) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        boolean internal = isInternal(user);
        List<ProductionAudit> audits;

        if (internal) {
            // 사내 계정은 요청한 제조사명으로 조회 (필터링 없이 전체)
            if (manufacturerName != null && !manufacturerName.trim().isEmpty()
                    && !"ALL".equalsIgnoreCase(manufacturerName.trim())
                    && !"전체".equalsIgnoreCase(manufacturerName.trim())) {
                audits = repository.findByManufacturerNameAndIsDeletedFalseInternal(manufacturerName);
            } else {
                audits = repository.findByIsDeletedFalse();
            }
        } else {
            // 제조사는 무조건 본인 업체 데이터 중 '공개'된 것만 조회
            String mfrName = (user.getManufacturer() != null) ? user.getManufacturer().getName()
                    : user.getCompanyName();
            log.info(">>>> [AUDIT DEBUG] Manufacturer Audits request. User: '{}', User Company: '{}'", username,
                    mfrName);
            audits = repository.findByManufacturerNameAndIsDisclosedTrueAndIsDeletedFalse(
                    ManufacturerScope.filterName(cleanCompanyName(mfrName)));
            log.info(">>>> [AUDIT DEBUG] Found Manufacturer Audits count: {}", audits.size());
        }

        java.time.LocalDate effectiveStart = null;
        java.time.LocalDate effectiveEnd = null;
        if (!includeAll) {
            java.time.LocalDate today = java.time.LocalDate.now();
            boolean hasStart = startDate != null && !startDate.trim().isEmpty();
            boolean hasEnd = endDate != null && !endDate.trim().isEmpty();
            if (!hasStart && !hasEnd) {
                // 기본 3개월(오늘 - 3개월 ~ 오늘) 정책 적용
                effectiveStart = today.minusMonths(defaultMonths);
                effectiveEnd = today;
            } else {
                try {
                    if (hasStart) effectiveStart = java.time.LocalDate.parse(startDate.trim());
                    if (hasEnd) effectiveEnd = java.time.LocalDate.parse(endDate.trim());
                } catch (Exception ignored) {
                }
            }
        }

        final java.time.LocalDate filterStart = effectiveStart;
        final java.time.LocalDate filterEnd = effectiveEnd;
        java.util.Map<String, PackagingAuditContext> contextMap = resolvePackagingContextMap(
                audits.stream().map(ProductionAudit::getItemCode).filter(Objects::nonNull).collect(Collectors.toSet()));
        return audits.stream()
                .filter(audit -> {
                    // 미등록/미진행 품목 및 등록일(uploadDate)이 없는 건은 기간 조건과 무관하게 항상 포함
                    if (audit.getUploadDate() == null || "PENDING".equalsIgnoreCase(audit.getStatus())) {
                        return true;
                    }
                    if (filterStart == null && filterEnd == null) {
                        return true;
                    }
                    java.time.LocalDate uploadedDate = audit.getUploadDate().toLocalDate();
                    if (filterStart != null && uploadedDate.isBefore(filterStart)) {
                        return false;
                    }
                    if (filterEnd != null && uploadedDate.isAfter(filterEnd)) {
                        return false;
                    }
                    return true;
                })
                .map(a -> convertToDTO(a, contextMap.get(a.getItemCode())))
                .collect(Collectors.toList());
    }

    /**
     * 생산감리 단건을 조회하며 제조사 계정의 경우 공개 여부 및 소유권을 검증합니다.
     *
     * @param id       생산감리 ID
     * @param username 요청 사용자명
     * @return 생산감리 DTO
     * @throws UsernameNotFoundException                                  사용자를 찾을 수 없는 경우
     * @throws IllegalArgumentException                                   해당 감리 내역이 없거나 삭제된 경우
     * @throws org.springframework.security.access.AccessDeniedException  타 제조사 또는 비공개 감리 접근 시
     */
    @Transactional(readOnly = true)
    public ProductionAuditDTO getAuditById(Long id, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        ProductionAudit audit = repository.findById(id)
                .filter(a -> !a.isDeleted())
                .orElse(null);

        // 제조사에게 자사 건이 아닌 것은 없는 건과 같게 응답한다.
        boolean manufacturer = ManufacturerScope.isManufacturer(user);
        if (audit == null) {
            if (manufacturer) {
                throw new jakarta.persistence.EntityNotFoundException("생산감리 내역을 찾을 수 없습니다.");
            }
            throw new IllegalArgumentException("생산감리 내역을 찾을 수 없습니다. ID: " + id);
        }

        boolean internal = isInternal(user);
        if (!internal) {
            String mfrName = (user.getManufacturer() != null) ? user.getManufacturer().getName() : user.getCompanyName();
            boolean sameName = cleanCompanyName(mfrName).equalsIgnoreCase(cleanCompanyName(audit.getManufacturerName()));
            if (manufacturer && !sameName) {
                throw new jakarta.persistence.EntityNotFoundException("생산감리 내역을 찾을 수 없습니다.");
            }
            if (!audit.isDisclosed() || !sameName) {
                throw new org.springframework.security.access.AccessDeniedException("해당 생산감리 내역에 접근할 수 없습니다.");
            }
        }
        java.util.Map<String, PackagingAuditContext> contextMap = audit.getItemCode() != null
                ? resolvePackagingContextMap(java.util.Set.of(audit.getItemCode()))
                : java.util.Map.of();
        return convertToDTO(audit, contextMap.get(audit.getItemCode()));
    }

    /**
     * 아직 사진감리가 등록되지 않은 미진행(PENDING) 품목 목록을 권한에 맞게 조회합니다.
     *
     * @param username         요청 사용자명
     * @param manufacturerName 제조사 필터명
     * @return 미진행 상태의 생산감리 DTO 목록
     * @throws UsernameNotFoundException 사용자를 찾을 수 없는 경우
     */
    @SuppressWarnings("deprecation")
    @Transactional(readOnly = true)
    public List<ProductionAuditDTO> getPendingAudits(String username, String manufacturerName) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        boolean internal = isInternal(user);
        List<Product> products;

        if (internal) {
            // 사내 계정은 요청한 제조사의 미진행 전체 조회
            if (manufacturerName != null && !manufacturerName.trim().isEmpty()
                    && !"ALL".equalsIgnoreCase(manufacturerName.trim())
                    && !"전체".equalsIgnoreCase(manufacturerName.trim())) {
                products = repository.findPendingProductsByManufacturerInternal(manufacturerName);
            } else {
                products = repository.findPendingProducts();
            }
        } else {
            // 제조사는 본인 업체 미진행 중 '공개요청'된 것만 조회
            String mfrName = (user.getManufacturer() != null) ? user.getManufacturer().getName()
                    : user.getCompanyName();
            log.info(">>>> [AUDIT] Pending Audits request. User: '{}', User Company: '{}'", username, mfrName);
            products = repository.findPendingProductsByManufacturerAndIsDisclosedTrue(
                    ManufacturerScope.filterName(cleanCompanyName(mfrName)));
            log.debug(">>>> [AUDIT] Found Pending count: {}", products.size());
        }

        java.util.Map<String, PackagingAuditContext> contextMap = resolvePackagingContextMap(
                products.stream().map(Product::getItemCode).filter(Objects::nonNull).collect(Collectors.toSet()));
        return products.stream().map(p -> {
            ProductionAuditDTO dto = new ProductionAuditDTO();
            dto.setItemCode(p.getItemCode());
            dto.setProductName(p.getProductName());
            String mfrName = (p.getManufacturerInfo() != null) ? p.getManufacturerInfo().getName()
                    : (p.getManufacturer() != null ? p.getManufacturer() : "");
            dto.setManufacturerName(mfrName);
            dto.setDisclosed(p.isPhotoAuditDisclosed());
            dto.setStatus("PENDING");
            applyPackagingContext(dto, contextMap.get(p.getItemCode()));
            return dto;
        }).collect(Collectors.toList());
    }

    /**
     * 신규 생산감리 내역을 등록하고 제품 공개 상태 동기화, 메일 회신 이력 기록 및 변경 이벤트를 발행합니다.
     *
     * @param dto      등록할 생산감리 DTO
     * @param username 등록자 사용자명
     * @return 저장된 생산감리 DTO
     * @throws UsernameNotFoundException 사용자를 찾을 수 없는 경우
     */
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(value = { "dashboard", "dashboard_stats" }, allEntries = true)
    public ProductionAuditDTO createAudit(ProductionAuditDTO dto, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        // 공개 관리 권한이 없으면 품목의 현재 공개 상태를 그대로 둔다.
        if (!canManageDisclosure(user)) {
            dto.setDisclosed(productRepository.findByItemCode(dto.getItemCode())
                    .map(Product::isPhotoAuditDisclosed).orElse(false));
        }

        ProductionAudit audit = new ProductionAudit();
        BeanUtils.copyProperties(dto, audit, "id", "uploadDate");
        audit.setIsDeleted(false);
        ProductionAudit savedAudit = repository.save(audit);

        // 제품 정보와 동기화
        productRepository.findByItemCode(dto.getItemCode()).ifPresent(p -> {
            p.setPhotoAuditDisclosed(dto.isDisclosed());
            productRepository.save(p);
        });

        // 생산감리 메일 회신 완료 기록 및 리드타임 산출
        mailDispatchHistoryService.recordReply("PRODUCTION_AUDIT", savedAudit.getId(), java.time.LocalDateTime.now(),
                "생산감리 사진 및 결과 등록 완료");

        String modifierName = user.getName() + " (" + (user.getCompanyName() != null ? user.getCompanyName() : "시스템")
                + ")";
        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("PRODUCTION_AUDIT")
                .entityId(savedAudit.getId())
                .action("CREATE")
                .modifier(modifierName)
                .modifierId(user.getId())
                .modifierUsername(user.getUsername())
                .modifierName(user.getName())
                .modifierCompany(user.getCompanyName())
                .description("생산감리 신규 등록: " + savedAudit.getProductName())
                .newEntity(savedAudit)
                .build());

        return convertToDTO(savedAudit);
    }

    /**
     * 생산감리 정보를 업데이트합니다.
     * [주요 로직]
     * 1. 이전 데이터와 비교하여 변경 사항을 ProductionAuditHistory에 자동 기록합니다.
     * 2. 제품(Product) 엔티티의 '사진감리 공개여부' 필드와 동기화합니다.
     * 3. 시스템 글로벌 Audit Log 이벤트를 발생시킵니다.
     * 
     * @param id       감리 ID
     * @param dto      수정할 데이터
     * @param username 수정자 ID
     * @return 업데이트된 ProductionAuditDTO
     */
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(value = { "dashboard", "dashboard_stats" }, allEntries = true)
    public ProductionAuditDTO updateAudit(Long id, ProductionAuditDTO dto, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        ProductionAudit audit = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Audit not found"));

        // [보안] 1. 제조사 계정 수평/수직 격리: 타 제조사의 생산감리 수정 시도 차단
        validateManufacturerOwnership(user, audit, "수정");

        // [보안] 2. 승인 문서 잠금 (APPROVED Lock): 관리자(ROLE_ADMIN) 및 예외 승인 권한자 외에는 승인 완료된 생산감리
        // 수정 차단
        if ("APPROVED".equalsIgnoreCase(audit.getStatus()) && !canEditApproved(user)) {
            log.warn(">>>> [SECURITY] User '{}' attempted to modify APPROVED audit {}. Locked.", username, id);
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "승인 완료된 생산감리는 수정할 수 없습니다. (관리자 예외 승인 필요)");
        }

        String oldJson = captureJson(audit);
        ProductionAudit oldAuditClone = new ProductionAudit();
        BeanUtils.copyProperties(audit, oldAuditClone);

        // Update fields if they are not null in DTO
        if (dto.getProductionDate() != null)
            audit.setProductionDate(dto.getProductionDate());

        // [수정] 사진 리스트 변경 시 삭제된 파일 처리 루틴
        handleFileCleanup(audit.getContainerImages(), dto.getContainerImages());
        handleFileCleanup(audit.getBoxImages(), dto.getBoxImages());
        handleFileCleanup(audit.getInboxImages(), dto.getInboxImages());
        handleFileCleanup(audit.getOutboxImages(), dto.getOutboxImages());
        handleFileCleanup(audit.getPalletImages(), dto.getPalletImages());
        handleFileCleanup(audit.getLoadImages(), dto.getLoadImages());

        if (dto.getContainerImages() != null)
            audit.setContainerImages(dto.getContainerImages());
        if (dto.getBoxImages() != null)
            audit.setBoxImages(dto.getBoxImages());
        if (dto.getInboxImages() != null)
            audit.setInboxImages(dto.getInboxImages());
        if (dto.getOutboxImages() != null)
            audit.setOutboxImages(dto.getOutboxImages());
        if (dto.getPalletImages() != null) {
            audit.setPalletImages(dto.getPalletImages());
            audit.setLoadImages(dto.getPalletImages());
        } else if (dto.getLoadImages() != null) {
            audit.setLoadImages(dto.getLoadImages());
        }
        if (dto.getContainerNetWeight() != null)
            audit.setContainerNetWeight(dto.getContainerNetWeight());
        if (dto.getPalletTotalHeightMm() != null)
            audit.setPalletTotalHeightMm(dto.getPalletTotalHeightMm());

        if (dto.getStatus() != null)
            audit.setStatus(dto.getStatus());
        if (dto.getRejectionReason() != null)
            audit.setRejectionReason(dto.getRejectionReason());
        boolean canDisclose = canManageDisclosure(user);
        if (canDisclose) {
            audit.setDisclosed(dto.isDisclosed());
        }

        ProductionAudit savedAudit = repository.save(audit);

        // 제품 정보와 동기화 (공개 상태는 공개 관리 권한이 있을 때만)
        productRepository.findByItemCode(audit.getItemCode()).filter(p -> canDisclose).ifPresent(p -> {
            boolean wasDisclosed = p.isPhotoAuditDisclosed();
            p.setPhotoAuditDisclosed(audit.isDisclosed());
            productRepository.save(p);

            if (!wasDisclosed && audit.isDisclosed() && p.getManufacturerInfo() != null
                    && p.getManufacturerInfo().getName() != null) {
                com.example.ims.entity.Manufacturer mfr = p.getManufacturerInfo();
                String mfrEmail = (mfr.getEmail() != null && !mfr.getEmail().isEmpty())
                        ? mfr.getEmail()
                        : manufacturerRepository.findByName(mfr.getName())
                                .map(com.example.ims.entity.Manufacturer::getEmail).orElse(null);
                if (mfrEmail != null && !mfrEmail.isEmpty()) {
                    emailService.sendProductionAuditNotificationEmail(mfrEmail, p);
                } else {
                    log.warn("Cannot send audit notification email: Manufacturer email not found for {}",
                            p.getManufacturerInfo().getName());
                }

                // [알림 연동] 생산감리 공개요청(사진 등록 요청) 시 제조사에 알림 적재
                try {
                    notificationService.createNotification(
                            "생산감리 사진 등록 요청",
                            String.format("품목 %s(%s)의 생산감리 사진 등록 요청이 등록되었습니다. 사진을 업로드해 주세요.",
                                    p.getProductName(), p.getItemCode()),
                            "PRODUCTION_AUDIT",
                            null,
                            "ROLE_MANUFACTURER",
                            p.getManufacturerInfo().getName(),
                            String.format("/production-audits?itemCode=%s", p.getItemCode()));
                } catch (Exception e) {
                    log.error("Failed to create audit request notification: {}", e.getMessage());
                }
            }
        });

        // [알림 연동] 제조사가 사진을 업로드하고 상태가 SUBMITTED(또는 업로드 완료 상태)가 되었을 때 품질팀에 알림 발송
        if ("SUBMITTED".equals(savedAudit.getStatus()) && !"SUBMITTED".equals(oldAuditClone.getStatus())) {
            try {
                notificationService.createNotification(
                        "생산감리 사진 제출 완료",
                        String.format("제조사(%s)에서 품목 %s의 생산감리 사진 3종 제출을 완료했습니다. 검토 바랍니다.",
                                savedAudit.getManufacturerName(), savedAudit.getProductName()),
                        "PRODUCTION_AUDIT",
                        null,
                        "ROLE_QUALITY",
                        null,
                        String.format("/production-audits?itemCode=%s", savedAudit.getItemCode()));
            } catch (Exception e) {
                log.error("Failed to create audit submit notification: {}", e.getMessage());
            }
        }

        String modifierName = user.getName() + " (" + (user.getCompanyName() != null ? user.getCompanyName() : "시스템")
                + ")";

        // 기록을 위해 상세 변경사항(ProductionAuditHistory) 자동 생성
        logChanges(oldAuditClone, savedAudit, user);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("PRODUCTION_AUDIT")
                .entityId(savedAudit.getId())
                .action("UPDATE")
                .modifier(modifierName)
                .modifierId(user.getId())
                .modifierUsername(user.getUsername())
                .modifierName(user.getName())
                .modifierCompany(user.getCompanyName())
                .description("생산감리 정보 수정: " + savedAudit.getProductName() + " (" + savedAudit.getStatus() + ")")
                .oldEntity(oldJson)
                .newEntity(captureJson(savedAudit))
                .build());

        return convertToDTO(savedAudit);
    }

    /**
     * 사내 계정은 조회 칸만 있으면 전체를 본다. 제조사 계정, 제조사가 연결된 계정,
     * 회사명이 등록 제조사와 같은 계정은 자사의 공개 건만 본다.
     */
    private boolean isInternal(User user) {
        if (RoleConstants.isSystemAdmin(user.getRole())) {
            return true;
        }
        if (isManufacturerUser(user)) {
            return false;
        }
        return ManufacturerScope.isHeadquarters(ManufacturerScope.companyName(user))
                || manufacturerRepository.findAll().stream()
                        .noneMatch(m -> ManufacturerScope.sameCompany(user.getCompanyName(), m.getName()));
    }

    private boolean canManageDisclosure(User user) {
        return isAdmin(user) || (user.getRole() != null && hasFeature(user, "AUDIT_DISCLOSE_MANAGE"));
    }

    private boolean canEditApproved(User user) {
        if (isAdmin(user))
            return true;
        if (user == null || user.getRole() == null)
            return false;
        return hasFeature(user, "AUDIT_EDIT_APPROVED");
    }

    private boolean hasFeature(User user, String permissionKey) {
        Boolean override = permissionService.featureOverride(user, permissionKey);
        return override != null ? override
                : roleService.hasPermission(ManufacturerScope.effectiveRole(user), permissionKey);
    }

    private void validateManufacturerOwnership(User user, ProductionAudit audit, String action) {
        if (!isManufacturerUser(user))
            return;
        String userMfr = cleanCompanyName(
                (user.getManufacturer() != null) ? user.getManufacturer().getName() : user.getCompanyName());
        String auditMfr = cleanCompanyName(audit.getManufacturerName());
        if (userMfr.isEmpty() || auditMfr.isEmpty() || !userMfr.equalsIgnoreCase(auditMfr)) {
            log.warn(">>>> [SECURITY] Manufacturer '{}' denied {} access to audit {} belonging to '{}'",
                    user.getUsername(), action, audit.getId(), audit.getManufacturerName());
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "해당 제조사의 생산감리에 접근할 권한이 없습니다.");
        }
    }

    private boolean isAdmin(User user) {
        if (user == null || user.getRole() == null)
            return false;
        return RoleConstants.isSystemAdmin(user.getRole()) || "admin".equalsIgnoreCase(user.getUsername());
    }

    private boolean isManufacturerUser(User user) {
        return user != null && ManufacturerScope.isManufacturer(user);
    }

    /**
     * 생산감리 내역을 논리 삭제(Soft Delete)합니다. 제조사 소유권 및 승인 잠금 상태를 검증합니다.
     *
     * @param id       삭제할 생산감리 ID
     * @param username 삭제 요청자 사용자명
     * @throws org.springframework.web.server.ResponseStatusException 권한 없음 또는 승인 완료 문서 삭제 시도 시
     */
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(value = { "dashboard", "dashboard_stats" }, allEntries = true)
    public void deleteAudit(Long id, String username) {
        User user = userRepository.findByUsername(username).orElseThrow();
        ProductionAudit audit = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Audit not found"));

        // [보안] 1. 제조사 계정 수평/수직 격리: 타 제조사의 생산감리 삭제 시도 차단
        validateManufacturerOwnership(user, audit, "삭제");

        // [보안] 2. 승인 문서 잠금 (APPROVED Lock): 관리자(ROLE_ADMIN) 및 예외 승인 권한자 외에는 승인 완료된 생산감리
        // 삭제 차단
        if ("APPROVED".equalsIgnoreCase(audit.getStatus()) && !canEditApproved(user)) {
            log.warn(">>>> [SECURITY] User '{}' attempted to delete APPROVED audit {}. Locked.", username, id);
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "승인 완료된 생산감리는 삭제할 수 없습니다. (관리자 예외 승인 필요)");
        }

        String oldJson = captureJson(audit);
        audit.setDeleted(true);
        audit.setDeletedAt(java.time.LocalDateTime.now());
        repository.save(audit);

        String modifierName = user.getName() + " (" + (user.getCompanyName() != null ? user.getCompanyName() : "시스템")
                + ")";
        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("PRODUCTION_AUDIT")
                .entityId(id)
                .action("DELETE")
                .modifier(modifierName)
                .modifierId(user.getId())
                .modifierUsername(user.getUsername())
                .modifierName(user.getName())
                .modifierCompany(user.getCompanyName())
                .description("생산감리 삭제: " + audit.getProductName())
                .oldEntity(oldJson)
                .newEntity("-")
                .build());
    }

    /**
     * 특정 생산감리의 데이터 변경 이력을 조회합니다. (역순)
     * 
     * @param auditId 감리 ID
     * @return 변경 이력 리스트
     */
    @Transactional(readOnly = true)
    public List<ProductionAuditHistory> getHistory(Long auditId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        if (!isInternal(user)) {
            getAuditById(auditId, username);
        }
        return historyRepository.findByAuditIdOrderByModifiedAtDesc(auditId);
    }

    /**
     * 생산감리 ID 또는 품목코드를 기준으로 발송할 요청 메일의 수신자, 제목, 본문 미리보기를 생성합니다.
     *
     * @param idOrItemCode 생산감리 ID 또는 품목코드
     * @return {@code toEmail}, {@code subject}, {@code body}를 담은 맵
     * @throws RuntimeException 해당 품목 또는 감리 정보를 찾을 수 없는 경우
     */
    @Transactional(readOnly = true)
    public java.util.Map<String, String> getAuditEmailPreview(String idOrItemCode) {
        ProductionAudit audit = null;
        com.example.ims.entity.Product product = null;

        // Try to parse as ID
        try {
            Long id = Long.parseLong(idOrItemCode);
            audit = repository.findById(id).orElse(null);
        } catch (NumberFormatException e) {
            // Not a number, so it is an itemCode
        }

        if (audit == null) {
            String itemCode = idOrItemCode;
            audit = repository.findByItemCode(itemCode).orElse(null);
            if (audit == null) {
                product = productRepository.findByItemCode(itemCode).orElse(null);
                if (product == null && !itemCode.equals("null") && !itemCode.equals("undefined")) {
                    product = productRepository.findByItemCodeIgnoreCase(itemCode).orElse(null);
                }

                if (product != null) {
                    audit = new ProductionAudit();
                    audit.setItemCode(product.getItemCode());
                    audit.setProductName(product.getProductName());
                    String mfrName = "";
                    try {
                        if (product.getManufacturerInfo() != null) {
                            mfrName = product.getManufacturerInfo().getName();
                        }
                    } catch (Exception e) {
                        log.warn("Failed to load manufacturerInfo proxy for itemCode: {}", product.getItemCode(), e);
                    }
                    audit.setManufacturerName(mfrName);
                } else {
                    throw new RuntimeException("해당 품목코드에 해당하는 제품 정보 또는 생산감리 정보를 찾을 수 없습니다.");
                }
            }
        }

        String toEmail = "";
        if (audit.getManufacturerName() != null && !audit.getManufacturerName().isEmpty()) {
            com.example.ims.entity.Manufacturer mfr = manufacturerRepository.findByName(audit.getManufacturerName())
                    .orElse(null);
            if (mfr != null && mfr.getEmail() != null) {
                toEmail = mfr.getEmail();
            }
        }

        // Try to load active template for PRODUCTION_AUDIT, fallback to default
        // hardcoded if not found
        com.example.ims.entity.MailTemplate template = mailTemplateService
                .getActiveTemplatesByCategory("PRODUCTION_AUDIT")
                .stream()
                .findFirst()
                .orElse(null);

        String subject;
        String body;

        if (template != null) {
            subject = emailService.processAuditTemplate(template.getSubject(), audit);
            body = emailService.processAuditTemplate(template.getBody(), audit);
        } else {
            subject = "[QMS 알림] 신제품 생산감리 사진 등록 요청 (" + audit.getProductName() + ")";
            body = "<html>\n<body style=\"font-family: 'Malgun Gothic', sans-serif; line-height: 1.6; color: #333;\">\n"
                    +
                    "  <div style=\"max-width: 600px; margin: 0 auto; padding: 20px; border: 1px solid #e2e8f0; border-radius: 12px; box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05);\">\n"
                    +
                    "    <h2 style=\"color: #0f172a; border-bottom: 2px solid #cbd5e1; padding-bottom: 10px;\">통합 품질 관리 시스템 (QMS)</h2>\n"
                    +
                    "    <p>안녕하세요, 귀사에 <b>신제품 생산감리 사진 등록</b>이 요청되었습니다.</p>\n" +
                    "    <div style=\"background-color: #f8fafc; padding: 15px; border-radius: 8px; margin: 20px 0;\">\n"
                    +
                    "      <ul style=\"margin: 0; padding-left: 20px; color: #475569;\">\n" +
                    "        <li style=\"margin-bottom: 8px;\"><b>품목코드:</b> "
                    + (audit.getItemCode() != null ? audit.getItemCode() : "") + "</li>\n" +
                    "        <li style=\"margin-bottom: 8px;\"><b>제품명:</b> "
                    + (audit.getProductName() != null ? audit.getProductName() : "") + "</li>\n" +
                    "      </ul>\n" +
                    "    </div>\n" +
                    "    <p>QMS 시스템에 접속하여 해당 제품에 대한 용기, 단상자, 적재 사진을 업로드해 주시기 바랍니다.</p>\n" +
                    "    <div style=\"text-align: center; margin: 30px 0;\">\n" +
                    "      <a href=\"" + frontendUrl + "/production-audit?itemCode=" + audit.getItemCode()
                    + "\" style=\"display: inline-block; padding: 12px 24px; color: #ffffff; background-color: #003366; text-decoration: none; border-radius: 6px; font-weight: bold;\">📸 생산감리 사진 등록하러 가기</a>\n"
                    +
                    "    </div>\n" +
                    "    <hr style=\"border: none; border-top: 1px solid #cbd5e1; margin: 20px 0;\" />\n" +
                    "    <p style=\"font-size: 12px; color: #94a3b8; text-align: center;\">본 메일은 QMS 시스템에서 자동으로 발송된 메일입니다.</p>\n"
                    +
                    "  </div>\n" +
                    "</body>\n" +
                    "</html>";
        }

        java.util.Map<String, String> preview = new java.util.HashMap<>();
        preview.put("toEmail", toEmail);
        preview.put("subject", subject);
        preview.put("body", body);
        return preview;
    }

    /**
     * 생산감리 요청 커스텀 이메일을 발송하고, 해당 품목/감리의 공개 상태를 자동 활성화하며 발송 이력을 기록합니다.
     *
     * @param idOrItemCode 생산감리 ID 또는 품목코드
     * @param emailRequest 수신자, 제목, 본문 요청 DTO
     * @param userDetails  발송자 인증 정보
     * @return Mock 발송 여부
     */
    @Transactional
    public boolean sendAuditCustomEmail(String idOrItemCode,
            com.example.ims.dto.AuditCustomEmailRequestDto emailRequest,
            org.springframework.security.core.userdetails.UserDetails userDetails) {
        String toEmail = emailRequest.toEmail();
        String subject = emailRequest.subject();
        String body = emailRequest.body();

        Long auditId = 0L;
        String itemCode = null;
        try {
            auditId = Long.parseLong(idOrItemCode);
        } catch (NumberFormatException e) {
            itemCode = idOrItemCode;
        }

        User modifier = null;
        if (userDetails != null) {
            modifier = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
        }

        ProductionAudit audit = null;
        if (auditId > 0) {
            audit = repository.findById(auditId).orElse(null);
        } else if (itemCode != null) {
            audit = repository.findByItemCode(itemCode).orElse(null);
        }

        final ProductionAudit target = audit;
        final String targetItemCode = audit != null ? audit.getItemCode() : itemCode;
        boolean undisclosed = (target != null && !target.isDisclosed()) || productRepository.findByItemCode(targetItemCode)
                .map(p -> !p.isPhotoAuditDisclosed()).orElse(false);
        if (undisclosed && (modifier == null || !canManageDisclosure(modifier))) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,
                    "비공개 감리는 메일을 보내면 제조사에게 공개됩니다. 공개 관리 권한이 있는 담당자가 먼저 공개한 뒤 보내 주세요.");
        }

        // 수신자 확인은 발송·공개 처리보다 먼저 한다.
        String manufacturerName = productRepository.findByItemCode(audit != null ? audit.getItemCode() : itemCode)
                .map(p -> p.getManufacturerInfo() != null ? p.getManufacturerInfo().getName() : p.getManufacturer())
                .orElse(null);
        recipientGuard.require(List.of(RecipientGuard.Target.of(manufacturerName, toEmail)), "PRODUCTION_AUDIT",
                audit != null ? audit.getId() : auditId);

        boolean isMock = false;
        // 판정한 주소와 같은 방식으로 나눠 보낸다.
        for (String email : RecipientGuard.split(List.of(toEmail))) {
            isMock = emailService.sendCustomEmail(email, subject, body);
        }

        // [추가] 메일 발송 완료 후 공개 상태 자동 적용

        if (audit != null) {
            if (!audit.isDisclosed()) {
                if (modifier != null) {
                    compareAndAdd(new java.util.ArrayList<>(), audit.getId(), modifier, "isDisclosed", false, true);
                }
                audit.setDisclosed(true);
                repository.save(audit);
            }
            productRepository.findByItemCode(audit.getItemCode()).ifPresent(p -> {
                p.setPhotoAuditDisclosed(true);
                productRepository.save(p);
            });
        } else if (itemCode != null) {
            final String finalItemCode = itemCode;
            productRepository.findByItemCode(finalItemCode).ifPresent(p -> {
                p.setPhotoAuditDisclosed(true);
                productRepository.save(p);
            });
        }

        String modifierName = modifier != null ? modifier.getName() : "시스템";
        Long modifierId = modifier != null ? modifier.getId() : null;
        String modifierUsername = modifier != null ? modifier.getUsername() : null;
        String modifierCompany = modifier != null ? modifier.getCompanyName() : null;

        // 메일 발송 이력 저장
        mailDispatchHistoryService.recordDispatch(
                "PRODUCTION_AUDIT",
                auditId > 0 ? auditId : (audit != null ? audit.getId() : 0L),
                audit != null ? audit.getItemCode() : (itemCode != null ? itemCode : String.valueOf(auditId)),
                "PRODUCTION_AUDIT_REQUEST",
                "생산감리 사진 등록 요청",
                audit != null ? audit.getManufacturerName() : "",
                toEmail,
                subject,
                body,
                modifierName,
                "MANUAL",
                0);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("PRODUCTION_AUDIT")
                .entityId(auditId > 0 ? auditId : (audit != null ? audit.getId() : 0L))
                .action("EMAIL_SENT")
                .modifier(modifierName)
                .modifierId(modifierId)
                .modifierUsername(modifierUsername)
                .modifierName(modifierName)
                .modifierCompany(modifierCompany)
                .description("신제품 생산감리 커스텀 이메일 발송 완료 (대상: " + toEmail + ")")
                .build());

        return isMock;
    }

    private void logChanges(ProductionAudit oldA, ProductionAudit newA, User user) {
        List<ProductionAuditHistory> batch = new ArrayList<>();
        compareAndAdd(batch, oldA.getId(), user, "productionDate", oldA.getProductionDate(), newA.getProductionDate());
        compareAndAdd(batch, oldA.getId(), user, "status", oldA.getStatus(), newA.getStatus());
        compareAndAdd(batch, oldA.getId(), user, "isDisclosed", oldA.isDisclosed(), newA.isDisclosed());
        compareAndAdd(batch, oldA.getId(), user, "rejectionReason", oldA.getRejectionReason(),
                newA.getRejectionReason());
        compareAndAdd(batch, oldA.getId(), user, "containerImages", oldA.getContainerImages(),
                newA.getContainerImages());
        compareAndAdd(batch, oldA.getId(), user, "boxImages", oldA.getBoxImages(), newA.getBoxImages());
        compareAndAdd(batch, oldA.getId(), user, "inboxImages", oldA.getInboxImages(), newA.getInboxImages());
        compareAndAdd(batch, oldA.getId(), user, "outboxImages", oldA.getOutboxImages(), newA.getOutboxImages());
        compareAndAdd(batch, oldA.getId(), user, "palletImages", oldA.getPalletImages(), newA.getPalletImages());
        compareAndAdd(batch, oldA.getId(), user, "loadImages", oldA.getLoadImages(), newA.getLoadImages());
        compareAndAdd(batch, oldA.getId(), user, "containerNetWeight", oldA.getContainerNetWeight(),
                newA.getContainerNetWeight());
        compareAndAdd(batch, oldA.getId(), user, "palletTotalHeightMm", oldA.getPalletTotalHeightMm(),
                newA.getPalletTotalHeightMm());

        if (!batch.isEmpty()) {
            historyRepository.saveAll(batch);
        }
    }

    private void compareAndAdd(List<ProductionAuditHistory> batch, Long auditId, User user, String field, Object oldVal,
            Object newVal) {
        String sOld = (oldVal == null) ? "-" : oldVal.toString();
        String sNew = (newVal == null) ? "-" : newVal.toString();
        if ("true".equals(sOld))
            sOld = "공개";
        if ("false".equals(sOld))
            sOld = "비공개";
        if ("true".equals(sNew))
            sNew = "공개";
        if ("false".equals(sNew))
            sNew = "비공개";

        if (!Objects.equals(sOld, sNew)) {
            String company = user.getCompanyName() != null ? user.getCompanyName() : "시스템";
            String modifierName = user.getName() + " (" + company + ")";
            batch.add(ProductionAuditHistory.builder()
                    .auditId(auditId)
                    .modifier(modifierName)
                    .modifierId(user.getId())
                    .modifierUsername(user.getUsername())
                    .modifierName(user.getName())
                    .modifierCompany(user.getCompanyName())
                    .fieldName(field)
                    .oldValue(sOld)
                    .newValue(sNew)
                    .build());
        }
    }

    private String captureJson(Object obj) {
        if (obj == null)
            return "-";
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "SNAPSHOT_ERROR";
        }
    }

    /**
     * 품목코드 기준으로 제품의 사진감리 공개 여부를 전환하고, 신규 공개 시 제조사 안내 메일을 발송합니다.
     *
     * @param itemCode    대상 품목코드
     * @param isDisclosed 공개 여부
     * @throws RuntimeException 제품을 찾을 수 없는 경우
     */
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(value = { "dashboard", "dashboard_stats" }, allEntries = true)
    public void toggleProductDisclosure(String itemCode, boolean isDisclosed, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        log.info("[SERVICE] Updating Disclosure for Item: {} to {}", itemCode, isDisclosed);
        Product product = productRepository.findByItemCode(itemCode)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        boolean wasDisclosed = product.isPhotoAuditDisclosed();
        if (wasDisclosed != isDisclosed && !canManageDisclosure(user)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.FORBIDDEN, "제조사 공개 여부를 변경할 권한이 없습니다.");
        }
        product.setPhotoAuditDisclosed(isDisclosed);
        productRepository.save(product);

        if (!wasDisclosed && isDisclosed && product.getManufacturerInfo() != null
                && product.getManufacturerInfo().getName() != null) {
            com.example.ims.entity.Manufacturer mfr = manufacturerRepository
                    .findByName(product.getManufacturerInfo().getName()).orElse(null);
            if (mfr != null && mfr.getEmail() != null && !mfr.getEmail().isEmpty()) {
                emailService.sendProductionAuditNotificationEmail(mfr.getEmail(), product);
            } else {
                log.warn("Cannot send audit notification email: Manufacturer email not found for {}",
                        product.getManufacturerInfo().getName());
            }
        }

        log.info("[SERVICE] Successfully saved product disclosure status.");
    }

    private ProductionAuditDTO convertToDTO(ProductionAudit entity) {
        PackagingAuditContext ctx = (entity.getItemCode() != null)
                ? resolvePackagingContextMap(List.of(entity.getItemCode())).get(entity.getItemCode())
                : null;
        return convertToDTO(entity, ctx);
    }

    private ProductionAuditDTO convertToDTO(ProductionAudit entity, PackagingAuditContext ctx) {
        ProductionAuditDTO dto = new ProductionAuditDTO();
        BeanUtils.copyProperties(entity, dto);
        // [하위 호환] 기존 loadImages 데이터를 palletImages로 안전하게 폴백 매핑
        if ((dto.getPalletImages() == null || dto.getPalletImages().isBlank())
                && dto.getLoadImages() != null && !dto.getLoadImages().isBlank()) {
            dto.setPalletImages(dto.getLoadImages());
        }
        applyPackagingContext(dto, ctx);
        return dto;
    }

    public record PackagingAuditContext(
            boolean hasInboxOrZipperBag,
            boolean hasChannelSticker,
            boolean hasCornerPost,
            String channelCode,
            String channelName,
            java.util.Map<String, Object> channelGuidance) {
    }

    /**
     * 단일 품목코드에 대한 포장사양서·BOM·유통채널 기준 컨텍스트를 조회합니다.
     *
     * @param itemCode 품목코드
     * @return 포장 감리 컨텍스트 레코드
     * @throws org.springframework.web.server.ResponseStatusException 제조사가 자사 품목이 아닌 것을 조회할 때(404)
     */
    @Transactional(readOnly = true)
    public PackagingAuditContext getPackagingContextFor(String itemCode, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        if (!isInternal(user) && productRepository.findByItemCode(itemCode)
                .filter(product -> ManufacturerScope.owns(user, product))
                .filter(product -> repository.findByItemCode(itemCode).map(ProductionAudit::isDisclosed)
                        .orElse(product.isPhotoAuditDisclosed()))
                .isEmpty()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "품목을 찾을 수 없습니다.");
        }
        return getPackagingContext(itemCode);
    }

    @Transactional(readOnly = true)
    public PackagingAuditContext getPackagingContext(String itemCode) {
        if (itemCode == null || itemCode.isBlank()) {
            return new PackagingAuditContext(false, false, false, null, null, null);
        }
        return resolvePackagingContextMap(List.of(itemCode)).getOrDefault(itemCode,
                new PackagingAuditContext(false, false, false, null, null, null));
    }

    private void applyPackagingContext(ProductionAuditDTO dto, PackagingAuditContext ctx) {
        if (ctx != null) {
            dto.setHasInboxOrZipperBag(ctx.hasInboxOrZipperBag());
            dto.setHasChannelSticker(ctx.hasChannelSticker());
            dto.setHasCornerPost(ctx.hasCornerPost());
            dto.setChannelCode(ctx.channelCode());
            dto.setChannelName(ctx.channelName());
            dto.setChannelGuidance(ctx.channelGuidance());
        }
    }

    /**
     * 품목코드 배치 기준 포장사양서/BOM/채널 기준 일괄 산출 (IN절 배치 조회, N+1 방지)
     */
    private java.util.Map<String, PackagingAuditContext> resolvePackagingContextMap(
            java.util.Collection<String> itemCodes) {
        java.util.Map<String, PackagingAuditContext> result = new java.util.HashMap<>();
        if (itemCodes == null || itemCodes.isEmpty()) {
            return result;
        }
        List<Product> products = productRepository.findByItemCodeInWithDetails(itemCodes);
        if (products == null || products.isEmpty()) {
            return result;
        }
        java.util.Map<Long, Product> productById = new java.util.HashMap<>();
        for (Product p : products) {
            if (p.getId() != null) {
                productById.put(p.getId(), p);
            }
        }
        List<com.example.ims.entity.PackagingSpecification> specs = productById.isEmpty()
                ? Collections.emptyList()
                : packagingSpecificationRepository.findByProductIdsWithBom(productById.keySet());

        java.util.Map<Long, com.example.ims.entity.PackagingSpecification> specByProductId = new java.util.HashMap<>();
        if (specs != null) {
            for (com.example.ims.entity.PackagingSpecification spec : specs) {
                if (spec.getProduct() != null && spec.getProduct().getId() != null) {
                    specByProductId.putIfAbsent(spec.getProduct().getId(), spec);
                }
            }
        }

        for (Product product : products) {
            com.example.ims.entity.PackagingSpecification spec = specByProductId.get(product.getId());
            boolean hasInboxOrZipper = false;
            boolean hasSticker = false;
            boolean hasCornerPost = false;

            boolean explicitNegativeInbox = spec != null && isNegativeFlag(spec.getInboxUseYn());
            if (spec != null) {
                if (isPositiveFlag(spec.getInboxUseYn()) || isMeaningfulSpec(spec.getZipperBagSpec())
                        || isMeaningfulSpec(spec.getInboxSpec())) {
                    hasInboxOrZipper = true;
                }
                if (!hasInboxOrZipper && spec.getBomItems() != null) {
                    for (com.example.ims.entity.PackagingSpecBomItem item : spec.getBomItems()) {
                        if (item.getMasterMaterial() != null) {
                            String compName = item.getMasterMaterial().getComponentName();
                            String matType = item.getMasterMaterial().getType();
                            String detType = item.getMasterMaterial().getDetailedType();
                            if (containsInboxOrZipperKeyword(compName)
                                    || containsInboxOrZipperKeyword(matType)
                                    || containsInboxOrZipperKeyword(detType)) {
                                hasInboxOrZipper = true;
                                break;
                            }
                        }
                    }
                }
                hasSticker = Boolean.TRUE.equals(spec.getApplyChannelSticker());
                hasCornerPost = isPositiveFlag(spec.getCornerPostUseYn());
            }

            if (!hasInboxOrZipper && !explicitNegativeInbox && product.getInboxInfo() != null
                    && Boolean.TRUE.equals(product.getInboxInfo().getHasInbox())) {
                boolean hasValidInboxMetrics = (product.getInboxInfo().getInboxQuantity() != null
                        && product.getInboxInfo().getInboxQuantity() > 0)
                        || (product.getInboxInfo().getInboxWidth() != null
                        && product.getInboxInfo().getInboxWidth() > 0);
                if (hasValidInboxMetrics) {
                    hasInboxOrZipper = true;
                }
            }

            com.example.ims.entity.SalesChannel channel = (product.getChannels() != null && !product.getChannels().isEmpty())
                    ? product.getChannels().iterator().next()
                    : null;
            if (channel != null) {
                if (!hasSticker && Boolean.TRUE.equals(channel.getChannelStickerRequired())) {
                    hasSticker = true;
                }
                if (!hasCornerPost && Boolean.TRUE.equals(channel.getPadAndFrameRequired())) {
                    hasCornerPost = true;
                }
            }

            String channelCode = channel != null ? channel.getChannelCode() : null;
            String channelName = channel != null ? channel.getName() : null;
            java.util.Map<String, Object> guidance = buildChannelGuidance(product, spec, channel, hasSticker, hasCornerPost);

            result.put(product.getItemCode(), new PackagingAuditContext(
                    hasInboxOrZipper, hasSticker, hasCornerPost, channelCode, channelName, guidance));
        }
        return result;
    }

    private java.util.Map<String, Object> buildChannelGuidance(
            Product product,
            com.example.ims.entity.PackagingSpecification spec,
            com.example.ims.entity.SalesChannel channel,
            boolean hasSticker,
            boolean hasCornerPost) {
        java.util.Map<String, Object> map = new java.util.LinkedHashMap<>();
        boolean isSet = product.isPlanningSet();

        // 1. 용기 기준
        java.util.Map<String, Object> container = new java.util.LinkedHashMap<>();
        putIfPresent(container, "markingType", spec != null ? firstNonBlank(spec.getContainerMarkingType(), spec.getContainerMarkingDisplay()) : null);
        putIfPresent(container, "markingLocation", spec != null ? spec.getContainerMarkingLocation() : null);
        String cStd = spec != null ? firstNonBlank(spec.getContainerMarkingStandard(), spec.getContainerMarkingText(), spec.getMarkingStandard()) : null;
        if (cStd == null && channel != null) {
            cStd = firstNonBlank(isSet ? channel.getSetContainerMarkingDisplay() : channel.getUnitBoxMarkingRule(),
                    channel.getExpDateFormat() != null ? "사용기한 표기: " + channel.getExpDateFormat() : null);
        }
        putIfPresent(container, "markingStandard", cStd);
        putIfPresent(container, "lotAndExpiryFormat", spec != null ? firstNonBlank(spec.getLotAndExpiryFormat(), spec.getContainerMarkingLotFormat(), channel != null ? channel.getExpDateFormat() : null) : (channel != null ? channel.getExpDateFormat() : null));
        putIfPresent(container, "weight", product.getWeight());
        putIfPresent(container, "capacity", product.getCapacity());
        map.put("container", container);

        // 2. 단상자 기준
        java.util.Map<String, Object> unitBox = new java.util.LinkedHashMap<>();
        putIfPresent(unitBox, "markingType", spec != null ? firstNonBlank(spec.getUnitBoxMarkingType(), spec.getUnitBoxMarkingDisplay()) : null);
        putIfPresent(unitBox, "markingLocation", spec != null ? spec.getUnitBoxMarkingLocation() : null);
        String uStd = spec != null ? firstNonBlank(spec.getUnitBoxMarkingStandard(), spec.getUnitBoxMarkingText(), spec.getMarkingStandard()) : null;
        if (uStd == null && channel != null) {
            uStd = firstNonBlank(isSet ? channel.getSetUnitBoxMarkingRule() : channel.getUnitBoxMarkingRule(),
                    channel.getExpDateFormat() != null ? "사용기한 표기: " + channel.getExpDateFormat() : null);
        }
        putIfPresent(unitBox, "markingStandard", uStd);
        putIfPresent(unitBox, "lotAndExpiryFormat", spec != null ? firstNonBlank(spec.getUnitBoxMarkingLotFormat(), spec.getUnitBoxMarkingExpiryFormat(), channel != null ? channel.getExpDateFormat() : null) : (channel != null ? channel.getExpDateFormat() : null));
        if (product.getDimensions() != null && product.getDimensions().getWidth() != null) {
            putIfPresent(unitBox, "dimensions", String.format("%s×%s×%smm",
                    stripZero(product.getDimensions().getWidth()),
                    stripZero(product.getDimensions().getLength()),
                    stripZero(product.getDimensions().getHeight())));
        }
        map.put("unitBox", unitBox);

        // 3. 인박스(지퍼백) 기준
        java.util.Map<String, Object> inbox = new java.util.LinkedHashMap<>();
        if (spec != null && spec.getInboxQty() != null) inbox.put("inboxQty", spec.getInboxQty());
        putIfPresent(inbox, "zipperBagSpec", spec != null ? firstNonBlank(spec.getZipperBagSpec(), spec.getInboxSpec()) : null);
        if (channel != null) {
            putIfPresent(inbox, "labelMarkingRule", isSet ? channel.getSetInboxLabelMarkingRule() : channel.getInboxLabelMarkingRule());
            putIfPresent(inbox, "dateFormat", channel.getInboxDateFormat());
        }
        map.put("inbox", inbox);

        // 4. 아웃박스 기준
        java.util.Map<String, Object> outbox = new java.util.LinkedHashMap<>();
        outbox.put("applyChannelSticker", hasSticker);
        String stickerStd = spec != null ? spec.getOutboxChannelStickerStandard() : null;
        if (stickerStd == null && hasSticker && channel != null) {
            stickerStd = "채널 스티커 단측면 부착 필수 (" + channel.getName() + ")";
        }
        putIfPresent(outbox, "channelStickerStandard", stickerStd);
        String stickerImageUrl = (spec != null && spec.getChannelStickerImageUrl() != null && !spec.getChannelStickerImageUrl().isBlank())
                ? spec.getChannelStickerImageUrl()
                : (channel != null
                        ? channelStickerImageRepository.findByChannel(channel)
                                .map(com.example.ims.entity.ChannelStickerImage::getImagePath)
                                .filter(p -> !p.isBlank())
                                .orElse(null)
                        : null);
        putIfPresent(outbox, "channelStickerImageUrl", stickerImageUrl);
        putIfPresent(outbox, "barcodeStickerStandard", spec != null ? spec.getOutboxBarcodeStickerStandard() : null);
        if (channel != null) {
            putIfPresent(outbox, "outboxLabelMarkingRule", isSet ? channel.getSetOutboxLabelMarkingRule() : channel.getOutboxLabelMarkingRule());
            putIfPresent(outbox, "outboxDateFormat", channel.getOutboxDateFormat());
        }
        if (spec != null && spec.getOutboxTotalQty() != null) outbox.put("outboxTotalQty", spec.getOutboxTotalQty());
        else if (spec != null && spec.getOutboxQty() != null) outbox.put("outboxTotalQty", spec.getOutboxQty());
        if (spec != null && spec.getOneOutboxWeight() != null) outbox.put("oneOutboxWeight", spec.getOneOutboxWeight());
        map.put("outbox", outbox);

        // 5. 팔레트 기준
        java.util.Map<String, Object> pallet = new java.util.LinkedHashMap<>();
        pallet.put("cornerPostUseYn", hasCornerPost ? "Y" : "N");
        putIfPresent(pallet, "palletHeightLimit", spec != null ? firstNonBlank(spec.getPalletHeightLimit(), channel != null ? channel.getSetPalletHeightLimit() : null) : (channel != null && channel.getMaxStackHeightMm() != null ? channel.getMaxStackHeightMm() + "mm" : null));
        putIfPresent(pallet, "palletPrecautions", spec != null ? spec.getPalletPrecautions() : null);
        if (channel != null) {
            putIfPresent(pallet, "palletLabelMarkingRule", isSet ? channel.getSetPalletLabelMarkingRule() : channel.getPalletLabelMarkingRule());
            putIfPresent(pallet, "palletDateFormat", channel.getPalletDateFormat());
            putIfPresent(pallet, "palletType", channel.getPalletType());
        }
        map.put("pallet", pallet);

        if (channel != null && channel.getSpecialNotes() != null && !channel.getSpecialNotes().isBlank()) {
            map.put("specialNotes", channel.getSpecialNotes());
        }
        return map;
    }

    private void putIfPresent(java.util.Map<String, Object> map, String key, Object val) {
        if (val != null && !(val instanceof String s && s.isBlank())) {
            map.put(key, val);
        }
    }

    private String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private String stripZero(Double v) {
        if (v == null) return "";
        return v == Math.floor(v) ? String.valueOf(v.longValue()) : String.valueOf(v);
    }

    private boolean isNegativeFlag(String val) {
        if (val == null || val.isBlank()) return false;
        String v = val.trim().toUpperCase();
        return v.equals("N") || v.equals("X") || v.equals("NO") || v.equals("FALSE")
                || v.equals("0") || v.equals("미사용") || v.equals("미적용") || v.equals("없음");
    }

    private boolean isPositiveFlag(String val) {
        if (val == null)
            return false;
        String v = val.trim().toUpperCase();
        return v.equals("O") || v.equals("Y") || v.equals("YES") || v.equals("TRUE")
                || v.equals("1") || v.equals("사용") || v.equals("적용");
    }

    private boolean isMeaningfulSpec(String val) {
        if (val == null || val.isBlank())
            return false;
        String v = val.trim().toUpperCase();
        return !v.equals("-") && !v.equals("없음") && !v.equals("미사용") && !v.equals("N/A") && !v.equals("NONE")
                && !v.equals("X");
    }

    private boolean containsInboxOrZipperKeyword(String text) {
        if (text == null || text.isBlank())
            return false;
        String upper = text.toUpperCase();
        return text.contains("인박스") || text.contains("지퍼백") || upper.contains("INBOX") || upper.contains("ZIPPER");
    }

    /**
     * 이미지 문자열 비교 후 삭제된 파일 스토리지에서 제거
     */
    private void handleFileCleanup(String oldImages, String newImages) {
        if (oldImages == null || oldImages.isBlank())
            return;

        List<String> oldList = Arrays.asList(oldImages.split(","));
        List<String> newList = (newImages == null || newImages.isBlank())
                ? Collections.emptyList()
                : Arrays.asList(newImages.split(","));

        for (String oldPath : oldList) {
            String trimmedPath = oldPath.trim();
            if (!trimmedPath.isEmpty() && !newList.stream().anyMatch(n -> n.trim().equals(trimmedPath))) {
                fileStorageService.deleteFile(trimmedPath);
            }
        }
    }

    /**
     * [고도화] 생산감리 목록을 엑셀 파일로 추출합니다.
     */
    public byte[] exportAudits(String username, String manufacturerName, String itemCode, String productName)
            throws java.io.IOException {
        return exportAudits(username, manufacturerName, itemCode, productName, null, null, false);
    }

    /**
     * 필터 조건이 적용된 생산감리 목록을 엑셀 파일 바이트 배열로 내보내고 감사 이벤트를 기록합니다.
     *
     * @param username         요청 사용자명
     * @param manufacturerName 제조사 필터명
     * @param itemCode         품목코드 필터
     * @param productName      제품명 필터
     * @param startDate        시작일(선택)
     * @param endDate          종료일(선택)
     * @param includeAll       전체 기간 포함 여부
     * @return 엑셀 바이트 배열
     * @throws java.io.IOException 엑셀 생성 중 오류 발생 시
     */
    public byte[] exportAudits(String username, String manufacturerName, String itemCode, String productName,
            String startDate, String endDate, boolean includeAll) throws java.io.IOException {
        List<ProductionAuditDTO> audits = getAllAudits(username, manufacturerName, startDate, endDate, includeAll);

        // 추가 필터링 (품목코드, 제품명)
        if ((itemCode != null && !itemCode.isEmpty()) || (productName != null && !productName.isEmpty())) {
            audits = audits.stream().filter(a -> {
                boolean matchesItem = (itemCode == null || itemCode.isEmpty())
                        || (a.getItemCode() != null && a.getItemCode().contains(itemCode));
                boolean matchesProduct = (productName == null || productName.isEmpty())
                        || (a.getProductName() != null && a.getProductName().contains(productName));
                return matchesItem && matchesProduct;
            }).collect(java.util.stream.Collectors.toList());
        }

        // [감사 로그] 엑셀 다운로드 이력 기록
        User userObj = userRepository.findByUsername(username).orElse(null);
        String modifierName = username;
        Long modifierId = null;
        String modifierNameOnly = null;
        String modifierCompany = null;

        if (userObj != null) {
            modifierName = userObj.getName() + " ("
                    + (userObj.getCompanyName() != null ? userObj.getCompanyName() : "시스템") + ")";
            modifierId = userObj.getId();
            modifierNameOnly = userObj.getName();
            modifierCompany = userObj.getCompanyName();
        }

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("PRODUCTION_AUDIT")
                .entityId(0L)
                .action("EXPORT")
                .modifier(modifierName)
                .modifierId(modifierId)
                .modifierUsername(username)
                .modifierName(modifierNameOnly)
                .modifierCompany(modifierCompany)
                .description("신제품 생산감리(사진감리) 엑셀 다운로드 수행 (내역: " + audits.size() + "건)")
                .build());

        String[] headers = {
                "ID", "상태", "품목코드", "제품명", "제조사", "생산일자", "업로드일시", "제조사공개", "반려사유"
        };

        return excelExportService.exportToExcel("생산감리", headers, audits, a -> new Object[] {
                a.getId(), a.getStatus(), a.getItemCode(), a.getProductName(), a.getManufacturerName(),
                a.getProductionDate(), a.getUploadDate(), a.isDisclosed(), a.getRejectionReason()
        });
    }

    private String cleanCompanyName(String name) {
        if (name == null)
            return "";
        int idx = name.indexOf("•");
        if (idx != -1) {
            name = name.substring(0, idx);
        }
        return name.replace("(주)", "").replace("주식회사", "").trim();
    }
}
