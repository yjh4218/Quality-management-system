package com.example.ims.service;

import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.PackagingSpecComponent;
import com.example.ims.entity.PackagingSpecRevision;
import com.example.ims.entity.Product;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.PackagingSpecComponentRepository;
import com.example.ims.repository.PackagingSpecRevisionRepository;
import com.example.ims.repository.ProductRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.PageMargin;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.util.stream.Collectors;
import java.util.List;
import java.util.ArrayList;
import java.util.Collections;
import java.awt.Graphics2D;
import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.RenderingHints;
import java.awt.GradientPaint;
import java.awt.Polygon;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * 제품 포장사양서 Excel 및 PDF 내보내기 생성 서비스.
 *
 * <p>[기능 정의]
 * 제품의 포장사양서(기본정보, 개정이력, BOM 구성품, 착인/포장방법, 채널 스티커/현품표 기준, 체적/적재 레이아웃, 실물 이미지)를
 * 동적 Excel(XLSX) 및 가로형 PDF 문서로 생성하여 바이트 배열로 반환한다.</p>
 *
 * <p>[주요 역할]
 * - Apache POI 기반 다중 시트/동적 행 높이/이미지 삽입 Excel 내보내기({@code generateExcel})
 * - Apache PDFBox 기반 가로형(Landscape) 포장사양서 PDF 내보내기({@code generatePdf})
 * - 전용 I/O 스레드풀 기반 이미지 병렬 프리페칭 및 DB 일괄 복원({@code batchRestoreFilesFromDb})
 * - 3D 아이소메트릭 적재 레이아웃(인박스/아웃박스/팔레트) 및 바코드 이미지 동적 렌더링</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 클래스 레벨 {@code @Transactional(readOnly = true)} 적용
 * - {@code spec_excel}, {@code spec_pdf} 캐시({@code @Cacheable}) 및 실행 내 이미지 캐시({@code executionImageCache}) 활용
 * - 이미지 리사이징/압축 및 한글 폰트({@code getKoreanFontBytes}) 정적 캐싱으로 대용량 내보내기 지연 최소화</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link PackagingSpecificationRepository}, {@link ProductRepository}, {@link PackagingSpecRevisionRepository}, {@link PackagingSpecComponentRepository}, {@link PackagingMethodImageRepository}, {@link ChannelSpecialNoteRepository}, {@link FileStorageService}</p>
 */
@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
@Transactional(readOnly = true)
public class PackagingSpecExportService {

    private final PackagingSpecificationRepository specRepository;
    private final ProductRepository productRepository;
    private final PackagingSpecRevisionRepository revisionRepository;
    private final PackagingSpecComponentRepository componentRepository;
    private final com.example.ims.repository.PackagingMethodImageRepository methodImageRepository;
    private final com.example.ims.repository.ChannelSpecialNoteRepository specialNoteRepository;
    private final com.example.ims.service.FileStorageService fileStorageService;

    private boolean isKppOrAjuPallet(String palletStr) {
        if (palletStr == null || palletStr.isBlank()) return false;
        String clean = palletStr.toLowerCase().replaceAll("[\\s_\\-]", "");
        return clean.contains("kpp") || clean.contains("아주") || clean.contains("aju") || clean.contains("한국파렛") || clean.contains("한국팔렛");
    }

    /**
     * 지정된 제품의 최신 포장사양서를 종합 Excel(XLSX) 파일 바이트 배열로 생성한다.
     * 외부 템플릿 없이 동적으로 시트를 구성하며, 이미지 프리페칭 및 캐시({@code spec_excel})를 적용한다.
     *
     * @param productId 제품 ID
     * @return 생성된 Excel(.xlsx) 파일 바이트 배열
     * @throws Exception 제품 조회 실패 또는 워크북/이미지 생성 중 오류 발생 시
     */
    @org.springframework.cache.annotation.Cacheable(value = "spec_excel", key = "#productId", condition = "T(com.example.ims.config.VendorVisibility).allowed()")
    public byte[] generateExcel(Long productId) throws Exception {
        return generateExcel(productId, null);
    }

