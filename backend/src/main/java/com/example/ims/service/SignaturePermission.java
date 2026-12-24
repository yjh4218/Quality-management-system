package com.example.ims.service;

import com.example.ims.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** 전자서명을 할 수 있는 역할 × 문서 유형. 서버 판정과 화면 표시가 함께 쓴다. */
@Component
@RequiredArgsConstructor
public class SignaturePermission {

    private static final List<String> DOCUMENT_TYPES = List.of(
            "CONTROLLED_DOCUMENT", "DOCUMENT", "NCR", "CAPA", "CHANGE_CONTROL", "INTERNAL_AUDIT", "RELEASE");
    private static final Set<String> SIGNERS = Set.of("QUALITY", "QUALITY_TEAM", "RESPONSIBLE_SALES");

    private final PermissionService permissionService;

    /** 목록에 없는 문서 유형은 거부한다. 디바이스 담당자는 해당 메뉴의 EDIT 권한이 있을 때만. */
    public boolean canSign(User user, String documentType) {
        if (documentType == null || !DOCUMENT_TYPES.contains(documentType)
                || user.getRole() == null || ManufacturerScope.isManufacturer(user)) {
            return false;
        }
        Set<String> roles = Arrays.stream(user.getRole().split(","))
                .map(role -> role.trim().toUpperCase(Locale.ROOT).replaceFirst("^ROLE_", ""))
                .collect(Collectors.toSet());
        if (roles.stream().anyMatch(SIGNERS::contains)) {
            return true;
        }
        String menu = switch (documentType) {
            case "CHANGE_CONTROL" -> "changeControl";
            case "DOCUMENT", "CONTROLLED_DOCUMENT" -> "controlledDocuments";
            default -> null;
        };
        return menu != null && roles.contains("DEVICE") && permissionService.can(menu, "EDIT");
    }

    /** 이 계정이 서명할 수 있는 문서 유형 */
    public List<String> signableTypes(User user) {
        return DOCUMENT_TYPES.stream().filter(type -> canSign(user, type)).toList();
    }
}
