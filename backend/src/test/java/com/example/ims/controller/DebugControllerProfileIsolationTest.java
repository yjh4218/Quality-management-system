package com.example.ims.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.test.context.ActiveProfiles;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * [보안 격리 검증] prod 및 ci 프로파일에서 디버그 전용 컨트롤러 빈이 등록되지 않음을 검증합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
class DebugControllerProfileIsolationTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    @DisplayName("ci 프로파일 컨텍스트에 DebugController·InternalDebugController 빈이 등록되지 않아야 한다")
    void debugControllersAreExcludedFromCiProfileContext() {
        assertThat(applicationContext.getBeansOfType(DebugController.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(InternalDebugController.class)).isEmpty();
    }

    @Test
    @DisplayName("DebugController·InternalDebugController는 dev/local 프로파일로만 제한되어야 한다")
    void debugControllersRequireDevOrLocalProfile() {
        Profile debugProfile = DebugController.class.getAnnotation(Profile.class);
        Profile internalProfile = InternalDebugController.class.getAnnotation(Profile.class);

        assertThat(debugProfile).isNotNull();
        assertThat(internalProfile).isNotNull();

        List<String> debugProfiles = Arrays.asList(debugProfile.value());
        List<String> internalProfiles = Arrays.asList(internalProfile.value());

        assertThat(debugProfiles).containsExactlyInAnyOrder("dev", "local").doesNotContain("prod", "ci", "!prod");
        assertThat(internalProfiles).containsExactlyInAnyOrder("dev", "local").doesNotContain("prod", "ci", "!prod");
    }
}
