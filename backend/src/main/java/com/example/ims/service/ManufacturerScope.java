package com.example.ims.service;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * 제조사 계정의 자사 여부 판정.
 * 양쪽에 연결된 제조사가 있으면 id 로, 없으면 정리한 회사명 전체 일치로 판정하며 한쪽이라도 비어 있으면 자사가 아니다.
 */
public final class ManufacturerScope {

    /** 제조사 계정에 회사 정보가 없을 때 조회 조건으로 쓰는 값. 어떤 회사명과도 맞지 않는다. */
    public static final String NO_COMPANY = "__NO_COMPANY__";

    private static volatile String hqCompanyName = "더파운더즈";

    private ManufacturerScope() {
    }

    /** 당사 회사명 설정값을 판정 규칙에 넣는다. */
    @org.springframework.stereotype.Component
    static class HqCompany {
        HqCompany(@org.springframework.beans.factory.annotation.Value("${app.company.hq-name:더파운더즈}") String name) {
            hqCompanyName = name;
        }
    }

    /** 제조사 계정의 조회 조건. 비어 있으면 조건 없음이 되지 않도록 NO_COMPANY 를 돌려준다. */
    public static String filterName(String companyName) {
        return companyName == null || companyName.isBlank() ? NO_COMPANY : companyName;
    }

    /** 권한 판정에 쓰는 역할. 제조사로 판정되는 계정은 제조사 역할로 본다(시스템 관리자 제외). */
    public static String effectiveRole(User user) {
        String role = user.getRole();
        if (role != null && isManufacturer(user)
                && !role.toUpperCase(Locale.ROOT).contains("MANUFACTURER")
                && !com.example.ims.config.RoleConstants.isSystemAdmin(role)) {
            return com.example.ims.config.RoleConstants.MANUFACTURER;
        }
        return role;
    }

    /** 제조사 역할, 부서가 "제조사", 또는 당사가 아닌 제조사에 연결된 계정(시스템 관리자 제외). */
    public static boolean isManufacturer(User user) {
        return (user.getRole() != null && user.getRole().toUpperCase(Locale.ROOT).contains("MANUFACTURER"))
                || "제조사".equals(user.getDepartment())
                || (user.getManufacturer() != null
                        && !com.example.ims.config.RoleConstants.isSystemAdmin(user.getRole())
                        && !isHeadquarters(user.getManufacturer().getName()));
    }

    /** 당사 회사명인지 */
    public static boolean isHeadquarters(String name) {
        return sameName(name, hqCompanyName);
    }

    /** 요청자가 제조사 계정이면 그 계정, 사내 계정이면 null. 계정을 찾지 못하면 거부한다. */
    public static User manufacturerOf(java.util.Optional<User> account) {
        User user = account.orElseThrow(
                () -> new org.springframework.security.access.AccessDeniedException("계정 정보를 확인할 수 없습니다."));
        return isManufacturer(user) ? user : null;
    }

    /** 사내 사용자는 모두, 제조사는 자사 품목만 */
    public static boolean canView(User user, Product product) {
        return !isManufacturer(user) || owns(user, product);
    }

    public static boolean owns(User user, Product product) {
        Manufacturer linked = product.getManufacturerInfo();
        Manufacturer mine = user.getManufacturer();
        if (mine != null && mine.getId() != null && linked != null && linked.getId() != null) {
            return mine.getId().equals(linked.getId());
        }
        return sameName(companyName(user),
                linked != null && linked.getName() != null ? linked.getName() : product.getManufacturer());
    }

    /** 제조사에 묶인 자료의 자사 여부. 연결된 제조사가 있으면 id 로, 없으면 회사명 전체 일치로 본다. */
    public static boolean owns(User user, Manufacturer manufacturer) {
        if (manufacturer == null) {
            return false;
        }
        Manufacturer mine = user.getManufacturer();
        if (mine != null && mine.getId() != null && manufacturer.getId() != null) {
            return mine.getId().equals(manufacturer.getId());
        }
        return sameName(companyName(user), manufacturer.getName());
    }

    /**
     * 계정의 소속 제조사 id. 연결된 제조사가 없으면 회사명이 정확히 한 곳과 일치할 때만 그 id, 아니면 null.
     */
    public static Long manufacturerId(User user, Supplier<List<Manufacturer>> manufacturers) {
        if (user.getManufacturer() != null && user.getManufacturer().getId() != null) {
            return user.getManufacturer().getId();
        }
        List<Long> matched = manufacturers.get().stream()
                .filter(manufacturer -> owns(user, manufacturer.getName()))
                .map(Manufacturer::getId)
                .toList();
        return matched.size() == 1 ? matched.get(0) : null;
    }

    /** 입고 건에는 제조사 id 가 없어 회사명으로만 판정한다. */
    public static boolean owns(User user, WmsInbound inbound) {
        return owns(user, inbound.getManufacturer());
    }

    /** 제조사가 이름으로만 기록된 자료 */
    public static boolean owns(User user, String manufacturerName) {
        return sameName(companyName(user), manufacturerName);
    }

    /** 회사명 표기 차이(주식회사·공백·대소문자 등)를 무시한 전체 일치 */
    public static boolean sameCompany(String a, String b) {
        return sameName(a, b);
    }

    /** 계정의 회사명. 연결된 제조사가 있으면 그 이름, 없으면 계정의 회사명. */
    public static String companyName(User user) {
        Manufacturer mine = user.getManufacturer();
        return mine != null && mine.getName() != null ? mine.getName() : user.getCompanyName();
    }

    private static boolean sameName(String a, String b) {
        String left = normalize(a);
        return !left.isEmpty() && left.equals(normalize(b));
    }

    private static String normalize(String name) {
        if (name == null) {
            return "";
        }
        // "회사명 • 부가정보" 형식은 앞부분이 회사명이다.
        int detail = name.indexOf("•");
        if (detail >= 0) {
            name = name.substring(0, detail);
        }
        return name.replace("㈜", "").replace("(주)", "").replace("주식회사", "")
                .replaceAll("[\\s\\u00A0\\u3000]+", "")
                .toLowerCase(Locale.ROOT);
    }
}
