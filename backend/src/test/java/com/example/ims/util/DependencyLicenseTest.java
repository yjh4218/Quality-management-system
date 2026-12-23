package com.example.ims.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * GPL·AGPL·LGPL 의존성이 새로 들어오면 실패한다.
 * 빌드 클래스패스의 jar 옆에 있는 pom(없으면 부모 pom)의 라이선스를 읽는다. 테스트 범위까지 포함하므로 배포 범위보다 엄격하다.
 */
class DependencyLicenseTest {

    private static final Pattern COPYLEFT = Pattern.compile("(?i)GPL|General Public License|gnu\\.org/licenses");
    private static final String LGPL_UNTIL_S2 = "LGPL 2.1. Spring Boot 4.2 전환(S2-2)의 Hibernate 7(Apache 2.0)에서 해소";

    /** 예외 목록: groupId:artifactId(또는 groupId:*) → 사유. 듀얼 라이선스는 선택한 라이선스를 적는다. */
    private static final Map<String, String> EXCEPTIONS = new LinkedHashMap<>();

    static {
        EXCEPTIONS.put("org.hibernate.orm:hibernate-core", LGPL_UNTIL_S2);
        EXCEPTIONS.put("org.hibernate.common:hibernate-commons-annotations", LGPL_UNTIL_S2);
        EXCEPTIONS.put("ch.qos.logback:logback-classic", "듀얼 라이선스(EPL-2.0 / LGPL-2.1) 중 EPL-2.0 선택");
        EXCEPTIONS.put("ch.qos.logback:logback-core", "듀얼 라이선스(EPL-2.0 / LGPL-2.1) 중 EPL-2.0 선택");
        EXCEPTIONS.put("jakarta.annotation:jakarta.annotation-api", "듀얼 라이선스(EPL 2.0 / GPL2 w/ CPE) 중 EPL 2.0 선택");
        EXCEPTIONS.put("jakarta.transaction:jakarta.transaction-api", "듀얼 라이선스(EPL 2.0 / GPL2 w/ CPE) 중 EPL 2.0 선택");
        EXCEPTIONS.put("org.eclipse.angus:jakarta.mail", "복수 라이선스(EPL 2.0 / GPL2 w/ CPE / EDL 1.0) 중 EPL 2.0 선택");
    }

    @Test
    @DisplayName("GPL·AGPL·LGPL 의존성과 라이선스를 알 수 없는 의존성이 없어야 한다")
    void noCopyleftDependencies() throws Exception {
        String classPath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        List<String> violations = new ArrayList<>();
        int checked = 0;

        for (String entry : classPath.split(File.pathSeparator)) {
            File jar = new File(entry);
            if (!entry.endsWith(".jar")) continue;
            // ~/.m2/repository/<group...>/<artifact>/<version>/<file>.jar
            File versionDir = jar.getParentFile();
            File artifactDir = versionDir.getParentFile();
            String path = artifactDir.getParentFile().getAbsolutePath().replace('\\', '/');
            int repo = path.indexOf("/repository/");
            if (repo < 0) continue;
            String group = path.substring(repo + "/repository/".length()).replace('/', '.');
            String key = group + ":" + artifactDir.getName();
            File pom = new File(versionDir, artifactDir.getName() + "-" + versionDir.getName() + ".pom");
            checked++;

            if (EXCEPTIONS.containsKey(key) || EXCEPTIONS.containsKey(group + ":*")) continue;
            List<String> licenses = licensesOf(pom);
            if (licenses.isEmpty()) {
                violations.add(key + " → 라이선스 정보 없음");
            } else if (licenses.stream().anyMatch(l -> COPYLEFT.matcher(l).find())) {
                violations.add(key + " → " + licenses);
            }
        }

        assertThat(checked).as("검사한 jar 수").isGreaterThan(50);
        assertThat(violations).as("예외 목록에 없는 GPL 계열·미확인 라이선스").isEmpty();
    }

    /** pom 의 라이선스(이름 + 주소). 없으면 부모 pom 을 따라간다. */
    private static List<String> licensesOf(File pom) throws Exception {
        List<String> result = new ArrayList<>();
        if (!pom.isFile()) return result;
        Element project = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(pom).getDocumentElement();

        Element licenses = child(project, "licenses");
        if (licenses != null) {
            for (Node n = licenses.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (n instanceof Element license) {
                    result.add((text(license, "name") + " " + text(license, "url")).trim());
                }
            }
        }
        Element parent = child(project, "parent");
        if (result.isEmpty() && parent != null) {
            String repository = pom.getAbsolutePath().replace('\\', '/');
            repository = repository.substring(0, repository.indexOf("/repository/") + "/repository/".length());
            String artifact = text(parent, "artifactId");
            String version = text(parent, "version");
            return licensesOf(new File(repository + text(parent, "groupId").replace('.', '/') + "/"
                    + artifact + "/" + version + "/" + artifact + "-" + version + ".pom"));
        }
        return result;
    }

    private static Element child(Element parent, String name) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && e.getTagName().equals(name)) return e;
        }
        return null;
    }

    private static String text(Element parent, String name) {
        Element e = child(parent, name);
        return e == null ? "" : e.getTextContent().trim();
    }
}
