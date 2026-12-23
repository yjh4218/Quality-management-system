package com.example.ims.service;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;

import java.util.Locale;

/**
 * 제조사 계정의 자사 여부 판정.
 * 양쪽에 연결된 제조사가 있으면 id 로, 없으면 정리한 회사명 전체 일치로 판정하며 한쪽이라도 비어 있으면 자사가 아니다.
 */
public final class ManufacturerScope {

    private ManufacturerScope() {
    }

    public static boolean isManufacturer(User user) {
        return (user.getRole() != null && user.getRole().toUpperCase(Locale.ROOT).contains("MANUFACTURER"))
                || "제조사".equals(user.getDepartment());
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

    /** 입고 건에는 제조사 id 가 없어 회사명으로만 판정한다. */
    public static boolean owns(User user, WmsInbound inbound) {
        return owns(user, inbound.getManufacturer());
    }

    /** 제조사가 이름으로만 기록된 자료 */
    public static boolean owns(User user, String manufacturerName) {
        return sameName(companyName(user), manufacturerName);
    }

    private static String companyName(User user) {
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
