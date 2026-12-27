package com.example.ims.service;

import com.example.ims.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** 전자서명 칸과 문서 유형 제한. 서버 판정과 화면 표시가 함께 쓴다. */
@Component
@RequiredArgsConstructor
public class SignaturePermission {

    private static final List<String> DOCUMENT_TYPES = List.of(
            "CONTROLLED_DOCUMENT", "DOCUMENT", "NCR", "CAPA", "CHANGE_CONTROL", "INTERNAL_AUDIT", "RELEASE");
    /** 디바이스 역할이 함께 가지면 문서 유형 제한을 받지 않는 역할 */
    private static final Set<String> SIGNERS = Set.of("QUALITY", "QUALITY_TEAM", "RESPONSIBLE_SALES");

    private final PermissionService permissionService;

    /**
     * 전자서명 칸이 있어야 하고 목록에 없는 문서 유형은 거부한다. 시스템 관리자와 제조사는 칸과 무관하게 불가.
     * 디바이스 담당자는 변경관리·관리 문서만, 해당 메뉴의 EDIT 권한이 있을 때 가능하다.
     */
    public boolean canSign(User user, String documentType) {
        if (documentType == null || !DOCUMENT_TYPES.contains(documentType)
                || user.getRole() == null || ManufacturerScope.isManufacturer(user)
                || !permissionService.roleCan(ManufacturerScope.effectiveRole(user), "officialRecords", "SIGN")) {
            return false;
        }
        Set<String> roles = Arrays.stream(user.getRole().split(","))
                .map(role -> role.trim().toUpperCase(Locale.ROOT).replaceFirst("^ROLE_", ""))
                .collect(Collectors.toSet());
        boolean signer = roles.stream().anyMatch(SIGNERS::contains);
        // 시스템 관리자는 칸 검사를 늘 통과하므로 여기서 제외한다.
        if (roles.contains("ADMIN") && !signer) {
            return false;
        }
        if (!roles.contains("DEVICE") || signer) {
            return true;
        }
        String menu = switch (documentType) {
            case "CHANGE_CONTROL" -> "changeControl";
            case "DOCUMENT", "CONTROLLED_DOCUMENT" -> "controlledDocuments";
            default -> null;
        };
        return menu != null && permissionService.roleCan(ManufacturerScope.effectiveRole(user), menu, "EDIT");
    }

    /** 이 계정이 서명할 수 있는 문서 유형 */
    public List<String> signableTypes(User user) {
        return DOCUMENT_TYPES.stream().filter(type -> canSign(user, type)).toList();
    }
}
