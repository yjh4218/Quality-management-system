package com.example.ims.service;

import com.example.ims.dto.PackagingSpecFullDto;
import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.Product;
import com.example.ims.repository.PackagingMethodImageRepository;
import com.example.ims.repository.PackagingSpecComponentRepository;
import com.example.ims.repository.PackagingSpecRevisionRepository;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.ProductRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class PackagingSpecServiceTest {

    @Mock
    private PackagingSpecificationRepository specRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private PackagingSpecRevisionRepository revisionRepository;

    @Mock
    private PackagingSpecComponentRepository componentRepository;

    @Mock
    private PackagingMethodImageRepository methodImageRepository;

    @InjectMocks
    private PackagingSpecService specService;

    @Test
    @DisplayName("포장사양서 동시 수정 충돌 시 ObjectOptimisticLockingFailureException 발생 검증")
    void saveFullSpec_optimisticLockConflict_throwsException() {
        // Given: DB에 존재하는 사양서는 optLockVersion = 2L
        PackagingSpecification dbSpec = PackagingSpecification.builder()
                .id(100L)
                .optLockVersion(2L)
                .version(1)
                .barcode("8801234567890")
                .build();

        Product product = Product.builder().id(1L).itemCode("PRD-001").build();

        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(specRepository.findByProductId(1L)).thenReturn(Collections.singletonList(dbSpec));
        when(specRepository.findById(100L)).thenReturn(Optional.of(dbSpec));

        // When: 클라이언트가 구버전(optLockVersion = 1L)으로 저장 요청
        PackagingSpecification incomingSpec = PackagingSpecification.builder()
                .id(100L)
                .optLockVersion(1L)
                .product(product)
                .barcode("8801234567890-NEW")
                .build();

        PackagingSpecFullDto dto = PackagingSpecFullDto.builder()
                .spec(incomingSpec)
                .build();

        // Then: Optimistic Locking 충돌 예외 발생 확인
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> {
            specService.saveFullSpec(dto, "tester");
        });
    }

    @Test
    @DisplayName("포장사양서 정상 수정 시 optLockVersion 일치하면 저장 성공")
    void saveFullSpec_versionMatches_savesSuccessfully() {
        // Given: DB에 존재하는 사양서는 optLockVersion = 1L
        PackagingSpecification dbSpec = PackagingSpecification.builder()
                .id(100L)
                .optLockVersion(1L)
                .version(1)
                .barcode("8801234567890")
                .build();

        Product product = Product.builder().id(1L).itemCode("PRD-001").build();

        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(specRepository.findByProductId(1L)).thenReturn(Collections.singletonList(dbSpec));
        when(specRepository.findById(100L)).thenReturn(Optional.of(dbSpec));
        when(specRepository.save(any(PackagingSpecification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When: 클라이언트가 일치하는 최신 버전(optLockVersion = 1L)으로 저장 요청
        PackagingSpecification incomingSpec = PackagingSpecification.builder()
                .id(100L)
                .optLockVersion(1L)
                .product(product)
                .barcode("8801234567890-UPDATED")
                .build();

        PackagingSpecFullDto dto = PackagingSpecFullDto.builder()
                .spec(incomingSpec)
                .build();

        PackagingSpecFullDto result = specService.saveFullSpec(dto, "tester");

        // Then: 성공 반환
        assertNotNull(result);
        assertEquals("8801234567890-UPDATED", result.getSpec().getBarcode());
    }

    @Test
    @DisplayName("구버전 클라이언트의 optLockVersion null 요청은 하위 호환 허용")
    void saveFullSpec_nullOptLockVersion_allowedForBackwardCompatibility() {
        // Given: DB에 존재하는 사양서는 optLockVersion = 1L
        PackagingSpecification dbSpec = PackagingSpecification.builder()
                .id(100L)
                .optLockVersion(1L)
                .version(1)
                .barcode("8801234567890")
                .build();

        Product product = Product.builder().id(1L).itemCode("PRD-001").build();

        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(specRepository.findByProductId(1L)).thenReturn(Collections.singletonList(dbSpec));
        when(specRepository.findById(100L)).thenReturn(Optional.of(dbSpec));
        when(specRepository.save(any(PackagingSpecification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When: 구버전 클라이언트는 optLockVersion = null
        PackagingSpecification incomingSpec = PackagingSpecification.builder()
                .id(100L)
                .optLockVersion(null)
                .product(product)
                .barcode("8801234567890-LEGACY")
                .build();

        PackagingSpecFullDto dto = PackagingSpecFullDto.builder()
                .spec(incomingSpec)
                .build();

        PackagingSpecFullDto result = specService.saveFullSpec(dto, "tester");

        // Then: 예외 없이 정상 저장
        assertNotNull(result);
        assertEquals("8801234567890-LEGACY", result.getSpec().getBarcode());
    }
}
