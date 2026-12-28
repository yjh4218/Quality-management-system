package com.example.ims.service;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.when;

/**
 * 포장사양서 엑셀 출력의 현재 동작 고정. 시트를 텍스트로 뽑아 기준 파일과 비교한다.
 * 그림 내용(바코드·도면)은 설치 글꼴에 따라 달라지므로 비교하지 않고 형식·위치만 본다.
 * 출력을 의도적으로 바꾼 경우: 기준 파일을 지우고 한 번 실행해 다시 만든 뒤 차이를 검토한다.
 */
@ExtendWith(MockitoExtension.class)
class PackagingSpecExcelPinTest {

    @Mock private PackagingSpecificationRepository specRepository;
    @Mock private ProductRepository productRepository;
    @Mock private PackagingSpecRevisionRepository revisionRepository;
    @Mock private PackagingSpecComponentRepository componentRepository;
    @Mock private PackagingMethodImageRepository methodImageRepository;
    @Mock private ChannelSpecialNoteRepository specialNoteRepository;
    @Mock private FileStorageService fileStorageService;

    @InjectMocks private PackagingSpecExportService exportService;

    @Test
    @DisplayName("값을 모두 채운 제품의 엑셀 출력이 기준 파일과 같다")
    void fullProduct() throws Exception {
        String image = dataImage(4);

        SalesChannel channel = fill(SalesChannel.builder().id(7L).build());
        channel.setChannelStickerRequired(true);
        channel.setPopRequired(true);

        Product product = Product.builder()
                .id(1L).itemCode("PIN-001").productName("고정 확인 크림 70ml").englishProductName("Pin Cream 70ml")
                .productBarcode("8800000000012").outboxBarcode("18800000000019")
                .capacity("70ml").weight("120g").shelfLifeMonths(36).openedShelfLifeMonths(12)
                .imagePath(image).imagePaths(new ArrayList<>(List.of(dataImage(5), dataImage(6))))
                .channels(new ArrayList<>(List.of(channel)))
                .build();

        PackagingSpecification spec = fill(PackagingSpecification.builder().id(10L).product(product).build());
        spec.setVersion(2);
        for (Field f : PackagingSpecification.class.getDeclaredFields()) {
            if (f.getName().endsWith("Image") || f.getName().endsWith("ImageFile") || f.getName().endsWith("ImageUrl")) {
                f.setAccessible(true);
                f.set(spec, image);
            }
            if (f.getName().endsWith("Json") || f.getName().endsWith("ViewConfig")) {
                f.setAccessible(true);
                f.set(spec, null);
            }
        }

        PackagingSpecComponent box = fill(PackagingSpecComponent.builder().id(1L).specId(10L).build());
        box.setImagePath(image);
        PackagingSpecComponent cap = PackagingSpecComponent.builder().id(2L).specId(10L).componentName("캡").build();

        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(specRepository.findByProductId(1L)).thenReturn(new ArrayList<>(List.of(spec)));
        when(componentRepository.findBySpecId(10L)).thenReturn(new ArrayList<>(List.of(box, cap)));
        when(revisionRepository.findBySpecId(10L)).thenReturn(new ArrayList<>(List.of(PackagingSpecRevision.builder()
                .id(1L).specId(10L).revisionNo(1).content("최초 제정")
                .revisionDate(LocalDate.of(2026, 1, 15)).revisionAuthor("작성자").build())));
        when(methodImageRepository.findActiveBySpecId(10L)).thenReturn(new ArrayList<>(List.of(PackagingMethodImage.builder()
                .id(1L).packagingSpecId(10L).imageUrl(image).captionText("1단계 설명").displayOrder(1.0).build())));
        when(specialNoteRepository.findByChannelId(7L)).thenReturn(new ArrayList<>());

        assertMatchesBaseline("packaging_spec_full.snap", exportService.generateExcel(1L));
    }

    @Test
    @DisplayName("값이 비어 있는 제품의 엑셀 출력이 기준 파일과 같다")
    void emptyProduct() throws Exception {
        when(productRepository.findById(2L)).thenReturn(Optional.of(Product.builder().id(2L).build()));
        when(specRepository.findByProductId(2L)).thenReturn(new ArrayList<>());

        assertMatchesBaseline("packaging_spec_empty.snap", exportService.generateExcel(2L));
    }

    @Test
    @DisplayName("용량은 제품명에 같은 용량이 없을 때만 붙인다")
    void capacityIsAppendedOnce() {
        assertEquals("크림 70ml", PackagingSpecExportService.withCapacity("크림 70ml", "70ml"));
        assertEquals("크림 70 ML", PackagingSpecExportService.withCapacity("크림 70 ML", "70ml"));
        assertEquals("크림70ml_AA", PackagingSpecExportService.withCapacity("크림70ml_AA", "70ml"));
        assertEquals("크림 170ml 70ml", PackagingSpecExportService.withCapacity("크림 170ml", "70ml"));
        assertEquals("크림 1.70ml 70ml", PackagingSpecExportService.withCapacity("크림 1.70ml", "70ml"));
        assertEquals("크림 70ml 7ml", PackagingSpecExportService.withCapacity("크림 70ml", "7ml"));
    }

