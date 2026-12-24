package com.example.ims.service;

import com.example.ims.entity.StoredFile;
import com.example.ims.repository.StoredFileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 업로드 파일 정보의 저장. */
class FileUploadPersistenceTest {

    @Test
    @DisplayName("파일 정보를 저장하지 못하면 업로드도 실패한다")
    void uploadFailsWhenSaveFails(@TempDir Path dir) {
        StoredFileRepository repository = mock(StoredFileRepository.class);
        when(repository.save(any(StoredFile.class))).thenThrow(new IllegalStateException("저장 실패"));
        FileStorageService service = new FileStorageService(dir.toString(), null, repository);

        assertThatThrownBy(() -> service.storeFile(
                new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-1.4".getBytes())))
                .hasMessageContaining("저장 실패");
    }
}
