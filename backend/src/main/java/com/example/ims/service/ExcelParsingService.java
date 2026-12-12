package com.example.ims.service;

import com.example.ims.dto.ProductIngredientDto;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * <p>엑셀 파일 파싱 전용 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 업로드된 전성분 엑셀 파일(.xls/.xlsx)을 파싱하여 {@link ProductIngredientDto} 목록으로 변환합니다.</li>
 *   <li>[주요 역할] Apache POI {@link WorkbookFactory}를 이용해 시트의 3행(인덱스 2)부터 성분명, 함량(%), INCI명, 알레르겐 및 배합한도 구분을 추출하고 % 값을 ppm/ppb로 자동 환산합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 상태 비저장(Stateless) 파싱 서비스로 try-with-resources로 스트림과 워크북 자원을 즉시 해제하며, 빈 행(국문명/영문명 모두 공백)은 자동 스킵합니다.</li>
 *   <li>[연관 컴포넌트] {@link ProductIngredientDto}, Apache POI ({@link WorkbookFactory})</li>
 * </ul>
 */
@Service
public class ExcelParsingService {

    /**
     * 전성분 엑셀 파일을 파싱하여 성분 DTO 목록을 반환하며, 함량(%) 입력 시 ppm 및 ppb를 자동 계산합니다.
     *
     * @param file 업로드된 엑셀 MultipartFile
     * @return 파싱된 성분 DTO 목록
     * @throws Exception 엑셀 파일 읽기 또는 포맷 파싱 실패 시
     */
    public List<ProductIngredientDto> parseIngredientExcel(MultipartFile file) throws Exception {
        List<ProductIngredientDto> ingredientsList = new ArrayList<>();

        try (InputStream is = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(is)) {

            Sheet sheet = workbook.getSheetAt(0);
            
            // Assume first row is header, second row is note. Start from row 2.
            for (int i = 2; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                ProductIngredientDto dto = new ProductIngredientDto();
                
                dto.setKorName(getCellValueAsString(row.getCell(0)));
                dto.setEngName(getCellValueAsString(row.getCell(1)));
                String percentStr = getCellValueAsString(row.getCell(2));
                String ppmStr = "";
                String ppbStr = "";

                // Auto conversion if percent is provided
                if (percentStr != null && !percentStr.trim().isEmpty()) {
                    try {
                        BigDecimal percentVal = new BigDecimal(percentStr.trim());
                        // Format to 2 decimal places
                        dto.setContentPercent(percentVal.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
                        
                        BigDecimal ppmVal = percentVal.multiply(new BigDecimal("10000"));
                        BigDecimal ppbVal = percentVal.multiply(new BigDecimal("10000000"));
                        
                        ppmStr = ppmVal.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
                        ppbStr = ppbVal.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
                    } catch (Exception ignored) {
                        dto.setContentPercent(percentStr);
                    }
                } else {
                    dto.setContentPercent(percentStr);
                }

                dto.setContentPpm(ppmStr);
                dto.setContentPpb(ppbStr);
                dto.setInciName(getCellValueAsString(row.getCell(3)));
                dto.setAllergenMark(getCellValueAsString(row.getCell(4)));
                dto.setLimitClass(getCellValueAsString(row.getCell(5)));

                // Skip if both korName and engName are empty (empty row)
                if ((dto.getKorName() == null || dto.getKorName().trim().isEmpty()) &&
                    (dto.getEngName() == null || dto.getEngName().trim().isEmpty())) {
                    continue;
                }

                ingredientsList.add(dto);
            }
        }
        
        return ingredientsList;
    }

    /**
     * 엑셀 셀 타입(문자열/숫자/날짜/불리언/수식)에 맞춰 문자열 값으로 변환합니다.
     *
     * @param cell Apache POI 셀 객체
     * @return 변환된 문자열 (null인 경우 빈 문자열)
     */
    private String getCellValueAsString(Cell cell) {
        if (cell == null) return "";
        
        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getDateCellValue().toString();
                } else {
                    // Prevent scientific notation
                    long longVal = (long) cell.getNumericCellValue();
                    if (cell.getNumericCellValue() == longVal) {
                        return String.valueOf(longVal);
                    }
                    return String.valueOf(cell.getNumericCellValue());
                }
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try {
                    return cell.getStringCellValue();
                } catch (Exception e) {
                    return String.valueOf(cell.getNumericCellValue());
                }
            default:
                return "";
        }
    }
}
