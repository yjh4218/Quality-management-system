package com.example.ims.service;

import com.example.ims.repository.DynamicScreenRepository;
import com.example.ims.repository.MasterDataSourceRepository;
import com.example.ims.repository.SalesChannelRepository;
import com.example.ims.repository.ScreenGridColumnRepository;
import com.example.ims.repository.ScreenSearchFieldRepository;
import com.example.ims.repository.SearchFieldCatalogRepository;
import com.example.ims.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * 운영(prod) 프로파일 ADMIN_INITIAL_PASSWORD Fail-Fast 검증 단위 테스트.
 */
class AdminPasswordFailFastTest {

    private SystemInitializationService createServiceWithProfiles(String... profiles) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);
        return new SystemInitializationService(
                mock(JdbcTemplate.class),
                mock(UserRepository.class),
                mock(PasswordEncoder.class),
                env,
                mock(MailCategoryService.class),
                mock(MailTemplateService.class),
                mock(SalesChannelRepository.class),
                mock(DocumentRequestService.class),
                null,
                null,
                mock(TransactionTemplate.class),
                mock(OfficialRecordPolicyService.class),
                mock(CsvValidationService.class),
                mock(DynamicScreenRepository.class),
                mock(MasterDataSourceRepository.class),
                mock(SearchFieldCatalogRepository.class),
                mock(ScreenSearchFieldRepository.class),
                mock(ScreenGridColumnRepository.class)
        );
    }

    @Test
    void prodProfile_throwsOnMissingOrWeakAdminPassword() {
        SystemInitializationService prodService = createServiceWithProfiles("prod");

        IllegalStateException nullEx = assertThrows(IllegalStateException.class,
                () -> prodService.validateProdAdminPassword(null));
        assertTrue(nullEx.getMessage().contains("ADMIN_INITIAL_PASSWORD"));

        assertThrows(IllegalStateException.class, () -> prodService.validateProdAdminPassword("   "));
        assertThrows(IllegalStateException.class, () -> prodService.validateProdAdminPassword("admin"));
        assertThrows(IllegalStateException.class, () -> prodService.validateProdAdminPassword("admin123"));
        assertThrows(IllegalStateException.class, () -> prodService.validateProdAdminPassword("1234"));
        assertThrows(IllegalStateException.class, () -> prodService.validateProdAdminPassword("password"));
        assertThrows(IllegalStateException.class, () -> prodService.validateProdAdminPassword("short7"));
    }

    @Test
    void prodProfile_allowsStrongAdminPassword() {
        SystemInitializationService prodService = createServiceWithProfiles("prod");
        assertDoesNotThrow(() -> prodService.validateProdAdminPassword("Str0ng!QmsPass2026"));
    }

    @Test
    void ciAndLocalProfiles_doNotFailFast() {
        SystemInitializationService ciService = createServiceWithProfiles("ci");
        assertDoesNotThrow(() -> ciService.validateProdAdminPassword(""));
        assertDoesNotThrow(() -> ciService.validateProdAdminPassword("admin"));

        SystemInitializationService localService = createServiceWithProfiles("local");
        assertDoesNotThrow(() -> localService.validateProdAdminPassword(null));
    }
}
