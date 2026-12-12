package com.example.ims.service;

import com.example.ims.entity.RegulatoryIngredient;
import com.example.ims.repository.RegulatoryIngredientRepository;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 화장품 원료/전성분 글로벌 규제 조회, 분석 및 엑셀 입출력 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * 국가별(KR, EU, CN, US, JP) 화장품 원료 규제 데이터 및 변경 이력 조회, 엑셀 전성분표 기반 규제 위반 분석, 규제 정보 수동 수정 및 크롤러 동기화 트리거를 제공합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>규제 원료 목록 및 규제 변경 이력 페이징/검색 조회</li>
 *   <li>글로벌 원료 규제 현황 엑셀 내보내기({@link #exportRegulatoryIngredientsToExcel})</li>
 *   <li>업로드된 엑셀 파일의 전성분(INCI/한글명) 및 배합비율(%) 기반 국가별 금지/한도초과 분석({@link #analyzeIngredientsFromExcel})</li>
 *   <li>원료 규제 정보 수동 업데이트 및 필드 단위 변경 이력 자동 기록({@link #updateRegulatoryIngredient})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)}, 수정 메서드는 {@code @Transactional}을 적용합니다.</li>
 *   <li>엑셀 성분 분석 시 {@code findByNames} 1회 배치 조회를 통해 N+1 쿼리를 방지합니다.</li>
 *   <li>수동 동기화는 {@link CompletableFuture#runAsync}로 비동기 실행하며 중복 실행을 차단합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link RegulatoryIngredientRepository}, {@link com.example.ims.repository.IngredientRegulationHistoryRepository}, {@link RegulatoryCrawlerService}
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProductIngredientService {

    private final RegulatoryIngredientRepository regulatoryRepository;
    private final com.example.ims.repository.IngredientRegulationHistoryRepository historyRepository;
    private final RegulatoryCrawlerService crawlerService;

    /**
     * 등록된 모든 규제 원료 목록을 조회합니다.
     *
     * @return 전체 규제 원료 엔티티 목록
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<com.example.ims.entity.RegulatoryIngredient> getAllRegulatoryIngredients() {
        return regulatoryRepository.findAll();
    }

    /**
     * 검색어(한글명 또는 INCI명) 조건으로 규제 원료 목록을 페이징 조회합니다.
     *
     * @param search   검색 키워드 (선택)
     * @param pageable 페이징 및 정렬 정보
     * @return 페이징된 규제 원료 목록
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public org.springframework.data.domain.Page<com.example.ims.entity.RegulatoryIngredient> getRegulatoryIngredientsPaged(
            String search, org.springframework.data.domain.Pageable pageable) {
        if (search == null || search.trim().isEmpty()) {
            return regulatoryRepository.findAll(pageable);
        }
        String query = search.trim();
        return regulatoryRepository.findByKoreanNameContainingOrInciNameContainingIgnoreCase(query, query, pageable);
    }

    /**
     * 검색어(한글명 또는 INCI명) 조건으로 원료 규제 변경 이력을 페이징 조회합니다.
     *
     * @param search   검색 키워드 (선택)
     * @param pageable 페이징 및 정렬 정보
     * @return 페이징된 규제 변경 이력 목록
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public org.springframework.data.domain.Page<com.example.ims.entity.IngredientRegulationHistory> getRegulationHistoryPaged(
            String search, org.springframework.data.domain.Pageable pageable) {
        if (search == null || search.trim().isEmpty()) {
            return historyRepository.findAll(pageable);
        }
        String query = search.trim();
        return historyRepository.findByKoreanNameContainingOrInciNameContainingIgnoreCase(query, query, pageable);
    }

    /**
     * 지정된 국가 목록에 대한 규제 데이터 수동 동기화를 비동기로 실행합니다.
     *
     * @param countries 동기화 대상 국가 코드 목록
     * @throws IllegalStateException 이미 동기화가 진행 중인 경우
     */
    public void triggerManualSync(List<String> countries) {
        if (crawlerService.isSyncing()) {
            throw new IllegalStateException("데이터 동기화가 이미 진행 중입니다. 잠시 후 다시 시도해 주세요.");
        }
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                crawlerService.syncByCountries(countries);
            } catch (Exception e) {
                log.error(">>>> [ASYNC SYNC] Background sync failed", e);
            }
        });
    }

    /**
     * 현재 규제 데이터 동기화 작업이 진행 중인지 여부를 반환합니다.
     *
     * @return 동기화 진행 여부
     */
    public boolean isSyncing() {
        return crawlerService.isSyncing();
    }

    /**
     * 전체 글로벌 규제 원료 데이터를 엑셀(.xlsx) 바이트 배열로 생성하여 반환합니다.
     *
     * @return 생성된 엑셀 파일 바이트 배열
     * @throws Exception 워크북 생성 또는 출력 중 오류 발생 시
     */
    public byte[] exportRegulatoryIngredientsToExcel() throws Exception {
        try (Workbook workbook = new XSSFWorkbook(); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Global Regulations");
            
            // Header (Localized to Korean)
            Row headerRow = sheet.createRow(0);
            String[] headers = {
                "INCI Name (Eng)", "성분명 (Kor)", "CAS No.", 
                "한국 (KR)", "한국 한도 (%)", 
                "유럽 (EU)", "유럽 한도 (%)", 
                "중국 (CN)", "중국 한도 (%)", 
                "미국 (US)", "미국 한도 (%)", 
                "일본 (JP)", "일본 한도 (%)"
            };
            
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                CellStyle style = workbook.createCellStyle();
                Font font = workbook.createFont();
                font.setBold(true);
                style.setFont(font);
                cell.setCellStyle(style);
            }

            List<RegulatoryIngredient> ingredients = regulatoryRepository.findAll();
            int rowIdx = 1;
            for (RegulatoryIngredient ing : ingredients) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(ing.getInciName());
                row.createCell(1).setCellValue(ing.getKoreanName() != null ? ing.getKoreanName() : "");
                row.createCell(2).setCellValue(ing.getCasNumber() != null ? ing.getCasNumber() : "");
                
                // Status Translation Helper
                row.createCell(3).setCellValue(translateStatus(ing.getKrStatus()));
                row.createCell(4).setCellValue(ing.getKrLimit() != null ? ing.getKrLimit() : 0.0);
                
                row.createCell(5).setCellValue(translateStatus(ing.getEuStatus()));
                row.createCell(6).setCellValue(ing.getEuLimit() != null ? ing.getEuLimit() : 0.0);
                
                row.createCell(7).setCellValue(translateStatus(ing.getCnStatus()));
                row.createCell(8).setCellValue(ing.getCnLimit() != null ? ing.getCnLimit() : 0.0);
                
                row.createCell(9).setCellValue(translateStatus(ing.getUsStatus()));
                row.createCell(10).setCellValue(ing.getUsLimit() != null ? ing.getUsLimit() : 0.0);
                
                row.createCell(11).setCellValue(translateStatus(ing.getJpStatus()));
                row.createCell(12).setCellValue(ing.getJpLimit() != null ? ing.getJpLimit() : 0.0);
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private String translateStatus(String status) {
        if (status == null) return "미지정";
        switch (status) {
            case "ALLOWED": return "사용가능";
            case "RESTRICTED": return "배합한도";
            case "PROHIBITED": return "사용불가";
            default: return "미지정";
        }
    }

    @Data
    @Builder
    public static class IngredientAnalysisResult {
        private String inciName;
        private Double percentage;
        private String status; // OK, CAUTION, DANGER
        private String message;
        private List<String> countryViolations;
    }

    /**
     * 업로드된 엑셀 파일의 성분명과 배합비율(%)을 파싱하여 5개국(KR, EU, CN, US, JP) 규제 적합성을 일괄 분석합니다.
     *
     * @param file 성분명 및 배합비율이 포함된 엑셀 파일
     * @return 성분별 규제 분석 결과 목록
     * @throws Exception 엑셀 파싱 중 오류 발생 시
     */
    public List<IngredientAnalysisResult> analyzeIngredientsFromExcel(MultipartFile file) throws Exception {
        List<IngredientAnalysisResult> results = new ArrayList<>();
        List<java.util.Map.Entry<String, Double>> parsedRows = new ArrayList<>();
        List<String> namesToQuery = new ArrayList<>();
        
        try (InputStream is = file.getInputStream(); Workbook workbook = new XSSFWorkbook(is)) {
            Sheet sheet = workbook.getSheetAt(0);
            
            // Assume Row 0 is header. Data starts from Row 1.
            // Column 0: INCI Name, Column 1: Percentage (%)
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;

                Cell nameCell = row.getCell(0);
                Cell percentCell = row.getCell(1);

                if (nameCell == null || nameCell.getCellType() == CellType.BLANK) continue;

                String inciName = nameCell.getStringCellValue().trim();
                Double percentage = 0.0;
                if (percentCell != null && percentCell.getCellType() == CellType.NUMERIC) {
                    percentage = percentCell.getNumericCellValue();
                }

                parsedRows.add(new java.util.AbstractMap.SimpleEntry<>(inciName, percentage));
                namesToQuery.add(inciName.toLowerCase());
            }
        }
        
        // [N+1 최적화] 엑셀 내 모든 성분을 단 1회의 쿼리로 일괄 조회
        java.util.Map<String, List<RegulatoryIngredient>> regMap = new java.util.HashMap<>();
        if (!namesToQuery.isEmpty()) {
            List<RegulatoryIngredient> foundList = regulatoryRepository.findByNames(namesToQuery);
            for (RegulatoryIngredient reg : foundList) {
                if (reg.getInciName() != null) {
                    regMap.computeIfAbsent(reg.getInciName().toLowerCase().trim(), k -> new ArrayList<>()).add(reg);
                }
                if (reg.getKoreanName() != null) {
                    regMap.computeIfAbsent(reg.getKoreanName().toLowerCase().trim(), k -> new ArrayList<>()).add(reg);
                }
            }
        }

        for (java.util.Map.Entry<String, Double> entry : parsedRows) {
            String inciName = entry.getKey();
            Double percentage = entry.getValue();
            List<RegulatoryIngredient> regulations = regMap.getOrDefault(inciName.toLowerCase(), java.util.Collections.emptyList());
            results.add(analyzeSingleIngredientWithRegs(inciName, percentage, regulations));
        }
        
        return results;
    }

    private IngredientAnalysisResult analyzeSingleIngredient(String inciName, Double percentage) {
        List<RegulatoryIngredient> regulations = regulatoryRepository.findByInciName(inciName);
        if (regulations.isEmpty() && inciName != null && !inciName.isEmpty()) {
            regulations = regulatoryRepository.findByKoreanName(inciName);
        }
        return analyzeSingleIngredientWithRegs(inciName, percentage, regulations);
    }

    private IngredientAnalysisResult analyzeSingleIngredientWithRegs(String inciName, Double percentage, List<RegulatoryIngredient> regulations) {
        if (regulations == null || regulations.isEmpty()) {
            return IngredientAnalysisResult.builder()
                    .inciName(inciName)
                    .percentage(percentage)
                    .status("OK")
                    .message("등록된 규제 정보가 없습니다. (미관리 대상)")
                    .countryViolations(new ArrayList<>())
                    .build();
        }

        List<String> violations = new ArrayList<>();
        String status = "OK";
        StringBuilder message = new StringBuilder();

        // 모든 규제 레코드를 순회하며 가장 엄격한 규제를 적용
        for (RegulatoryIngredient reg : regulations) {
            // Check KR
            if ("PROHIBITED".equalsIgnoreCase(reg.getKrStatus()) && !violations.contains("KOREA (금지)")) {
                status = "DANGER";
                violations.add("KOREA (금지)");
            } else if ("RESTRICTED".equalsIgnoreCase(reg.getKrStatus())) {
                Double limit = reg.getKrLimit();
                if (limit != null && percentage > limit) {
                    String v = "KOREA (한도초과: " + limit + "%)";
                    if (!violations.contains(v)) { status = "DANGER"; violations.add(v); }
                }
            }

            // Check EU
            if ("PROHIBITED".equalsIgnoreCase(reg.getEuStatus()) && !violations.contains("EU (금지)")) {
                status = "DANGER";
                violations.add("EU (금지)");
            } else if ("RESTRICTED".equalsIgnoreCase(reg.getEuStatus())) {
                Double limit = reg.getEuLimit();
                if (limit != null && percentage > limit) {
                    String v = "EU (한도초과: " + limit + "%)";
                    if (!violations.contains(v)) { status = "DANGER"; violations.add(v); }
                }
            }

            // Check CN
            if ("PROHIBITED".equalsIgnoreCase(reg.getCnStatus()) && !violations.contains("CHINA (금지)")) {
                status = "DANGER";
                violations.add("CHINA (금지)");
            } else if ("RESTRICTED".equalsIgnoreCase(reg.getCnStatus())) {
                Double limit = reg.getCnLimit();
                if (limit != null && percentage > limit) {
                    String v = "CHINA (한도초과: " + limit + "%)";
                    if (!violations.contains(v)) { status = "DANGER"; violations.add(v); }
                }
            }

            // Check US
            if ("PROHIBITED".equalsIgnoreCase(reg.getUsStatus()) && !violations.contains("USA (금지)")) {
                status = "DANGER";
                violations.add("USA (금지)");
            } else if ("RESTRICTED".equalsIgnoreCase(reg.getUsStatus())) {
                Double limit = reg.getUsLimit();
                if (limit != null && percentage > limit) {
                    String v = "USA (한도초과: " + limit + "%)";
                    if (!violations.contains(v)) { status = "DANGER"; violations.add(v); }
                }
            }

            // Check JP
            if ("PROHIBITED".equalsIgnoreCase(reg.getJpStatus()) && !violations.contains("JAPAN (금지)")) {
                status = "DANGER";
                violations.add("JAPAN (금지)");
            } else if ("RESTRICTED".equalsIgnoreCase(reg.getJpStatus())) {
                Double limit = reg.getJpLimit();
                if (limit != null && percentage > limit) {
                    String v = "JAPAN (한도초과: " + limit + "%)";
                    if (!violations.contains(v)) { status = "DANGER"; violations.add(v); }
                }
            }
        }

        if (violations.isEmpty()) {
            message.append("모든 국가 규제를 준수합니다.");
        } else {
            message.append("다음 국가 규정 위반이 감지되었습니다: ").append(String.join(", ", violations));
        }

        return IngredientAnalysisResult.builder()
                .inciName(inciName)
                .percentage(percentage)
                .status(status)
                .message(message.toString())
                .countryViolations(violations)
                .build();
    }

    /**
     * 특정 규제 원료의 기본 정보, 국가별 상태/한도 및 세부 한도 목록을 수정하고 변경 이력을 기록합니다.
     *
     * @param id      수정할 규제 원료 ID
     * @param updated 수정 요청 DTO
     * @return 저장된 규제 원료 엔티티
     * @throws RuntimeException 해당 ID의 원료를 찾을 수 없는 경우
     */
    @org.springframework.transaction.annotation.Transactional
    public com.example.ims.entity.RegulatoryIngredient updateRegulatoryIngredient(Long id, com.example.ims.dto.RegulatoryIngredientUpdateDto updated) {
        log.info(">>>> [DEBUG] Updating ingredient id: {}, payload: {}", id, updated);
        com.example.ims.entity.RegulatoryIngredient existing = regulatoryRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Ingredient not found with id: " + id));
        
        String updater = "ADMIN";
        String inci = existing.getInciName();
        String kor = existing.getKoreanName();
        String cas = existing.getCasNumber();

        if (updated.getKoreanName() != null && !updated.getKoreanName().equals(existing.getKoreanName())) {
            logHistory(inci, updated.getKoreanName(), cas, "ALL", "koreanName", existing.getKoreanName(), updated.getKoreanName(), updater);
            existing.setKoreanName(updated.getKoreanName());
        }
        if (updated.getCasNumber() != null && !updated.getCasNumber().equals(existing.getCasNumber())) {
            logHistory(inci, kor, updated.getCasNumber(), "ALL", "casNumber", existing.getCasNumber(), updated.getCasNumber(), updater);
            existing.setCasNumber(updated.getCasNumber());
        }
        if (updated.getRemarks() != null && !updated.getRemarks().equals(existing.getRemarks())) {
            logHistory(inci, kor, cas, "ALL", "remarks", existing.getRemarks(), updated.getRemarks(), updater);
            existing.setRemarks(updated.getRemarks());
        }

        if (updated.getKrStatus() != null && !updated.getKrStatus().equals(existing.getKrStatus())) {
            logHistory(inci, kor, cas, "KR", "status", existing.getKrStatus(), updated.getKrStatus(), updater);
            existing.setKrStatus(updated.getKrStatus());
        }
        if (updated.getKrLimit() != null && !updated.getKrLimit().equals(existing.getKrLimit())) {
            logHistory(inci, kor, cas, "KR", "limit", String.valueOf(existing.getKrLimit()), String.valueOf(updated.getKrLimit()), updater);
            existing.setKrLimit(updated.getKrLimit());
        }

        if (updated.getEuStatus() != null && !updated.getEuStatus().equals(existing.getEuStatus())) {
            logHistory(inci, kor, cas, "EU", "status", existing.getEuStatus(), updated.getEuStatus(), updater);
            existing.setEuStatus(updated.getEuStatus());
        }
        if (updated.getEuLimit() != null && !updated.getEuLimit().equals(existing.getEuLimit())) {
            logHistory(inci, kor, cas, "EU", "limit", String.valueOf(existing.getEuLimit()), String.valueOf(updated.getEuLimit()), updater);
            existing.setEuLimit(updated.getEuLimit());
        }

        if (updated.getCnStatus() != null && !updated.getCnStatus().equals(existing.getCnStatus())) {
            logHistory(inci, kor, cas, "CN", "status", existing.getCnStatus(), updated.getCnStatus(), updater);
            existing.setCnStatus(updated.getCnStatus());
        }
        if (updated.getCnLimit() != null && !updated.getCnLimit().equals(existing.getCnLimit())) {
            logHistory(inci, kor, cas, "CN", "limit", String.valueOf(existing.getCnLimit()), String.valueOf(updated.getCnLimit()), updater);
            existing.setCnLimit(updated.getCnLimit());
        }

        if (updated.getUsStatus() != null && !updated.getUsStatus().equals(existing.getUsStatus())) {
            logHistory(inci, kor, cas, "US", "status", existing.getUsStatus(), updated.getUsStatus(), updater);
            existing.setUsStatus(updated.getUsStatus());
        }
        if (updated.getUsLimit() != null && !updated.getUsLimit().equals(existing.getUsLimit())) {
            logHistory(inci, kor, cas, "US", "limit", String.valueOf(existing.getUsLimit()), String.valueOf(updated.getUsLimit()), updater);
            existing.setUsLimit(updated.getUsLimit());
        }

        if (updated.getJpStatus() != null && !updated.getJpStatus().equals(existing.getJpStatus())) {
            logHistory(inci, kor, cas, "JP", "status", existing.getJpStatus(), updated.getJpStatus(), updater);
            existing.setJpStatus(updated.getJpStatus());
        }
        if (updated.getJpLimit() != null && !updated.getJpLimit().equals(existing.getJpLimit())) {
            logHistory(inci, kor, cas, "JP", "limit", String.valueOf(existing.getJpLimit()), String.valueOf(updated.getJpLimit()), updater);
            existing.setJpLimit(updated.getJpLimit());
        }

        if (updated.getIngredientLimitDetails() != null) {
            existing.getLimitDetails().clear();
            for (com.example.ims.dto.IngredientLimitDetailDto dto : updated.getIngredientLimitDetails()) {
                com.example.ims.entity.IngredientLimitDetail entity = com.example.ims.entity.IngredientLimitDetail.builder()
                        .ingredient(existing)
                        .country(dto.getCountry())
                        .productType(dto.getProductType())
                        .limitPercent(dto.getLimitPercent())
                        .conditionText(dto.getConditionText())
                        .isManual(true)
                        .build();
                existing.getLimitDetails().add(entity);
            }
        }

        return regulatoryRepository.save(existing);
    }

    private void logHistory(String inci, String kor, String cas, String country, String field, String oldVal, String newVal, String updater) {
        if (oldVal == null && newVal == null) return;
        if (oldVal != null && oldVal.equals(newVal)) return;

        historyRepository.save(com.example.ims.entity.IngredientRegulationHistory.builder()
                .inciName(inci)
                .koreanName(kor)
                .casNumber(cas)
                .changeType("UPDATE")
                .country(country)
                .fieldName(field)
                .oldValue(oldVal)
                .newValue(newVal)
                .updatedBy(updater)
                .build());
    }
}