    @Test
    @DisplayName("PDF 도 용량은 한 번만 적고, 제품명이 없으면 비운다")
    void pdfProductName() throws Exception {
        when(productRepository.findById(3L)).thenReturn(Optional.of(Product.builder().id(3L)
                .productName("Cream 70ml").englishProductName("Pin Cream 70ml").capacity("70ml").build()));
        when(productRepository.findById(4L)).thenReturn(Optional.of(Product.builder().id(4L).capacity("70ml").build()));
        when(specRepository.findByProductId(org.mockito.ArgumentMatchers.anyLong())).thenReturn(new ArrayList<>());

        String named = pdfText(exportService.generatePdf(3L));
        assertTrue(named.contains("Cream 70ml"), named);
        assertFalse(named.contains("70ml 70ml"), named);
        String unnamed = pdfText(exportService.generatePdf(4L));
        assertFalse(unnamed.contains("null"), unnamed);
    }

    private static String pdfText(byte[] pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            return new org.apache.pdfbox.text.PDFTextStripper().getText(document).replaceAll("[\\s\\x00\\u00a0]+", " ");
        }
    }

    /** 비어 있는 String 칸은 "[필드명]", Integer 칸은 선언 순서 번호로 채워 어느 칸이 어디에 나오는지 드러낸다. */
    private static <T> T fill(T target) throws IllegalAccessException {
        int n = 1;
        for (Field f : target.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            n++;
            if (f.get(target) != null) continue;
            if (f.getType() == String.class) f.set(target, "[" + f.getName() + "]");
            else if (f.getType() == Integer.class) f.set(target, n);
            else if (f.getType() == Double.class) f.set(target, n + 0.5);
        }
        return target;
    }

    private static String dataImage(int size) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB), "png", out);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
    }

    private static void assertMatchesBaseline(String name, byte[] excel) throws Exception {
        String actual = dump(excel);
        Path baseline = Path.of("src/test/resources/export", name);
        if (!Files.exists(baseline)) {
            Files.createDirectories(baseline.getParent());
            Files.writeString(baseline, actual, StandardCharsets.UTF_8);
            fail("기준 파일을 새로 만들었습니다. 내용을 검토한 뒤 다시 실행하세요: " + baseline);
        }
        assertEquals(Files.readString(baseline, StandardCharsets.UTF_8).replace("\r\n", "\n"), actual);
    }

    private static String dump(byte[] excel) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(excel))) {
            for (Sheet sheet : wb) {
                sb.append("## ").append(sheet.getSheetName()).append('\n');
                int columns = 0;
                for (Row row : sheet) columns = Math.max(columns, row.getLastCellNum());
                sb.append("cols:");
                for (int c = 0; c < columns; c++) {
                    sb.append(' ').append(CellReference.convertNumToColString(c)).append('=').append(sheet.getColumnWidth(c));
                }
                sb.append('\n');
                for (Row row : sheet) {
                    String cells = java.util.stream.StreamSupport.stream(row.spliterator(), false)
                            .filter(cell -> cell.getCellType() != CellType.BLANK && !cell.toString().isEmpty())
                            .map(cell -> CellReference.convertNumToColString(cell.getColumnIndex()) + "="
                                    + (cell.getCellType() == CellType.STRING ? "" : cell.getCellType() + ":")
                                    + cell.toString().replace("\r", "").replace("\n", "\\n"))
                            .collect(Collectors.joining(" | "));
                    sb.append(row.getRowNum() + 1).append(" h=").append(row.getHeightInPoints());
                    if (!cells.isEmpty()) sb.append(' ').append(cells);
                    sb.append('\n');
                }
                sb.append("merged: ").append(sheet.getMergedRegions().stream()
                        .map(CellRangeAddress::formatAsString).sorted().collect(Collectors.joining(" "))).append('\n');
                XSSFDrawing drawing = (XSSFDrawing) sheet.getDrawingPatriarch();
                List<XSSFShape> shapes = drawing == null ? List.of() : drawing.getShapes();
                sb.append("images: ").append(shapes.size()).append('\n');
                for (XSSFShape shape : shapes) {
                    XSSFPicture picture = (XSSFPicture) shape;
                    XSSFClientAnchor a = picture.getClientAnchor();
                    sb.append("  ").append(new CellReference(a.getRow1(), a.getCol1()).formatAsString())
                            .append('(').append(a.getDx1()).append(',').append(a.getDy1()).append(") ")
                            .append(new CellReference(a.getRow2(), a.getCol2()).formatAsString())
                            .append('(').append(a.getDx2()).append(',').append(a.getDy2()).append(") ")
                            .append(picture.getPictureData().getMimeType()).append('\n');
                }
            }
        }
        return sb.toString();
    }
}