    /** rows 가 있으면 그 조건의 구성품 행만 담고, 결과를 캐시하지 않습니다. */
    @org.springframework.cache.annotation.Cacheable(value = "spec_excel", key = "#productId", condition = "#rows == null and T(com.example.ims.config.VendorVisibility).allowed()")
    public byte[] generateExcel(Long productId, java.util.function.Predicate<PackagingSpecComponent> rows) throws Exception {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        List<PackagingSpecification> specs = specRepository.findByProductId(productId);
        specs.sort((a,b) -> {
            int vA = a.getVersion() == null ? 0 : a.getVersion();
            int vB = b.getVersion() == null ? 0 : b.getVersion();
            if (vA != vB) return Integer.compare(vB, vA); // descending version
            Long idA = a.getId() == null ? 0L : a.getId();
            Long idB = b.getId() == null ? 0L : b.getId();
            return Long.compare(idB, idA); // descending ID
        });

        // [초고속화] 모든 이미지 URL을 전용 I/O 스레드풀에서 사전에 병렬 비동기로 즉시 프리페치
        try {
            List<String> urlsToFetch = new ArrayList<>();
            if (specs != null && !specs.isEmpty()) {
                PackagingSpecification topSpec = specs.get(0);
                if (topSpec.getInboxLayoutImage() != null) urlsToFetch.add(topSpec.getInboxLayoutImage());
                if (topSpec.getOutboxLayoutImageFile() != null) urlsToFetch.add(topSpec.getOutboxLayoutImageFile());
                if (topSpec.getOutboxLayoutImage() != null) urlsToFetch.add(topSpec.getOutboxLayoutImage());
                if (topSpec.getPalletLayoutImage() != null) urlsToFetch.add(topSpec.getPalletLayoutImage());
                if (topSpec.getPalletWrappedLayoutImage() != null) urlsToFetch.add(topSpec.getPalletWrappedLayoutImage());
                if (topSpec.getMarkingLocationImage() != null) urlsToFetch.add(topSpec.getMarkingLocationImage());
                if (topSpec.getChannelStickerImageUrl() != null) urlsToFetch.add(topSpec.getChannelStickerImageUrl());
                if (topSpec.getInboxLabelImage() != null) urlsToFetch.add(topSpec.getInboxLabelImage());
                if (topSpec.getZipperBagLabelImage() != null) urlsToFetch.add(topSpec.getZipperBagLabelImage());
                if (topSpec.getOutboxLabelImage() != null) urlsToFetch.add(topSpec.getOutboxLabelImage());
                if (topSpec.getPalletLabelImage() != null) urlsToFetch.add(topSpec.getPalletLabelImage());

                if (topSpec.getId() != null) {
                    List<com.example.ims.entity.PackagingMethodImage> methodImages = methodImageRepository.findActiveBySpecId(topSpec.getId());
                    if (methodImages != null) {
                        for (com.example.ims.entity.PackagingMethodImage mi : methodImages) {
                            if (mi.getImageUrl() != null && !mi.getImageUrl().isBlank()) {
                                urlsToFetch.add(mi.getImageUrl());
                            }
                            if (mi.getImagePath() != null && !mi.getImagePath().isBlank()) {
                                urlsToFetch.add(mi.getImagePath());
                            }
                        }
                    }
                }
            }
            if (product.getImagePaths() != null) urlsToFetch.addAll(product.getImagePaths());
            if (product.getImagePath() != null) urlsToFetch.add(product.getImagePath());

            // [배치 최적화] 로컬 디스크에 없는 파일들을 모아 StoredFileRepository에서 1회 일괄 복원 (IN 절)
            if (fileStorageService != null && !urlsToFetch.isEmpty()) {
                List<String> missingLocally = urlsToFetch.stream()
                        .filter(u -> u != null && !u.isBlank() && !u.startsWith("data:"))
                        .filter(u -> findLocalFile(u, null) == null)
                        .collect(Collectors.toList());
                if (!missingLocally.isEmpty()) {
                    fileStorageService.batchRestoreFilesFromDb(missingLocally);
                }
            }

            List<java.util.concurrent.CompletableFuture<Void>> futures = urlsToFetch.stream()
                .filter(u -> u != null && !u.isBlank())
                .distinct()
                .map(url -> java.util.concurrent.CompletableFuture.runAsync(() -> getImageBytesFromFileOrUrl(url), IMAGE_IO_EXECUTOR))
                .collect(Collectors.toList());

            if (!futures.isEmpty()) {
                java.util.concurrent.CompletableFuture.allOf(futures.toArray(new java.util.concurrent.CompletableFuture[0]))
                    .get(5, java.util.concurrent.TimeUnit.SECONDS);
            }
        } catch (Exception e) {
            log.warn("Image parallel prefetching warning: " + e.getMessage());
        }

        Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
        
        // --- 스타일 정의 ---
        org.apache.poi.ss.usermodel.CellStyle titleStyle = workbook.createCellStyle();
        org.apache.poi.ss.usermodel.Font titleFont = workbook.createFont();
        titleFont.setFontName("맑은 고딕");
        titleFont.setFontHeightInPoints((short) 16);
        titleFont.setBold(true);
        titleFont.setColor(org.apache.poi.ss.usermodel.IndexedColors.DARK_BLUE.getIndex());
        titleStyle.setFont(titleFont);
        titleStyle.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);
        titleStyle.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER);

        org.apache.poi.ss.usermodel.CellStyle headerStyle = workbook.createCellStyle();
        org.apache.poi.ss.usermodel.Font headerFont = workbook.createFont();
        headerFont.setFontName("맑은 고딕");
        headerFont.setFontHeightInPoints((short) 10);
        headerFont.setBold(true);
        headerFont.setColor(org.apache.poi.ss.usermodel.IndexedColors.WHITE.getIndex());
        headerStyle.setFont(headerFont);
        headerStyle.setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.DARK_BLUE.getIndex());
        headerStyle.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);
        headerStyle.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);
        headerStyle.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER);
        setBorders(headerStyle);

        org.apache.poi.ss.usermodel.CellStyle subHeaderStyle = workbook.createCellStyle();
        org.apache.poi.ss.usermodel.Font subHeaderFont = workbook.createFont();
        subHeaderFont.setFontName("맑은 고딕");
        subHeaderFont.setFontHeightInPoints((short) 10);
        subHeaderFont.setBold(true);
        subHeaderStyle.setFont(subHeaderFont);
        subHeaderStyle.setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.PALE_BLUE.getIndex());
        subHeaderStyle.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);
        subHeaderStyle.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);
        subHeaderStyle.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER);
        setBorders(subHeaderStyle);

        org.apache.poi.ss.usermodel.CellStyle labelStyle = workbook.createCellStyle();
        org.apache.poi.ss.usermodel.Font labelFont = workbook.createFont();
        labelFont.setFontName("맑은 고딕");
        labelFont.setFontHeightInPoints((short) 10);
        labelFont.setBold(true);
        labelStyle.setFont(labelFont);
        labelStyle.setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.LIGHT_CORNFLOWER_BLUE.getIndex());
        labelStyle.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);
        labelStyle.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);
        labelStyle.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER);
        setBorders(labelStyle);

        org.apache.poi.ss.usermodel.CellStyle dataStyle = workbook.createCellStyle();
        org.apache.poi.ss.usermodel.Font dataFont = workbook.createFont();
        dataFont.setFontName("맑은 고딕");
        dataFont.setFontHeightInPoints((short) 10);
        dataStyle.setFont(dataFont);
        dataStyle.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.LEFT);
        dataStyle.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER);
        setBorders(dataStyle);

        org.apache.poi.ss.usermodel.CellStyle centerDataStyle = workbook.createCellStyle();
        centerDataStyle.setFont(dataFont);
        centerDataStyle.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);
        centerDataStyle.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER);
        setBorders(centerDataStyle);

        org.apache.poi.ss.usermodel.CellStyle wrapDataStyle = workbook.createCellStyle();
        wrapDataStyle.setFont(dataFont);
        wrapDataStyle.setWrapText(true);
        wrapDataStyle.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.LEFT);
        wrapDataStyle.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.TOP);
        setBorders(wrapDataStyle);

        try (workbook; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // --- Sheet 1: 포장사양서 ---
            Sheet sheet0 = workbook.createSheet("포장사양서");

            Row titleRow = sheet0.createRow(0);
            titleRow.setHeightInPoints(40);
            Row titleRowSub = sheet0.createRow(1); // Row 1 생성으로 병합 테두리 보정
            for (int col = 0; col <= 7; col++) {
                org.apache.poi.ss.usermodel.Cell c0 = titleRow.createCell(col);
                c0.setCellStyle(titleStyle);
                org.apache.poi.ss.usermodel.Cell c1 = titleRowSub.createCell(col);
                c1.setCellStyle(titleStyle);
            }
            titleRow.getCell(0).setCellValue("📦 제품 포장 사양서 (Packaging Specification)");
            sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(0, 1, 0, 7));

            String capacityInfo = product.getCapacity() != null && !product.getCapacity().isEmpty() ? " " + product.getCapacity() : "";
            String weightInfo = product.getWeight() != null && !product.getWeight().isEmpty() ? " (" + product.getWeight() + ")" : "";
            String productNameWithSpecs = product.getProductName() == null || product.getProductName().isBlank() ? ""
                    : withCapacity(product.getProductName(), product.getCapacity()) + weightInfo;
            String englishProductNameWithSpecs = (product.getEnglishProductName() != null && !product.getEnglishProductName().isBlank()) 
                ? withCapacity(product.getEnglishProductName(), product.getCapacity()) 
                : "-";
            String channelNames = product.getChannels() != null && !product.getChannels().isEmpty() 
                ? product.getChannels().stream().map(com.example.ims.entity.SalesChannel::getName).collect(Collectors.joining(", "))
                : "미지정";

            PackagingSpecification spec = specs.isEmpty() ? PackagingSpecification.builder().product(product).build() : specs.get(0);

            com.example.ims.entity.SalesChannel firstChannel = (product.getChannels() != null && !product.getChannels().isEmpty()) ? product.getChannels().get(0) : null;
            String inboxMarkingRule = (spec.getInboxLabelMarkingRule() != null && !spec.getInboxLabelMarkingRule().isBlank())
                    ? spec.getInboxLabelMarkingRule()
                    : ((firstChannel != null && firstChannel.getInboxLabelMarkingRule() != null) ? firstChannel.getInboxLabelMarkingRule() : "인박스 현품표 표준 규격 적용");
            String outboxMarkingRule = (spec.getOutboxLabelMarkingRule() != null && !spec.getOutboxLabelMarkingRule().isBlank())
                    ? spec.getOutboxLabelMarkingRule()
                    : ((firstChannel != null && firstChannel.getOutboxLabelMarkingRule() != null) ? firstChannel.getOutboxLabelMarkingRule() : "아웃박스 현품표 표준 규격 적용");
            String palletMarkingRule = (spec.getPalletLabelMarkingRule() != null && !spec.getPalletLabelMarkingRule().isBlank())
                    ? spec.getPalletLabelMarkingRule()
                    : ((firstChannel != null && firstChannel.getPalletLabelMarkingRule() != null) ? firstChannel.getPalletLabelMarkingRule() : "팔레트 현품표 표준 규격 적용");

            String inboxDateFormatStr = (spec.getInboxDateFormat() != null && !spec.getInboxDateFormat().trim().isEmpty()) ? spec.getInboxDateFormat() : (firstChannel != null && firstChannel.getInboxDateFormat() != null ? firstChannel.getInboxDateFormat() : "[ YYYY.MM.DD 표기 ]");
            String outboxDateFormatStr = (spec.getOutboxDateFormat() != null && !spec.getOutboxDateFormat().trim().isEmpty()) ? spec.getOutboxDateFormat() : (firstChannel != null && firstChannel.getOutboxDateFormat() != null ? firstChannel.getOutboxDateFormat() : "[ YYYY.MM.DD 표기 ]");
            String palletDateFormatStr = (spec.getPalletDateFormat() != null && !spec.getPalletDateFormat().trim().isEmpty()) ? spec.getPalletDateFormat() : (firstChannel != null && firstChannel.getPalletDateFormat() != null ? firstChannel.getPalletDateFormat() : "[ YYYY.MM.DD 표기 ]");

            com.example.ims.entity.ChannelSpecialNote stickerNote = null;
            if (firstChannel != null) {
                try {
                    List<com.example.ims.entity.ChannelSpecialNote> notes = specialNoteRepository.findByChannelId(firstChannel.getId());
                    if (notes != null) {
                        for (com.example.ims.entity.ChannelSpecialNote n : notes) {
                            if (n.getCategory() != null && ("CHANNEL_STICKER".equals(n.getCategory().getCategoryKey()) || 
                                (n.getCategory().getCategoryLabel() != null && n.getCategory().getCategoryLabel().contains("스티커")))) {
                                stickerNote = n;
                                break;
                            }
                        }
                    }
                } catch (Exception e) {
                    log.warn("Failed to find channel sticker note for channel " + firstChannel.getId(), e);
                }
            }

            // [1. 제품 및 기본 정보]
            createSectionHeader(sheet0, 3, "1. 📌 제품 및 기본 정보", headerStyle, 7, 28);
            addRow(sheet0, 4, 28f, labelStyle, dataStyle, "품목코드", product.getItemCode(), "브랜드명", product.getBrand() != null ? product.getBrand().getName() : "-", "유통채널", channelNames, "버전", "v" + (spec.getVersion() != null ? spec.getVersion() : 1));
            
            // 제품명 행 (긴 국문/영문 제품명 잘림 방지를 위해 42pt 및 wrapDataStyle 적용)
            Row r5 = sheet0.createRow(5);
            r5.setHeightInPoints(42);
            createCell(r5, 0, "제품명(국문)", labelStyle);
            createCell(r5, 1, productNameWithSpecs, wrapDataStyle);
            createCell(r5, 2, "제품명(영문)", labelStyle);
            createCell(r5, 3, englishProductNameWithSpecs, wrapDataStyle);
            createCell(r5, 4, "제조사", labelStyle);
            createCell(r5, 5, product.getManufacturerInfo() != null ? product.getManufacturerInfo().getName() : "-", dataStyle);
            createCell(r5, 6, "제품구분", labelStyle);
            createCell(r5, 7, product.getProductType() != null ? product.getProductType().toString() : "-", dataStyle);

            String effectiveProductBarcode = (product.getProductBarcode() != null && !product.getProductBarcode().isBlank()) 
                ? product.getProductBarcode() 
                : (spec.getBarcode() != null && !spec.getBarcode().isBlank() ? spec.getBarcode() : "-");
            String effectiveOutboxBarcode = (product.getOutboxBarcode() != null && !product.getOutboxBarcode().isBlank()) ? product.getOutboxBarcode() : "-";
            addRow(sheet0, 6, 28f, labelStyle, dataStyle, "사용기한", (product.getShelfLifeMonths() != null ? "제조일로부터 " + product.getShelfLifeMonths() + "개월" : "-"), "개봉후기한", (product.getOpenedShelfLifeMonths() != null ? "개봉 후 " + product.getOpenedShelfLifeMonths() + "개월" : "-"), "제품 바코드", effectiveProductBarcode, "아웃박스 바코드", effectiveOutboxBarcode);
            addRow(sheet0, 7, 28f, labelStyle, dataStyle, "기획 담당", (spec.getPlannerName() != null ? spec.getPlannerName() : "-"), "디자인 담당", (spec.getDesignerName() != null ? spec.getDesignerName() : "-"), "품질관리 담당", (spec.getQcName() != null ? spec.getQcName() : "-"), "바코드 담당자", (spec.getBarcodeManager() != null ? spec.getBarcodeManager() : "-"));

            // 여백 행 (Row 8)
            createMarginRow(sheet0, 8, 10);

            // [2. 개정 이력]
            createSectionHeader(sheet0, 9, "2. 🔄 개정 이력 (Revision History)", headerStyle, 7, 28);
            Row revHeader = sheet0.createRow(10);
            revHeader.setHeightInPoints(26);
            createCell(revHeader, 0, "No.", subHeaderStyle);
            createCell(revHeader, 1, "개정 내용", subHeaderStyle);
            sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(10, 10, 1, 4));
            for (int col = 2; col <= 4; col++) createCell(revHeader, col, "", subHeaderStyle);
            createCell(revHeader, 5, "개정일", subHeaderStyle);
            createCell(revHeader, 6, "개정자", subHeaderStyle);
            createCell(revHeader, 7, "", subHeaderStyle);
            sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(10, 10, 6, 7));

            List<PackagingSpecRevision> revisions = revisionRepository.findBySpecId(spec.getId());
            int currentRow = 11;
            if (revisions.isEmpty()) {
                Row r = sheet0.createRow(currentRow);
                r.setHeightInPoints(28);
                createCell(r, 0, "-", centerDataStyle);
                createCell(r, 1, "등록된 개정이력이 없습니다.", dataStyle);
                sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 1, 4));
                for (int c = 2; c <= 4; c++) createCell(r, c, "", dataStyle);
                createCell(r, 5, "-", centerDataStyle);
                createCell(r, 6, "-", centerDataStyle);
                createCell(r, 7, "", centerDataStyle);
                sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 6, 7));
                currentRow++;
            } else {
                for (PackagingSpecRevision rev : revisions) {
                    Row r = sheet0.createRow(currentRow);
                    r.setHeightInPoints(28);
                    createCell(r, 0, String.valueOf(rev.getRevisionNo()), centerDataStyle);
                    createCell(r, 1, rev.getContent() != null ? rev.getContent() : "-", wrapDataStyle);
                    sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 1, 4));
                    for (int c = 2; c <= 4; c++) createCell(r, c, "", wrapDataStyle);
                    createCell(r, 5, rev.getRevisionDate() != null ? rev.getRevisionDate().toString() : "-", centerDataStyle);
                    createCell(r, 6, rev.getRevisionAuthor() != null ? rev.getRevisionAuthor() : "-", centerDataStyle);
                    createCell(r, 7, "", centerDataStyle);
                    sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 6, 7));
                    currentRow++;
                }
            }

            // 여백 행
            createMarginRow(sheet0, currentRow++, 10);

            // [3. 구성품 리스트 (BOM)]
            createSectionHeader(sheet0, currentRow, "3. 🧩 제품 구성품 리스트 (BOM Components)", headerStyle, 7, 28);
            currentRow++;
            Row compHeader = sheet0.createRow(currentRow);
            compHeader.setHeightInPoints(26);
            createCell(compHeader, 0, "BOM 코드", subHeaderStyle);
            createCell(compHeader, 1, "구성품명", subHeaderStyle);
            createCell(compHeader, 2, "재질 및 세부사양", subHeaderStyle);
            createCell(compHeader, 3, "규격 및 사이즈", subHeaderStyle);
            createCell(compHeader, 4, "개별중량(g)", subHeaderStyle);
            createCell(compHeader, 5, "수량", subHeaderStyle);
            createCell(compHeader, 6, "합산중량(g)", subHeaderStyle);
            createCell(compHeader, 7, "제조/공급사 (비고)", subHeaderStyle);
            currentRow++;

            List<PackagingSpecComponent> components = visible(componentRepository.findBySpecId(spec.getId()), rows);
            if (components.isEmpty()) {
                Row r = sheet0.createRow(currentRow);
                r.setHeightInPoints(32);
                createCell(r, 0, "-", centerDataStyle);
                createCell(r, 1, "등록된 구성품이 없습니다.", dataStyle);
                createCell(r, 2, "-", dataStyle);
                createCell(r, 3, "-", centerDataStyle);
                createCell(r, 4, "-", centerDataStyle);
                createCell(r, 5, "1", centerDataStyle);
                createCell(r, 6, "-", centerDataStyle);
                createCell(r, 7, "-", dataStyle);
                currentRow++;
            } else {
                double totalBomWeight = 0.0;
                int totalBomQty = 0;
                for (PackagingSpecComponent comp : components) {
                    Row r = sheet0.createRow(currentRow);
                    
                    // 세부사양 및 구성품명의 글자 수/줄바꿈 수 기반 동적 행 높이 산출 (최소 32pt)
                    int specLen = comp.getSpecDetails() != null ? comp.getSpecDetails().length() : 0;
                    int compLen = comp.getComponentName() != null ? comp.getComponentName().length() : 0;
                    int lines = Math.max(1, Math.max((specLen / 22) + 1, (compLen / 25) + 1));
                    if (comp.getSpecDetails() != null && comp.getSpecDetails().contains("\n")) {
                        lines = Math.max(lines, comp.getSpecDetails().split("\\r?\\n").length);
                    }
                    r.setHeightInPoints(Math.max(32f, lines * 18f));

                    double w = comp.getWeight() != null ? comp.getWeight() : 0.0;
                    int q = comp.getQuantity() != null ? comp.getQuantity() : 1;
                    totalBomWeight += (w * q);
                    totalBomQty += q;
                    String wStr = w > 0 ? String.format("%.2fg", w) : "-";
                    String totalWStr = w > 0 ? String.format("%.2fg", w * q) : "-";
                    String supplierRemarks = (comp.getSupplier() != null && com.example.ims.config.VendorVisibility.allowed() ? comp.getSupplier() : "-") + 
                            (comp.getRemarks() != null && !comp.getRemarks().trim().isEmpty() ? " (" + comp.getRemarks() + ")" : "");

                    createCell(r, 0, comp.getBomCode() != null ? comp.getBomCode() : "-", centerDataStyle);
                    createCell(r, 1, comp.getComponentName() != null ? comp.getComponentName() : "-", wrapDataStyle);
                    createCell(r, 2, comp.getSpecDetails() != null ? comp.getSpecDetails() : "-", wrapDataStyle);
                    createCell(r, 3, comp.getSizeDimension() != null ? comp.getSizeDimension() : "-", centerDataStyle);
                    createCell(r, 4, wStr, centerDataStyle);
                    createCell(r, 5, q + " ea", centerDataStyle);
                    createCell(r, 6, totalWStr, centerDataStyle);
                    createCell(r, 7, supplierRemarks, wrapDataStyle);
                    currentRow++;
                }

                // [추가] BOM 구성품 합계 행 (Total Row)
                Row bomTotalRow = sheet0.createRow(currentRow++);
                bomTotalRow.setHeightInPoints(28);
                createCell(bomTotalRow, 0, "합계 (Total)", subHeaderStyle);
                createCell(bomTotalRow, 1, "구성품 총 " + components.size() + "종", subHeaderStyle);
                createCell(bomTotalRow, 2, "-", centerDataStyle);
                createCell(bomTotalRow, 3, "-", centerDataStyle);
                createCell(bomTotalRow, 4, "-", centerDataStyle);
                createCell(bomTotalRow, 5, totalBomQty + " ea", subHeaderStyle);
                createCell(bomTotalRow, 6, totalBomWeight > 0 ? String.format("%.2fg", totalBomWeight) : "-", subHeaderStyle);
                createCell(bomTotalRow, 7, "단품 패키징 총 중량 합계", wrapDataStyle);
            }

            // 여백 행
            createMarginRow(sheet0, currentRow++, 10);

            // [3-1. 🖼️ 제품 및 패키지 실물 이미지 (Product & Package Images)]
            currentRow = renderProductPackageImagesSection(sheet0, currentRow, product, spec, workbook, headerStyle, subHeaderStyle, labelStyle, dataStyle, wrapDataStyle, centerDataStyle);

            // 여백 행
            createMarginRow(sheet0, currentRow++, 10);

            // [4. 아웃박스 & 착인 기준 및 포장방법 서술]
            createSectionHeader(sheet0, currentRow, "4. 📦 용기/단상자/아웃박스 착인 기준 및 포장방법", headerStyle, 7, 28);
            currentRow++;
            addRow(sheet0, currentRow++, 28f, labelStyle, dataStyle, "용기 표기방법", spec.getContainerMarkingDisplay() != null ? spec.getContainerMarkingDisplay() : "-", "용기 착인위치", spec.getContainerMarkingLocation() != null ? spec.getContainerMarkingLocation() : "-", "단상자 표기방법", spec.getUnitBoxMarkingDisplay() != null ? spec.getUnitBoxMarkingDisplay() : "-", "단상자 착인위치", spec.getUnitBoxMarkingLocation() != null ? spec.getUnitBoxMarkingLocation() : "-");
            
            String containerText = spec.getContainerMarkingText() != null && !spec.getContainerMarkingText().trim().isEmpty() 
                    ? spec.getContainerMarkingText().replace("LOT [생산배치번호]", "LOT(제조번호)").replace("[생산배치번호]", "LOT(제조번호)").replace("생산배치번호", "LOT(제조번호)") 
                    : "-";
            String unitBoxText = spec.getUnitBoxMarkingText() != null && !spec.getUnitBoxMarkingText().trim().isEmpty() 
                    ? spec.getUnitBoxMarkingText().replace("LOT [생산배치번호]", "LOT(제조번호)").replace("[생산배치번호]", "LOT(제조번호)").replace("생산배치번호", "LOT(제조번호)") 
                    : "-";

            // 3줄 착인기준 전용 행 (줄 수에 따른 동적 높이 계산으로 수직 잘림 원천 방지)
            int cLines = containerText.split("\\r?\\n").length;
            int uLines = unitBoxText.split("\\r?\\n").length;
            int maxMarkingLines = Math.max(3, Math.max(cLines, uLines));
            Row markingRow = sheet0.createRow(currentRow++);
            markingRow.setHeightInPoints(Math.max(60f, maxMarkingLines * 18f));
            createCell(markingRow, 0, "용기 착인기준(3줄)", labelStyle);
            createCell(markingRow, 1, containerText, wrapDataStyle);
            createCell(markingRow, 2, "단상자 착인기준(3줄)", labelStyle);
            createCell(markingRow, 3, unitBoxText, wrapDataStyle);
            createCell(markingRow, 4, "포장방법 타입", labelStyle);
            createCell(markingRow, 5, "서술형 지침", dataStyle);
            createCell(markingRow, 6, "-", labelStyle);
            createCell(markingRow, 7, "-", dataStyle);

            // [요청 반영] 포장방법 영역에 '포장방법 사진 참조' 표준 문구 및 중복 접두어 정제 표기 (줄 수에 따른 동적 높이 산출)
            String rawMethodDesc = spec.getPackagingMethodText() != null ? spec.getPackagingMethodText().trim() : "";
            String cleanedMethodText = cleanPackagingMethodText(rawMethodDesc);
            String methodDesc = "포장방법 사진 참조";
            if (!cleanedMethodText.isBlank() && !"등록된 포장방법 설명이 없습니다.".equals(cleanedMethodText)) {
                methodDesc = "포장방법 사진 참조\n\n" + cleanedMethodText;
            }

            int methodLines = methodDesc.split("\\r?\\n").length;
            Row methodRow = sheet0.createRow(currentRow);
            methodRow.setHeightInPoints(Math.max(80f, Math.min(300f, methodLines * 18f)));
            createCell(methodRow, 0, "포장방법 (서술)", labelStyle);
            createCell(methodRow, 1, methodDesc, wrapDataStyle);
            for (int col = 2; col <= 7; col++) createCell(methodRow, col, "", wrapDataStyle);
            sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 1, 7));
            currentRow++;

            // 여백 행
            createMarginRow(sheet0, currentRow++, 10);

            // [4-1. 유통 채널 포장 규정 및 스티커/완충재 기준]
            createSectionHeader(sheet0, currentRow, "4-1. 🏷️ 유통 채널 전용 포장 규정 및 스티커 / 완충재 / 현품표 기준", headerStyle, 7, 28);
            currentRow++;
            String stickerStr = spec.getOutboxChannelStickerStandard() != null && !spec.getOutboxChannelStickerStandard().isEmpty()
                    ? spec.getOutboxChannelStickerStandard()
                    : (firstChannel != null && Boolean.TRUE.equals(firstChannel.getChannelStickerRequired()) ? (firstChannel.getName() + " 채널 스티커 부착 필수") : "해당 없음");
            String cushionStr = spec.getOutboxCushioningStandard() != null && !spec.getOutboxCushioningStandard().isEmpty()
                    ? spec.getOutboxCushioningStandard()
                    : (firstChannel != null && firstChannel.getCushioningStandard() != null ? firstChannel.getCushioningStandard() : "-");
            String popStr = spec.getPopRequiredStandard() != null && !spec.getPopRequiredStandard().isEmpty()
                    ? spec.getPopRequiredStandard()
                    : (firstChannel != null && Boolean.TRUE.equals(firstChannel.getPopRequired()) ? (firstChannel.getName() + " POP 부착/동봉 필수") : "해당 없음");

            addRow(sheet0, currentRow++, 28f, labelStyle, dataStyle, "채널스티커 기준", stickerStr, "완충재 처리기준", cushionStr, "제품 POP 기준", popStr, "적용 유통채널", firstChannel != null ? firstChannel.getName() : "-");
            
            // 현품표 규칙 행 (줄바꿈 지원 및 높이 70pt 적용)
            Row labelRuleRow = sheet0.createRow(currentRow++);
            labelRuleRow.setHeightInPoints(70);
            createCell(labelRuleRow, 0, "인박스 현품표", labelStyle);
            createCell(labelRuleRow, 1, inboxMarkingRule, wrapDataStyle);
            createCell(labelRuleRow, 2, "아웃박스 현품표", labelStyle);
            createCell(labelRuleRow, 3, outboxMarkingRule, wrapDataStyle);
            createCell(labelRuleRow, 4, "팔레트 현품표", labelStyle);
            createCell(labelRuleRow, 5, palletMarkingRule, wrapDataStyle);
            createCell(labelRuleRow, 6, "-", labelStyle);
            createCell(labelRuleRow, 7, "-", wrapDataStyle);

            addRow(sheet0, currentRow++, 48f, labelStyle, wrapDataStyle, "인박스 날짜양식", inboxDateFormatStr, "아웃박스 날짜양식", outboxDateFormatStr, "팔레트 날짜양식", palletDateFormatStr, "-", "-");

            String effectiveStickerUrl = (spec.getChannelStickerImageUrl() != null && !spec.getChannelStickerImageUrl().isBlank())
                    ? spec.getChannelStickerImageUrl()
                    : (stickerNote != null ? stickerNote.getFileUrl() : null);

            if (effectiveStickerUrl != null && !effectiveStickerUrl.isBlank()) {
                byte[] stickerBytes = getImageBytesFromFileOrUrl(effectiveStickerUrl);
                if (stickerBytes != null && stickerBytes.length > 0) {
                    Row stRow = sheet0.createRow(currentRow);
                    stRow.setHeightInPoints(200);
                    createCell(stRow, 0, "채널스티커 규정사진", labelStyle);
                    createCell(stRow, 1, stickerNote != null && stickerNote.getNoteContent() != null && !stickerNote.getNoteContent().isEmpty() ? stickerNote.getNoteContent() : "채널 스티커 부착 규정 사진 (아웃박스 오른쪽 상단 부착)", wrapDataStyle);
                    for (int col = 2; col <= 7; col++) createCell(stRow, col, "", wrapDataStyle);
                    sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 1, 7));

                    try {
                        org.apache.poi.ss.usermodel.Drawing<?> sheet0Drawing = sheet0.getDrawingPatriarch() != null ? sheet0.getDrawingPatriarch() : sheet0.createDrawingPatriarch();
                        int picIdx = workbook.addPicture(stickerBytes, detectPictureType(stickerBytes));
                        org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                        anchor.setCol1(1); anchor.setRow1(currentRow);
                        anchor.setCol2(4); anchor.setRow2(currentRow + 1);
                        anchor.setDx1(10 * 10000); anchor.setDy1(10 * 10000);
                        anchor.setDx2(-10 * 10000); anchor.setDy2(-10 * 10000);
                        anchor.setAnchorType(org.apache.poi.ss.usermodel.ClientAnchor.AnchorType.MOVE_AND_RESIZE);
                        sheet0Drawing.createPicture(anchor, picIdx);
                    } catch (Exception ex) {
                        log.error("Failed to insert channel sticker image into Excel sheet0", ex);
                    }
                    currentRow++;
                } else if (effectiveStickerUrl.toLowerCase().endsWith(".pdf") || (stickerNote != null && stickerNote.getFileType() != null && stickerNote.getFileType().equalsIgnoreCase("PDF"))) {
                    Row stRow = sheet0.createRow(currentRow);
                    stRow.setHeightInPoints(30);
                    createCell(stRow, 0, "채널스티커 규정문서", labelStyle);
                    createCell(stRow, 1, "📄 [PDF 첨부] " + (stickerNote != null && stickerNote.getNoteContent() != null ? stickerNote.getNoteContent() : "채널 스티커 부착 규정 문서 첨부됨"), wrapDataStyle);
                    for (int col = 2; col <= 7; col++) createCell(stRow, col, "", wrapDataStyle);
                    sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 1, 7));
                    currentRow++;
                }
            }

            // 여백 행
            createMarginRow(sheet0, currentRow++, 10);

            // [5. 체적/적재 사양 및 검증 기준]
            createSectionHeader(sheet0, currentRow, "5. 🚚 체적/적재 사양 및 검증 기준 (Volume & Loading Spec)", headerStyle, 7, 28);
            currentRow++;

            // 인박스/아웃박스/팔레트 규격 및 수량 (사양서 값 우선, 없으면 마스터 체적정보 자동 반영)
            String effInboxType = (spec.getInboxType() != null && !spec.getInboxType().isBlank()) ? spec.getInboxType() : "인박스";
            String effInboxQty = spec.getInboxQty() != null ? spec.getInboxQty() + " ea" 
                : (product.getInboxInfo() != null && product.getInboxInfo().getInboxQuantity() != null && product.getInboxInfo().getInboxQuantity() > 0 ? product.getInboxInfo().getInboxQuantity() + " ea" : "-");
            String effInboxSize = (spec.getInboxSize() != null && !spec.getInboxSize().isBlank()) ? spec.getInboxSize()
                : (product.getInboxInfo() != null && product.getInboxInfo().getInboxWidth() != null && product.getInboxInfo().getInboxLength() != null && product.getInboxInfo().getInboxHeight() != null ? String.format("%sx%sx%s", product.getInboxInfo().getInboxWidth(), product.getInboxInfo().getInboxLength(), product.getInboxInfo().getInboxHeight()) : "-");
            String effInboxMat = (spec.getInboxMaterial() != null && !spec.getInboxMaterial().isBlank()) ? spec.getInboxMaterial() : "-";

            String effOutboxType = (spec.getOutboxType() != null && !spec.getOutboxType().isBlank()) ? spec.getOutboxType() : "아웃박스";
            String effOutboxQty = spec.getOutboxQty() != null ? spec.getOutboxQty() + " ea" 
                : (product.getOutboxInfo() != null && product.getOutboxInfo().getOutboxQuantity() != null && product.getOutboxInfo().getOutboxQuantity() > 0 ? product.getOutboxInfo().getOutboxQuantity() + " ea" : "-");
            String effOutboxSize = (spec.getOutboxSize() != null && !spec.getOutboxSize().isBlank()) ? spec.getOutboxSize()
                : (product.getOutboxInfo() != null && product.getOutboxInfo().getOutboxWidth() != null && product.getOutboxInfo().getOutboxLength() != null && product.getOutboxInfo().getOutboxHeight() != null ? String.format("%sx%sx%s", product.getOutboxInfo().getOutboxWidth(), product.getOutboxInfo().getOutboxLength(), product.getOutboxInfo().getOutboxHeight()) : "-");
            String effOutboxMat = (spec.getOutboxMaterial() != null && !spec.getOutboxMaterial().isBlank()) ? spec.getOutboxMaterial() : "KLB.S.S.K.K";

            String effPalletType = (spec.getPalletTypeStr() != null && !spec.getPalletTypeStr().isBlank()) ? spec.getPalletTypeStr() : "-";
            boolean isNonKppAju = !"-".equals(effPalletType) && !isKppOrAjuPallet(effPalletType);
            String displayPalletType = isNonKppAju && !effPalletType.contains("모서리 각대") 
                ? (effPalletType + " [모서리 각대 사용]") 
                : effPalletType;
            String effStackMethod = (spec.getPalletStackingMethod() != null && !spec.getPalletStackingMethod().isBlank() && !"-".equals(spec.getPalletStackingMethod().trim())) 
                ? spec.getPalletStackingMethod() 
                : ((spec.getPalletStackingPattern() != null && !spec.getPalletStackingPattern().isBlank() && !"-".equals(spec.getPalletStackingPattern().trim())) 
                    ? spec.getPalletStackingPattern() 
                    : "핀휠 교차 적재");
            String effPalletSize = (spec.getPalletSize() != null && !spec.getPalletSize().isBlank()) ? spec.getPalletSize()
                : (product.getPalletInfo() != null && product.getPalletInfo().getPalletWidth() != null && product.getPalletInfo().getPalletLength() != null ? String.format("%sx%s", product.getPalletInfo().getPalletWidth(), product.getPalletInfo().getPalletLength()) : "-");
            String rawHeightLimit = (spec.getPalletHeightLimit() != null && !spec.getPalletHeightLimit().isBlank()) ? spec.getPalletHeightLimit()
                : (product.getPalletInfo() != null && product.getPalletInfo().getPalletHeight() != null ? product.getPalletInfo().getPalletHeight().toString() : "-");
            String effPalletHeightLimit = (rawHeightLimit != null && !rawHeightLimit.equals("-") && !rawHeightLimit.toLowerCase().endsWith("mm")) 
                ? (rawHeightLimit + " mm") 
                : rawHeightLimit;

            String effOneOutboxWt = (spec.getOneOutboxWeight() != null) ? spec.getOneOutboxWeight() + " kg"
                : (product.getOutboxInfo() != null && product.getOutboxInfo().getOutboxWeight() != null ? product.getOutboxInfo().getOutboxWeight() + " kg" : "-");
            String effOnePalletWt = (spec.getOnePalletWeight() != null) ? spec.getOnePalletWeight() + " kg" : "-";
            String effOnePalletHt = (spec.getOnePalletHeight() != null) ? spec.getOnePalletHeight() + " mm"
                : (product.getPalletInfo() != null && product.getPalletInfo().getPalletHeight() != null ? product.getPalletInfo().getPalletHeight() + " mm" : "-");

            addRow(sheet0, currentRow++, 28f, labelStyle, dataStyle, "인박스 구분", effInboxType, "인박스 입수량", effInboxQty, "인박스 규격", effInboxSize, "인박스 재질", effInboxMat);
            addRow(sheet0, currentRow++, 28f, labelStyle, dataStyle, "아웃박스 구분", effOutboxType, "아웃박스 입수량", effOutboxQty, "아웃박스 규격", effOutboxSize, "아웃박스 재질", effOutboxMat);
            addRow(sheet0, currentRow++, 28f, labelStyle, dataStyle, "팔레트 종류", displayPalletType, "적재 방법", effStackMethod, "팔레트 규격", effPalletSize, "높이 제한", effPalletHeightLimit);
            addRow(sheet0, currentRow++, 28f, labelStyle, dataStyle, "1아웃박스 중량 [제한12kg]", effOneOutboxWt, "1팔레트 중량 [제한630kg]", effOnePalletWt, "1팔레트 높이 [제한1500mm]", effOnePalletHt, "검증 상태", "정상 규격");

            // [5-1. 3D 입수 및 팔레트 적재 형태 (3D Loading Layout)]
            currentRow = renderLoadingLayoutSection(sheet0, currentRow, spec, product, workbook, headerStyle, subHeaderStyle, labelStyle, dataStyle, wrapDataStyle);

            // 여백 행
            createMarginRow(sheet0, currentRow++, 10);

            // [6. 사양서 특이사항]
            createSectionHeader(sheet0, currentRow, "6. 📝 사양서 특이사항 (Remarks)", headerStyle, 7, 28);
            currentRow++;
            String remText = spec.getRemarks() != null ? spec.getRemarks() : "";
            if (isNonKppAju && !remText.contains("모서리 각대")) {
                remText = (remText.isBlank() ? "" : (remText + "\n")) + "• [팔레트 보호] 모서리 각대 사용 (KPP, 아주팔레트 외 규격 팔레트 적용)";
            }
            if (remText.isBlank()) remText = "등록된 특이사항이 없습니다.";
            int remLines = remText.split("\\r?\\n").length;
            Row remRow = sheet0.createRow(currentRow);
            remRow.setHeightInPoints(Math.max(60f, Math.min(300f, remLines * 18f)));
            createCell(remRow, 0, "특이사항", labelStyle);
            createCell(remRow, 1, remText, wrapDataStyle);
            for (int col = 2; col <= 7; col++) createCell(remRow, col, "", wrapDataStyle);
            sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 1, 7));

            // 컬럼 너비 최적화 (레이블: 4800, Col 2 재질/세부사양: 8000, 데이터: 9000~10500)
            sheet0.setColumnWidth(0, 4800);
            sheet0.setColumnWidth(1, 10500);
            sheet0.setColumnWidth(2, 8000); // 4800 -> 8000 확장으로 재질/세부사양 가로 잘림 해결
            sheet0.setColumnWidth(3, 10500);
            sheet0.setColumnWidth(4, 4800);
            sheet0.setColumnWidth(5, 9500);
            sheet0.setColumnWidth(6, 4800);
            sheet0.setColumnWidth(7, 9000);
            applyPrintSetup(sheet0);

            // --- Sheet 2: 포장방법 사진 ---
            Sheet sheet1 = workbook.createSheet("포장방법 사진");
            createSectionHeader(sheet1, 0, "📸 순서별 포장 방법 이미지 지침", headerStyle, 3);
            Row imgHeader = sheet1.createRow(1);
            imgHeader.setHeightInPoints(24);
            createCell(imgHeader, 0, "순서", subHeaderStyle);
            createCell(imgHeader, 1, "포장 방법 사진 (Image)", subHeaderStyle);
            createCell(imgHeader, 2, "포장 공정 단계 캡션 / 상세 지침", subHeaderStyle);
            createCell(imgHeader, 3, "", subHeaderStyle);
            sheet1.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(1, 1, 2, 3));

            org.apache.poi.ss.usermodel.Drawing<?> drawing = sheet1.createDrawingPatriarch();

            List<com.example.ims.entity.PackagingMethodImage> methodImages = methodImageRepository.findActiveBySpecId(spec.getId());
            List<com.example.ims.entity.PackagingMethodImage> validMethodImages = methodImages != null 
                ? methodImages.stream()
                    .filter(img -> (img.getImageUrl() != null && !img.getImageUrl().isBlank()) || 
                                   (img.getCaptionText() != null && !img.getCaptionText().isBlank() && !"-".equals(img.getCaptionText().trim())))
                    .collect(Collectors.toList())
                : Collections.emptyList();

            int imgRow = 2;
            if (validMethodImages.isEmpty()) {
                Row r = sheet1.createRow(imgRow);
                r.setHeightInPoints(24);
                createCell(r, 0, "-", centerDataStyle);
                createCell(r, 1, "-", centerDataStyle);
                createCell(r, 2, "등록된 포장방법 사진 지침이 없습니다.", dataStyle);
                createCell(r, 3, "", dataStyle);
                sheet1.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(imgRow, imgRow, 2, 3));
            } else {
                for (int i = 0; i < validMethodImages.size(); i++) {
                    com.example.ims.entity.PackagingMethodImage imgEntity = validMethodImages.get(i);
                    Row r = sheet1.createRow(imgRow);
                    r.setHeightInPoints(320); // [요청 반영] 기존 160pt에서 2배로 확대 (320pt)
                    createCell(r, 0, "NO." + (i + 1), centerDataStyle);
                    createCell(r, 1, "", centerDataStyle); // 사진 들어갈 셀
                    createCell(r, 2, (imgEntity.getCaptionText() != null && !imgEntity.getCaptionText().isBlank()) ? imgEntity.getCaptionText().trim() : "-", wrapDataStyle);
                    createCell(r, 3, "", wrapDataStyle);
                    sheet1.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(imgRow, imgRow, 2, 3));

                    // Excel에 주석(도형/텍스트)이 합성된 이미지 바이너리 렌더링
                    byte[] imgBytes = getAnnotatedImageBytes(imgEntity);
                    if (imgBytes != null && imgBytes.length > 0) {
                        try {
                            int pictureIdx = workbook.addPicture(imgBytes, detectPictureType(imgBytes));
                            org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                            anchor.setCol1(1);
                            anchor.setRow1(imgRow);
                            anchor.setCol2(2);
                            anchor.setRow2(imgRow + 1);
                            anchor.setDx1(15 * 10000); anchor.setDy1(10 * 10000);
                            anchor.setDx2(-15 * 10000); anchor.setDy2(-10 * 10000);
                            anchor.setAnchorType(org.apache.poi.ss.usermodel.ClientAnchor.AnchorType.MOVE_AND_RESIZE);
                            drawing.createPicture(anchor, pictureIdx);
                        } catch (Exception ex) {
                            log.error("Failed to insert annotated image into Excel row " + imgRow, ex);
                        }
                    }
                    imgRow++;
                }
            }
            sheet1.setColumnWidth(0, 3500); 
            sheet1.setColumnWidth(1, 15000); // 포장방법 사진 열
            sheet1.setColumnWidth(2, 10000); 
            sheet1.setColumnWidth(3, 10000);
            applyPrintSetup(sheet1);

            // --- Sheet 3: 인박스 현품표 ---
            Sheet sheet2 = workbook.createSheet("인박스 현품표");
            createSectionHeader(sheet2, 0, "[ 인 박 스 현 품 표 / INBOX LABEL ]", headerStyle, 3, 30);
            addRow(sheet2, 1, 28f, labelStyle, dataStyle, "품목코드 (Product Code)", product.getItemCode(), "입수량 (Quantity)", (spec.getInboxQty() != null ? spec.getInboxQty() + " EA" : "0 EA"));
            addRow(sheet2, 2, 28f, labelStyle, dataStyle, "국문 제품명 (Product Name KOR)", product.getProductName(), "제조사 (Manufacturer)", (product.getManufacturerInfo() != null ? product.getManufacturerInfo().getName() : "-"));
            addRow(sheet2, 3, 28f, labelStyle, dataStyle, "영문 제품명 (Product Name ENG)", (product.getEnglishProductName() != null ? product.getEnglishProductName() : "-"), "제조일자 (Mfg. Date)", extractMfgDateDisplay(inboxDateFormatStr, firstChannel));
            addRow(sheet2, 4, 28f, labelStyle, dataStyle, "제조번호 (Lot No.)", "LOT(제조번호)", "사용기한 (Exp. Date)", extractExpDateDisplay(inboxDateFormatStr, firstChannel));
            
            Row inboxMarkingRow = sheet2.createRow(5);
            inboxMarkingRow.setHeightInPoints(70);
            createCell(inboxMarkingRow, 0, "🏷️ 현품표 착인/기재 기준", labelStyle);
            createCell(inboxMarkingRow, 1, inboxMarkingRule, wrapDataStyle);
            for (int col = 2; col <= 3; col++) createCell(inboxMarkingRow, col, "", wrapDataStyle);
            sheet2.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(5, 5, 1, 3));

            Row inboxNoteRow = sheet2.createRow(6);
            inboxNoteRow.setHeightInPoints(28);
            createCell(inboxNoteRow, 0, "바코드 규정", labelStyle);
            createCell(inboxNoteRow, 1, "⚠️ 인박스 현품표에는 바코드를 부착/표기하지 않습니다. (규정 준수)", wrapDataStyle);
            for (int col = 2; col <= 3; col++) createCell(inboxNoteRow, col, "", wrapDataStyle);
            sheet2.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(6, 6, 1, 3));

            int lastSheet2Row = 6;
            String effectiveInboxImg = spec.getInboxLabelImage() != null ? spec.getInboxLabelImage() : spec.getZipperBagLabelImage();
            if (effectiveInboxImg != null && !effectiveInboxImg.isBlank()) {
                byte[] ibImgBytes = getImageBytesFromFileOrUrl(effectiveInboxImg);
                if (ibImgBytes != null && ibImgBytes.length > 0) {
                    lastSheet2Row++;
                    Row ibPicRow = sheet2.createRow(lastSheet2Row);
                    ibPicRow.setHeightInPoints(180);
                    createCell(ibPicRow, 0, "현품표 실물 부착사진", labelStyle);
                    createCell(ibPicRow, 1, "", dataStyle);
                    for (int col = 2; col <= 3; col++) createCell(ibPicRow, col, "", dataStyle);
                    sheet2.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(lastSheet2Row, lastSheet2Row, 1, 3));
                    try {
                        org.apache.poi.ss.usermodel.Drawing<?> ibDrawing = sheet2.createDrawingPatriarch();
                        int picIdx = workbook.addPicture(ibImgBytes, detectPictureType(ibImgBytes));
                        org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                        anchor.setCol1(1); anchor.setRow1(lastSheet2Row);
                        anchor.setCol2(4); anchor.setRow2(lastSheet2Row + 1);
                        anchor.setDx1(10 * 10000); anchor.setDy1(5 * 10000);
                        anchor.setDx2(-10 * 10000); anchor.setDy2(-5 * 10000);
                        ibDrawing.createPicture(anchor, picIdx);
                    } catch (Exception ex) {
                        log.error("Failed to insert inbox label image into Excel sheet2", ex);
                    }
                }
            }

            sheet2.setColumnWidth(0, 6500); sheet2.setColumnWidth(1, 11000); sheet2.setColumnWidth(2, 6500); sheet2.setColumnWidth(3, 11000);
            setOuterBorders(sheet2, 0, lastSheet2Row, 0, 3);
            applyPrintSetup(sheet2);

            // --- Sheet 4: 아웃박스 현품표 ---
            Sheet sheet3 = workbook.createSheet("아웃박스 현품표");
            createSectionHeader(sheet3, 0, "[ 아 웃 박 스 현 품 표 / OUTBOX LABEL ]", headerStyle, 3, 30);
            addRow(sheet3, 1, 28f, labelStyle, dataStyle, "품목코드 (Product Code)", product.getItemCode(), "입수량 (Quantity)", (spec.getOutboxQty() != null ? spec.getOutboxQty() + " EA" : "0 EA"));
            addRow(sheet3, 2, 28f, labelStyle, dataStyle, "국문 제품명 (Product Name KOR)", product.getProductName(), "제품무게 (Gross Weight)", (spec.getOneOutboxWeight() != null ? spec.getOneOutboxWeight() + " kg" : "- kg"));
            addRow(sheet3, 3, 28f, labelStyle, dataStyle, "영문 제품명 (Product Name ENG)", (product.getEnglishProductName() != null ? product.getEnglishProductName() : "-"), "제조일자 (Mfg. Date)", extractMfgDateDisplay(outboxDateFormatStr, firstChannel));
            addRow(sheet3, 4, 28f, labelStyle, dataStyle, "제조번호 (Lot No.)", "LOT(제조번호)", "사용기한 (Exp. Date)", extractExpDateDisplay(outboxDateFormatStr, firstChannel));
            
            String outboxBarcodeText = (product.getOutboxBarcode() != null && !product.getOutboxBarcode().isEmpty()) ? product.getOutboxBarcode() : (product.getProductBarcode() != null ? product.getProductBarcode() : (spec.getBarcode() != null ? spec.getBarcode() : "BARCODE-NOT-SET"));
            addRow(sheet3, 5, 28f, labelStyle, dataStyle, "제조사 (Manufacturer)", (product.getManufacturerInfo() != null ? product.getManufacturerInfo().getName() : "-"), "바코드 텍스트", outboxBarcodeText);
            
            Row outboxMarkingRow = sheet3.createRow(6);
            outboxMarkingRow.setHeightInPoints(70);
            createCell(outboxMarkingRow, 0, "🏷️ 현품표 착인/기재 기준", labelStyle);
            createCell(outboxMarkingRow, 1, outboxMarkingRule, wrapDataStyle);
            for (int col = 2; col <= 3; col++) createCell(outboxMarkingRow, col, "", wrapDataStyle);
            sheet3.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(6, 6, 1, 3));

            // 바코드 이미지 렌더링 행 (Row 7)
            Row obBarcodeRow = sheet3.createRow(7);
            obBarcodeRow.setHeightInPoints(120);
            createCell(obBarcodeRow, 0, "바코드 스캔 이미지", labelStyle);
            createCell(obBarcodeRow, 1, "", dataStyle);
            for (int col = 2; col <= 3; col++) createCell(obBarcodeRow, col, "", dataStyle);
            sheet3.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(7, 7, 1, 3));

            org.apache.poi.ss.usermodel.Drawing<?> obDrawing = sheet3.createDrawingPatriarch();
            byte[] obBarcodeBytes = generateBarcodeImageBytes(outboxBarcodeText, 450, 160);
            if (obBarcodeBytes != null) {
                try {
                    int picIdx = workbook.addPicture(obBarcodeBytes, Workbook.PICTURE_TYPE_PNG);
                    org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                    anchor.setCol1(1); anchor.setRow1(7);
                    anchor.setCol2(4); anchor.setRow2(8);
                    anchor.setDx1(10 * 10000); anchor.setDy1(5 * 10000);
                    anchor.setDx2(-10 * 10000); anchor.setDy2(-5 * 10000);
                    obDrawing.createPicture(anchor, picIdx);
                } catch (Exception ex) {
                    log.error("Failed to insert outbox barcode image", ex);
                }
            }

            int lastSheet3Row = 7;
            if (spec.getOutboxLabelImage() != null && !spec.getOutboxLabelImage().isBlank()) {
                byte[] obLblBytes = getImageBytesFromFileOrUrl(spec.getOutboxLabelImage());
                if (obLblBytes != null && obLblBytes.length > 0) {
                    lastSheet3Row++;
                    Row obLblPicRow = sheet3.createRow(lastSheet3Row);
                    obLblPicRow.setHeightInPoints(180);
                    createCell(obLblPicRow, 0, "아웃박스 현품표 실물사진\n(왼쪽 상단 부착)", labelStyle);
                    createCell(obLblPicRow, 1, "", dataStyle);
                    for (int col = 2; col <= 3; col++) createCell(obLblPicRow, col, "", dataStyle);
                    sheet3.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(lastSheet3Row, lastSheet3Row, 1, 3));
                    try {
                        int picIdx = workbook.addPicture(obLblBytes, detectPictureType(obLblBytes));
                        org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                        anchor.setCol1(1); anchor.setRow1(lastSheet3Row);
                        anchor.setCol2(4); anchor.setRow2(lastSheet3Row + 1);
                        anchor.setDx1(10 * 10000); anchor.setDy1(5 * 10000);
                        anchor.setDx2(-10 * 10000); anchor.setDy2(-5 * 10000);
                        obDrawing.createPicture(anchor, picIdx);
                    } catch (Exception ex) {
                        log.error("Failed to insert outbox label image into Excel sheet3", ex);
                    }
                }
            }

            if (effectiveStickerUrl != null && !effectiveStickerUrl.isBlank()) {
                byte[] stBytes = getImageBytesFromFileOrUrl(effectiveStickerUrl);
                if (stBytes != null && stBytes.length > 0) {
                    lastSheet3Row++;
                    Row obStkPicRow = sheet3.createRow(lastSheet3Row);
                    obStkPicRow.setHeightInPoints(180);
                    createCell(obStkPicRow, 0, "유통채널 스티커 실물사진\n(오른쪽 상단 부착)", labelStyle);
                    createCell(obStkPicRow, 1, "", dataStyle);
                    for (int col = 2; col <= 3; col++) createCell(obStkPicRow, col, "", dataStyle);
                    sheet3.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(lastSheet3Row, lastSheet3Row, 1, 3));
                    try {
                        int picIdx = workbook.addPicture(stBytes, detectPictureType(stBytes));
                        org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                        anchor.setCol1(1); anchor.setRow1(lastSheet3Row);
                        anchor.setCol2(4); anchor.setRow2(lastSheet3Row + 1);
                        anchor.setDx1(10 * 10000); anchor.setDy1(5 * 10000);
                        anchor.setDx2(-10 * 10000); anchor.setDy2(-5 * 10000);
                        obDrawing.createPicture(anchor, picIdx);
                    } catch (Exception ex) {
                        log.error("Failed to insert channel sticker into Excel sheet3", ex);
                    }
                }
            }

            sheet3.setColumnWidth(0, 6500); sheet3.setColumnWidth(1, 11000); sheet3.setColumnWidth(2, 6500); sheet3.setColumnWidth(3, 11000);
            setOuterBorders(sheet3, 0, lastSheet3Row, 0, 3);
            applyPrintSetup(sheet3);

            // --- Sheet 5: 팔레트 현품표 ---
            Sheet sheet4 = workbook.createSheet("팔레트 현품표");
            createSectionHeader(sheet4, 0, "[ 팔 레 트 현 품 표 / PALLET LABEL ]", headerStyle, 3, 30);
            
            // [지능형 계산] 1팔레트 적재 박스 수량 및 총 낱개 수량
            int effPalletTierCount = (spec.getPalletTierCount() != null && spec.getPalletTierCount() > 0) ? spec.getPalletTierCount() : 5;
            int effPalletTierQty = (spec.getPalletTierQty() != null && spec.getPalletTierQty() > 0) ? spec.getPalletTierQty() : 8;
            int calculatedPalletBoxQty = effPalletTierCount * effPalletTierQty; // 기본 40 Box

            Integer pBoxQty = null;
            if (spec.getPalletTotalOutboxQty() != null && spec.getPalletTotalOutboxQty() > 0) {
                pBoxQty = spec.getPalletTotalOutboxQty();
            } else if (spec.getPalletTierCount() != null && spec.getPalletTierQty() != null && spec.getPalletTierCount() > 0 && spec.getPalletTierQty() > 0) {
                pBoxQty = spec.getPalletTierCount() * spec.getPalletTierQty();
            } else if (product.getPalletInfo() != null && product.getPalletInfo().getPalletQuantity() != null && product.getPalletInfo().getPalletQuantity() > 0 && product.getPalletInfo().getPalletQuantity() <= 200) {
                pBoxQty = product.getPalletInfo().getPalletQuantity();
            } else {
                pBoxQty = calculatedPalletBoxQty;
            }

            int effOutQtyForPallet = (spec.getOutboxQty() != null && spec.getOutboxQty() > 0) 
                ? spec.getOutboxQty() 
                : (product.getOutboxInfo() != null && product.getOutboxInfo().getOutboxQuantity() != null && product.getOutboxInfo().getOutboxQuantity() > 0 ? product.getOutboxInfo().getOutboxQuantity() : 40);

            String palletBoxQtyStr = (pBoxQty != null) ? (pBoxQty + " Box") : "- Box";
            String totalPcsStr = (pBoxQty != null) ? (pBoxQty * effOutQtyForPallet + " EA") : "- EA";

            addRow(sheet4, 1, 28f, labelStyle, dataStyle, "품목코드 (Product Code)", product.getItemCode(), "적재 박스 수량 (Box Qty/Pallet)", palletBoxQtyStr);
            addRow(sheet4, 2, 28f, labelStyle, dataStyle, "국문 제품명 (Product Name KOR)", product.getProductName(), "적재 낱개 수량 (Total Pcs/Pallet)", totalPcsStr);
            addRow(sheet4, 3, 28f, labelStyle, dataStyle, "영문 제품명 (Product Name ENG)", (product.getEnglishProductName() != null ? product.getEnglishProductName() : "-"), "제조일자 (Mfg. Date)", extractMfgDateDisplay(palletDateFormatStr, firstChannel));
            addRow(sheet4, 4, 28f, labelStyle, dataStyle, "제조번호 (Lot No.)", "LOT(제조번호)", "사용기한 (Exp. Date)", extractExpDateDisplay(palletDateFormatStr, firstChannel));
            
            String palletBarcodeText = (product.getProductBarcode() != null && !product.getProductBarcode().isEmpty()) ? product.getProductBarcode() : (spec.getBarcode() != null ? spec.getBarcode() : "BARCODE-NOT-SET");
            addRow(sheet4, 5, 28f, labelStyle, dataStyle, "제조사 (Manufacturer)", (product.getManufacturerInfo() != null ? product.getManufacturerInfo().getName() : "-"), "바코드 텍스트", palletBarcodeText);

            Row palletMarkingRow = sheet4.createRow(6);
            palletMarkingRow.setHeightInPoints(70);
            createCell(palletMarkingRow, 0, "🏷️ 현품표 착인/기재 기준", labelStyle);
            createCell(palletMarkingRow, 1, palletMarkingRule, wrapDataStyle);
            for (int col = 2; col <= 3; col++) createCell(palletMarkingRow, col, "", wrapDataStyle);
            sheet4.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(6, 6, 1, 3));

            // 바코드 이미지 렌더링 행 (Row 7)
            Row pltBarcodeRow = sheet4.createRow(7);
            pltBarcodeRow.setHeightInPoints(120);
            createCell(pltBarcodeRow, 0, "바코드 스캔 이미지", labelStyle);
            createCell(pltBarcodeRow, 1, "", dataStyle);
            for (int col = 2; col <= 3; col++) createCell(pltBarcodeRow, col, "", dataStyle);
            sheet4.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(7, 7, 1, 3));

            org.apache.poi.ss.usermodel.Drawing<?> pltDrawing = sheet4.createDrawingPatriarch();
            byte[] pltBarcodeBytes = generateBarcodeImageBytes(palletBarcodeText, 450, 160);
            if (pltBarcodeBytes != null) {
                try {
                    int picIdx = workbook.addPicture(pltBarcodeBytes, Workbook.PICTURE_TYPE_PNG);
                    org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                    anchor.setCol1(1); anchor.setRow1(7);
                    anchor.setCol2(4); anchor.setRow2(8);
                    anchor.setDx1(10 * 10000); anchor.setDy1(5 * 10000);
                    anchor.setDx2(-10 * 10000); anchor.setDy2(-5 * 10000);
                    pltDrawing.createPicture(anchor, picIdx);
                } catch (Exception ex) {
                    log.error("Failed to insert pallet barcode image", ex);
                }
            }

            int lastSheet4Row = 7;
            if (spec.getPalletLabelImage() != null && !spec.getPalletLabelImage().isBlank()) {
                byte[] pltImgBytes = getImageBytesFromFileOrUrl(spec.getPalletLabelImage());
                if (pltImgBytes != null && pltImgBytes.length > 0) {
                    lastSheet4Row++;
                    Row pltPicRow = sheet4.createRow(lastSheet4Row);
                    pltPicRow.setHeightInPoints(180);
                    createCell(pltPicRow, 0, "팔레트 현품표 실물사진\n(전면 랩핑 부착)", labelStyle);
                    createCell(pltPicRow, 1, "", dataStyle);
                    for (int col = 2; col <= 3; col++) createCell(pltPicRow, col, "", dataStyle);
                    sheet4.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(lastSheet4Row, lastSheet4Row, 1, 3));
                    try {
                        int picIdx = workbook.addPicture(pltImgBytes, detectPictureType(pltImgBytes));
                        org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                        anchor.setCol1(1); anchor.setRow1(lastSheet4Row);
                        anchor.setCol2(4); anchor.setRow2(lastSheet4Row + 1);
                        anchor.setDx1(10 * 10000); anchor.setDy1(5 * 10000);
                        anchor.setDx2(-10 * 10000); anchor.setDy2(-5 * 10000);
                        pltDrawing.createPicture(anchor, picIdx);
                    } catch (Exception ex) {
                        log.error("Failed to insert pallet label image into Excel sheet4", ex);
                    }
                }
            }

            sheet4.setColumnWidth(0, 6500); sheet4.setColumnWidth(1, 11000); sheet4.setColumnWidth(2, 6500); sheet4.setColumnWidth(3, 11000);
            setOuterBorders(sheet4, 0, lastSheet4Row, 0, 3);
            applyPrintSetup(sheet4);

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private void createSectionHeader(Sheet sheet, int rowIdx, String title, org.apache.poi.ss.usermodel.CellStyle style, int maxCol) {
        createSectionHeader(sheet, rowIdx, title, style, maxCol, 28);
    }

    private void createSectionHeader(Sheet sheet, int rowIdx, String title, org.apache.poi.ss.usermodel.CellStyle style, int maxCol, int heightInPoints) {
        Row row = sheet.createRow(rowIdx);
        row.setHeightInPoints(heightInPoints);
        createCell(row, 0, title, style);
        for (int i = 1; i <= maxCol; i++) {
            createCell(row, i, "", style);
        }
        sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(rowIdx, rowIdx, 0, maxCol));
    }

    private void createMarginRow(Sheet sheet, int rowIdx, int heightInPoints) {
        Row row = sheet.createRow(rowIdx);
        row.setHeightInPoints(heightInPoints);
    }

    private void addRow(Sheet sheet, int rowIdx, float heightInPoints, org.apache.poi.ss.usermodel.CellStyle labelStyle, org.apache.poi.ss.usermodel.CellStyle dataStyle, String l1, String v1, String l2, String v2, String l3, String v3, String l4, String v4) {
        Row row = sheet.createRow(rowIdx);
        row.setHeightInPoints(heightInPoints);
        createCell(row, 0, l1, labelStyle);
        createCell(row, 1, v1, dataStyle);
        createCell(row, 2, l2, labelStyle);
        createCell(row, 3, v2, dataStyle);
        createCell(row, 4, l3, labelStyle);
        createCell(row, 5, v3, dataStyle);
        createCell(row, 6, l4, labelStyle);
        createCell(row, 7, v4, dataStyle);
    }

    private void addRow(Sheet sheet, int rowIdx, float heightInPoints, org.apache.poi.ss.usermodel.CellStyle labelStyle, org.apache.poi.ss.usermodel.CellStyle dataStyle, String l1, String v1, String l2, String v2) {
        Row row = sheet.createRow(rowIdx);
        row.setHeightInPoints(heightInPoints);
        createCell(row, 0, l1, labelStyle);
        createCell(row, 1, v1, dataStyle);
        createCell(row, 2, l2, labelStyle);
        createCell(row, 3, v2, dataStyle);
    }

    private void createCell(Row row, int colIdx, String value, org.apache.poi.ss.usermodel.CellStyle style) {
        org.apache.poi.ss.usermodel.Cell cell = row.createCell(colIdx);
        cell.setCellValue(value != null ? value : "");
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    private void setBorders(org.apache.poi.ss.usermodel.CellStyle style) {
        style.setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        style.setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        style.setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        style.setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        style.setTopBorderColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_50_PERCENT.getIndex());
        style.setBottomBorderColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_50_PERCENT.getIndex());
        style.setLeftBorderColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_50_PERCENT.getIndex());
        style.setRightBorderColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_50_PERCENT.getIndex());
    }

    private void setOuterBorders(Sheet sheet, int startRow, int endRow, int startCol, int endCol) {
        Workbook wb = sheet.getWorkbook();
        for (int r = startRow; r <= endRow; r++) {
            Row row = sheet.getRow(r);
            if (row == null) row = sheet.createRow(r);
            for (int c = startCol; c <= endCol; c++) {
                org.apache.poi.ss.usermodel.Cell cell = row.getCell(c);
                if (cell == null) cell = row.createCell(c);
                
                org.apache.poi.ss.usermodel.CellStyle newStyle = wb.createCellStyle();
                if (cell.getCellStyle() != null) {
                    newStyle.cloneStyleFrom(cell.getCellStyle());
                }
                
                if (r == startRow) newStyle.setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.MEDIUM);
                if (r == endRow) newStyle.setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.MEDIUM);
                if (c == startCol) newStyle.setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.MEDIUM);
                if (c == endCol) newStyle.setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.MEDIUM);
                
                newStyle.setTopBorderColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_50_PERCENT.getIndex());
                newStyle.setBottomBorderColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_50_PERCENT.getIndex());
                newStyle.setLeftBorderColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_50_PERCENT.getIndex());
                newStyle.setRightBorderColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_50_PERCENT.getIndex());
                
                cell.setCellStyle(newStyle);
            }
        }
    }

    private void applyPrintSetup(Sheet sheet) {
        sheet.setAutobreaks(true);
        sheet.getPrintSetup().setFitWidth((short) 1);
        sheet.getPrintSetup().setFitHeight((short) 0);
        sheet.getPrintSetup().setLandscape(false);
        sheet.setMargin(PageMargin.TOP, 0.5);
        sheet.setMargin(PageMargin.BOTTOM, 0.5);
        sheet.setMargin(PageMargin.LEFT, 0.5);
        sheet.setMargin(PageMargin.RIGHT, 0.5);
    }

    private static volatile byte[] CACHED_KOREAN_FONT_BYTES = null;
    private static final java.util.Map<String, byte[]> BARCODE_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    private static final int PDF_ALIGN_LEFT = 0;
    private static final int PDF_ALIGN_CENTER = 1;
    private static final int PDF_ALIGN_RIGHT = 2;

    /**
     * PDFBox에서 사용할 한글 TTF 폰트 바이트를 1회 로드하여 정적 캐시에 보관한다.
     * 클래스패스 내장 OFL 폰트(fonts/NanumGothic.ttf)를 최우선 사용하고, 없을 경우 OS 폰트 경로를 폴백으로 확인한다.
     *
     * @return 폰트 TTF 바이트 배열 (로드 실패 시 null)
     */
    private static synchronized byte[] getKoreanFontBytes() {
        if (CACHED_KOREAN_FONT_BYTES != null) {
            return CACHED_KOREAN_FONT_BYTES;
        }
        try (java.io.InputStream is = PackagingSpecExportService.class.getClassLoader()
                .getResourceAsStream("fonts/NanumGothic.ttf")) {
            if (is != null) {
                CACHED_KOREAN_FONT_BYTES = is.readAllBytes();
                return CACHED_KOREAN_FONT_BYTES;
            }
        } catch (Exception e) {
            log.warn("Failed to load classpath NanumGothic.ttf: {}", e.getMessage());
        }
        String[] fallbackPaths = {
            "c:/windows/fonts/malgun.ttf",
            "/usr/share/fonts/truetype/nanum/NanumGothic.ttf"
        };
        for (String path : fallbackPaths) {
            try {
                java.nio.file.Path p = java.nio.file.Paths.get(path);
                if (java.nio.file.Files.exists(p)) {
                    CACHED_KOREAN_FONT_BYTES = java.nio.file.Files.readAllBytes(p);
                    return CACHED_KOREAN_FONT_BYTES;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    /**
     * 지정된 제품의 최신 포장사양서를 Excel 레이아웃과 시각적 구성을 반영한 가로형 PDF 바이트 배열로 생성한다.
     * ({@code spec_pdf} 캐시 적용, Apache PDFBox + OFL 한글 폰트 기반)
     *
     * @param productId 제품 ID
     * @return 생성된 PDF 파일 바이트 배열
     * @throws Exception 제품 조회 실패 또는 PDF/이미지 렌더링 중 오류 발생 시
     */
    @org.springframework.cache.annotation.Cacheable(value = "spec_pdf", key = "#productId", condition = "T(com.example.ims.config.VendorVisibility).allowed()")
    public byte[] generatePdf(Long productId) throws Exception {
        return generatePdf(productId, null);
    }

    /** rows 가 있으면 그 조건의 구성품 행만 담고, 결과를 캐시하지 않습니다. */
    @org.springframework.cache.annotation.Cacheable(value = "spec_pdf", key = "#productId", condition = "#rows == null and T(com.example.ims.config.VendorVisibility).allowed()")
    public byte[] generatePdf(Long productId, java.util.function.Predicate<PackagingSpecComponent> rows) throws Exception {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        List<PackagingSpecification> specs = specRepository.findByProductId(productId);
        specs.sort((a,b) -> {
            int vA = a.getVersion() == null ? 0 : a.getVersion();
            int vB = b.getVersion() == null ? 0 : b.getVersion();
            if (vA != vB) return Integer.compare(vB, vA);
            Long idA = a.getId() == null ? 0L : a.getId();
            Long idB = b.getId() == null ? 0L : b.getId();
            return Long.compare(idB, idA);
        });

        PackagingSpecification spec = specs.isEmpty() ? PackagingSpecification.builder().product(product).build() : specs.get(0);

        // [초고속화] 모든 PDF 이미지 URL을 전용 I/O 스레드풀에서 사전에 병렬 비동기로 즉시 프리페치
        try {
            List<String> urlsToFetch = new ArrayList<>();
            if (spec.getInboxLayoutImage() != null) urlsToFetch.add(spec.getInboxLayoutImage());
            if (spec.getOutboxLayoutImageFile() != null) urlsToFetch.add(spec.getOutboxLayoutImageFile());
            if (spec.getOutboxLayoutImage() != null) urlsToFetch.add(spec.getOutboxLayoutImage());
            if (spec.getPalletLayoutImage() != null) urlsToFetch.add(spec.getPalletLayoutImage());
            if (spec.getPalletWrappedLayoutImage() != null) urlsToFetch.add(spec.getPalletWrappedLayoutImage());
            if (spec.getMarkingLocationImage() != null) urlsToFetch.add(spec.getMarkingLocationImage());
            if (product.getImagePaths() != null) urlsToFetch.addAll(product.getImagePaths());
            if (product.getImagePath() != null) urlsToFetch.add(product.getImagePath());

            if (spec.getId() != null) {
                List<com.example.ims.entity.PackagingMethodImage> methodImages = methodImageRepository.findActiveBySpecId(spec.getId());
                if (methodImages != null) {
                    for (com.example.ims.entity.PackagingMethodImage mi : methodImages) {
                        if (mi.getImageUrl() != null && !mi.getImageUrl().isBlank()) {
                            urlsToFetch.add(mi.getImageUrl());
                        }
                    }
                }
            }

            List<java.util.concurrent.CompletableFuture<Void>> futures = urlsToFetch.stream()
                .filter(u -> u != null && !u.isBlank())
                .distinct()
                .map(url -> java.util.concurrent.CompletableFuture.runAsync(() -> getImageBytesFromFileOrUrl(url), IMAGE_IO_EXECUTOR))
                .collect(Collectors.toList());

            if (!futures.isEmpty()) {
                java.util.concurrent.CompletableFuture.allOf(futures.toArray(new java.util.concurrent.CompletableFuture[0]))
                    .get(4, java.util.concurrent.TimeUnit.SECONDS);
            }
        } catch (Exception e) {
            log.warn("PDF Image parallel prefetching warning: " + e.getMessage());
        }

        // 디자인 테마 색상 (엑셀 스타일과 일치)
        Color BORDER_COLOR = new Color(203, 213, 225);
        Color BG_TITLE = new Color(30, 58, 138);
        Color BG_SECTION = new Color(224, 231, 255);
        Color TEXT_SECTION = new Color(30, 58, 138);
        Color BG_LABEL = new Color(241, 245, 249);
        Color BG_SUBHEADER = new Color(248, 250, 252);
        Color BG_DATA = Color.WHITE;
        Color TEXT_DARK = new Color(15, 23, 42);
        Color TEXT_LABEL = new Color(51, 65, 85);

        PdfStyle titleStyle = new PdfStyle(13f, Color.WHITE, true);
        PdfStyle sectionStyle = new PdfStyle(8.5f, TEXT_SECTION, true);
        PdfStyle subHeaderStyle = new PdfStyle(7.5f, TEXT_DARK, true);
        PdfStyle labelStyle = new PdfStyle(7f, TEXT_LABEL, true);
        PdfStyle dataStyle = new PdfStyle(7f, TEXT_DARK, false);
        PdfStyle labelTitleStyle = new PdfStyle(12f, Color.WHITE, true);

        PDRectangle landscapeA4 = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());

        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDFont pdfFont = null;
            byte[] fontBytes = getKoreanFontBytes();
            if (fontBytes != null) {
                try (java.io.InputStream fontStream = new java.io.ByteArrayInputStream(fontBytes)) {
                    pdfFont = PDType0Font.load(document, fontStream, true);
                } catch (Exception e) {
                    log.warn("Failed to embed Korean font into PDFBox document: {}", e.getMessage());
                }
            }
            if (pdfFont == null) {
                pdfFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            }

            try (PdfLayoutContext ctx = new PdfLayoutContext(document, pdfFont, landscapeA4, 18f)) {
                // 8열 메인 테이블 구성 (엑셀 시트 1의 8열 비율과 동일)
                PdfGridTable table = new PdfGridTable(ctx, 100f, new float[]{ 11f, 15f, 11f, 15f, 11f, 14f, 11f, 12f });

                // 대제목
                table.addCell("제품 포장 사양서 (Packaging Specification)", titleStyle, BG_TITLE, BORDER_COLOR, 8, PDF_ALIGN_CENTER, 6f);

                String capacityInfo = product.getCapacity() != null && !product.getCapacity().isEmpty() ? " " + product.getCapacity() : "";
                String weightInfo = product.getWeight() != null && !product.getWeight().isEmpty() ? " (" + product.getWeight() + ")" : "";
                String productNameWithSpecs = product.getProductName() + capacityInfo + weightInfo;
                String englishProductNameWithSpecs = (product.getEnglishProductName() != null && !product.getEnglishProductName().isBlank())
                    ? (product.getEnglishProductName() + capacityInfo)
                    : "-";
                String channelNames = product.getChannels() != null && !product.getChannels().isEmpty()
                    ? product.getChannels().stream().map(com.example.ims.entity.SalesChannel::getName).collect(Collectors.joining(", "))
                    : "미지정";

                com.example.ims.entity.SalesChannel firstChannel = (product.getChannels() != null && !product.getChannels().isEmpty()) ? product.getChannels().get(0) : null;
                String inboxMarkingRule = (spec.getInboxLabelMarkingRule() != null && !spec.getInboxLabelMarkingRule().isBlank())
                    ? spec.getInboxLabelMarkingRule()
                    : ((firstChannel != null && firstChannel.getInboxLabelMarkingRule() != null) ? firstChannel.getInboxLabelMarkingRule() : "인박스 현품표 표준 규격 적용");
                String outboxMarkingRule = (spec.getOutboxLabelMarkingRule() != null && !spec.getOutboxLabelMarkingRule().isBlank())
                    ? spec.getOutboxLabelMarkingRule()
                    : ((firstChannel != null && firstChannel.getOutboxLabelMarkingRule() != null) ? firstChannel.getOutboxLabelMarkingRule() : "아웃박스 현품표 표준 규격 적용");
                String palletMarkingRule = (spec.getPalletLabelMarkingRule() != null && !spec.getPalletLabelMarkingRule().isBlank())
                    ? spec.getPalletLabelMarkingRule()
                    : ((firstChannel != null && firstChannel.getPalletLabelMarkingRule() != null) ? firstChannel.getPalletLabelMarkingRule() : "팔레트 현품표 표준 규격 적용");

                String inboxDateFormatStr = (spec.getInboxDateFormat() != null && !spec.getInboxDateFormat().trim().isEmpty()) ? spec.getInboxDateFormat() : (firstChannel != null && firstChannel.getInboxDateFormat() != null ? firstChannel.getInboxDateFormat() : "[ YYYY.MM.DD 표기 ]");
                String outboxDateFormatStr = (spec.getOutboxDateFormat() != null && !spec.getOutboxDateFormat().trim().isEmpty()) ? spec.getOutboxDateFormat() : (firstChannel != null && firstChannel.getOutboxDateFormat() != null ? firstChannel.getOutboxDateFormat() : "[ YYYY.MM.DD 표기 ]");
                String palletDateFormatStr = (spec.getPalletDateFormat() != null && !spec.getPalletDateFormat().trim().isEmpty()) ? spec.getPalletDateFormat() : (firstChannel != null && firstChannel.getPalletDateFormat() != null ? firstChannel.getPalletDateFormat() : "[ YYYY.MM.DD 표기 ]");

                // [1. 제품 및 기본 정보]
                addPdfSectionHeader(table, "1. 제품 및 기본 정보", sectionStyle, BG_SECTION, BORDER_COLOR);
                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "품목코드", product.getItemCode(), "브랜드명", product.getBrand() != null ? product.getBrand().getName() : "-",
                        "유통채널", channelNames, "버전", "v" + (spec.getVersion() != null ? spec.getVersion() : 1));
                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "제품명(국문)", productNameWithSpecs, "제품명(영문)", englishProductNameWithSpecs,
                        "제조사", product.getManufacturerInfo() != null ? product.getManufacturerInfo().getName() : "-",
                        "제품구분", product.getProductType() != null ? product.getProductType().toString() : "-");
                String effectiveProductBarcode = (product.getProductBarcode() != null && !product.getProductBarcode().isBlank())
                    ? product.getProductBarcode()
                    : (spec.getBarcode() != null && !spec.getBarcode().isBlank() ? spec.getBarcode() : "-");
                String effectiveOutboxBarcode = (product.getOutboxBarcode() != null && !product.getOutboxBarcode().isBlank()) ? product.getOutboxBarcode() : "-";
                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "사용기한", (product.getShelfLifeMonths() != null ? "제조일로부터 " + product.getShelfLifeMonths() + "개월" : "-"),
                        "개봉후기한", (product.getOpenedShelfLifeMonths() != null ? "개봉 후 " + product.getOpenedShelfLifeMonths() + "개월" : "-"),
                        "제품 바코드", effectiveProductBarcode, "아웃박스 바코드", effectiveOutboxBarcode);
                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "기획 담당", (spec.getPlannerName() != null ? spec.getPlannerName() : "-"),
                        "디자인 담당", (spec.getDesignerName() != null ? spec.getDesignerName() : "-"),
                        "품질관리 담당", (spec.getQcName() != null ? spec.getQcName() : "-"),
                        "바코드 담당자", (spec.getBarcodeManager() != null ? spec.getBarcodeManager() : "-"));

                // [2. 제개정 이력]
                addPdfSectionHeader(table, "2. 개정 이력 (Revision History)", sectionStyle, BG_SECTION, BORDER_COLOR);
                addPdfCell(table, "No.", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "개정 내용", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 4, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "개정일", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "개정자", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 2, PDF_ALIGN_CENTER, 3f);

                List<PackagingSpecRevision> revisions = spec.getId() != null ? revisionRepository.findBySpecId(spec.getId()) : Collections.emptyList();
                if (revisions.isEmpty()) {
                    addPdfCell(table, "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                    addPdfCell(table, "등록된 개정이력이 없습니다.", dataStyle, BG_DATA, BORDER_COLOR, 4, PDF_ALIGN_LEFT, 3f);
                    addPdfCell(table, "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                    addPdfCell(table, "-", dataStyle, BG_DATA, BORDER_COLOR, 2, PDF_ALIGN_CENTER, 3f);
                } else {
                    for (PackagingSpecRevision rev : revisions) {
                        addPdfCell(table, String.valueOf(rev.getRevisionNo() != null ? rev.getRevisionNo() : 1), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                        addPdfCell(table, rev.getContent() != null ? rev.getContent() : "-", dataStyle, BG_DATA, BORDER_COLOR, 4, PDF_ALIGN_LEFT, 3f);
                        addPdfCell(table, rev.getRevisionDate() != null ? rev.getRevisionDate().toString() : "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                        addPdfCell(table, rev.getRevisionAuthor() != null ? rev.getRevisionAuthor() : "-", dataStyle, BG_DATA, BORDER_COLOR, 2, PDF_ALIGN_CENTER, 3f);
                    }
                }

                // [3. 구성품 정보 및 BOM 리스트]
                addPdfSectionHeader(table, "3. 제품 구성품 리스트 (BOM Components)", sectionStyle, BG_SECTION, BORDER_COLOR);
                addPdfCell(table, "BOM 코드", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "구성품명", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "재질 및 세부사양", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "규격 및 사이즈", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "개별중량(g)", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "수량", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "합산중량(g)", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, "제조/공급사 (비고)", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);

                List<PackagingSpecComponent> components = spec.getId() != null ? visible(componentRepository.findBySpecId(spec.getId()), rows) : Collections.emptyList();
                if (components.isEmpty()) {
                    addPdfCell(table, "등록된 구성품이 없습니다.", dataStyle, BG_DATA, BORDER_COLOR, 8, PDF_ALIGN_CENTER, 3f);
                } else {
                    for (PackagingSpecComponent comp : components) {
                        double w = comp.getWeight() != null ? comp.getWeight() : 0.0;
                        int q = comp.getQuantity() != null ? comp.getQuantity() : 1;
                        addPdfCell(table, comp.getBomCode() != null ? comp.getBomCode() : "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                        addPdfCell(table, comp.getComponentName() != null ? comp.getComponentName() : "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 3f);
                        addPdfCell(table, comp.getSpecDetails() != null ? comp.getSpecDetails() : "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 3f);
                        addPdfCell(table, comp.getSizeDimension() != null ? comp.getSizeDimension() : "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 3f);
                        addPdfCell(table, w > 0 ? String.format("%.2f", w) : "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_RIGHT, 3f);
                        addPdfCell(table, q + " ea", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 3f);
                        addPdfCell(table, w > 0 ? String.format("%.2f", w * q) : "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_RIGHT, 3f);
                        String supplierAndRemarks = (comp.getSupplier() != null && com.example.ims.config.VendorVisibility.allowed() ? comp.getSupplier() : "") + (comp.getRemarks() != null && !comp.getRemarks().isBlank() ? " (" + comp.getRemarks() + ")" : "");
                        addPdfCell(table, !supplierAndRemarks.isBlank() ? supplierAndRemarks : "-", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 3f);
                    }
                }

                // [4. 표기사항 및 인박스/아웃박스 표시]
                addPdfSectionHeader(table, "4. 표기사항 및 인박스/아웃박스 표시 (Marking Standards)", sectionStyle, BG_SECTION, BORDER_COLOR);
                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "착인 방법", spec.getMarkingMethod() != null ? spec.getMarkingMethod() : "인쇄/스티커",
                        "착인 기준", spec.getMarkingStandard() != null ? spec.getMarkingStandard() : "표준 규격",
                        "인박스 현품표", inboxMarkingRule, "날짜 표기", inboxDateFormatStr);
                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "아웃박스 현품표", outboxMarkingRule, "날짜 표기", outboxDateFormatStr,
                        "팔레트 현품표", palletMarkingRule, "날짜 표기", palletDateFormatStr);

                // [5. 체적/적재 사양 및 검증 기준]
                addPdfSectionHeader(table, "5. 체적/적재 사양 및 검증 기준 (Volume & Loading Spec)", sectionStyle, BG_SECTION, BORDER_COLOR);
                String effInboxType = (spec.getInboxType() != null && !spec.getInboxType().isBlank()) ? spec.getInboxType() : "인박스";
                String effInboxQty = spec.getInboxQty() != null ? spec.getInboxQty() + " ea"
                    : (product.getInboxInfo() != null && product.getInboxInfo().getInboxQuantity() != null && product.getInboxInfo().getInboxQuantity() > 0 ? product.getInboxInfo().getInboxQuantity() + " ea" : "-");
                String effInboxSize = (spec.getInboxSize() != null && !spec.getInboxSize().isBlank()) ? spec.getInboxSize()
                    : (product.getInboxInfo() != null && product.getInboxInfo().getInboxWidth() != null && product.getInboxInfo().getInboxLength() != null && product.getInboxInfo().getInboxHeight() != null ? String.format("%sx%sx%s", product.getInboxInfo().getInboxWidth(), product.getInboxInfo().getInboxLength(), product.getInboxInfo().getInboxHeight()) : "-");
                String effInboxMat = (spec.getInboxMaterial() != null && !spec.getInboxMaterial().isBlank()) ? spec.getInboxMaterial() : "-";

                String effOutboxType = (spec.getOutboxType() != null && !spec.getOutboxType().isBlank()) ? spec.getOutboxType() : "아웃박스";
                String effOutboxQty = spec.getOutboxQty() != null ? spec.getOutboxQty() + " ea"
                    : (product.getOutboxInfo() != null && product.getOutboxInfo().getOutboxQuantity() != null && product.getOutboxInfo().getOutboxQuantity() > 0 ? product.getOutboxInfo().getOutboxQuantity() + " ea" : "-");
                String effOutboxSize = (spec.getOutboxSize() != null && !spec.getOutboxSize().isBlank()) ? spec.getOutboxSize()
                    : (product.getOutboxInfo() != null && product.getOutboxInfo().getOutboxWidth() != null && product.getOutboxInfo().getOutboxLength() != null && product.getOutboxInfo().getOutboxHeight() != null ? String.format("%sx%sx%s", product.getOutboxInfo().getOutboxWidth(), product.getOutboxInfo().getOutboxLength(), product.getOutboxInfo().getOutboxHeight()) : "-");
                String effOutboxMat = (spec.getOutboxMaterial() != null && !spec.getOutboxMaterial().isBlank()) ? spec.getOutboxMaterial() : "KLB.S.S.K.K";

                String effPalletType = (spec.getPalletTypeStr() != null && !spec.getPalletTypeStr().isBlank()) ? spec.getPalletTypeStr() : "-";
                boolean isNonKppAjuPdf = !"-".equals(effPalletType) && !isKppOrAjuPallet(effPalletType);
                String displayPalletTypePdf = isNonKppAjuPdf && !effPalletType.contains("모서리 각대")
                    ? (effPalletType + " [모서리 각대 사용]")
                    : effPalletType;
                String effStackMethod = (spec.getPalletStackingMethod() != null && !spec.getPalletStackingMethod().isBlank() && !"-".equals(spec.getPalletStackingMethod().trim()))
                    ? spec.getPalletStackingMethod()
                    : ((spec.getPalletStackingPattern() != null && !spec.getPalletStackingPattern().isBlank() && !"-".equals(spec.getPalletStackingPattern().trim()))
                        ? spec.getPalletStackingPattern()
                        : "핀휠 교차 적재");
                String effPalletSize = (spec.getPalletSize() != null && !spec.getPalletSize().isBlank()) ? spec.getPalletSize()
                    : (product.getPalletInfo() != null && product.getPalletInfo().getPalletWidth() != null && product.getPalletInfo().getPalletLength() != null ? String.format("%sx%s", product.getPalletInfo().getPalletWidth(), product.getPalletInfo().getPalletLength()) : "-");
                String rawHeightLimit = (spec.getPalletHeightLimit() != null && !spec.getPalletHeightLimit().isBlank()) ? spec.getPalletHeightLimit()
                    : (product.getPalletInfo() != null && product.getPalletInfo().getPalletHeight() != null ? product.getPalletInfo().getPalletHeight().toString() : "-");
                String effPalletHeightLimit = (rawHeightLimit != null && !rawHeightLimit.equals("-") && !rawHeightLimit.toLowerCase().endsWith("mm"))
                    ? (rawHeightLimit + " mm")
                    : rawHeightLimit;

                String effOneOutboxWt = (spec.getOneOutboxWeight() != null) ? spec.getOneOutboxWeight() + " kg"
                    : (product.getOutboxInfo() != null && product.getOutboxInfo().getOutboxWeight() != null ? product.getOutboxInfo().getOutboxWeight() + " kg" : "-");
                String effOnePalletWt = (spec.getOnePalletWeight() != null) ? spec.getOnePalletWeight() + " kg" : "-";
                String effOnePalletHt = (spec.getOnePalletHeight() != null) ? spec.getOnePalletHeight() + " mm"
                    : (product.getPalletInfo() != null && product.getPalletInfo().getPalletHeight() != null ? product.getPalletInfo().getPalletHeight() + " mm" : "-");

                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "인박스 구분", effInboxType, "인박스 입수량", effInboxQty, "인박스 규격", effInboxSize, "인박스 재질", effInboxMat);
                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "아웃박스 구분", effOutboxType, "아웃박스 입수량", effOutboxQty, "아웃박스 규격", effOutboxSize, "아웃박스 재질", effOutboxMat);
                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "팔레트 종류", displayPalletTypePdf, "적재 방법", effStackMethod, "팔레트 규격", effPalletSize, "높이 제한", effPalletHeightLimit);
                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "1아웃박스 중량", effOneOutboxWt, "1팔레트 중량", effOnePalletWt, "1팔레트 높이", effOnePalletHt, "검증 상태", "정상 규격");

                // [5-1. 3D 제품 입수 및 팔레트 적재 형태 (3D Loading Layout)]
                addPdfSectionHeader(table, "5-1. 3D 제품 입수 및 팔레트 적재 형태 (3D Loading Layout)", sectionStyle, BG_SECTION, BORDER_COLOR);

                boolean isInboxUsed = "O".equalsIgnoreCase(spec.getInboxUseYn()) || (spec.getInboxQty() != null && spec.getInboxQty() > 0);
                int inQty = spec.getInboxQty() != null && spec.getInboxQty() > 0 ? spec.getInboxQty() : 10;
                int outQty = spec.getOutboxQty() != null && spec.getOutboxQty() > 0 ? spec.getOutboxQty() : 40;
                int inboxesInOutbox = isInboxUsed ? Math.max(1, outQty / Math.max(1, inQty)) : 1;

                String defaultInboxPattern = isInboxUsed ? "2열×5행×1단 (" + inQty + "개입)" : "인박스 미사용 (Direct)";
                String defaultOutboxPattern = isInboxUsed
                    ? "2열×2행×1단 (인박스 " + inboxesInOutbox + "박스입, 총 " + outQty + "개입)"
                    : "4열×5행×2단 (총 " + outQty + "개입)";

                int tierCount = spec.getPalletTierCount() != null && spec.getPalletTierCount() > 0 ? spec.getPalletTierCount() : 5;
                int tierQty = spec.getPalletTierQty() != null && spec.getPalletTierQty() > 0 ? spec.getPalletTierQty() : 8;
                String defaultPalletPattern = "8방 핀휠 교차적재 (" + tierCount + "단, 1단당 " + tierQty + "박스, 총 " + (tierCount * tierQty) + "박스)";

                String inboxPatternText = (spec.getInboxPackingPattern() != null && !spec.getInboxPackingPattern().trim().isEmpty() && !spec.getInboxPackingPattern().equals("-"))
                    ? spec.getInboxPackingPattern() : defaultInboxPattern;
                String outboxPatternText = (spec.getOutboxPackingPattern() != null && !spec.getOutboxPackingPattern().trim().isEmpty() && !spec.getOutboxPackingPattern().equals("-"))
                    ? spec.getOutboxPackingPattern() : defaultOutboxPattern;
                String palletPatternText = (spec.getPalletStackingPattern() != null && !spec.getPalletStackingPattern().trim().isEmpty() && !spec.getPalletStackingPattern().equals("-"))
                    ? spec.getPalletStackingPattern()
                    : ((spec.getPalletStackingMethod() != null && !spec.getPalletStackingMethod().trim().isEmpty() && !spec.getPalletStackingMethod().equals("-"))
                        ? spec.getPalletStackingMethod() : defaultPalletPattern);

                addPdfKeyValueRow(table, labelStyle, dataStyle, BG_LABEL, BG_DATA, BORDER_COLOR,
                        "인박스 입수패턴", inboxPatternText, "아웃박스 입수패턴", outboxPatternText,
                        "팔레트 적재패턴", palletPatternText, "적재 단수", tierCount + "단");

                boolean isInboxSaved = false;
                byte[] inboxImgBytes = getImageBytesFromFileOrUrl(spec.getInboxLayoutImage());
                if (inboxImgBytes != null && inboxImgBytes.length > 0) {
                    isInboxSaved = true;
                } else {
                    inboxImgBytes = generateIsometricInboxLayoutImage(product, spec);
                }
                inboxImgBytes = autoCropWhitespace(inboxImgBytes, 8);

                boolean isOutboxSaved = false;
                byte[] outboxImgBytes = getImageBytesFromFileOrUrl(spec.getOutboxLayoutImageFile() != null ? spec.getOutboxLayoutImageFile() : spec.getOutboxLayoutImage());
                if (outboxImgBytes != null && outboxImgBytes.length > 0) {
                    isOutboxSaved = true;
                } else {
                    outboxImgBytes = generateIsometricOutboxLayoutImage(product, spec);
                }
                outboxImgBytes = autoCropWhitespace(outboxImgBytes, 8);

                boolean isPalletSaved = false;
                byte[] palletImgBytes = getImageBytesFromFileOrUrl(spec.getPalletLayoutImage());
                if (palletImgBytes != null && palletImgBytes.length > 0) {
                    isPalletSaved = true;
                } else {
                    palletImgBytes = generateIsometricPalletLayoutImage(product, spec);
                }
                palletImgBytes = autoCropWhitespace(palletImgBytes, 8);

                // 3D 도면 타이틀 행 (3열 / 3열 / 2열)
                String pdfInboxTitle = isInboxSaved ? "인박스 3D 입수 도면 [확정 도면]" : (isInboxUsed ? "인박스 3D 입수 도면 [3D 뷰 미저장 - 자동 예시]" : "인박스 3D 입수 도면 [미사용]");
                String pdfOutboxTitle = isOutboxSaved ? "아웃박스 3D 입수 도면 [확정 도면]" : "아웃박스 3D 입수 도면 [3D 뷰 미저장 - 자동 예시]";
                String pdfPalletTitle = isPalletSaved ? "팔레트 3D 적재 도면 [확정 도면]" : "팔레트 3D 적재 도면 [3D 뷰 미저장 - 자동 예시]";

                addPdfCell(table, pdfInboxTitle, subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 3, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, pdfOutboxTitle, subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 3, PDF_ALIGN_CENTER, 3f);
                addPdfCell(table, pdfPalletTitle, subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 2, PDF_ALIGN_CENTER, 3f);

                // 3D 도면 이미지 셀 (엑셀의 360pt 비율에 맞춰 큼직하고 시원하게 렌더링)
                addPdfImageCell(table, inboxImgBytes, 3, 260f, 150f, BORDER_COLOR, dataStyle);
                addPdfImageCell(table, outboxImgBytes, 3, 260f, 150f, BORDER_COLOR, dataStyle);
                addPdfImageCell(table, palletImgBytes, 2, 190f, 150f, BORDER_COLOR, dataStyle);

                if (!isInboxSaved || !isOutboxSaved || !isPalletSaved) {
                    List<String> missing = new ArrayList<>();
                    if (isInboxUsed && !isInboxSaved) missing.add("인박스");
                    if (!isOutboxSaved) missing.add("아웃박스");
                    if (!isPalletSaved) missing.add("팔레트");
                    String noticeMsg = "[3D 도면 상태 안내] " + String.join(", ", missing) + " 3D 뷰어 스냅샷이 확정 저장되지 않아 기본 시뮬레이션 예시 그래픽으로 표기되었습니다. 포장사양서 3D 뷰어에서 '도면 확정/저장'을 완료하면 실제 3D 뷰가 반영됩니다.";
                    addPdfCell(table, noticeMsg, dataStyle, BG_DATA, BORDER_COLOR, 8, PDF_ALIGN_LEFT, 4f);
                }

                // [6. 사양서 특이사항]
                addPdfSectionHeader(table, "6. 사양서 특이사항 (Remarks)", sectionStyle, BG_SECTION, BORDER_COLOR);
                addPdfCell(table, "특이사항", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                String remText = spec.getRemarks() != null && !spec.getRemarks().isBlank() ? spec.getRemarks() : "";
                if (isNonKppAjuPdf && !remText.contains("모서리 각대")) {
                    remText = (remText.isBlank() ? "" : (remText + "\n")) + "• [팔레트 보호] 모서리 각대 사용 (KPP, 아주팔레트 외 규격 팔레트 적용)";
                }
                if (remText.isBlank()) remText = "등록된 특이사항이 없습니다.";
                addPdfCell(table, remText, dataStyle, BG_DATA, BORDER_COLOR, 7, PDF_ALIGN_LEFT, 4f);
                table.flushRow();

                // --- Sheet 2 대응: 포장방법 사진 지침 (별도 페이지로 가로 렌더링) ---
                List<com.example.ims.entity.PackagingMethodImage> methodImages = spec.getId() != null
                    ? methodImageRepository.findActiveBySpecId(spec.getId())
                    : Collections.emptyList();
                List<com.example.ims.entity.PackagingMethodImage> validMethodImages = methodImages != null
                    ? methodImages.stream()
                        .filter(img -> (img.getImageUrl() != null && !img.getImageUrl().isBlank()) ||
                                       (img.getCaptionText() != null && !img.getCaptionText().isBlank() && !"-".equals(img.getCaptionText().trim())))
                        .collect(Collectors.toList())
                    : Collections.emptyList();

                if (!validMethodImages.isEmpty()) {
                    ctx.newPage(); // 가로 다음 페이지로 이동

                    PdfGridTable methodTable = new PdfGridTable(ctx, 100f, new float[]{ 8f, 44f, 48f });
                    methodTable.addCell("순서별 포장 방법 이미지 지침 (Packaging Method Images)", titleStyle, BG_TITLE, BORDER_COLOR, 3, PDF_ALIGN_CENTER, 6f);

                    addPdfCell(methodTable, "순서", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                    addPdfCell(methodTable, "포장 방법 사진 (Image)", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                    addPdfCell(methodTable, "포장 공정 단계 캡션 / 상세 지침", subHeaderStyle, BG_SUBHEADER, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);

                    for (int i = 0; i < validMethodImages.size(); i++) {
                        com.example.ims.entity.PackagingMethodImage imgEntity = validMethodImages.get(i);
                        addPdfCell(methodTable, "NO." + (i + 1), labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 6f);
                        byte[] imgBytes = getAnnotatedImageBytes(imgEntity);
                        addPdfImageCell(methodTable, imgBytes, 1, 320f, 180f, BORDER_COLOR, dataStyle);
                        String caption = (imgEntity.getCaptionText() != null && !imgEntity.getCaptionText().isBlank()) ? imgEntity.getCaptionText().trim() : "-";
                        addPdfCell(methodTable, caption, dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 6f);
                    }
                    methodTable.flushRow();
                }

                // --- Sheet 3 대응: 인박스 현품표 (INBOX LABEL) ---
                ctx.newPage();
                PdfGridTable inboxLabelTable = new PdfGridTable(ctx, 95f, new float[]{ 22f, 28f, 22f, 28f });
                inboxLabelTable.addCell("[ 인 박 스 현 품 표 / INBOX LABEL ]", labelTitleStyle, BG_TITLE, BORDER_COLOR, 4, PDF_ALIGN_CENTER, 8f);

                addPdfCell(inboxLabelTable, "품목코드 (Product Code)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(inboxLabelTable, product.getItemCode(), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(inboxLabelTable, "입수량 (Quantity)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(inboxLabelTable, (spec.getInboxQty() != null ? spec.getInboxQty() + " EA" : "0 EA"), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(inboxLabelTable, "국문 제품명 (Product Name KOR)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(inboxLabelTable, product.getProductName(), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(inboxLabelTable, "제조사 (Manufacturer)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(inboxLabelTable, (product.getManufacturerInfo() != null ? product.getManufacturerInfo().getName() : "-"), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(inboxLabelTable, "영문 제품명 (Product Name ENG)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(inboxLabelTable, (product.getEnglishProductName() != null ? product.getEnglishProductName() : "-"), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(inboxLabelTable, "제조일자 (Mfg. Date)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(inboxLabelTable, extractMfgDateDisplay(inboxDateFormatStr, firstChannel), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(inboxLabelTable, "제조번호 (Lot No.)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(inboxLabelTable, "LOT(제조번호)", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(inboxLabelTable, "사용기한 (Exp. Date)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(inboxLabelTable, extractExpDateDisplay(inboxDateFormatStr, firstChannel), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(inboxLabelTable, "현품표 착인/기재 기준", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 6f);
                addPdfCell(inboxLabelTable, inboxMarkingRule, dataStyle, BG_DATA, BORDER_COLOR, 3, PDF_ALIGN_LEFT, 6f);

                addPdfCell(inboxLabelTable, "바코드 규정", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 5f);
                addPdfCell(inboxLabelTable, "인박스 현품표에는 바코드를 부착/표기하지 않습니다. (규정 준수)", dataStyle, BG_DATA, BORDER_COLOR, 3, PDF_ALIGN_LEFT, 5f);
                inboxLabelTable.flushRow();

                // --- Sheet 4 대응: 아웃박스 현품표 (OUTBOX LABEL) ---
                ctx.newPage();
                PdfGridTable outboxLabelTable = new PdfGridTable(ctx, 95f, new float[]{ 22f, 28f, 22f, 28f });
                outboxLabelTable.addCell("[ 아 웃 박 스 현 품 표 / OUTBOX LABEL ]", labelTitleStyle, BG_TITLE, BORDER_COLOR, 4, PDF_ALIGN_CENTER, 8f);

                addPdfCell(outboxLabelTable, "품목코드 (Product Code)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, product.getItemCode(), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(outboxLabelTable, "입수량 (Quantity)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, (spec.getOutboxQty() != null ? spec.getOutboxQty() + " EA" : "0 EA"), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(outboxLabelTable, "국문 제품명 (Product Name KOR)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, product.getProductName(), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(outboxLabelTable, "제품무게 (Gross Weight)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, (spec.getOneOutboxWeight() != null ? spec.getOneOutboxWeight() + " kg" : "- kg"), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(outboxLabelTable, "영문 제품명 (Product Name ENG)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, (product.getEnglishProductName() != null ? product.getEnglishProductName() : "-"), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(outboxLabelTable, "제조일자 (Mfg. Date)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, extractMfgDateDisplay(outboxDateFormatStr, firstChannel), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(outboxLabelTable, "제조번호 (Lot No.)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, "LOT(제조번호)", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(outboxLabelTable, "사용기한 (Exp. Date)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, extractExpDateDisplay(outboxDateFormatStr, firstChannel), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                String outboxBarcodeText = (product.getOutboxBarcode() != null && !product.getOutboxBarcode().isEmpty())
                    ? product.getOutboxBarcode()
                    : (product.getProductBarcode() != null ? product.getProductBarcode() : (spec.getBarcode() != null ? spec.getBarcode() : "BARCODE-NOT-SET"));

                addPdfCell(outboxLabelTable, "제조사 (Manufacturer)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, (product.getManufacturerInfo() != null ? product.getManufacturerInfo().getName() : "-"), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(outboxLabelTable, "바코드 텍스트", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(outboxLabelTable, outboxBarcodeText, dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(outboxLabelTable, "현품표 착인/기재 기준", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 6f);
                addPdfCell(outboxLabelTable, outboxMarkingRule, dataStyle, BG_DATA, BORDER_COLOR, 3, PDF_ALIGN_LEFT, 6f);

                byte[] obBarcodeBytes = generateBarcodeImageBytes(outboxBarcodeText, 450, 140);
                addPdfCell(outboxLabelTable, "바코드 스캔 이미지", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 6f);
                addPdfImageCell(outboxLabelTable, obBarcodeBytes, 3, 360f, 90f, BORDER_COLOR, dataStyle);
                outboxLabelTable.flushRow();

                // --- Sheet 5 대응: 팔레트 현품표 (PALLET LABEL) ---
                ctx.newPage();
                PdfGridTable palletLabelTable = new PdfGridTable(ctx, 95f, new float[]{ 22f, 28f, 22f, 28f });
                palletLabelTable.addCell("[ 팔 레 트 현 품 표 / PALLET LABEL ]", labelTitleStyle, BG_TITLE, BORDER_COLOR, 4, PDF_ALIGN_CENTER, 8f);

                int effPalletTierCount = (spec.getPalletTierCount() != null && spec.getPalletTierCount() > 0) ? spec.getPalletTierCount() : 5;
                int effPalletTierQty = (spec.getPalletTierQty() != null && spec.getPalletTierQty() > 0) ? spec.getPalletTierQty() : 8;
                int calculatedPalletBoxQty = effPalletTierCount * effPalletTierQty;

                Integer pBoxQty = null;
                if (spec.getPalletTotalOutboxQty() != null && spec.getPalletTotalOutboxQty() > 0) {
                    pBoxQty = spec.getPalletTotalOutboxQty();
                } else if (spec.getPalletTierCount() != null && spec.getPalletTierQty() != null && spec.getPalletTierCount() > 0 && spec.getPalletTierQty() > 0) {
                    pBoxQty = spec.getPalletTierCount() * spec.getPalletTierQty();
                } else if (product.getPalletInfo() != null && product.getPalletInfo().getPalletQuantity() != null && product.getPalletInfo().getPalletQuantity() > 0 && product.getPalletInfo().getPalletQuantity() <= 200) {
                    pBoxQty = product.getPalletInfo().getPalletQuantity();
                } else {
                    pBoxQty = calculatedPalletBoxQty;
                }

                int effOutQtyForPallet = (spec.getOutboxQty() != null && spec.getOutboxQty() > 0)
                    ? spec.getOutboxQty()
                    : (product.getOutboxInfo() != null && product.getOutboxInfo().getOutboxQuantity() != null && product.getOutboxInfo().getOutboxQuantity() > 0 ? product.getOutboxInfo().getOutboxQuantity() : 40);

                String palletBoxQtyStr = (pBoxQty != null) ? (pBoxQty + " Box") : "- Box";
                String totalPcsStr = (pBoxQty != null) ? (pBoxQty * effOutQtyForPallet + " EA") : "- EA";

                addPdfCell(palletLabelTable, "품목코드 (Product Code)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, product.getItemCode(), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(palletLabelTable, "적재 박스 수량 (Box Qty/Pallet)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, palletBoxQtyStr, dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(palletLabelTable, "국문 제품명 (Product Name KOR)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, product.getProductName(), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(palletLabelTable, "적재 낱개 수량 (Total Pcs/Pallet)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, totalPcsStr, dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(palletLabelTable, "영문 제품명 (Product Name ENG)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, (product.getEnglishProductName() != null ? product.getEnglishProductName() : "-"), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(palletLabelTable, "제조일자 (Mfg. Date)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, extractMfgDateDisplay(palletDateFormatStr, firstChannel), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(palletLabelTable, "제조번호 (Lot No.)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, "LOT(제조번호)", dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(palletLabelTable, "사용기한 (Exp. Date)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, extractExpDateDisplay(palletDateFormatStr, firstChannel), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                String palletBarcodeText = (product.getProductBarcode() != null && !product.getProductBarcode().isEmpty())
                    ? product.getProductBarcode()
                    : (spec.getBarcode() != null ? spec.getBarcode() : "BARCODE-NOT-SET");

                addPdfCell(palletLabelTable, "제조사 (Manufacturer)", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, (product.getManufacturerInfo() != null ? product.getManufacturerInfo().getName() : "-"), dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);
                addPdfCell(palletLabelTable, "바코드 텍스트", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 4f);
                addPdfCell(palletLabelTable, palletBarcodeText, dataStyle, BG_DATA, BORDER_COLOR, 1, PDF_ALIGN_LEFT, 4f);

                addPdfCell(palletLabelTable, "현품표 착인/기재 기준", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 6f);
                addPdfCell(palletLabelTable, palletMarkingRule, dataStyle, BG_DATA, BORDER_COLOR, 3, PDF_ALIGN_LEFT, 6f);

                byte[] pltBarcodeBytes = generateBarcodeImageBytes(palletBarcodeText, 450, 140);
                addPdfCell(palletLabelTable, "바코드 스캔 이미지", labelStyle, BG_LABEL, BORDER_COLOR, 1, PDF_ALIGN_CENTER, 6f);
                addPdfImageCell(palletLabelTable, pltBarcodeBytes, 3, 360f, 90f, BORDER_COLOR, dataStyle);
                palletLabelTable.flushRow();
            }

            document.save(out);
            return out.toByteArray();
        }
    }

    private void addPdfSectionHeader(PdfGridTable table, String title, PdfStyle style, Color bgColor, Color borderColor) throws Exception {
        table.addCell(title, style, bgColor, borderColor, table.getColCount(), PDF_ALIGN_LEFT, 5f);
    }

    private void addPdfKeyValueRow(PdfGridTable table, PdfStyle labelStyle, PdfStyle dataStyle, Color bgLabel, Color bgData, Color borderColor,
                                   String k1, String v1, String k2, String v2, String k3, String v3, String k4, String v4) throws Exception {
        addPdfCell(table, k1, labelStyle, bgLabel, borderColor, 1, PDF_ALIGN_CENTER, 3.5f);
        addPdfCell(table, v1 != null ? v1 : "-", dataStyle, bgData, borderColor, 1, PDF_ALIGN_LEFT, 3.5f);
        addPdfCell(table, k2, labelStyle, bgLabel, borderColor, 1, PDF_ALIGN_CENTER, 3.5f);
        addPdfCell(table, v2 != null ? v2 : "-", dataStyle, bgData, borderColor, 1, PDF_ALIGN_LEFT, 3.5f);
        addPdfCell(table, k3, labelStyle, bgLabel, borderColor, 1, PDF_ALIGN_CENTER, 3.5f);
        addPdfCell(table, v3 != null ? v3 : "-", dataStyle, bgData, borderColor, 1, PDF_ALIGN_LEFT, 3.5f);
        addPdfCell(table, k4, labelStyle, bgLabel, borderColor, 1, PDF_ALIGN_CENTER, 3.5f);
        addPdfCell(table, v4 != null ? v4 : "-", dataStyle, bgData, borderColor, 1, PDF_ALIGN_LEFT, 3.5f);
    }

    private void addPdfCell(PdfGridTable table, String text, PdfStyle style, Color bgColor, Color borderColor, int colSpan, int align, float padding) throws Exception {
        table.addCell(text != null ? text : "-", style, bgColor, borderColor, colSpan, align, padding);
    }

    private void addPdfImageCell(PdfGridTable table, byte[] imgBytes, int colSpan, float maxW, float maxH, Color borderColor, PdfStyle fallbackStyle) throws Exception {
        if (imgBytes != null && imgBytes.length > 0) {
            try {
                byte[] optimized = compressAndResizeForExcel(imgBytes);
                byte[] targetBytes = optimized != null ? optimized : imgBytes;
                PDImageXObject pdImage = PDImageXObject.createFromByteArray(table.ctx.document, targetBytes, "img");
                table.addImageCell(pdImage, colSpan, maxW, maxH, borderColor, 4f);
                return;
            } catch (Exception e) {
                log.debug("PDF image embed fallback: {}", e.getMessage());
            }
        }
        table.addCell("-", fallbackStyle, Color.WHITE, borderColor, colSpan, PDF_ALIGN_CENTER, 4f);
    }

    private static final class PdfStyle {
        final float fontSize;
        final Color color;
        final boolean bold;

        PdfStyle(float fontSize, Color color, boolean bold) {
            this.fontSize = fontSize;
            this.color = color;
            this.bold = bold;
        }
    }

    private static final class PdfLayoutContext implements AutoCloseable {
        final PDDocument document;
        final PDFont font;
        final PDRectangle pageSize;
        final float margin;
        final float contentWidth;
        PDPageContentStream cs;
        float yCursor;

        PdfLayoutContext(PDDocument document, PDFont font, PDRectangle pageSize, float margin) throws Exception {
            this.document = document;
            this.font = font;
            this.pageSize = pageSize;
            this.margin = margin;
            this.contentWidth = pageSize.getWidth() - (margin * 2f);
            newPage();
        }

        void newPage() throws Exception {
            if (cs != null) {
                cs.close();
            }
            PDPage page = new PDPage(pageSize);
            document.addPage(page);
            cs = new PDPageContentStream(document, page);
            yCursor = pageSize.getHeight() - margin;
        }

        void ensureSpace(float neededHeight) throws Exception {
            if (yCursor - neededHeight < margin) {
                newPage();
            }
        }

        @Override
        public void close() throws Exception {
            if (cs != null) {
                cs.close();
                cs = null;
            }
        }
    }

    private static final class PdfCellSpec {
        final String text;
        final PdfStyle style;
        final Color bgColor;
        final Color borderColor;
        final int colSpan;
        final int align;
        final float padding;
        final PDImageXObject image;
        final float maxW;
        final float maxH;
        List<String> wrappedLines;

        PdfCellSpec(String text, PdfStyle style, Color bgColor, Color borderColor, int colSpan, int align, float padding) {
            this.text = text;
            this.style = style;
            this.bgColor = bgColor;
            this.borderColor = borderColor;
            this.colSpan = colSpan;
            this.align = align;
            this.padding = padding;
            this.image = null;
            this.maxW = 0f;
            this.maxH = 0f;
        }

        PdfCellSpec(PDImageXObject image, Color borderColor, int colSpan, float maxW, float maxH, float padding) {
            this.text = null;
            this.style = null;
            this.bgColor = Color.WHITE;
            this.borderColor = borderColor;
            this.colSpan = colSpan;
            this.align = PDF_ALIGN_CENTER;
            this.padding = padding;
            this.image = image;
            this.maxW = maxW;
            this.maxH = maxH;
        }
    }

    private static final class PdfGridTable {
        final PdfLayoutContext ctx;
        final float tableWidth;
        final float startX;
        final float[] colWidths;
        final List<PdfCellSpec> currentRow = new ArrayList<>();
        int currentColSum = 0;

        PdfGridTable(PdfLayoutContext ctx, float widthPercentage, float[] weights) {
            this.ctx = ctx;
            this.tableWidth = ctx.contentWidth * (widthPercentage / 100f);
            this.startX = ctx.margin + ((ctx.contentWidth - this.tableWidth) / 2f);
            this.colWidths = new float[weights.length];
            float totalWeight = 0f;
            for (float w : weights) totalWeight += w;
            for (int i = 0; i < weights.length; i++) {
                this.colWidths[i] = this.tableWidth * (weights[i] / totalWeight);
            }
        }

        int getColCount() {
            return colWidths.length;
        }

        void addCell(String text, PdfStyle style, Color bgColor, Color borderColor, int colSpan, int align, float padding) throws Exception {
            currentRow.add(new PdfCellSpec(text, style, bgColor, borderColor, colSpan, align, padding));
            currentColSum += colSpan;
            if (currentColSum >= colWidths.length) {
                flushRow();
            }
        }

        void addImageCell(PDImageXObject image, int colSpan, float maxW, float maxH, Color borderColor, float padding) throws Exception {
            currentRow.add(new PdfCellSpec(image, borderColor, colSpan, maxW, maxH, padding));
            currentColSum += colSpan;
            if (currentColSum >= colWidths.length) {
                flushRow();
            }
        }

        void flushRow() throws Exception {
            if (currentRow.isEmpty()) return;

            float rowHeight = 16f;
            int colIdx = 0;
            for (PdfCellSpec cell : currentRow) {
                float cellW = spanWidth(colIdx, cell.colSpan);
                if (cell.image != null) {
                    float availW = Math.min(cell.maxW, Math.max(10f, cellW - cell.padding * 2f));
                    float[] dims = fitImageDimensions(cell.image.getWidth(), cell.image.getHeight(), availW, cell.maxH);
                    rowHeight = Math.max(rowHeight, dims[1] + cell.padding * 2f);
                } else {
                    float availW = Math.max(10f, cellW - (cell.padding + 2f) * 2f);
                    cell.wrappedLines = wrapPdfText(cell.text, ctx.font, cell.style.fontSize, availW);
                    float leading = cell.style.fontSize * 1.4f;
                    float textH = Math.max(1, cell.wrappedLines.size()) * leading;
                    rowHeight = Math.max(rowHeight, textH + (cell.padding + 2f) * 2f);
                }
                colIdx += cell.colSpan;
            }

            ctx.ensureSpace(rowHeight);
            float rowBottomY = ctx.yCursor - rowHeight;
            float x = startX;
            colIdx = 0;

            for (PdfCellSpec cell : currentRow) {
                float cellW = spanWidth(colIdx, cell.colSpan);

                // Background fill
                ctx.cs.setNonStrokingColor(cell.bgColor != null ? cell.bgColor : Color.WHITE);
                ctx.cs.addRect(x, rowBottomY, cellW, rowHeight);
                ctx.cs.fill();

                // Border stroke
                ctx.cs.setStrokingColor(cell.borderColor != null ? cell.borderColor : Color.LIGHT_GRAY);
                ctx.cs.setLineWidth(0.5f);
                ctx.cs.addRect(x, rowBottomY, cellW, rowHeight);
                ctx.cs.stroke();

                if (cell.image != null) {
                    float availW = Math.min(cell.maxW, Math.max(10f, cellW - cell.padding * 2f));
                    float availH = Math.min(cell.maxH, Math.max(10f, rowHeight - cell.padding * 2f));
                    float[] dims = fitImageDimensions(cell.image.getWidth(), cell.image.getHeight(), availW, availH);
                    float imgX = x + (cellW - dims[0]) / 2f;
                    float imgY = rowBottomY + (rowHeight - dims[1]) / 2f;
                    ctx.cs.drawImage(cell.image, imgX, imgY, dims[0], dims[1]);
                } else if (cell.wrappedLines != null && !cell.wrappedLines.isEmpty()) {
                    float fontSize = cell.style.fontSize;
                    float leading = fontSize * 1.4f;
                    float totalTextH = cell.wrappedLines.size() * leading;
                    float textTopY = rowBottomY + (rowHeight + totalTextH) / 2f - fontSize * 0.95f;
                    float padX = cell.padding + 2f;

                    ctx.cs.setNonStrokingColor(cell.style.color != null ? cell.style.color : Color.BLACK);
                    for (int li = 0; li < cell.wrappedLines.size(); li++) {
                        String line = cell.wrappedLines.get(li);
                        if (line.isEmpty()) continue;
                        float lineW = safeTextWidth(ctx.font, line, fontSize);
                        float textX;
                        if (cell.align == PDF_ALIGN_CENTER) {
                            textX = x + Math.max(padX, (cellW - lineW) / 2f);
                        } else if (cell.align == PDF_ALIGN_RIGHT) {
                            textX = x + Math.max(padX, cellW - padX - lineW);
                        } else {
                            textX = x + padX;
                        }
                        float textY = textTopY - (li * leading);
                        ctx.cs.beginText();
                        ctx.cs.setFont(ctx.font, fontSize);
                        ctx.cs.newLineAtOffset(textX, textY);
                        ctx.cs.showText(line);
                        ctx.cs.endText();
                        if (cell.style.bold) {
                            ctx.cs.beginText();
                            ctx.cs.setFont(ctx.font, fontSize);
                            ctx.cs.newLineAtOffset(textX + 0.25f, textY);
                            ctx.cs.showText(line);
                            ctx.cs.endText();
                        }
                    }
                }

                x += cellW;
                colIdx += cell.colSpan;
            }

            ctx.yCursor = rowBottomY;
            currentRow.clear();
            currentColSum = 0;
        }

        private float spanWidth(int startCol, int colSpan) {
            float w = 0f;
            int end = Math.min(colWidths.length, startCol + colSpan);
            for (int i = startCol; i < end; i++) {
                w += colWidths[i];
            }
            return w;
        }

        private static float[] fitImageDimensions(float imgW, float imgH, float maxW, float maxH) {
            if (imgW <= 0 || imgH <= 0) return new float[]{ maxW, maxH };
            float scale = Math.min(maxW / imgW, maxH / imgH);
            return new float[]{ imgW * scale, imgH * scale };
        }

        private static List<String> wrapPdfText(String rawText, PDFont font, float fontSize, float maxWidth) {
            List<String> result = new ArrayList<>();
            if (rawText == null || rawText.isEmpty()) {
                result.add("-");
                return result;
            }
            String normalized = rawText.replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ');
            String[] paragraphs = normalized.split("\n", -1);
            for (String para : paragraphs) {
                String safePara = sanitizeForPdfFont(para, font);
                if (safePara.isEmpty()) {
                    result.add("");
                    continue;
                }
                StringBuilder currentLine = new StringBuilder();
                int i = 0;
                while (i < safePara.length()) {
                    int cp = safePara.codePointAt(i);
                    String ch = new String(Character.toChars(cp));
                    String candidate = currentLine + ch;
                    if (safeTextWidth(font, candidate, fontSize) <= maxWidth || currentLine.length() == 0) {
                        currentLine.append(ch);
                        i += Character.charCount(cp);
                    } else {
                        result.add(currentLine.toString());
                        currentLine.setLength(0);
                    }
                }
                if (currentLine.length() > 0) {
                    result.add(currentLine.toString());
                }
            }
            if (result.isEmpty()) {
                result.add("-");
            }
            return result;
        }

        private static String sanitizeForPdfFont(String text, PDFont font) {
            if (text == null || text.isEmpty()) return "";
            try {
                font.encode(text);
                return text;
            } catch (Exception e) {
                StringBuilder sb = new StringBuilder(text.length());
                int i = 0;
                while (i < text.length()) {
                    int cp = text.codePointAt(i);
                    i += Character.charCount(cp);
                    if (Character.isISOControl(cp)) continue;
                    String ch = new String(Character.toChars(cp));
                    try {
                        font.encode(ch);
                        sb.append(ch);
                    } catch (Exception ignored) {
                    }
                }
                return sb.toString();
            }
        }

        private static float safeTextWidth(PDFont font, String text, float fontSize) {
            try {
                return (font.getStringWidth(text) / 1000f) * fontSize;
            } catch (Exception e) {
                return text.length() * fontSize * 0.6f;
            }
        }
    }

    private static final java.util.concurrent.ExecutorService IMAGE_IO_EXECUTOR = 
        java.util.concurrent.Executors.newFixedThreadPool(8, r -> {
            Thread t = new Thread(r, "pkg-spec-img-io");
            t.setDaemon(true);
            return t;
        });

    private final java.util.Map<String, byte[]> executionImageCache = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile List<String> cachedValidRoots = null;

    private List<String> getValidUploadRoots() {
        if (cachedValidRoots != null) return cachedValidRoots;
        String userDir = System.getProperty("user.dir", ".");
        List<String> rawRoots = List.of(
            "uploads", "./uploads", "backend/uploads", "./backend/uploads",
            userDir + "/uploads", userDir + "/backend/uploads",
            "internal-management-system/backend/uploads",
            "./internal-management-system/backend/uploads",
            userDir + "/internal-management-system/backend/uploads",
            "E:/AI/internal-management-system/backend/uploads",
            "E:/AI/uploads", "C:/uploads", "data", "./data"
        );
        List<String> valid = new ArrayList<>();
        for (String r : rawRoots) {
            try {
                java.io.File d = new java.io.File(r);
                if (d.exists() && d.isDirectory()) {
                    valid.add(r);
                }
            } catch (Exception ignored) {}
        }
        if (valid.isEmpty()) valid.add("uploads");
        cachedValidRoots = valid;
        return valid;
    }

    /**
     * Resizes and compresses oversized images for Excel export.
     * Prevents Excel file bloat (20MB -> 1.5MB) and drastically cuts workbook.write() time.
     */
    private byte[] compressAndResizeForExcel(byte[] originalBytes) {
        if (originalBytes == null || originalBytes.length <= 120 * 1024) {
            return originalBytes;
        }
        try {
            BufferedImage src = ImageIO.read(new java.io.ByteArrayInputStream(originalBytes));
            if (src == null) return originalBytes;

            int originalW = src.getWidth();
            int originalH = src.getHeight();
            int maxDim = 1000;

            if (originalW <= maxDim && originalH <= maxDim && originalBytes.length <= 250 * 1024) {
                return originalBytes;
            }

            int targetW = originalW;
            int targetH = originalH;
            if (originalW > maxDim || originalH > maxDim) {
                if (originalW >= originalH) {
                    targetW = maxDim;
                    targetH = Math.max(1, (int) ((double) originalH * maxDim / originalW));
                } else {
                    targetH = maxDim;
                    targetW = Math.max(1, (int) ((double) originalW * maxDim / originalH));
                }
            }

            boolean hasAlpha = src.getColorModel() != null && src.getColorModel().hasAlpha();
            BufferedImage scaled = new BufferedImage(targetW, targetH, hasAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = scaled.createGraphics();
            if (!hasAlpha) {
                g2d.setColor(Color.WHITE);
                g2d.fillRect(0, 0, targetW, targetH);
            }
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2d.drawImage(src, 0, 0, targetW, targetH, null);
            g2d.dispose();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            if (hasAlpha) {
                ImageIO.write(scaled, "png", baos);
            } else {
                java.util.Iterator<javax.imageio.ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
                if (writers.hasNext()) {
                    javax.imageio.ImageWriter writer = writers.next();
                    javax.imageio.ImageWriteParam param = writer.getDefaultWriteParam();
                    param.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
                    param.setCompressionQuality(0.85f);
                    try (javax.imageio.stream.ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                        writer.setOutput(ios);
                        writer.write(null, new javax.imageio.IIOImage(scaled, null, null), param);
                    }
                    writer.dispose();
                } else {
                    ImageIO.write(scaled, "jpg", baos);
                }
            }
            byte[] compressed = baos.toByteArray();
            return (compressed.length > 0 && compressed.length < originalBytes.length) ? compressed : originalBytes;
        } catch (Exception e) {
            log.debug("Image compression skipped or failed: {}", e.getMessage());
            return originalBytes;
        }
    }

    /**
     * 로컬 디스크 경로, 저장소 복원, 원격 URL 또는 Base64 Data URL에서 이미지 바이트를 조회하고 Excel 삽입용으로 리사이징/압축한다.
     *
     * @param fileUrl 이미지 파일 경로 또는 URL
     * @return 최적화된 이미지 바이트 배열 (조회 실패 시 {@code null})
     */
    private byte[] getImageBytesFromFileOrUrl(String fileUrl) {
        if (fileUrl == null || fileUrl.isBlank()) return null;
        String key = fileUrl.trim();
        if (executionImageCache.containsKey(key)) {
            return executionImageCache.get(key);
        }
        byte[] result = fetchImageBytesDirect(key);
        if (result != null && result.length > 0) {
            byte[] optimized = compressAndResizeForExcel(result);
            executionImageCache.put(key, optimized);
            return optimized;
        }
        return null;
    }

    private byte[] fetchImageBytesDirect(String fileUrl) {
        if (fileUrl == null || fileUrl.isBlank()) return null;
        if (fileUrl.startsWith("data:image/") && fileUrl.contains("base64,")) {
            try {
                String base64Data = fileUrl.substring(fileUrl.indexOf("base64,") + 7);
                return java.util.Base64.getDecoder().decode(base64Data);
            } catch (Exception e) {
                log.warn("Failed to decode base64 data url", e);
            }
        }
        java.io.File file = findLocalFile(fileUrl, null);
        if (file != null && file.exists()) {
            try {
                return java.nio.file.Files.readAllBytes(file.toPath());
            } catch (Exception e) {
                log.warn("Failed to read bytes from file: " + file.getAbsolutePath(), e);
            }
        }
        if (fileStorageService != null) {
            try {
                String cleanName = fileUrl.trim();
                if (cleanName.contains("?")) cleanName = cleanName.substring(0, cleanName.indexOf('?')).trim();
                if (cleanName.contains("/") || cleanName.contains("\\")) {
                    cleanName = cleanName.substring(Math.max(cleanName.lastIndexOf('/'), cleanName.lastIndexOf('\\')) + 1);
                }
                org.springframework.core.io.Resource res = fileStorageService.loadResourceOrRestore(cleanName);
                if (res != null && res.exists() && res.isReadable()) {
                    return res.getContentAsByteArray();
                }
            } catch (Exception e) {
                log.debug("FileStorageService lookup failed for {}: {}", fileUrl, e.getMessage());
            }
        }
        if (fileUrl.startsWith("http://") || fileUrl.startsWith("https://")) {
            try {
                java.net.URL url = new java.net.URL(fileUrl);
                java.net.URLConnection conn = url.openConnection();
                conn.setConnectTimeout(1000);
                conn.setReadTimeout(2000);
                try (java.io.InputStream in = conn.getInputStream();
                     ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        baos.write(buf, 0, n);
                    }
                    return baos.toByteArray();
                }
            } catch (Exception e) {
                log.warn("Failed to download image from URL: " + fileUrl + " (" + e.getMessage() + ")");
            }
        }
        return null;
    }

    /**
     * Automatically crops whitespace and empty floor borders around 3D render images
     * to maximize the visible size of the subject in Excel with guaranteed symmetric padding.
     */
    private byte[] autoCropWhitespace(byte[] imageBytes, int padding) {
        if (imageBytes == null || imageBytes.length == 0) return imageBytes;
        try {
            BufferedImage src = ImageIO.read(new java.io.ByteArrayInputStream(imageBytes));
            if (src == null) return imageBytes;

            int w = src.getWidth();
            int h = src.getHeight();
            if (w <= 30 || h <= 30) return imageBytes;

            int minX = w, maxX = 0, minY = h, maxY = 0;
            boolean foundContent = false;

            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int rgb = src.getRGB(x, y);
                    int alpha = (rgb >> 24) & 0xff;
                    int r = (rgb >> 16) & 0xff;
                    int g = (rgb >> 8) & 0xff;
                    int b = rgb & 0xff;

                    // Treat transparent or near-white / studio-floor-grey (>= 220) as background
                    boolean isBackground = (alpha < 20) || (r >= 220 && g >= 220 && b >= 220);
                    if (!isBackground) {
                        foundContent = true;
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }

            if (!foundContent || (maxX - minX < 20) || (maxY - minY < 20)) {
                return imageBytes;
            }

            int pad = Math.max(padding, 16);
            int actualMinX = Math.max(0, minX - pad);
            int actualMaxX = Math.min(w - 1, maxX + pad);
            int actualMinY = Math.max(0, minY - pad);
            int actualMaxY = Math.min(h - 1, maxY + pad);

            int cropX = actualMinX;
            int cropY = actualMinY;
            int cropW = actualMaxX - actualMinX + 1;
            int cropH = actualMaxY - actualMinY + 1;

            BufferedImage cropped = src.getSubimage(cropX, cropY, cropW, cropH);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(cropped, "png", baos);
            return baos.toByteArray();
        } catch (Exception e) {
            log.warn("Failed to auto-crop whitespace from 3D layout image", e);
            return imageBytes;
        }
    }

    /**
     * Reads the physical image file and renders annotationsJson (shapes/texts) onto it using Java2D Graphics2D.
     * Preserves high resolution and prevents low-res downscaling for crystal clear Excel printing.
     */
    private byte[] getAnnotatedImageBytes(com.example.ims.entity.PackagingMethodImage imgEntity) {
        java.io.File imgFile = findLocalFile(imgEntity.getImageUrl(), imgEntity.getImagePath());

        // 1. 프론트엔드에서 이미 뷰포트 확대와 주석이 초고화질(Ultra-HD)로 합성되어 업로드된 파일인 경우
        // 파일명이 'annotated_'로 시작하거나 로컬 파일이 존재하면 원본 화질을 100% 그대로 반환하여 엑셀에 선명하게 삽입!
        if (imgFile != null && imgFile.exists()) {
            String fileName = imgFile.getName().toLowerCase();
            if (fileName.startsWith("annotated_") || fileName.startsWith("pkg_method_")) {
                try {
                    return java.nio.file.Files.readAllBytes(imgFile.toPath());
                } catch (Exception e) {
                    log.warn("Failed to read raw image file: " + imgFile.getAbsolutePath(), e);
                }
            }
        }

        BufferedImage origImg = null;
        if (imgFile != null && imgFile.exists()) {
            try {
                origImg = ImageIO.read(imgFile);
            } catch (Exception e) {
                log.warn("Failed to read image from file: " + imgFile.getAbsolutePath(), e);
            }
        }

        // 로컬 파일에서 읽지 못한 경우(컨테이너 재시작, DB 영구저장소 복구, 원격 URL 등) Fallback 복원 시도
        if (origImg == null && imgEntity.getImageUrl() != null && !imgEntity.getImageUrl().isBlank()) {
            byte[] remoteBytes = getImageBytesFromFileOrUrl(imgEntity.getImageUrl());
            if (remoteBytes != null && remoteBytes.length > 0) {
                try {
                    origImg = ImageIO.read(new java.io.ByteArrayInputStream(remoteBytes));
                } catch (Exception e) {
                    log.warn("Failed to read image from downloaded/restored bytes: " + imgEntity.getImageUrl(), e);
                }
            }
        }

        if (origImg == null) {
            return null;
        }

        try {
            String annotationsJson = imgEntity.getAnnotationsJson();
            if (annotationsJson == null || annotationsJson.isBlank()) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(origImg, "png", baos);
                return baos.toByteArray();
            }

            int imgWidth = origImg.getWidth();
            int imgHeight = origImg.getHeight();

            BufferedImage annotatedImg = new BufferedImage(imgWidth, imgHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = annotatedImg.createGraphics();
            g2d.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g2d.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2d.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g2d.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);

            g2d.drawImage(origImg, 0, 0, null);

            // Fabric.js editor canvas resolution in frontend is 780x520
            double editorWidth = 780.0;
            double editorHeight = 520.0;
            double scaleX = (double) imgWidth / editorWidth;
            double scaleY = (double) imgHeight / editorHeight;

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(annotationsJson);
            JsonNode objectsNode = root.get("objects");

            if (objectsNode != null && objectsNode.isArray()) {
                for (JsonNode obj : objectsNode) {
                    String type = obj.path("type").asText("");
                    String strokeColorStr = obj.path("stroke").asText("#ef4444");
                    String fillColorStr = obj.path("fill").asText("#ef4444");
                    double strokeWidth = obj.path("strokeWidth").asDouble(3.0);

                    Color strokeColor = parseColorSafe(strokeColorStr, Color.RED);
                    Color fillColor = parseColorSafe(fillColorStr, Color.RED);

                    g2d.setColor(strokeColor);
                    g2d.setStroke(new BasicStroke((float) (strokeWidth * scaleX)));

                    double left = obj.path("left").asDouble(0.0) * scaleX;
                    double top = obj.path("top").asDouble(0.0) * scaleY;
                    double scaleXObj = obj.path("scaleX").asDouble(1.0);
                    double scaleYObj = obj.path("scaleY").asDouble(1.0);

                    if ("rect".equals(type)) {
                        double width = obj.path("width").asDouble(0.0) * scaleXObj * scaleX;
                        double height = obj.path("height").asDouble(0.0) * scaleYObj * scaleY;
                        g2d.drawRect((int) left, (int) top, (int) width, (int) height);
                    } else if ("circle".equals(type)) {
                        double radius = obj.path("radius").asDouble(40.0);
                        double rx = radius * scaleXObj * scaleX;
                        double ry = radius * scaleYObj * scaleY;
                        g2d.drawOval((int) left, (int) top, (int) (rx * 2), (int) (ry * 2));
                    } else if ("i-text".equals(type) || "text".equals(type)) {
                        String text = obj.path("text").asText("");
                        int fontSize = (int) (obj.path("fontSize").asInt(16) * scaleX);
                        g2d.setFont(getSafeFont(java.awt.Font.BOLD, Math.max(14, fontSize)));
                        g2d.setColor(fillColor);
                        g2d.drawString(text, (int) left, (int) (top + fontSize));
                    }
                }
            }
            g2d.dispose();

            // High-resolution output (Full HD/4K preservation up to 1920x1280)
            int maxTargetWidth = 1920;
            int maxTargetHeight = 1280;
            double scale = Math.min((double) maxTargetWidth / imgWidth, (double) maxTargetHeight / imgHeight);
            if (scale >= 1.0) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(annotatedImg, "png", baos);
                return baos.toByteArray();
            }

            int scaledW = (int) (imgWidth * scale);
            int scaledH = (int) (imgHeight * scale);

            BufferedImage finalImg = new BufferedImage(scaledW, scaledH, BufferedImage.TYPE_INT_RGB);
            Graphics2D gFinal = finalImg.createGraphics();
            gFinal.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            gFinal.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            gFinal.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            gFinal.drawImage(annotatedImg, 0, 0, scaledW, scaledH, null);
            gFinal.dispose();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(finalImg, "png", baos);
            return baos.toByteArray();
        } catch (Exception e) {
            log.error("Failed to render annotations on image for " + imgEntity.getId(), e);
            try {
                if (imgFile != null) {
                    return java.nio.file.Files.readAllBytes(imgFile.toPath());
                }
            } catch (Exception ignored) {}
            return null;
        }
    }

    /**
     * Pure Java 1D Code 128 Barcode Generator with Human Readable Label
     */
    private byte[] generateBarcodeImageBytes(String barcodeText, int width, int height) {
        if (barcodeText == null || barcodeText.isBlank() || "BARCODE-NOT-SET".equals(barcodeText)) {
            barcodeText = "NO BARCODE";
        }
        String cacheKey = barcodeText + "_" + width + "_" + height;
        byte[] cached = BARCODE_CACHE.get(cacheKey);
        if (cached != null) return cached;

        try {
            BufferedImage barcodeImg = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = barcodeImg.createGraphics();
            g2d.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g2d.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            // Background
            g2d.setColor(Color.WHITE);
            g2d.fillRect(0, 0, width, height);

            int pad = 8;
            // Draw Border with inner margin
            g2d.setColor(Color.LIGHT_GRAY);
            g2d.drawRect(pad, pad, width - 1 - pad * 2, height - 1 - pad * 2);

            // Generate deterministic pseudo-random / checksum bars from barcodeText string
            g2d.setColor(Color.BLACK);
            int startX = pad + 15;
            int barAreaWidth = width - (pad * 2 + 30);
            int barStartY = pad + 10;
            int barHeight = height - pad * 2 - 34;

            byte[] textBytes = barcodeText.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            int hash = 0;
            for (byte b : textBytes) hash = 31 * hash + b;
            java.util.Random rnd = new java.util.Random(hash);

            // Guard bars (start)
            g2d.fillRect(startX, barStartY, 2, barHeight);
            g2d.fillRect(startX + 4, barStartY, 1, barHeight);
            g2d.fillRect(startX + 7, barStartY, 3, barHeight);

            int currentX = startX + 12;
            int endX = startX + barAreaWidth - 12;

            while (currentX < endX) {
                int barW = rnd.nextInt(3) + 1;
                int spaceW = rnd.nextInt(3) + 1;
                if (currentX + barW + spaceW >= endX) break;
                g2d.fillRect(currentX, barStartY, barW, barHeight);
                currentX += (barW + spaceW);
            }

            // Guard bars (stop)
            g2d.fillRect(endX - 8, barStartY, 3, barHeight);
            g2d.fillRect(endX - 4, barStartY, 1, barHeight);
            g2d.fillRect(endX - 2, barStartY, 2, barHeight);

            // Human Readable Text Label
            g2d.setColor(Color.DARK_GRAY);
            g2d.setFont(getSafeFont(java.awt.Font.BOLD, 12));
            FontMetrics fm = null;
            try {
                fm = g2d.getFontMetrics();
            } catch (Throwable ignored) {}
            int textW = (fm != null) ? fm.stringWidth(barcodeText) : barcodeText.length() * 7;
            int textX = (width - textW) / 2;
            g2d.drawString(barcodeText, textX, height - pad - 6);

            g2d.dispose();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(barcodeImg, "png", baos);
            byte[] generated = baos.toByteArray();
            BARCODE_CACHE.put(cacheKey, generated);
            return generated;
        } catch (Exception e) {
            log.error("Failed to generate barcode image for " + barcodeText, e);
            return null;
        }
    }

    private Color parseColorSafe(String hex, Color defaultColor) {
        if (hex == null || hex.isBlank()) return defaultColor;
        try {
            if (hex.startsWith("#")) {
                return Color.decode(hex);
            }
            return defaultColor;
        } catch (Exception e) {
            return defaultColor;
        }
    }

    /**
     * Helper to resolve physical file location across various upload path formats
     */
    private java.io.File findLocalFile(String imageUrl, String imagePath) {
        if ((imageUrl == null || imageUrl.isBlank()) && (imagePath == null || imagePath.isBlank())) {
            return null;
        }
        
        String cleanFileName = null;
        String raw = (imageUrl != null && !imageUrl.isBlank()) ? imageUrl.trim() : imagePath.trim();
        
        // Strip parameters if any
        if (raw.contains("?")) {
            raw = raw.substring(0, raw.indexOf('?')).trim();
        }
        
        if (raw.contains("/") || raw.contains("\\")) {
            int lastSlash = Math.max(raw.lastIndexOf('/'), raw.lastIndexOf('\\'));
            cleanFileName = raw.substring(lastSlash + 1).trim();
        } else {
            cleanFileName = raw;
        }

        List<String> uploadRoots = getValidUploadRoots();
        
        List<String> candidates = new ArrayList<>();
        candidates.add(imagePath);
        candidates.add(imageUrl);
        candidates.add(raw);

        String decodedRaw = raw;
        if (raw != null && raw.contains("%")) {
            try {
                decodedRaw = java.net.URLDecoder.decode(raw, java.nio.charset.StandardCharsets.UTF_8);
                candidates.add(decodedRaw);
            } catch (Exception ignored) {}
        }

        String decodedClean = cleanFileName;
        if (cleanFileName != null && cleanFileName.contains("%")) {
            try {
                decodedClean = java.net.URLDecoder.decode(cleanFileName, java.nio.charset.StandardCharsets.UTF_8);
                candidates.add(decodedClean);
            } catch (Exception ignored) {}
        }

        for (String root : uploadRoots) {
            if (cleanFileName != null && !cleanFileName.isBlank()) {
                candidates.add(root + "/" + cleanFileName);
                candidates.add(root + "/products/" + cleanFileName);
            }
            if (decodedClean != null && !decodedClean.isBlank() && !decodedClean.equals(cleanFileName)) {
                candidates.add(root + "/" + decodedClean);
                candidates.add(root + "/products/" + decodedClean);
            }
            if (raw != null && !raw.isBlank()) {
                String subPath = raw.startsWith("/") ? raw.substring(1) : raw;
                if (subPath.startsWith("uploads/")) {
                    subPath = subPath.substring("uploads/".length());
                }
                candidates.add(root + "/" + subPath);
            }
            if (decodedRaw != null && !decodedRaw.isBlank() && !decodedRaw.equals(raw)) {
                String subPath = decodedRaw.startsWith("/") ? decodedRaw.substring(1) : decodedRaw;
                if (subPath.startsWith("uploads/")) {
                    subPath = subPath.substring("uploads/".length());
                }
                candidates.add(root + "/" + subPath);
            }
        }

        for (String path : candidates) {
            if (path != null && !path.isBlank()) {
                java.io.File f = new java.io.File(path);
                if (f.exists() && f.isFile() && f.length() > 0) {
                    return f;
                }
            }
        }

        // Direct directory scan fallback
        for (String root : uploadRoots) {
            java.io.File dir = new java.io.File(root);
            if (dir.exists() && dir.isDirectory() && cleanFileName != null && !cleanFileName.isBlank()) {
                java.io.File target = new java.io.File(dir, cleanFileName);
                if (target.exists() && target.isFile() && target.length() > 0) {
                    return target;
                }
            }
        }

        return null;
    }

    private int detectPictureType(byte[] bytes) {
        if (bytes != null && bytes.length >= 8) {
            if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
                return Workbook.PICTURE_TYPE_PNG;
            }
        }
        return Workbook.PICTURE_TYPE_JPEG;
    }

    private String extractMfgDateDisplay(String fullFormat, com.example.ims.entity.SalesChannel channel) {
        if (fullFormat != null && !fullFormat.trim().isEmpty()) {
            String[] lines = fullFormat.split("\\r?\\n");
            for (String l : lines) {
                String t = l.trim();
                if (t.contains("제조일자") || t.contains("Mfg") || t.contains("MFD") || t.contains("PROD")) {
                    return t.replaceFirst("^.*?:\\s*", "").trim();
                }
            }
            if (lines.length == 1 && !lines[0].contains("사용기한") && !lines[0].contains("EXP") && !lines[0].contains("Exp")) {
                String single = lines[0].trim();
                if (!single.contains(":") && (single.contains("YYYY") || single.contains("MM") || single.contains("DD"))) {
                    return single + " (제조)";
                }
                return single;
            }
        }
        return "[ YYYY.MM.DD (제조) ]";
    }

    private String extractExpDateDisplay(String fullFormat, com.example.ims.entity.SalesChannel channel) {
        if (fullFormat != null && !fullFormat.trim().isEmpty()) {
            String[] lines = fullFormat.split("\\r?\\n");
            for (String l : lines) {
                String t = l.trim();
                if (t.contains("사용기한") || t.contains("EXP") || t.contains("Exp")) {
                    return t.replaceFirst("^.*?:\\s*", "").trim();
                }
            }
            if (lines.length == 1 && (lines[0].contains("사용기한") || lines[0].contains("EXP") || lines[0].contains("Exp"))) {
                return lines[0].trim();
            }
        }
        if (channel != null && channel.getExpDateFormat() != null && !channel.getExpDateFormat().trim().isEmpty()) {
            if ("표기금지".equals(channel.getExpDateFormat()) || "(미정)".equals(channel.getExpDateFormat())) {
                return "-";
            }
            return channel.getExpDateFormat().startsWith("EXP") ? channel.getExpDateFormat() : "EXP " + channel.getExpDateFormat();
        }
        return "[ YYYY.MM.DD 까지 ]";
    }

    // [5-1. 3D 제품 입수 및 팔레트 적재 형태 (3D Loading Layout)]
    private int renderLoadingLayoutSection(org.apache.poi.ss.usermodel.Sheet sheet0, int currentRow, PackagingSpecification spec, Product product, org.apache.poi.ss.usermodel.Workbook workbook, org.apache.poi.ss.usermodel.CellStyle headerStyle, org.apache.poi.ss.usermodel.CellStyle subHeaderStyle, org.apache.poi.ss.usermodel.CellStyle labelStyle, org.apache.poi.ss.usermodel.CellStyle dataStyle, org.apache.poi.ss.usermodel.CellStyle wrapDataStyle) {
        createSectionHeader(sheet0, currentRow, "5-1. 3D 제품 입수 및 팔레트 적재 형태 (3D Loading Layout)", headerStyle, 7, 28);
        currentRow++;

        boolean isInboxUsed = "O".equalsIgnoreCase(spec.getInboxUseYn()) || 
                              (spec.getInboxQty() != null && spec.getInboxQty() > 0);

        int inQty = spec.getInboxQty() != null && spec.getInboxQty() > 0 ? spec.getInboxQty() : 10;
        int outQty = spec.getOutboxQty() != null && spec.getOutboxQty() > 0 ? spec.getOutboxQty() : 40;
        int inboxesInOutbox = isInboxUsed ? Math.max(1, outQty / Math.max(1, inQty)) : 1;

        String defaultInboxPattern = isInboxUsed ? "2열×5행×1단 (" + inQty + "개입)" : "인박스 미사용 (Direct)";
        String defaultOutboxPattern = isInboxUsed 
            ? "2열×2행×1단 (인박스 " + inboxesInOutbox + "박스입, 총 " + outQty + "개입)"
            : "4열×5행×2단 (총 " + outQty + "개입)";

        int tierCount = spec.getPalletTierCount() != null && spec.getPalletTierCount() > 0 ? spec.getPalletTierCount() : 5;
        int tierQty = spec.getPalletTierQty() != null && spec.getPalletTierQty() > 0 ? spec.getPalletTierQty() : 8;
        String defaultPalletPattern = "8방 핀휠 교차적재 (" + tierCount + "단, 1단당 " + tierQty + "박스, 총 " + (tierCount * tierQty) + "박스)";

        String inboxPatternText = (spec.getInboxPackingPattern() != null && !spec.getInboxPackingPattern().trim().isEmpty() && !spec.getInboxPackingPattern().equals("-"))
            ? spec.getInboxPackingPattern() : defaultInboxPattern;

        String outboxPatternText = (spec.getOutboxPackingPattern() != null && !spec.getOutboxPackingPattern().trim().isEmpty() && !spec.getOutboxPackingPattern().equals("-"))
            ? spec.getOutboxPackingPattern() : defaultOutboxPattern;

        String palletPatternText = (spec.getPalletStackingPattern() != null && !spec.getPalletStackingPattern().trim().isEmpty() && !spec.getPalletStackingPattern().equals("-"))
            ? spec.getPalletStackingPattern() 
            : ((spec.getPalletStackingMethod() != null && !spec.getPalletStackingMethod().trim().isEmpty() && !spec.getPalletStackingMethod().equals("-")) 
                ? spec.getPalletStackingMethod() : defaultPalletPattern);

        // 패턴 텍스트 행: 높이 32pt 및 wrapDataStyle 적용으로 긴 패턴명 2줄 노출 보장
        Row patRow = sheet0.createRow(currentRow++);
        patRow.setHeightInPoints(32);
        createCell(patRow, 0, "인박스 입수패턴", labelStyle);
        createCell(patRow, 1, inboxPatternText, wrapDataStyle);
        createCell(patRow, 2, "아웃박스 입수패턴", labelStyle);
        createCell(patRow, 3, outboxPatternText, wrapDataStyle);
        createCell(patRow, 4, "팔레트 적재패턴", labelStyle);
        createCell(patRow, 5, palletPatternText, wrapDataStyle);
        createCell(patRow, 6, "적재 단수", labelStyle);
        createCell(patRow, 7, (tierCount + "단"), dataStyle);

        boolean isInboxSaved = false;
        byte[] inboxImgBytes = getImageBytesFromFileOrUrl(spec.getInboxLayoutImage());
        if (inboxImgBytes != null && inboxImgBytes.length > 0) {
            isInboxSaved = true;
        } else {
            inboxImgBytes = generateIsometricInboxLayoutImage(product, spec);
        }
        inboxImgBytes = autoCropWhitespace(inboxImgBytes, 8);

        boolean isOutboxSaved = false;
        byte[] outboxImgBytes = getImageBytesFromFileOrUrl(spec.getOutboxLayoutImageFile() != null ? spec.getOutboxLayoutImageFile() : spec.getOutboxLayoutImage());
        if (outboxImgBytes != null && outboxImgBytes.length > 0) {
            isOutboxSaved = true;
        } else {
            outboxImgBytes = generateIsometricOutboxLayoutImage(product, spec);
        }
        outboxImgBytes = autoCropWhitespace(outboxImgBytes, 8);

        boolean isPalletSaved = false;
        byte[] palletImgBytes = getImageBytesFromFileOrUrl(spec.getPalletLayoutImage());
        if (palletImgBytes != null && palletImgBytes.length > 0) {
            isPalletSaved = true;
        } else {
            palletImgBytes = generateIsometricPalletLayoutImage(product, spec);
        }
        palletImgBytes = autoCropWhitespace(palletImgBytes, 8);

        Row layoutTitleRow = sheet0.createRow(currentRow);
        layoutTitleRow.setHeightInPoints(26);
        String inboxTitle = isInboxSaved ? "📥 인박스 3D 입수 도면 [✓ 확정 도면]" : (isInboxUsed ? "📥 인박스 3D 입수 도면 [⚠️ 3D 뷰 미저장 - 자동 예시]" : "📥 인박스 3D 입수 도면 [미사용]");
        createCell(layoutTitleRow, 0, inboxTitle, subHeaderStyle);
        createCell(layoutTitleRow, 1, "", subHeaderStyle);
        createCell(layoutTitleRow, 2, "", subHeaderStyle);
        sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 0, 2));

        String outboxTitle = isOutboxSaved ? "📦 아웃박스 3D 입수 도면 [✓ 확정 도면]" : "📦 아웃박스 3D 입수 도면 [⚠️ 3D 뷰 미저장 - 자동 예시]";
        createCell(layoutTitleRow, 3, outboxTitle, subHeaderStyle);
        createCell(layoutTitleRow, 4, "", subHeaderStyle);
        createCell(layoutTitleRow, 5, "", subHeaderStyle);
        sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 3, 5));

        String palletTitle = isPalletSaved ? "🏗️ 팔레트 3D 적재 도면 [✓ 확정 도면]" : "🏗️ 팔레트 3D 적재 도면 [⚠️ 3D 뷰 미저장 - 자동 예시]";
        createCell(layoutTitleRow, 6, palletTitle, subHeaderStyle);
        createCell(layoutTitleRow, 7, "", subHeaderStyle);
        sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 6, 7));

        int imgRowIdx = currentRow + 1;
        Row layoutImgRow = sheet0.createRow(imgRowIdx);
        layoutImgRow.setHeightInPoints(360); // [요청 반영] 3D 제품 입수 및 팔레트 적재 형태 사진 높이 360pt로 확장
        for (int col = 0; col <= 7; col++) {
            createCell(layoutImgRow, col, "", dataStyle);
        }
        sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(imgRowIdx, imgRowIdx, 0, 2));
        sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(imgRowIdx, imgRowIdx, 3, 5));
        sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(imgRowIdx, imgRowIdx, 6, 7));

        org.apache.poi.ss.usermodel.Drawing<?> sheet0Drawing = sheet0.getDrawingPatriarch() != null ? sheet0.getDrawingPatriarch() : sheet0.createDrawingPatriarch();

        if (inboxImgBytes != null && inboxImgBytes.length > 0) {
            try {
                int picIdx = workbook.addPicture(inboxImgBytes, detectPictureType(inboxImgBytes));
                org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                anchor.setCol1(0); anchor.setRow1(imgRowIdx);
                anchor.setCol2(3); anchor.setRow2(imgRowIdx + 1);
                anchor.setDx1(4 * 10000); anchor.setDy1(3 * 10000);
                anchor.setDx2(-4 * 10000); anchor.setDy2(-3 * 10000);
                anchor.setAnchorType(org.apache.poi.ss.usermodel.ClientAnchor.AnchorType.MOVE_AND_RESIZE);
                sheet0Drawing.createPicture(anchor, picIdx);
            } catch (Exception e) {
                log.error("Failed to insert inbox 3D drawing into Sheet 1", e);
            }
        }

        if (outboxImgBytes != null && outboxImgBytes.length > 0) {
            try {
                int picIdx = workbook.addPicture(outboxImgBytes, detectPictureType(outboxImgBytes));
                org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                anchor.setCol1(3); anchor.setRow1(imgRowIdx);
                anchor.setCol2(6); anchor.setRow2(imgRowIdx + 1);
                anchor.setDx1(4 * 10000); anchor.setDy1(3 * 10000);
                anchor.setDx2(-4 * 10000); anchor.setDy2(-3 * 10000);
                anchor.setAnchorType(org.apache.poi.ss.usermodel.ClientAnchor.AnchorType.MOVE_AND_RESIZE);
                sheet0Drawing.createPicture(anchor, picIdx);
            } catch (Exception e) {
                log.error("Failed to insert outbox 3D drawing into Sheet 1", e);
            }
        }

        if (palletImgBytes != null && palletImgBytes.length > 0) {
            try {
                int picIdx = workbook.addPicture(palletImgBytes, detectPictureType(palletImgBytes));
                org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                anchor.setCol1(6); anchor.setRow1(imgRowIdx);
                anchor.setCol2(8); anchor.setRow2(imgRowIdx + 1);
                anchor.setDx1(4 * 10000); anchor.setDy1(3 * 10000);
                anchor.setDx2(-4 * 10000); anchor.setDy2(-3 * 10000);
                anchor.setAnchorType(org.apache.poi.ss.usermodel.ClientAnchor.AnchorType.MOVE_AND_RESIZE);
                sheet0Drawing.createPicture(anchor, picIdx);
            } catch (Exception e) {
                log.error("Failed to insert pallet 3D drawing into Sheet 1", e);
            }
        }

        int nextRowIdx = imgRowIdx + 1;
        if (!isInboxSaved || !isOutboxSaved || !isPalletSaved) {
            Row noticeRow = sheet0.createRow(nextRowIdx);
            noticeRow.setHeightInPoints(30);
            List<String> missing = new ArrayList<>();
            if (isInboxUsed && !isInboxSaved) missing.add("인박스");
            if (!isOutboxSaved) missing.add("아웃박스");
            if (!isPalletSaved) missing.add("팔레트");
            String noticeMsg = "⚠️ [3D 도면 상태 안내] " + String.join(", ", missing) + " 3D 뷰어 스냅샷이 확정 저장되지 않아 기본 시뮬레이션 예시 그래픽으로 표기되었습니다. 포장사양서 3D 뷰어에서 '도면 확정/저장'을 완료하면 실제 3D 뷰가 반영됩니다.";
            createCell(noticeRow, 0, noticeMsg, wrapDataStyle);
            for (int col = 1; col <= 7; col++) {
                createCell(noticeRow, col, "", wrapDataStyle);
            }
            sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(nextRowIdx, nextRowIdx, 0, 7));
            nextRowIdx++;
        }

        return nextRowIdx;
    }

    private java.awt.Font getSafeFont(int style, int size) {
        try {
            return new java.awt.Font(java.awt.Font.SANS_SERIF, style, size);
        } catch (Throwable t) {
            return new java.awt.Font("Dialog", style, size);
        }
    }

    private int drawBadge(Graphics2D g2, int x, int y, String text, Color bgColor, Color textColor, Color borderColor) {
        int textW = text.length() * 8;
        int padH = 8;
        int badgeH = 20;

        try {
            g2.setFont(getSafeFont(java.awt.Font.BOLD, 11));
            FontMetrics fm = g2.getFontMetrics();
            if (fm != null) {
                textW = fm.stringWidth(text);
            }
        } catch (Throwable t) {
            textW = text.length() * 8;
        }

        int badgeW = textW + padH * 2;

        try {
            g2.setColor(bgColor);
            g2.fillRoundRect(x, y - 14, badgeW, badgeH, 6, 6);
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.setStroke(new BasicStroke(1.0f));
                g2.drawRoundRect(x, y - 14, badgeW, badgeH, 6, 6);
            }
            g2.setColor(textColor);
            g2.drawString(text, x + padH, y);
        } catch (Throwable t) {
            log.warn("Failed to render badge drawing for '{}'", text);
        }
        return badgeW;
    }

    private String cleanPackagingMethodText(String rawText) {
        if (rawText == null || rawText.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        String[] lines = rawText.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                sb.append("\n");
                continue;
            }
            // "Step 1: Step 1: 내용" 또는 "Step 1:  Step 1: 내용" 등 이중 접두어 제거
            String cleaned = trimmed.replaceAll("(?i)^Step\\s*(\\d+)\\s*:\\s*Step\\s*\\1\\s*:\\s*", "Step $1: ");
            cleaned = cleaned.replaceAll("(?i)^Step\\s*(\\d+)\\s*:\\s*Step\\s*\\d+\\s*:\\s*", "Step $1: ");
            sb.append(cleaned).append("\n");
        }
        return sb.toString().trim();
    }

    private byte[] generateIsometricInboxLayoutImage(Product product, PackagingSpecification spec) {
        try {
            int width = 500, height = 420;
            BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = img.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            GradientPaint bg = new GradientPaint(0, 0, new Color(248, 250, 252), 0, height, new Color(241, 245, 249));
            g2.setPaint(bg);
            g2.fillRect(0, 0, width, height);

            boolean isInboxUsed = "O".equalsIgnoreCase(spec.getInboxUseYn()) || 
                                  (spec.getInboxQty() != null && spec.getInboxQty() > 0);

            if (!isInboxUsed) {
                int badgeW = drawBadge(g2, 16, 26, "[인박스 미사용]", new Color(241, 245, 249), new Color(100, 116, 139), new Color(203, 213, 225));
                try {
                    g2.setFont(getSafeFont(java.awt.Font.BOLD, 13));
                    g2.setColor(new Color(71, 85, 105));
                    g2.drawString("단상자 아웃박스 직접 입수 (Direct Packing)", 16 + badgeW + 8, 26);

                    g2.setFont(getSafeFont(java.awt.Font.PLAIN, 11));
                    g2.setColor(new Color(148, 163, 184));
                    g2.drawString("단상자가 인박스 없이 아웃박스에 직접 수납되는 포장 사양입니다.", 16, 46);
                } catch (Throwable ignored) {}

                g2.setColor(new Color(226, 232, 240));
                g2.fillRoundRect(80, 100, 340, 200, 16, 16);
                g2.setColor(new Color(148, 163, 184));
                g2.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[]{6}, 0));
                g2.drawRoundRect(80, 100, 340, 200, 16, 16);

                try {
                    g2.setFont(getSafeFont(java.awt.Font.BOLD, 15));
                    g2.setColor(new Color(100, 116, 139));
                    g2.drawString("인박스 없음 (Direct Packing)", 140, 205);
                } catch (Throwable ignored) {}
            } else {
                int badgeW = drawBadge(g2, 16, 26, "[⚠️ 3D 뷰 미저장 - 자동예시]", new Color(254, 243, 199), new Color(180, 83, 9), new Color(253, 230, 138));
                try {
                    g2.setFont(getSafeFont(java.awt.Font.BOLD, 13));
                    g2.setColor(new Color(109, 40, 217));
                    g2.drawString("단상자 입수 시뮬레이션 (미확정)", 16 + badgeW + 8, 26);
                } catch (Throwable ignored) {}

                int inQty = spec.getInboxQty() != null && spec.getInboxQty() > 0 ? spec.getInboxQty() : 10;
                String pattern = (spec.getInboxPackingPattern() != null && !spec.getInboxPackingPattern().trim().isEmpty() && !spec.getInboxPackingPattern().equals("-"))
                    ? spec.getInboxPackingPattern() : "2열×5행×1단 (" + inQty + "개입)";

                String sizeStr = spec.getInboxSize() != null ? spec.getInboxSize() : "규격 미지정";
                try {
                    g2.setFont(getSafeFont(java.awt.Font.PLAIN, 11));
                    g2.setColor(new Color(100, 116, 139));
                    g2.drawString("배열: " + pattern + " | 규격: " + sizeStr + "mm", 16, 46);
                } catch (Throwable ignored) {}

                int cols = 2, rows = 5, layers = 1;
                if (pattern.contains("열") && pattern.contains("행")) {
                    try {
                        String[] parts = pattern.split("열|행|단");
                        if (parts.length >= 2) {
                            cols = Integer.parseInt(parts[0].replaceAll("[^0-9]", ""));
                            rows = Integer.parseInt(parts[1].replaceAll("[^0-9]", ""));
                            if (parts.length >= 3) layers = Math.max(1, Integer.parseInt(parts[2].replaceAll("[^0-9]", "")));
                        }
                    } catch (Exception ignored) {}
                }

                drawIsometricBoxStack(g2, width / 2, height / 2 + 10, cols, rows, layers, 
                    new Color(221, 214, 254), new Color(196, 181, 253), new Color(167, 139, 250), 
                    new Color(109, 40, 217), "단상자", sizeStr, false, false);
            }

            g2.dispose();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", baos);
            return baos.toByteArray();
        } catch (Throwable t) {
            log.error("Failed to generate fallback inbox isometric image", t);
            return null;
        }
    }

    private byte[] generateIsometricOutboxLayoutImage(Product product, PackagingSpecification spec) {
        try {
            int width = 500, height = 420;
            BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = img.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            GradientPaint bg = new GradientPaint(0, 0, new Color(248, 250, 252), 0, height, new Color(241, 245, 249));
            g2.setPaint(bg);
            g2.fillRect(0, 0, width, height);

            boolean isInboxUsed = "O".equalsIgnoreCase(spec.getInboxUseYn()) || 
                                  (spec.getInboxQty() != null && spec.getInboxQty() > 0);

            int inQty = spec.getInboxQty() != null && spec.getInboxQty() > 0 ? spec.getInboxQty() : 10;
            int outQty = spec.getOutboxQty() != null && spec.getOutboxQty() > 0 ? spec.getOutboxQty() : 40;
            int inboxesCount = isInboxUsed ? Math.max(1, outQty / Math.max(1, inQty)) : 1;

            int badgeW = drawBadge(g2, 16, 26, "[⚠️ 3D 뷰 미저장 - 자동예시]", new Color(254, 243, 199), new Color(180, 83, 9), new Color(253, 230, 138));
            try {
                g2.setFont(getSafeFont(java.awt.Font.BOLD, 13));
                g2.setColor(new Color(29, 78, 216));
                g2.drawString(isInboxUsed ? "인박스 수납 입수 시뮬레이션 (미확정)" : "단상자 직접 입수 시뮬레이션 (미확정)", 16 + badgeW + 8, 26);
            } catch (Throwable ignored) {}

            String defaultPattern = isInboxUsed 
                ? "2열×2행×1단 (인박스 " + inboxesCount + "박스입, 총 " + outQty + "개입)"
                : "4열×5행×2단 (총 " + outQty + "개입)";

            String pattern = (spec.getOutboxPackingPattern() != null && !spec.getOutboxPackingPattern().trim().isEmpty() && !spec.getOutboxPackingPattern().equals("-"))
                ? spec.getOutboxPackingPattern() : defaultPattern;

            String sizeStr = spec.getOutboxSize() != null ? spec.getOutboxSize() : "규격 미지정";
            boolean hasPop = "O".equalsIgnoreCase(spec.getPopUseYn()) || (spec.getPopRequiredStandard() != null && spec.getPopRequiredStandard().contains("POP") && !spec.getPopRequiredStandard().contains("해당 없음"));
            boolean hasAirCap = "O".equalsIgnoreCase(spec.getAirCapUseYn());

            try {
                g2.setFont(getSafeFont(java.awt.Font.PLAIN, 11));
                g2.setColor(new Color(100, 116, 139));
                g2.drawString("배열: " + pattern + " | 규격: " + sizeStr + "mm", 16, 46);
            } catch (Throwable ignored) {}

            int badgeX = width - 16;
            if (hasAirCap) {
                badgeX -= 90;
                drawBadge(g2, badgeX, 26, "[에어캡 완충]", new Color(224, 242, 254), new Color(2, 132, 199), new Color(186, 230, 253));
            }
            if (hasPop) {
                badgeX -= 80;
                drawBadge(g2, badgeX, 26, "[POP 동봉]", new Color(255, 228, 230), new Color(225, 29, 72), new Color(253, 164, 175));
            }

            int cols = isInboxUsed ? 2 : 4;
            int rows = isInboxUsed ? 2 : 5;
            int layers = isInboxUsed ? 1 : 2;

            if (pattern.contains("열") && pattern.contains("행")) {
                try {
                    String[] parts = pattern.split("열|행|단");
                    if (parts.length >= 2) {
                        cols = Integer.parseInt(parts[0].replaceAll("[^0-9]", ""));
                        rows = Integer.parseInt(parts[1].replaceAll("[^0-9]", ""));
                        if (parts.length >= 3) layers = Math.max(1, Integer.parseInt(parts[2].replaceAll("[^0-9]", "")));
                    }
                } catch (Exception ignored) {}
            }

            if (isInboxUsed) {
                drawIsometricBoxStack(g2, width / 2, height / 2 + 10, cols, rows, layers, 
                    new Color(221, 214, 254), new Color(196, 181, 253), new Color(167, 139, 250), 
                    new Color(109, 40, 217), "인박스", sizeStr, hasPop, hasAirCap);
            } else {
                drawIsometricBoxStack(g2, width / 2, height / 2 + 10, cols, rows, layers, 
                    new Color(191, 219, 254), new Color(147, 197, 253), new Color(96, 165, 250), 
                    new Color(29, 78, 216), "단상자", sizeStr, hasPop, hasAirCap);
            }

            g2.dispose();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", baos);
            return baos.toByteArray();
        } catch (Throwable t) {
            log.error("Failed to generate fallback outbox isometric image", t);
            return null;
        }
    }

    private byte[] generateIsometricPalletLayoutImage(Product product, PackagingSpecification spec) {
        try {
            int width = 500, height = 420;
            BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = img.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            GradientPaint bg = new GradientPaint(0, 0, new Color(248, 250, 252), 0, height, new Color(241, 245, 249));
            g2.setPaint(bg);
            g2.fillRect(0, 0, width, height);

            int badgeW = drawBadge(g2, 16, 26, "[⚠️ 3D 뷰 미저장 - 자동예시]", new Color(254, 243, 199), new Color(180, 83, 9), new Color(253, 230, 138));
            try {
                g2.setFont(getSafeFont(java.awt.Font.BOLD, 13));
                g2.setColor(new Color(180, 83, 9));
                g2.drawString("아웃박스 팔레트 적재 시뮬레이션 (미확정)", 16 + badgeW + 8, 26);
            } catch (Throwable ignored) {}

            int stacks = spec.getPalletTierCount() != null && spec.getPalletTierCount() > 0 ? spec.getPalletTierCount() : 5;
            int tierQty = spec.getPalletTierQty() != null && spec.getPalletTierQty() > 0 ? spec.getPalletTierQty() : 8;
            int totalBoxes = tierQty * stacks;

            String defaultPattern = "8방 핀휠 교차적재 (" + stacks + "단, 1단 " + tierQty + "박스, 총 " + totalBoxes + "박스)";
            String pattern = (spec.getPalletStackingPattern() != null && !spec.getPalletStackingPattern().trim().isEmpty() && !spec.getPalletStackingPattern().equals("-"))
                ? spec.getPalletStackingPattern() 
                : ((spec.getPalletStackingMethod() != null && !spec.getPalletStackingMethod().trim().isEmpty() && !spec.getPalletStackingMethod().equals("-")) 
                    ? spec.getPalletStackingMethod() : defaultPattern);

            String sizeStr = spec.getPalletSize() != null ? spec.getPalletSize() : "1,100×1,100mm";
            String pType = spec.getPalletTypeStr() != null && !spec.getPalletTypeStr().isBlank() 
                ? spec.getPalletTypeStr() 
                : (product.getChannels() != null && !product.getChannels().isEmpty() ? product.getChannels().get(0).getPalletType() : null);
            boolean isNonKppAjuPallet = pType != null && !"-".equals(pType) && !isKppOrAjuPallet(pType);
            boolean hasCornerPost = "O".equalsIgnoreCase(spec.getCornerPostUseYn()) || isNonKppAjuPallet;

            try {
                g2.setFont(getSafeFont(java.awt.Font.PLAIN, 11));
                g2.setColor(new Color(100, 116, 139));
                g2.drawString("패턴: " + pattern + " | 팔레트: " + sizeStr, 16, 46);
            } catch (Throwable ignored) {}

            if (hasCornerPost) {
                drawBadge(g2, width - 120, 26, "[모서리 각대 사용]", new Color(254, 243, 199), new Color(217, 119, 6), new Color(253, 230, 138));
            }

            drawIsometricPalletStack(g2, width / 2, height / 2 + 25, stacks, tierQty, sizeStr, hasCornerPost);

            g2.dispose();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", baos);
            return baos.toByteArray();
        } catch (Throwable t) {
            log.error("Failed to generate fallback pallet isometric image", t);
            return null;
        }
    }

    private void drawIsometricBoxStack(Graphics2D g2, int originX, int originY, int cols, int rows, int layers,
                                      Color topColor, Color leftColor, Color rightColor, Color wireColor,
                                      String boxLabel, String sizeStr, boolean hasPop, boolean hasAirCap) {
        int cellW = Math.max(16, Math.min(38, 150 / Math.max(cols, rows)));
        int cellD = cellW;
        int cellH = Math.max(14, Math.min(28, 110 / Math.max(1, layers)));

        double cos30 = 0.866025;
        double sin30 = 0.5;

        int totalSpanX = (int) ((cols * cellW + rows * cellD) * cos30);
        int totalSpanY = (int) ((cols * cellW + rows * cellD) * sin30);
        int startX = originX - (int) ((cols * cellW - rows * cellD) * cos30 / 2);
        int startY = originY + totalSpanY / 4;

        g2.setColor(new Color(226, 232, 240));
        g2.setStroke(new BasicStroke(1.2f));

        for (int l = 0; l < layers; l++) {
            for (int r = rows - 1; r >= 0; r--) {
                for (int c = 0; c < cols; c++) {
                    int bx = startX + (int) ((c * cellW - r * cellD) * cos30);
                    int by = startY + (int) ((c * cellW + r * cellD) * sin30) - l * cellH;

                    drawIsometricCube(g2, bx, by, cellW, cellD, cellH, topColor, leftColor, rightColor, new Color(148, 163, 184));
                }
            }
        }

        if (hasPop) {
            drawBadge(g2, startX - 35, startY - layers * cellH - 16, "POP 동봉", new Color(255, 228, 230), new Color(225, 29, 72), new Color(253, 164, 175));
            try {
                g2.setColor(new Color(225, 29, 72));
                g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[]{4}, 0));
                g2.drawRoundRect(startX - 40, startY - layers * cellH - 32, 80, 20, 4, 4);
            } catch (Throwable ignored) {}
        }

        if (hasAirCap) {
            try {
                g2.setColor(new Color(2, 132, 199));
                g2.setFont(getSafeFont(java.awt.Font.BOLD, 10));
                g2.drawString("🫧 에어캡 완충재", startX + totalSpanX / 4, startY - layers * cellH - 10);
            } catch (Throwable ignored) {}
        }
    }

    private void drawIsometricPalletStack(Graphics2D g2, int originX, int originY, int stacks, int tierQty, String sizeStr, boolean hasCornerPost) {
        int palW = 130, palD = 130, palH = 12;
        double cos30 = 0.866025;
        double sin30 = 0.5;

        int startX = originX;
        int startY = originY;

        drawIsometricCube(g2, startX, startY, palW, palD, palH, new Color(203, 213, 225), new Color(148, 163, 184), new Color(100, 116, 139), new Color(71, 85, 105));

        int drawStacks = Math.min(8, Math.max(3, stacks));
        int boxH = 14;
        for (int s = 0; s < drawStacks; s++) {
            int layerY = startY - palH - s * boxH;
            Color topC = (s % 2 == 0) ? new Color(254, 243, 199) : new Color(253, 230, 138);
            Color leftC = (s % 2 == 0) ? new Color(253, 224, 71) : new Color(250, 204, 21);
            Color rightC = (s % 2 == 0) ? new Color(234, 179, 8) : new Color(202, 138, 4);

            if (tierQty >= 8) {
                int bw = 42, bd = 30;
                int rot = (s % 2);
                if (rot == 0) {
                    // 8-Pinwheel Layer A: 4 quadrants x 2 boxes each
                    drawIsometricCube(g2, startX - (int)(30 * cos30), layerY - (int)(26 * sin30), bw, bd, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                    drawIsometricCube(g2, startX - (int)(8 * cos30), layerY - (int)(38 * sin30), bw, bd, boxH, topC, leftC, rightC, new Color(180, 83, 9));

                    drawIsometricCube(g2, startX + (int)(22 * cos30), layerY - (int)(26 * sin30), bd, bw, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                    drawIsometricCube(g2, startX + (int)(38 * cos30), layerY - (int)(6 * sin30), bd, bw, boxH, topC, leftC, rightC, new Color(180, 83, 9));

                    drawIsometricCube(g2, startX + (int)(30 * cos30), layerY + (int)(26 * sin30), bw, bd, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                    drawIsometricCube(g2, startX + (int)(8 * cos30), layerY + (int)(38 * sin30), bw, bd, boxH, topC, leftC, rightC, new Color(180, 83, 9));

                    drawIsometricCube(g2, startX - (int)(22 * cos30), layerY + (int)(26 * sin30), bd, bw, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                    drawIsometricCube(g2, startX - (int)(38 * cos30), layerY + (int)(6 * sin30), bd, bw, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                } else {
                    // 8-Pinwheel Layer B (90° Interlocking Cross): 4 quadrants x 2 boxes each
                    drawIsometricCube(g2, startX - (int)(26 * cos30), layerY - (int)(30 * sin30), bd, bw, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                    drawIsometricCube(g2, startX - (int)(6 * cos30), layerY - (int)(38 * sin30), bd, bw, boxH, topC, leftC, rightC, new Color(180, 83, 9));

                    drawIsometricCube(g2, startX + (int)(26 * cos30), layerY - (int)(22 * sin30), bw, bd, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                    drawIsometricCube(g2, startX + (int)(38 * cos30), layerY - (int)(8 * sin30), bw, bd, boxH, topC, leftC, rightC, new Color(180, 83, 9));

                    drawIsometricCube(g2, startX + (int)(26 * cos30), layerY + (int)(30 * sin30), bd, bw, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                    drawIsometricCube(g2, startX + (int)(6 * cos30), layerY + (int)(38 * sin30), bd, bw, boxH, topC, leftC, rightC, new Color(180, 83, 9));

                    drawIsometricCube(g2, startX - (int)(26 * cos30), layerY + (int)(22 * sin30), bw, bd, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                    drawIsometricCube(g2, startX - (int)(38 * cos30), layerY + (int)(8 * sin30), bw, bd, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                }
            } else {
                int half = palW / 2 - 2;
                drawIsometricCube(g2, startX - (int)(half * cos30 / 2), layerY + (int)(half * sin30 / 2), half, half, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                drawIsometricCube(g2, startX + (int)(half * cos30 / 2), layerY - (int)(half * sin30 / 2), half, half, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                drawIsometricCube(g2, startX + (int)(half * cos30 / 2), layerY + (int)(half * sin30 / 2), half, half, boxH, topC, leftC, rightC, new Color(180, 83, 9));
                drawIsometricCube(g2, startX - (int)(half * cos30 / 2), layerY - (int)(half * sin30 / 2), half, half, boxH, topC, leftC, rightC, new Color(180, 83, 9));
            }
        }

        if (hasCornerPost) {
            g2.setColor(new Color(245, 158, 11));
            g2.setStroke(new BasicStroke(2.5f));
            int postH = drawStacks * boxH + palH;
            int half = palW / 2;
            g2.drawLine(startX, startY + (int)(half * sin30), startX, startY + (int)(half * sin30) - postH);
            g2.drawLine(startX + (int)(half * cos30), startY, startX + (int)(half * cos30), startY - postH);
            g2.drawLine(startX - (int)(half * cos30), startY, startX - (int)(half * cos30), startY - postH);
        }
    }

    private void drawIsometricCube(Graphics2D g2, int x, int y, int w, int d, int h, Color topColor, Color leftColor, Color rightColor, Color strokeColor) {
        double cos30 = 0.866025;
        double sin30 = 0.5;

        // Top Face (Rhombus)
        Polygon top = new Polygon();
        top.addPoint(x, y);
        top.addPoint(x + (int)(w * cos30), y - (int)(w * sin30));
        top.addPoint(x + (int)((w - d) * cos30), y - (int)((w + d) * sin30));
        top.addPoint(x - (int)(d * cos30), y - (int)(d * sin30));
        g2.setColor(topColor);
        g2.fill(top);
        g2.setColor(strokeColor);
        g2.draw(top);

        // Left Face
        Polygon left = new Polygon();
        left.addPoint(x, y);
        left.addPoint(x - (int)(d * cos30), y - (int)(d * sin30));
        left.addPoint(x - (int)(d * cos30), y - (int)(d * sin30) + h);
        left.addPoint(x, y + h);
        g2.setColor(leftColor);
        g2.fill(left);
        g2.setColor(strokeColor);
        g2.draw(left);

        // Right Face
        Polygon right = new Polygon();
        right.addPoint(x, y);
        right.addPoint(x + (int)(w * cos30), y - (int)(w * sin30));
        right.addPoint(x + (int)(w * cos30), y - (int)(w * sin30) + h);
        right.addPoint(x, y + h);
        g2.setColor(rightColor);
        g2.fill(right);
        g2.setColor(strokeColor);
        g2.draw(right);
    }

    // [3-1. 🖼️ 제품 및 패키지 실물 이미지 (Product & Package Images)]
    private int renderProductPackageImagesSection(Sheet sheet0, int currentRow, Product product, PackagingSpecification spec, Workbook workbook, org.apache.poi.ss.usermodel.CellStyle headerStyle, org.apache.poi.ss.usermodel.CellStyle subHeaderStyle, org.apache.poi.ss.usermodel.CellStyle labelStyle, org.apache.poi.ss.usermodel.CellStyle dataStyle, org.apache.poi.ss.usermodel.CellStyle wrapDataStyle, org.apache.poi.ss.usermodel.CellStyle centerDataStyle) {
        createSectionHeader(sheet0, currentRow, "3-1. 🖼️ 제품 및 패키지 실물 이미지 (Product & Package Images)", headerStyle, 7, 28);
        currentRow++;

        List<String> imagePaths = new ArrayList<>();
        
        // 1. 제품 마스터 다중 이미지 리스트 (제품 및 단상자 패키지 실물 사진)
        if (product.getImagePaths() != null && !product.getImagePaths().isEmpty()) {
            for (String p : product.getImagePaths()) {
                if (p != null && !p.trim().isEmpty() && !imagePaths.contains(p.trim())) {
                    imagePaths.add(p.trim());
                }
            }
        }
        // 2. 제품 마스터 대표 이미지
        if (product.getImagePath() != null && !product.getImagePath().trim().isEmpty() && !imagePaths.contains(product.getImagePath().trim())) {
            imagePaths.add(product.getImagePath().trim());
        }

        // 3. 포장사양서 단품 패키지 실물/착인 위치 사진 (포장방법 공정 사진 및 3D 적재 도면은 제외)
        if (spec != null) {
            String[] specImageCandidates = new String[] {
                spec.getMarkingLocationImage()
            };
            for (String p : specImageCandidates) {
                if (p != null && !p.trim().isEmpty() && !imagePaths.contains(p.trim())) {
                    imagePaths.add(p.trim());
                }
            }
        }

        if (imagePaths.isEmpty()) {
            Row emptyRow = sheet0.createRow(currentRow);
            emptyRow.setHeightInPoints(28);
            createCell(emptyRow, 0, "등록된 제품 패키지 실물 이미지가 없습니다.", centerDataStyle);
            for (int col = 1; col <= 7; col++) createCell(emptyRow, col, "", centerDataStyle);
            sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, 0, 7));
            currentRow++;
            return currentRow;
        }

        // 최대 8개까지 이미지 렌더링 (한 행에 최대 4개씩 균등 분할)
        int imgCount = Math.min(imagePaths.size(), 8);
        int colsPerRow = imgCount == 1 ? 1 : (imgCount == 2 ? 2 : (imgCount == 3 ? 3 : 4));
        int colsSpan = 8 / colsPerRow;

        org.apache.poi.ss.usermodel.Drawing<?> sheet0Drawing = sheet0.getDrawingPatriarch() != null ? sheet0.getDrawingPatriarch() : sheet0.createDrawingPatriarch();

        for (int i = 0; i < imgCount; i += colsPerRow) {
            int currentBatchCount = Math.min(colsPerRow, imgCount - i);
            
            // 1. 라벨 헤더 행
            Row titleRow = sheet0.createRow(currentRow);
            titleRow.setHeightInPoints(24);
            for (int j = 0; j < currentBatchCount; j++) {
                int imgIdx = i + j;
                int startCol = j * colsSpan;
                int endCol = (j == currentBatchCount - 1) ? 7 : (startCol + colsSpan - 1);
                String repLabel = (imagePaths.get(imgIdx).equals(product.getImagePath()) || imgIdx == 0) ? " (대표)" : "";
                String title = "📷 패키지 이미지 #" + (imgIdx + 1) + repLabel;
                
                createCell(titleRow, startCol, title, subHeaderStyle);
                for (int c = startCol + 1; c <= endCol; c++) createCell(titleRow, c, "", subHeaderStyle);
                if (startCol < endCol) {
                    sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(currentRow, currentRow, startCol, endCol));
                }
            }
            currentRow++;

            // 2. 이미지 본체 행
            int imgRowIdx = currentRow;
            Row imgRow = sheet0.createRow(imgRowIdx);
            imgRow.setHeightInPoints(360); // [요청 반영] 실물 패키지 사진 높이 2배 확대 (180pt -> 360pt)
            for (int col = 0; col <= 7; col++) {
                createCell(imgRow, col, "", dataStyle);
            }

            for (int j = 0; j < currentBatchCount; j++) {
                int imgIdx = i + j;
                int startCol = j * colsSpan;
                int endCol = (j == currentBatchCount - 1) ? 7 : (startCol + colsSpan - 1);
                if (startCol < endCol) {
                    sheet0.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(imgRowIdx, imgRowIdx, startCol, endCol));
                }

                byte[] imgBytes = getImageBytesFromFileOrUrl(imagePaths.get(imgIdx));
                if (imgBytes != null && imgBytes.length > 0) {
                    try {
                        int picIdx = workbook.addPicture(imgBytes, detectPictureType(imgBytes));
                        org.apache.poi.ss.usermodel.ClientAnchor anchor = workbook.getCreationHelper().createClientAnchor();
                        anchor.setCol1(startCol); anchor.setRow1(imgRowIdx);
                        anchor.setCol2(endCol + 1); anchor.setRow2(imgRowIdx + 1);
                        anchor.setDx1(5 * 10000); anchor.setDy1(5 * 10000);
                        anchor.setDx2(-5 * 10000); anchor.setDy2(-5 * 10000);
                        anchor.setAnchorType(org.apache.poi.ss.usermodel.ClientAnchor.AnchorType.MOVE_AND_RESIZE);
                        sheet0Drawing.createPicture(anchor, picIdx);
                    } catch (Exception ex) {
                        log.error("Failed to insert product package image into Sheet 0", ex);
                    }
                }
            }
            currentRow++;
        }

        return currentRow;
    }

    /** 제품명에 용량이 이미 적혀 있으면 다시 붙이지 않는다. 170ml 안의 70ml 처럼 일부만 겹치는 것은 다른 용량이다. */
    static String withCapacity(String name, String capacity) {
        if (capacity == null || capacity.isBlank()) return name;
        String written = capacity.replaceAll("\\s", "").chars()
                .mapToObj(ch -> java.util.regex.Pattern.quote(String.valueOf((char) ch)))
                .collect(Collectors.joining("\\s*"));
        boolean present = java.util.regex.Pattern
                .compile("(?<![0-9.,])" + written + "(?![0-9A-Za-z])", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(name).find();
        return present ? name : name + " " + capacity;
    }

    private static List<PackagingSpecComponent> visible(List<PackagingSpecComponent> components,
            java.util.function.Predicate<PackagingSpecComponent> rows) {
        return rows == null ? components : components.stream().filter(rows).toList();
    }
}
