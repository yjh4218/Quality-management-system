package com.example.ims;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.StoredFile;
import com.example.ims.entity.User;
import com.example.ims.repository.StoredFileRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.FileStorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ReviewFixRegressionTest {

    @TempDir
    Path uploadDir;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void asyncUploadKeepsManufacturerOwner() {
        StoredFileRepository files = mock(StoredFileRepository.class);
        UserRepository users = mock(UserRepository.class);
        when(users.findByUsername("maker")).thenReturn(Optional.of(
                User.builder().username("maker").manufacturer(Manufacturer.builder().id(7L).build()).build()));
        FileStorageService service = new FileStorageService(uploadDir.toString(), null, files);
        ReflectionTestUtils.setField(service, "userRepository", users);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("maker", "n/a", List.of()));

        service.storeFileBytes(new byte[]{1, 2, 3}, "claims/a.png", "image/png", "a.png");

        ArgumentCaptor<StoredFile> saved = ArgumentCaptor.forClass(StoredFile.class);
        verify(files, timeout(5000)).save(saved.capture());
        assertEquals(7L, saved.getValue().getManufacturerId());
    }
}
