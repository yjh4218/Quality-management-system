package com.example.ims.service;

import com.example.ims.entity.Brand;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.Product;
import com.example.ims.repository.ChannelSpecialNoteRepository;
import com.example.ims.repository.PackagingMethodImageRepository;
import com.example.ims.repository.PackagingSpecComponentRepository;
import com.example.ims.repository.PackagingSpecRevisionRepository;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.ProductRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * Apache PDFBox 기반 포장사양서 PDF 생성 및 한글 임베딩 무결성 단위 테스트.
 */
@ExtendWith(MockitoExtension.class)
class PackagingSpecExportPdfBoxTest {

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
    @Mock
    private ChannelSpecialNoteRepository specialNoteRepository;
    @Mock
    private FileStorageService fileStorageService;

    @InjectMocks
    private PackagingSpecExportService exportService;

    @Test
    void generatePdf_rendersKoreanTextCleanlyWithPdfBox() throws Exception {
        Brand brand = new Brand();
        brand.setName("아누아");

        Manufacturer manufacturer = new Manufacturer();
        manufacturer.setName("한국콜마제조사");

        Product product = new Product();
        product.setId(1L);
        product.setItemCode("PRD-KR-001");
        product.setProductName("어성초 진정 토너 패드");
        product.setEnglishProductName("Heartleaf Soothing Toner Pad");
        product.setBrand(brand);
        product.setManufacturerInfo(manufacturer);
        product.setProductBarcode("8809999900012");

        PackagingSpecification spec = PackagingSpecification.builder()
                .id(10L)
                .product(product)
                .version(2)
                .remarks("정상 규격 합격 및 모서리 각대 적용")
                .inboxQty(12)
                .outboxQty(48)
                .build();

        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(specRepository.findByProductId(1L)).thenReturn(new java.util.ArrayList<>(List.of(spec)));
        when(revisionRepository.findBySpecId(10L)).thenReturn(Collections.emptyList());
        when(componentRepository.findBySpecId(10L)).thenReturn(Collections.emptyList());
        when(methodImageRepository.findActiveBySpecId(10L)).thenReturn(Collections.emptyList());

        byte[] pdfBytes = exportService.generatePdf(1L);

        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0, "생성된 PDF 크기는 0보다 커야 합니다.");

        String header = new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII);
        assertEquals("%PDF-", header, "PDF 시그니처(%PDF-)로 시작해야 합니다.");

        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            assertTrue(doc.getNumberOfPages() >= 4, "기본사양/인박스/아웃박스/팔레트 페이지가 생성되어야 합니다.");
            String extractedText = new PDFTextStripper().getText(doc);
            String normalizedText = extractedText.replace('\u0000', ' ').replaceAll("\\s+", " ");
            assertTrue(normalizedText.contains("어성초 진정 토너 패드"), "한글 품목명이 추출 텍스트에 포함되어야 합니다.");
            assertTrue(normalizedText.contains("한국콜마제조사"), "한글 제조사명이 추출 텍스트에 포함되어야 합니다.");
            assertTrue(normalizedText.contains("정상 규격"), "한글 판정/규격 상태가 추출 텍스트에 포함되어야 합니다.");
        }
    }
}
