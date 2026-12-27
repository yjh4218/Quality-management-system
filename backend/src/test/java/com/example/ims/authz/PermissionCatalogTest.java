package com.example.ims.authz;

import com.example.ims.service.PermissionCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** 계정별 권한 목록은 서버 코드가 실제로 검사하는 칸과 맞아야 한다. */
class PermissionCatalogTest {

    private static final Pattern CAN = Pattern.compile(
            "(?:can|userCan|cellCan|roleCan)\\(\\s*(?:[^,'\"()]+(?:\\([^()]*\\))?,\\s*)?['\"](\\w+)['\"]\\s*,\\s*['\"]([A-Z_]+)['\"]");
    private static final Pattern CAN_ANY = Pattern.compile("canAny\\(\\s*['\"]([A-Z_]+)['\"]((?:\\s*,\\s*['\"]\\w+['\"])+)");
    private static final Pattern AUTHORITY = Pattern.compile("MENU_([A-Z]+)_([A-Z_]+)\\b");
    private static final Pattern FINAL_CELL = Pattern.compile("new FinalCell\\(\"(\\w+)\", \"(\\w+)\"");

    /** 주석과 API 설명을 뺀 서버 코드 */
    private static String code(String... skipped) throws IOException {
        StringBuilder all = new StringBuilder();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java/com/example/ims"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String name = file.getFileName().toString();
                if (name.matches(".*(PermissionCatalog|Seed|Initializ).*")) {
                    continue;
                }
                if (List.of(skipped).contains(name.replace(".java", ""))) {
                    continue;
                }
                all.append(Files.readString(file)
                        .replaceAll("(?s)/\\*.*?\\*/", "")
                        .replaceAll("(?m)^\\s*//.*$", "")
                        .replaceAll("@Operation\\([^\\n]*", "")).append('\n');
            }
        }
        return all.toString();
    }

    private static Set<String> checkedCells(String code) {
        Set<String> used = new HashSet<>();
        for (Pattern pattern : List.of(CAN, FINAL_CELL)) {
            Matcher m = pattern.matcher(code);
            while (m.find()) {
                used.add(m.group(1) + ":" + m.group(2));
            }
        }
        Matcher any = CAN_ANY.matcher(code);
        while (any.find()) {
            Matcher menu = Pattern.compile("\\w+").matcher(any.group(2));
            while (menu.find()) {
                used.add(menu.group() + ":" + any.group(1));
            }
        }
        Matcher authority = AUTHORITY.matcher(code);
        while (authority.find()) {
            String key = PermissionCatalog.MENUS.keySet().stream()
                    .filter(k -> k.equalsIgnoreCase(authority.group(1))).findFirst().orElse(authority.group(1));
            used.add(key + ":" + authority.group(2));
        }
        return used;
    }

    @Test
    @DisplayName("등록 칸은 서버가 등록을 따로 검사하는 메뉴에만 있다")
    void createMenus() throws IOException {
        List<String> checked = checkedCells(code()).stream().filter(c -> c.endsWith(":CREATE"))
                .map(c -> c.split(":")[0]).toList();
        assertThat(PermissionCatalog.CREATE_MENUS).containsExactlyInAnyOrderElementsOf(checked);
        PermissionCatalog.MENUS.forEach((menu, actions) -> assertThat(actions.contains("CREATE")).as(menu)
                .isEqualTo(PermissionCatalog.CREATE_MENUS.contains(menu)));
    }

    @Test
    @DisplayName("서버가 검사하는 칸은 모두 목록에 있고, 검사하지 않는 칸은 '화면 표시만'으로 구분한다")
    void checkedAndScreenOnly() throws IOException {
        String code = code();
        Set<String> used = checkedCells(code);
        assertThat(used).allSatisfy(cell -> {
            String[] part = cell.split(":");
            assertThat(PermissionCatalog.contains(part[0], part[1])).as(cell).isTrue();
        });
        List<String> screenOnly = new ArrayList<>();
        PermissionCatalog.MENUS.forEach((menu, actions) -> actions.stream()
                .filter(action -> !"CREATE".equals(action) && !used.contains(menu + ":" + action))
                .forEach(action -> screenOnly.add(menu + ":" + action)));
        // RoleService 는 기능 권한 이름을 나열만 한다
        String withoutList = code("RoleService");
        for (String feature : PermissionCatalog.FEATURES) {
            boolean checked = Stream.of(withoutList.split("\n"))
                    .anyMatch(line -> !line.contains("List.of") && !line.contains("Set.of")
                            && (line.contains("'" + feature + "'") || line.contains("\"" + feature + "\"")));
            if (!checked) {
                screenOnly.add(feature + ":MANAGE");
            }
        }
        assertThat(PermissionCatalog.SCREEN_ONLY).containsExactlyInAnyOrderElementsOf(screenOnly);
    }
}
