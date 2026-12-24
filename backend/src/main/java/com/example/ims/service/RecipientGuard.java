package com.example.ims.service;

import com.example.ims.entity.MailRecipientApproval;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.User;
import com.example.ims.exception.RecipientException;
import com.example.ims.repository.MailRecipientApprovalRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 제조사 자료가 담긴 메일의 수신자 판정. 모든 발송 지점이 이 서비스를 함께 쓴다.
 * 화면은 확인한 주소와 사유를 {@link #CONFIRM_HEADER} 헤더(URL 인코딩 JSON)로 보낸다.
 */
@Service
@RequiredArgsConstructor
public class RecipientGuard {

    public static final String CONFIRM_HEADER = "X-Recipient-Confirm";

    public enum Kind { REGISTERED, INTERNAL, OTHER_MANUFACTURER, UNREGISTERED }

    /** 한 묶음의 발송: 대상 제조사들과 받는 주소들 */
    public record Target(Collection<String> manufacturers, Collection<String> emails) {
        public static Target of(String manufacturer, String emails) {
            return new Target(manufacturer == null ? List.of() : List.of(manufacturer),
                    emails == null ? List.of() : List.of(emails));
        }
    }

    private final UserRepository userRepository;
    private final ManufacturerRepository manufacturerRepository;
    private final MailRecipientApprovalRepository approvalRepository;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    @Value("${app.company.hq-name:더파운더즈}")
    private String hqCompanyName = "더파운더즈";

    /** 주소 목록을 나누고 앞뒤 공백 제거·소문자로 맞춘다. */
    public static List<String> split(Collection<String> emails) {
        return emails.stream()
                .filter(Objects::nonNull)
                .flatMap(value -> Arrays.stream(value.split("[,;]")))
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
    }

    public Map<String, Kind> classify(Collection<String> manufacturers, Collection<String> emails) {
        List<String> targets = manufacturers.stream().filter(name -> name != null && !name.isBlank()).toList();
        List<User> users = userRepository.findByEnabledTrueAndEmailIsNotNull();
        List<Manufacturer> masters = manufacturerRepository.findByActiveTrueAndDeletedFalse();
        Map<String, Kind> result = new LinkedHashMap<>();
        for (String email : split(emails)) {
            List<User> accounts = users.stream()
                    .filter(user -> user.getEmail() != null && user.getEmail().trim().equalsIgnoreCase(email))
                    .toList();
            List<Manufacturer> represented = masters.stream()
                    .filter(master -> master.getEmail() != null && split(List.of(master.getEmail())).contains(email))
                    .toList();
            boolean registered = targets.stream().anyMatch(target ->
                    accounts.stream().anyMatch(user -> ManufacturerScope.owns(user, target))
                            || represented.stream().anyMatch(master -> ManufacturerScope.sameCompany(master.getName(), target)));
            boolean internal = accounts.stream().anyMatch(user ->
                    !ManufacturerScope.isManufacturer(user) && ManufacturerScope.owns(user, hqCompanyName));
            boolean other = !targets.isEmpty() && (!represented.isEmpty() || accounts.stream().anyMatch(user ->
                    !ManufacturerScope.owns(user, hqCompanyName)
                            && (ManufacturerScope.isManufacturer(user)
                                    ? user.getManufacturer() != null || (user.getCompanyName() != null && !user.getCompanyName().isBlank())
                                    : masters.stream().anyMatch(master -> ManufacturerScope.owns(user, master.getName())))));
            result.put(email, registered ? Kind.REGISTERED : internal ? Kind.INTERNAL
                    : other ? Kind.OTHER_MANUFACTURER : Kind.UNREGISTERED);
        }
        return result;
    }

    /** 보낼 수 없거나 확인·사유가 필요한 주소가 있으면 예외. 아무것도 기록하지 않는다. */
    public void verify(List<Target> targets) {
        unregisteredIfAllowed(targets, confirmation());
    }

    /** {@link #verify} 를 통과하면 사유로 승인한 주소를 기록한다. 발송·저장보다 먼저 부른다. */
    @Transactional
    public void require(List<Target> targets, String businessType, Long targetId) {
        Confirmation confirmation = confirmation();
        List<Map.Entry<String, String>> approved = unregisteredIfAllowed(targets, confirmation);
        if (approved.isEmpty()) return;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth == null ? "SYSTEM" : auth.getName();
        for (Map.Entry<String, String> entry : approved) {
            approvalRepository.save(MailRecipientApproval.builder()
                    .manufacturer(limit(entry.getKey(), 255))
                    .email(limit(entry.getValue(), 255))
                    .reason(limit(confirmation.reason(), 500))
                    .approvedBy(limit(username, 100))
                    .approvedAt(LocalDateTime.now())
                    .businessType(businessType)
                    .targetId(targetId)
                    .build());
        }
        auditLogService.logAction(username, "MAIL_UNREGISTERED_RECIPIENT", "등록 담당자가 아닌 주소로 발송 승인",
                String.format("업무 %s #%s, 수신 %s, 사유: %s", businessType, targetId,
                        approved.stream().map(Map.Entry::getValue).distinct().collect(Collectors.joining(", ")),
                        confirmation.reason()));
    }

    /**
     * 자동·재발송에서 보낼 수 있는 주소만 남긴다. 등록 담당자, 사내 직원, 이전에 사유로 승인한 주소이며
     * 대상 제조사가 없는 이력은 그대로 둔다.
     */
    public List<String> allowedForResend(String manufacturer, String emails) {
        List<String> all = split(emails == null ? List.of() : List.of(emails));
        if (manufacturer == null || manufacturer.isBlank()) return all;
        Map<String, Kind> kinds = classify(List.of(manufacturer), all);
        return all.stream().filter(email -> switch (kinds.get(email)) {
            case REGISTERED, INTERNAL -> true;
            case OTHER_MANUFACTURER -> false;
            case UNREGISTERED -> approvalRepository.findByEmail(email).stream()
                    .anyMatch(row -> ManufacturerScope.sameCompany(row.getManufacturer(), manufacturer));
        }).toList();
    }

    /** 재발송에서 뺀 주소를 원래 발송자(계정명 또는 이름)에게 알린다. 찾지 못하면 관리자에게 알린다. */
    public void notifyExcluded(String sender, String sourceLabel, Collection<String> excluded) {
        Set<String> usernames = new LinkedHashSet<>();
        if (sender != null) {
            userRepository.findByUsername(sender).ifPresent(user -> usernames.add(user.getUsername()));
            if (usernames.isEmpty()) {
                userRepository.findByEnabledTrueAndEmailIsNotNull().stream()
                        .filter(user -> sender.equals(user.getName()) && !ManufacturerScope.isManufacturer(user))
                        .forEach(user -> usernames.add(user.getUsername()));
            }
        }
        String title = "메일 재발송에서 제외된 주소가 있습니다";
        String message = sourceLabel + ": 등록된 담당자가 아니어서 보내지 않은 주소 " + String.join(", ", excluded);
        if (usernames.isEmpty()) {
            notificationService.createNotification(title, message, "MAIL_RECIPIENT", null, "ROLE_ADMIN", null, null);
        }
        usernames.forEach(username ->
                notificationService.createNotification(title, message, "MAIL_RECIPIENT", username, null, null, null));
    }

    private record Confirmation(String reason, Set<String> emails) {}

    private List<Map.Entry<String, String>> unregisteredIfAllowed(List<Target> targets, Confirmation confirmation) {
        Set<String> rejected = new LinkedHashSet<>();
        Set<String> unregistered = new LinkedHashSet<>();
        List<Map.Entry<String, String>> rows = new ArrayList<>();
        for (Target target : targets) {
            String manufacturer = target.manufacturers().stream().filter(Objects::nonNull).collect(Collectors.joining(", "));
            classify(target.manufacturers(), target.emails()).forEach((email, kind) -> {
                if (kind == Kind.OTHER_MANUFACTURER) rejected.add(email);
                if (kind == Kind.UNREGISTERED) {
                    unregistered.add(email);
                    rows.add(Map.entry(manufacturer, email));
                }
            });
        }
        if (!rejected.isEmpty()) {
            throw new RecipientException(true, List.copyOf(rejected));
        }
        if (!unregistered.isEmpty()
                && (confirmation.reason().isBlank() || !confirmation.emails().containsAll(unregistered))) {
            throw new RecipientException(false, List.copyOf(unregistered));
        }
        return rows;
    }

    private Confirmation confirmation() {
        Confirmation none = new Confirmation("", Set.of());
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) return none;
        HttpServletRequest request = attributes.getRequest();
        String header = request.getHeader(CONFIRM_HEADER);
        if (header == null) return none;
        try {
            JsonNode node = objectMapper.readTree(URLDecoder.decode(header, StandardCharsets.UTF_8));
            List<String> emails = new ArrayList<>();
            node.path("emails").forEach(email -> emails.add(email.asText()));
            return new Confirmation(node.path("reason").asText("").trim(), Set.copyOf(split(emails)));
        } catch (Exception e) {
            return none;
        }
    }

    private static String limit(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
