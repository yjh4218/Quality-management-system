package com.example.ims.service;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.UserRecipientDto;
import com.example.ims.entity.Announcement;
import com.example.ims.entity.User;
import com.example.ims.entity.Manufacturer;
import com.example.ims.event.EntityChangeEvent;
import com.example.ims.repository.AnnouncementRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.AnnouncementCategoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.cache.annotation.CacheEvict;

import java.time.LocalDate;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 전체공지사항(Announcement)의 등록, 수정, 삭제, 대상자 필터링 및 이메일 발송을 담당하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 사내 및 협력사(제조사) 대상 공지사항의 라이프사이클을 관리하고,
 * 역할/소속/카테고리 기반 노출 필터링 및 메일·인앱 알림 연동을 제공합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>ANC-YYYYMMDD-000 형식 일련번호 자동 채번 및 중복 검증</li>
 *   <li>관리자용 전체 목록 조회 및 사용자 역할/제조사/부서 기반 활성 공지 필터링</li>
 *   <li>등록·수정·소프트 삭제 시 감사 이력({@code EntityChangeEvent}) 및 알림 이벤트 발행</li>
 *   <li>수신자 검색(IDOR 수평 격리 포함) 및 공지 이메일 발송/미리보기</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>생성/수정/삭제 시 {@code @CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)}로 대시보드 캐시 무효화</li>
 *   <li>{@code ROLE_MANUFACTURER} 계정은 수신자 검색 시 본인 소속 회사로만 강제 격리(IDOR 방어)</li>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)} 적용</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link AnnouncementRepository}, {@link UserRepository}, {@link ManufacturerRepository},
 * {@link RoleService}, {@link EmailService}, {@link AnnouncementCategoryRepository}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AnnouncementService {

    private final RecipientGuard recipientGuard;
    private final AnnouncementRepository announcementRepository;
    private final UserRepository userRepository;
    private final RoleService roleService;
    private final ApplicationEventPublisher eventPublisher;
    private final ManufacturerRepository manufacturerRepository;
    private final EmailService emailService;
    private final AnnouncementCategoryRepository announcementCategoryRepository;

    @org.springframework.beans.factory.annotation.Value("${app.frontend.url:http://localhost:5173}")
    private String frontendUrl;

    /**
     * 모든 전체공지 목록 조회 (관리자 또는 공지 모니터링 관리 페이지용)
     */
    @Transactional(readOnly = true)
    public List<Announcement> getAllAnnouncements() {
        return announcementRepository.findByIsDeletedFalseOrderByCreatedAtDescAnnouncementNumberDesc();
    }

    /** 관리 화면 목록. 제조사 계정에는 자신에게 노출되는 공지만 돌려준다. */
    @Transactional(readOnly = true)
    public List<Announcement> getAnnouncementsFor(String username) {
        return isManufacturerUser(username) ? getActiveAnnouncementsForUser(username) : getAllAnnouncements();
    }

    public boolean isManufacturerUser(String username) {
        return userRepository.findByUsername(username).map(ManufacturerScope::isManufacturer).orElse(false);
    }

    /**
     * 특정 사용자에게 노출되는 활성 전체공지 필터링 조회 (대시보드 노출용)
     */
    @Transactional(readOnly = true)
    public List<Announcement> getActiveAnnouncementsForUser(String username) {
        List<Announcement> allActive = announcementRepository.findByIsDeletedFalseOrderByCreatedAtDescAnnouncementNumberDesc();

        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return List.of();
        }

        // Admin은 모든 공지사항을 볼 수 있습니다.
        if (RoleConstants.isSystemAdmin(user.getRole())) {
            return allActive;
        }

        // ANNOUNCEMENT_ALL_VIEW 고급 권한 보유 여부 확인
        boolean hasAllViewPermission = false;
        if (user.getRole() != null) {
            String[] roles = ManufacturerScope.effectiveRole(user).split(",");
            for (String r : roles) {
                String roleKey = r.trim();
                if (!roleKey.startsWith("ROLE_")) {
                    roleKey = "ROLE_" + roleKey;
                }
                if (roleService.hasPermission(roleKey, "ANNOUNCEMENT_ALL_VIEW")) {
                    hasAllViewPermission = true;
                    break;
                }
            }
        }

        boolean isManufacturer = ManufacturerScope.isManufacturer(user);
        if (hasAllViewPermission && !isManufacturer) {
            return allActive;
        }

        // 사용자의 역할 리스트
        final List<String> userRoles = user.getRole() != null ? 
                Arrays.stream(ManufacturerScope.effectiveRole(user).split(","))
                        .map(String::trim)
                        .map(r -> r.startsWith("ROLE_") ? r : "ROLE_" + r)
                        .collect(Collectors.toList())
                : List.of();

        String manufacturerCategory = null;

        if (isManufacturer && user.getCompanyName() != null && !user.getCompanyName().isBlank()) {
            manufacturerCategory = manufacturerRepository.findByName(user.getCompanyName())
                    .map(Manufacturer::getCategory)
                    .orElse(null);
        }

        final String finalCategory = manufacturerCategory;

        // 사용자 대상 타입 및 역할에 맞춰 필터링
        return allActive.stream()
                .filter(announcement -> {
                    String targetType = announcement.getTargetType();
                    if (targetType == null) {
                        targetType = "ALL";
                    }

                    if ("ALL".equalsIgnoreCase(targetType)) {
                        return true;
                    }

                    if ("CATEGORY".equalsIgnoreCase(targetType)) {
                        if (!isManufacturer || finalCategory == null) return false;
                        return finalCategory.equalsIgnoreCase(announcement.getTargetCategory());
                    }

                    if ("MANUFACTURER".equalsIgnoreCase(targetType)) {
                        if (!isManufacturer || !ManufacturerScope.owns(user, announcement.getTargetManufacturer())) return false;

                        String depts = announcement.getTargetDepartments();
                        if (depts == null || depts.trim().isEmpty()) {
                            return true; // 부서 설정이 안 되어 있으면 전체 노출
                        }
                        List<String> targetDepts = Arrays.stream(depts.split(","))
                                .map(String::trim)
                                .collect(Collectors.toList());
                        return user.getDepartment() != null && targetDepts.contains(user.getDepartment().trim());
                    }

                    // 하위 호환성 (targetRoles 필드가 지정되어 있는 경우)
                    String targetRoles = announcement.getTargetRoles();
                    if (targetRoles == null || targetRoles.trim().isEmpty()) {
                        // 기존 targetType이 카테고리명인 경우
                        if (isManufacturer && finalCategory != null && finalCategory.equalsIgnoreCase(targetType)) {
                            return true;
                        }
                        return false;
                    }
                    List<String> targetList = Arrays.stream(targetRoles.split(","))
                            .map(String::trim)
                            .collect(Collectors.toList());
                    return targetList.stream().anyMatch(userRoles::contains);
                })
                .collect(Collectors.toList());
    }

    /**
     * 전체공지 생성
     */
    @Transactional
    @CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public Announcement createAnnouncement(Announcement announcement, String modifier) {
        // 일련번호 생성 (ANC-YYYYMMDD-000)
        String newNumber = announcement.getAnnouncementNumber() != null ? announcement.getAnnouncementNumber().trim() : "";
        if (newNumber.isEmpty()) {
            String dateStr = LocalDate.now().toString().replace("-", "");
            Long seq = announcementRepository.getNextAnnouncementSequence();
            newNumber = String.format("ANC-%s-%03d", dateStr, seq);
        } else {
            // 중복 검증
            if (announcementRepository.findByAnnouncementNumber(newNumber).isPresent()) {
                throw new IllegalArgumentException("이미 존재하는 공지 번호입니다: " + newNumber);
            }
        }
        announcement.setAnnouncementNumber(newNumber);

        // 생성자 정보 세팅
        announcement.setCreatedByUsername(modifier);
        userRepository.findByUsername(modifier).ifPresent(u -> {
            announcement.setCreatedByName(u.getName());
        });
        announcement.setDeleted(false);

        Announcement saved = announcementRepository.save(announcement);

        // 변경 이력 이벤트 발행
        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("ANNOUNCEMENT")
                .entityId(saved.getId())
                .action("CREATE")
                .modifier(modifier)
                .description("Created new announcement: " + saved.getTitle() + " (" + newNumber + ")")
                .newEntity(saved)
                .build());

        // [알림 연동] 공지사항 등록 시 매핑된 알림 이벤트 발행
        eventPublisher.publishEvent(com.example.ims.event.NotificationEvent.builder()
                .sourceDomain("ANNOUNCEMENT")
                .sourceAction("CREATE")
                .title("📣 신규 공지사항 등록 알림")
                .message(String.format("새로운 공지사항이 등록되었습니다: %s", saved.getTitle()))
                .category("ANNOUNCEMENT")
                .linkUrl("/announcements")
                .allManufacturers(forAllManufacturers(saved))
                .manufacturerNames(targetManufacturerNames(saved))
                .build());

        return saved;
    }

    /**
     * 전체공지 수정
     */
    @Transactional
    @CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public Announcement updateAnnouncement(Long id, Announcement details, String modifier) {
        Announcement announcement = announcementRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Announcement not found with id: " + id));

        Announcement oldSnapshot = Announcement.builder()
                .announcementNumber(announcement.getAnnouncementNumber())
                .title(announcement.getTitle())
                .content(announcement.getContent())
                .targetRoles(announcement.getTargetRoles())
                .categoryId(announcement.getCategoryId())
                .targetType(announcement.getTargetType())
                .targetCategory(announcement.getTargetCategory())
                .targetManufacturer(announcement.getTargetManufacturer())
                .targetDepartments(announcement.getTargetDepartments())
                .createdByUsername(announcement.getCreatedByUsername())
                .createdByName(announcement.getCreatedByName())
                .isDeleted(announcement.isDeleted())
                .build();

        // 공지번호 유지 또는 갱신 검증
        String newNum = details.getAnnouncementNumber() != null ? details.getAnnouncementNumber().trim() : "";
        if (!newNum.isEmpty() && !newNum.equals(announcement.getAnnouncementNumber())) {
            Optional<Announcement> existing = announcementRepository.findByAnnouncementNumber(newNum);
            if (existing.isPresent() && !existing.get().getId().equals(id)) {
                throw new IllegalArgumentException("이미 사용 중인 공지 번호입니다: " + newNum);
            }
            announcement.setAnnouncementNumber(newNum);
        }

        announcement.setTitle(details.getTitle());
        announcement.setContent(details.getContent());
        announcement.setTargetRoles(details.getTargetRoles());
        announcement.setCategoryId(details.getCategoryId());
        announcement.setTargetType(details.getTargetType());
        announcement.setTargetCategory(details.getTargetCategory());
        announcement.setTargetManufacturer(details.getTargetManufacturer());
        announcement.setTargetDepartments(details.getTargetDepartments());

        Announcement updated = announcementRepository.save(announcement);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("ANNOUNCEMENT")
                .entityId(updated.getId())
                .action("UPDATE")
                .modifier(modifier)
                .description("Updated announcement: " + updated.getTitle() + " (" + updated.getAnnouncementNumber() + ")")
                .oldEntity(oldSnapshot)
                .newEntity(updated)
                .build());

        return updated;
    }

    /**
     * 전체공지 소프트 델리트
     */
    @Transactional
    @CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public void deleteAnnouncement(Long id, String modifier) {
        Announcement announcement = announcementRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Announcement not found with id: " + id));

        Announcement oldSnapshot = Announcement.builder()
                .announcementNumber(announcement.getAnnouncementNumber())
                .title(announcement.getTitle())
                .content(announcement.getContent())
                .targetRoles(announcement.getTargetRoles())
                .categoryId(announcement.getCategoryId())
                .targetType(announcement.getTargetType())
                .createdByUsername(announcement.getCreatedByUsername())
                .createdByName(announcement.getCreatedByName())
                .isDeleted(announcement.isDeleted())
                .build();

        announcement.setDeleted(true);
        announcementRepository.save(announcement);

        eventPublisher.publishEvent(EntityChangeEvent.builder()
                .entityType("ANNOUNCEMENT")
                .entityId(id)
                .action("DELETE")
                .modifier(modifier)
                .description("Deleted announcement: " + announcement.getTitle() + " (" + announcement.getAnnouncementNumber() + ")")
                .oldEntity(oldSnapshot)
                .build());
    }

    /**
     * 지정된 대상 사용자들에게 전체공지 이메일 발송
     */
    @Transactional
    public void sendAnnouncementEmail(Long id) {
        sendAnnouncementEmail(id, null);
    }

    /**
     * 커스텀 수신 대상자 또는 기존 타겟 대상자에게 전체공지 이메일 발송
     */
    @Transactional
    public void sendAnnouncementEmail(Long id, List<String> customRecipientEmails) {
        Announcement announcement = announcementRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Announcement not found with id: " + id));

        // 영속화 방지: 카테고리가 널일 경우 강제 맵핑
        if (announcement.getCategory() == null && announcement.getCategoryId() != null) {
            announcementCategoryRepository.findById(announcement.getCategoryId()).ifPresent(announcement::setCategory);
        }

        List<String> targetEmails;
        if (customRecipientEmails != null && !customRecipientEmails.isEmpty()) {
            targetEmails = customRecipientEmails.stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(e -> !e.isEmpty() && e.contains("@"))
                    .distinct()
                    .collect(Collectors.toList());
        } else {
            List<User> targetUsers = resolveTargetUsers(
                    announcement.getTargetType(),
                    announcement.getTargetCategory(),
                    announcement.getTargetManufacturer(),
                    announcement.getTargetDepartments()
            );
            targetEmails = targetUsers.stream()
                    .map(User::getEmail)
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(e -> !e.isEmpty() && e.contains("@"))
                    .distinct()
                    .collect(Collectors.toList());
        }

        if (targetEmails.isEmpty()) {
            log.info("No target emails found for announcement email: {}", announcement.getId());
            return;
        }

        requireRecipients(announcement, targetEmails);

        // 이메일 발송
        for (String email : targetEmails) {
            try {
                // 프로퍼티/환경변수(app.frontend.url)에서 주입받은 도메인 주소 사용
                emailService.sendAnnouncementNotificationEmail(email, announcement, frontendUrl);
            } catch (Exception e) {
                log.error("Failed to send announcement email to: {}", email, e);
            }
        }

        announcement.setEmailSent(true);
        announcement.setEmailSentAt(java.time.LocalDateTime.now());
        announcementRepository.save(announcement);
    }

    /** 모든 제조사가 볼 수 있는 공지인지. 조회 화면의 대상 판단과 같은 기준이다. */
    private static boolean forAllManufacturers(Announcement announcement) {
        String type = announcement.getTargetType();
        if (type == null || "ALL".equalsIgnoreCase(type)) return true;
        if ("MANUFACTURER".equalsIgnoreCase(type) || "CATEGORY".equalsIgnoreCase(type)) return false;
        String roles = announcement.getTargetRoles();
        return roles != null && Arrays.stream(roles.split(",")).map(String::trim).anyMatch("ROLE_MANUFACTURER"::equals);
    }

    /** 특정 업체 대상 공지의 업체명. 대상을 알 수 없으면 빈 목록. */
    private List<String> targetManufacturerNames(Announcement announcement) {
        String type = announcement.getTargetType();
        if (forAllManufacturers(announcement)) return List.of();
        if ("MANUFACTURER".equalsIgnoreCase(type)) {
            return announcement.getTargetManufacturer() == null ? List.of() : List.of(announcement.getTargetManufacturer());
        }
        String roles = announcement.getTargetRoles();
        boolean category = "CATEGORY".equalsIgnoreCase(type);
        if (!category && roles != null && !roles.isBlank()) return List.of();
        String name = category ? announcement.getTargetCategory() : type;
        if (name == null || name.isBlank()) return List.of();
        return manufacturerRepository.findByCategory(name).stream()
                .map(Manufacturer::getName).filter(Objects::nonNull).toList();
    }

    /** 전체 대상(ALL) 공지가 아니면 저장된 대상 기준으로 수신자를 확인한다. */
    private void requireRecipients(Announcement announcement, List<String> emails) {
        String type = announcement.getTargetType();
        if (type == null || "ALL".equalsIgnoreCase(type)) return;
        List<String> manufacturers;
        if ("MANUFACTURER".equalsIgnoreCase(type)) {
            manufacturers = announcement.getTargetManufacturer() == null
                    ? List.of() : List.of(announcement.getTargetManufacturer());
        } else {
            String category = "CATEGORY".equalsIgnoreCase(type) ? announcement.getTargetCategory() : type;
            manufacturers = manufacturerRepository.findByActiveTrueAndDeletedFalse().stream()
                    .filter(m -> category != null && category.equalsIgnoreCase(m.getCategory()))
                    .map(Manufacturer::getName)
                    .toList();
        }
        recipientGuard.require(List.of(new RecipientGuard.Target(manufacturers, emails)), "ANNOUNCEMENT", announcement.getId());
    }

    /**
     * 공지 수신자 추가를 위한 활성 사용자 검색 (이름, 회사명, 부서명, 계정명, 이메일)
     */
    @Transactional(readOnly = true)
    public List<UserRecipientDto> searchRecipients(String keyword) {
        return searchRecipients(keyword, null, false, null);
    }

    /**
     * 등록 사용자(users)와 제조사 마스터(manufacturers)를 통합·중복 제거하여 수신자 목록을 조회합니다.
     * ROLE_MANUFACTURER 계정은 본인 소속 회사 연락처만 조회할 수 있도록 수평 격리합니다.
     */
    @Transactional(readOnly = true)
    public List<UserRecipientDto> searchRecipients(String keyword, String manufacturerName, boolean includeAll, String currentUsername) {
        String effectiveMfrFilter = manufacturerName != null ? manufacturerName.trim() : "";

        boolean isManufacturerCaller = false;
        if (currentUsername != null && !currentUsername.isBlank()) {
            User currentUser = userRepository.findByUsername(currentUsername).orElse(null);
            if (currentUser != null && ManufacturerScope.isManufacturer(currentUser)) {
                isManufacturerCaller = true;
                String ownCompany = currentUser.getCompanyName() != null && !currentUser.getCompanyName().isBlank()
                        ? currentUser.getCompanyName().trim()
                        : (currentUser.getManufacturer() != null && currentUser.getManufacturer().getName() != null
                                ? currentUser.getManufacturer().getName().trim()
                                : "");
                if (ownCompany.isEmpty()) {
                    return Collections.emptyList();
                }
                // 제조사 계정은 요청 파라미터와 무관하게 본인 소속 회사로만 강제 격리
                effectiveMfrFilter = ownCompany;
            }
        }

        String kw = keyword != null ? keyword.trim().toLowerCase() : "";
        if (kw.isEmpty() && effectiveMfrFilter.isEmpty() && !includeAll) {
            return Collections.emptyList();
        }

        final String mfrFilterLower = effectiveMfrFilter.toLowerCase();
        java.util.Map<String, UserRecipientDto> deduped = new java.util.LinkedHashMap<>();

        // 1. 활성 등록 사용자(users)
        List<User> activeUsers = userRepository.findByEnabledTrueAndEmailIsNotNull();
        for (User u : activeUsers) {
            if (u.getEmail() == null || u.getEmail().trim().isEmpty()) {
                continue;
            }
            String emailTrimmed = u.getEmail().trim();
            String company = u.getCompanyName() != null ? u.getCompanyName().trim() : "";

            if (!mfrFilterLower.isEmpty() && !company.toLowerCase().equals(mfrFilterLower)) {
                continue;
            }
            if (!kw.isEmpty() && !matchesRecipientKeyword(kw, u.getName(), company, u.getDepartment(), u.getPosition(), u.getUsername(), emailTrimmed)) {
                continue;
            }
            deduped.putIfAbsent(emailTrimmed.toLowerCase(), UserRecipientDto.fromEntity(u));
        }

        // 2. 활성 제조사 마스터(manufacturers)
        List<Manufacturer> activeManufacturers = manufacturerRepository.findByActiveTrueAndDeletedFalse();
        for (Manufacturer m : activeManufacturers) {
            if (m.getEmail() == null || m.getEmail().trim().isEmpty()) {
                continue;
            }
            String mfrCompany = m.getName() != null ? m.getName().trim() : "";
            if (!mfrFilterLower.isEmpty() && !mfrCompany.toLowerCase().equals(mfrFilterLower)) {
                continue;
            }
            String contactName = (m.getContactPerson() != null && !m.getContactPerson().trim().isEmpty())
                    ? m.getContactPerson().trim()
                    : mfrCompany;

            for (String rawEmail : m.getEmail().split("[,;]")) {
                String emailTrimmed = rawEmail.trim();
                if (emailTrimmed.isEmpty() || !emailTrimmed.contains("@")) {
                    continue;
                }
                if (!kw.isEmpty() && !matchesRecipientKeyword(kw, contactName, mfrCompany, m.getDepartment(), m.getPosition(), null, emailTrimmed)) {
                    continue;
                }
                deduped.putIfAbsent(emailTrimmed.toLowerCase(), UserRecipientDto.builder()
                        .id(m.getId() != null ? -m.getId() : null)
                        .username(null)
                        .name(contactName)
                        .email(emailTrimmed)
                        .companyName(mfrCompany)
                        .department(m.getDepartment())
                        .position(m.getPosition())
                        .role("ROLE_MANUFACTURER")
                        .build());
            }
        }

        int maxResults = (includeAll || !mfrFilterLower.isEmpty()) ? 300 : 50;
        final boolean shouldMask = isManufacturerCaller;
        return deduped.values().stream()
                .limit(maxResults)
                .map(dto -> shouldMask ? maskRecipientPii(dto) : dto)
                .collect(Collectors.toList());
    }

    private UserRecipientDto maskRecipientPii(UserRecipientDto dto) {
        if (dto == null) return null;
        return UserRecipientDto.builder()
                .id(dto.getId())
                .username(null)
                .name(maskName(dto.getName()))
                .email(maskEmail(dto.getEmail()))
                .companyName(dto.getCompanyName())
                .department(dto.getDepartment())
                .position(dto.getPosition())
                .role(dto.getRole())
                .build();
    }

    private String maskName(String name) {
        if (name == null || name.isBlank()) return "";
        String t = name.trim();
        if (t.length() <= 1) return "*";
        return t.charAt(0) + "*".repeat(t.length() - 1);
    }

    private String maskEmail(String email) {
        if (email == null || email.isBlank()) return "";
        int at = email.indexOf('@');
        if (at <= 0) return "***";
        String local = email.substring(0, at);
        String domain = email.substring(at);
        String prefix = local.length() <= 2 ? local.substring(0, 1) : local.substring(0, 2);
        return prefix + "***" + domain;
    }

    /**
     * 키워드가 수신자의 이름, 회사명, 부서, 직급, 계정명 또는 이메일에 포함되는지 확인합니다.
     *
     * @param kw       소문자 변환된 검색 키워드
     * @param name     이름
     * @param company  회사명
     * @param dept     부서명
     * @param position 직급
     * @param username 계정명
     * @param email    이메일 주소
     * @return 하나 이상의 필드에 키워드가 포함되면 {@code true}
     */
    private boolean matchesRecipientKeyword(String kw, String name, String company, String dept, String position, String username, String email) {
        return (name != null && name.toLowerCase().contains(kw))
                || (company != null && company.toLowerCase().contains(kw))
                || (dept != null && dept.toLowerCase().contains(kw))
                || (position != null && position.toLowerCase().contains(kw))
                || (username != null && username.toLowerCase().contains(kw))
                || (email != null && email.toLowerCase().contains(kw));
    }

    /**
     * 공지 수신 대상 사용자 조회 로직 공통화
     */
    public List<User> resolveTargetUsers(String targetType, String targetCategory, String targetManufacturer, String targetDepartments) {
        String type = targetType != null ? targetType : "ALL";

        if ("ALL".equalsIgnoreCase(type)) {
            return userRepository.findByEnabledTrueAndEmailIsNotNull().stream()
                    .filter(u -> !u.getEmail().trim().isEmpty())
                    .collect(Collectors.toList());
        } else if ("CATEGORY".equalsIgnoreCase(type)) {
            List<String> targetCompanies = (targetCategory != null && !targetCategory.isEmpty())
                    ? manufacturerRepository.findByCategory(targetCategory).stream().map(Manufacturer::getName).filter(Objects::nonNull).toList()
                    : Collections.emptyList();
            return targetCompanies.isEmpty() ? Collections.emptyList() :
                    userRepository.findByEnabledTrueAndEmailIsNotNullAndCompanyNameIn(targetCompanies).stream()
                            .filter(u -> u.getRole() != null && u.getRole().contains("ROLE_MANUFACTURER"))
                            .filter(u -> !u.getEmail().trim().isEmpty())
                            .collect(Collectors.toList());
        } else if ("MANUFACTURER".equalsIgnoreCase(type)) {
            List<User> mfrUsers = (targetManufacturer != null && !targetManufacturer.isEmpty())
                    ? userRepository.findByEnabledTrueAndEmailIsNotNullAndCompanyName(targetManufacturer)
                    : Collections.emptyList();
            return mfrUsers.stream()
                    .filter(u -> u.getRole() != null && u.getRole().contains("ROLE_MANUFACTURER"))
                    .filter(u -> !u.getEmail().trim().isEmpty())
                    .filter(u -> {
                        if (targetDepartments == null || targetDepartments.trim().isEmpty()) {
                            return true; // 부서 미지정 시 회사 소속 전체 발송
                        }
                        List<String> deptList = Arrays.stream(targetDepartments.split(","))
                                .map(String::trim)
                                .collect(Collectors.toList());
                        return u.getDepartment() != null && deptList.contains(u.getDepartment().trim());
                    })
                    .collect(Collectors.toList());
        } else {
            // 하위 호환성 카테고리 매칭
            List<String> targetCompanies = manufacturerRepository.findByCategory(type).stream()
                    .map(Manufacturer::getName).filter(Objects::nonNull).toList();
            return targetCompanies.isEmpty() ? Collections.emptyList() :
                    userRepository.findByEnabledTrueAndEmailIsNotNullAndCompanyNameIn(targetCompanies).stream()
                            .filter(u -> u.getRole() != null && u.getRole().contains("ROLE_MANUFACTURER"))
                            .filter(u -> !u.getEmail().trim().isEmpty())
                            .collect(Collectors.toList());
        }
    }

    /**
     * 특정 공지의 실제 수신 대상자 리스트 조회
     */
    @Transactional(readOnly = true)
    public List<UserRecipientDto> getRecipientsForAnnouncement(Long id) {
        Announcement announcement = announcementRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Announcement not found with id: " + id));

        return resolveTargetUsers(
                announcement.getTargetType(),
                announcement.getTargetCategory(),
                announcement.getTargetManufacturer(),
                announcement.getTargetDepartments()
        ).stream()
         .map(UserRecipientDto::fromEntity)
         .collect(Collectors.toList());
    }

    /**
     * 작성/수정 중인 공지 초안(Draft)의 수신 대상자 리스트 실시간 미리보기
     */
    @Transactional(readOnly = true)
    public List<UserRecipientDto> getPreviewRecipients(Announcement draft) {
        if (draft == null) return Collections.emptyList();

        return resolveTargetUsers(
                draft.getTargetType(),
                draft.getTargetCategory(),
                draft.getTargetManufacturer(),
                draft.getTargetDepartments()
        ).stream()
         .map(UserRecipientDto::fromEntity)
         .collect(Collectors.toList());
    }
}
