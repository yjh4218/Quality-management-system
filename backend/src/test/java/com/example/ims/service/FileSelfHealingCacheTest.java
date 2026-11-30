package com.example.ims.service;

import com.example.ims.entity.StoredFile;
import com.example.ims.repository.StoredFileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * [배포 환경 파일 영구 보존 및 자가 복구 캐시 단위 테스트]
 */
public class FileSelfHealingCacheTest {

    @TempDir
    Path tempUploadDir;

    private StoredFileRepository storedFileRepository;
    private FileStorageService fileStorageService;

    @BeforeEach
    public void setUp() {
        storedFileRepository = mock(StoredFileRepository.class);
        fileStorageService = new FileStorageService(tempUploadDir.toString(), null, storedFileRepository);
    }

    @Test
    public void testStoreAndSelfHealingRestore() throws IOException {
        String testContent = "Hello QMS Self Healing File!";
        byte[] testBytes = testContent.getBytes();
        String relativePath = "test_image.png";

        // 1. Mock DB 저장소 동작
        StoredFile mockStored = StoredFile.builder()
                .filePath(relativePath)
                .fileName("test_image.png")
                .contentType("image/png")
                .fileSize((long) testBytes.length)
                .fileData(testBytes)
                .build();
        when(storedFileRepository.findById(relativePath)).thenReturn(Optional.of(mockStored));

        // 2. storeFileBytes 호출 검증
        String savedPath = fileStorageService.storeFileBytes(testBytes, relativePath, "image/png", "test_image.png");
        assertEquals(relativePath, savedPath);
        verify(storedFileRepository, timeout(3000).times(1)).save(any(StoredFile.class));

        // 3. 로컬 디스크 파일 생성 확인
        Path localFile = tempUploadDir.resolve(relativePath);
        assertTrue(Files.exists(localFile), "Local file should exist after store");

        // 4. 로컬 디스크 파일 강제 삭제 (컨테이너 재부팅/슬립 시뮬레이션)
        Files.delete(localFile);
        assertFalse(Files.exists(localFile), "Local file should be deleted to simulate container restart");

        // 5. loadResourceOrRestore 호출 -> Self-Healing으로 자동 복구되는지 검증
        Resource restoredResource = fileStorageService.loadResourceOrRestore(relativePath);
        assertNotNull(restoredResource, "Restored resource should not be null");
        assertTrue(restoredResource.exists(), "Restored resource should exist");
        assertTrue(Files.exists(localFile), "Local file should have been re-created by self-healing cache");
        assertArrayEquals(testBytes, Files.readAllBytes(localFile), "Restored content must match original bytes");
    }

    @Test
    public void testNonExistentFileReturnsNull() {
        when(storedFileRepository.findById(anyString())).thenReturn(Optional.empty());
        Resource result = fileStorageService.loadResourceOrRestore("non_existent_file.pdf");
        assertNull(result, "Missing file should return null without throwing exception");
    }

    @Test
    public void testUrlEncodedKoreanFileNameDirectDiskHitWithoutDbQuery() throws IOException {
        String testContent = "Korean WebP Image Bytes";
        byte[] testBytes = testContent.getBytes();
        String koreanFileName = "[마스터]_포장방법.webp";

        // 로컬 디스크에 한글 파일명으로 저장
        Path localFile = tempUploadDir.resolve(koreanFileName);
        Files.write(localFile, testBytes);
        assertTrue(Files.exists(localFile));

        // URL 인코딩된 경로로 요청 (%5B = [, %5D = ])
        String urlEncodedPath = "%5B%EB%A7%88%EC%8A%A4%ED%84%B0%5D_%ED%8F%AC%EC%9E%A5%EB%B0%A9%EB%B2%95.webp";

        Resource resource = fileStorageService.loadResourceOrRestore(urlEncodedPath);
        assertNotNull(resource, "Resource should be found via URL decoded disk path");
        assertTrue(resource.exists());
        assertArrayEquals(testBytes, resource.getContentAsByteArray());

        // 로컬 디스크에서 즉시 히트했으므로 DB 조회가 전혀 발생하지 않아야 함 (0 DB query)
        verify(storedFileRepository, never()).findById(anyString());
    }

    @Test
    public void testBatchRestoreFilesFromDb() throws IOException {
        String testContent = "Batch Restored Bytes";
        byte[] testBytes = testContent.getBytes();
        String filePath = "[마스터]_batch_test.png";

        StoredFile mockStored = StoredFile.builder()
                .filePath(filePath)
                .fileName("batch_test.png")
                .contentType("image/png")
                .fileSize((long) testBytes.length)
                .fileData(testBytes)
                .build();

        when(storedFileRepository.findAllById(any())).thenReturn(java.util.List.of(mockStored));

        // 인코딩된 경로로 일괄 복원 요청
        String encoded = "%5B%EB%A7%88%EC%8A%A4%ED%84%B0%5D_batch_test.png";
        fileStorageService.batchRestoreFilesFromDb(java.util.List.of(encoded));

        verify(storedFileRepository, times(1)).findAllById(any());
        Path restoredFile = tempUploadDir.resolve(filePath);
        assertTrue(Files.exists(restoredFile), "File should be restored on local disk after batch restore");
        assertArrayEquals(testBytes, Files.readAllBytes(restoredFile));
    }
}
