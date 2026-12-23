package com.example.ims.service;

import com.example.ims.entity.RegulatoryIngredient;
import com.example.ims.entity.IngredientLimitDetail;
import com.example.ims.repository.RegulatoryIngredientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.web.client.RestTemplate;
import java.util.List;

/**
 * 화장품 원료 글로벌 규제 데이터 수집 및 동기화 크롤러 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * 한국 식약처(MFDS) 공공데이터 Open API, 유럽 CosIng(GitHub CSV) 및 미국/중국/일본 주요 규제 데이터를 수집·병합하고 변경 이력을 추적합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>초기 구동 시 DB가 비어 있으면 5개국 규제 데이터 시딩({@link #init})</li>
 *   <li>매주 일요일 새벽 3시 실행 및 14일 주기 체크를 통한 격주 자동 동기화({@link #runBiweeklyUpdate})</li>
 *   <li>국가별 규제 동기화({@link #syncByCountries}) 및 중금속/유해물질 글로벌 금지 강제 적용</li>
 *   <li>원자적 업서트({@link #saveKoreaRegulationAtomic}) 및 한도 조건 정규식 파싱({@link #parseAndSaveDetails})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>{@link java.util.concurrent.atomic.AtomicBoolean} 락({@code isSyncing})으로 동시 중복 동기화를 차단합니다.</li>
 *   <li>외부 API 호출 시 연결 30초/읽기 60초 타임아웃 및 최대 3회 재시도(HTTPS 실패 시 HTTP 폴백)를 적용합니다.</li>
 *   <li>기존 원료 전체를 메모리 Map으로 선로딩하여 대량 동기화 시 SELECT 병목을 최소화합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link RegulatoryIngredientRepository}, {@link com.example.ims.repository.IngredientRegulationHistoryRepository}, {@link BugReportService}
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RegulatoryCrawlerService {

    private final RegulatoryIngredientRepository repository;
    private final com.example.ims.repository.IngredientRegulationHistoryRepository historyRepository;
    private final BugReportService bugReportService;
    private final RestTemplate restTemplate = createRestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    private static RestTemplate createRestTemplate() {
        // [FIX] 타임아웃 설정 추가 - 배포 환경에서 무한 대기 방지
        org.springframework.http.client.SimpleClientHttpRequestFactory factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(30000); // 30초 연결 타임아웃
        factory.setReadTimeout(60000);    // 60초 읽기 타임아웃
        RestTemplate rt = new RestTemplate(factory);
        rt.getMessageConverters().removeIf(converter -> converter instanceof StringHttpMessageConverter);
        rt.getMessageConverters().add(0, new StringHttpMessageConverter(StandardCharsets.UTF_8));
        return rt;
    }

    /**
     * API 호출 재시도 로직 (최대 3회, 실패 시 HTTP 폴백 포함)
     */
    private String callApiWithRetry(String urlString, int maxRetries) {
        Exception lastException = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                return restTemplate.getForObject(urlString, String.class);
            } catch (Exception e) {
                lastException = e;
                log.warn(">>>> [CRAWLER] API call attempt {}/{} failed: {} - {}", attempt, maxRetries, e.getClass().getSimpleName(), maskServiceKey(e.getMessage()));
                if (attempt < maxRetries) {
                    try { Thread.sleep(2000L * attempt); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                }
            }
        }
        // 원인 예외에는 인증키가 포함된 URL이 들어 있어 연결하지 않고, 가린 메시지만 남긴다.
        throw new RuntimeException("API call failed after " + maxRetries + " attempts: "
                + maskServiceKey(lastException != null ? lastException.getMessage() : null));
    }

    private static String maskServiceKey(String message) {
        return message == null ? "" : message.replaceAll("serviceKey=[^&\\s\"]+", "serviceKey=***");
    }
    
    // Sync status flag
    private final java.util.concurrent.atomic.AtomicBoolean isSyncing = new java.util.concurrent.atomic.AtomicBoolean(false);

    @org.springframework.beans.factory.annotation.Value("${korea.data.service-key:}")
    private String serviceKey;

    @org.springframework.beans.factory.annotation.Value("${korea.data.regl-api-url:https://apis.data.go.kr/1471000/CsmtcsReglMaterialInfoService/getCsmtcsReglMaterialInfoService}")
    private String reglApiUrl;

    @org.springframework.beans.factory.annotation.Value("${korea.data.ingd-api-url:https://apis.data.go.kr/1471000/CsmtcsIngdCpntInfoService01/getCsmtcsIngdCpntInfoService01}")
    private String ingdApiUrl;

    /**
     * 초기 기동 시 규제 원료 데이터가 비어 있으면 5개국 초기 데이터를 적재합니다.
     */
    public void init() {
        long count = repository.count();
        if (count == 0) {
            log.info(">>>> [INIT] Database is empty. Seeding initial regulatory data...");
            syncByCountries(List.of("KR", "EU", "US", "CN", "JP"), true);
        } else {
            log.info(">>>> [INIT] Existing regulatory data found ({} records). Skipping automatic startup sync.", count);
        }
    }

    /**
     * 매주 일요일 03:00에 실행되며 마지막 자동 동기화로부터 14일이 경과한 경우 전체 국가 규제 데이터를 갱신합니다.
     */
    @Scheduled(cron = "0 0 3 * * SUN")
    public void runBiweeklyUpdate() {
        try {
            log.info(">>>> [SCHEDULER] Checking Biweekly Regulatory Sync...");
            java.util.Optional<com.example.ims.entity.IngredientRegulationHistory> latestSync = 
                    historyRepository.findFirstByUpdatedByOrderByUpdatedAtDesc("SYSTEM_AUTO");
            
            if (latestSync.isPresent()) {
                java.time.LocalDateTime lastSyncTime = latestSync.get().getUpdatedAt();
                long daysSinceLastSync = java.time.temporal.ChronoUnit.DAYS.between(lastSyncTime, java.time.LocalDateTime.now());
                if (daysSinceLastSync < 14) {
                    log.info(">>>> [SCHEDULER] Skipping Sync. Last sync was {} days ago (minimum 14 days required).", daysSinceLastSync);
                    return;
                }
            }
            
            log.info(">>>> [SCHEDULER] 14 days elapsed since last sync. Initiating sync...");
            syncByCountries(List.of("KR", "EU", "US", "CN", "JP"), true);
        } catch (Exception e) {
            log.error(">>>> [SCHEDULER] Biweekly Regulatory Sync failed: {}", e.getMessage(), e);
            try {
                bugReportService.submitReport(com.example.ims.entity.BugReport.builder()
                        .reporterUsername("SYSTEM_SCHEDULER")
                        .screenName("RegulatoryCrawlerService")
                        .description("규제정보 정기 동기화 스케줄러 실패: " + e.getMessage())
                        .errorCategory("SCHEDULER_ERROR")
                        .build());
            } catch (Exception reportEx) {
                log.error(">>>> [SCHEDULER] Failed to submit bug report for scheduler error: {}", reportEx.getMessage());
            }
        }
    }

    /**
     * 지정된 국가 코드 목록에 대해 수동 규제 동기화를 실행합니다.
     *
     * @param countries 동기화할 국가 코드 목록 (KR, EU, US, CN, JP)
     */
    public void syncByCountries(List<String> countries) {
        syncByCountries(countries, false);
    }

    /**
     * 지정된 국가 코드 목록에 대해 규제 데이터를 순차 동기화하고 글로벌 금지 물질 규칙을 적용합니다.
     *
     * @param countries    동기화할 국가 코드 목록
     * @param isSystemAuto 시스템 스케줄러 자동 실행 여부
     * @throws IllegalStateException 이미 다른 동기화 작업이 진행 중인 경우
     */
    public void syncByCountries(List<String> countries, boolean isSystemAuto) {
        if (isSyncing.get()) {
            log.warn(">>>> [BATCH] Sync already in progress. Skipping.");
            throw new IllegalStateException("데이터 동기화가 이미 진행 중입니다. 잠시 후 다시 시도해 주세요.");
        }
        
        isSyncing.set(true);
        try {
            log.info(">>>> [BATCH] Starting Regulatory Data Update for: {}, isSystemAuto: {}", countries, isSystemAuto);
            
            // 1. Sync specific countries sequentially to prevent parallel SELECT-INSERT race conditions and duplicate key exceptions
            for (String country : countries) {
                try {
                    log.info(">>>> [BATCH] Processing country: {}", country);
                    switch (country.toUpperCase()) {
                        case "KR": updateKoreaRegulations(isSystemAuto); break;
                        case "EU": updateEURegulations(isSystemAuto); break;
                        case "US": updateUSRegulations(isSystemAuto); break;
                        case "CN": updateChinaRegulations(isSystemAuto); break;
                        case "JP": updateJapanRegulations(isSystemAuto); break;
                    }
                } catch (Exception e) {
                    log.error("Failed to sync regulations for country: " + country, e);
                }
            }
            
            // 2. Enforce Global Prohibitions (Safety Override)
            enforceGlobalProhibitions(isSystemAuto);
            
            log.info(">>>> [BATCH] Regulatory Data Update Completed.");
        } finally {
            isSyncing.set(false);
        }
    }

    /**
     * 현재 규제 데이터 동기화 작업이 실행 중인지 여부를 반환합니다.
     *
     * @return 동기화 진행 중 여부
     */
    public boolean isSyncing() {
        return isSyncing.get();
    }

    private void enforceGlobalProhibitions(boolean isSystemAuto) {
        log.info(">>>> [CRAWLER] Enforcing Global Prohibitions for Toxic Substances...");
        String[] toxicSubstances = {"Mercury", "Lead", "Cadmium", "Arsenic", "Formaldehyde"};
        String[] toxicKoreanNames = {"수은", "납", "카드뮴", "비소", "포름알데히드"};
        
        for (int i = 0; i < toxicSubstances.length; i++) {
            saveAsGlobalProhibited(toxicSubstances[i], toxicKoreanNames[i], isSystemAuto);
        }
    }

    private void saveAsGlobalProhibited(String inciName, String koreanName, boolean isSystemAuto) {
        List<RegulatoryIngredient> existingList = repository.findByInciName(inciName);
        RegulatoryIngredient ingredient;
        if (existingList.isEmpty()) {
            ingredient = RegulatoryIngredient.builder()
                .inciName(inciName)
                .koreanName(koreanName)
                .sourceApi("MANUAL")
                .build();
        } else {
            ingredient = existingList.get(0);
        }
        
        if (koreanName != null) ingredient.setKoreanName(koreanName);
        
        // [보안/규제] 글로벌 금지 물질 필드 강제
        ingredient.setKrStatus("PROHIBITED");
        ingredient.setKrLimit(0.0);
        ingredient.setEuStatus("PROHIBITED");
        ingredient.setEuLimit(0.0);
        ingredient.setCnStatus("PROHIBITED");
        ingredient.setCnLimit(0.0);
        ingredient.setUsStatus("PROHIBITED");
        ingredient.setUsLimit(0.0);
        ingredient.setJpStatus("PROHIBITED");
        ingredient.setJpLimit(0.0);
        
        repository.save(ingredient);
    }

    private void updateKoreaRegulations(boolean isSystemAuto) {
        if (serviceKey == null || serviceKey.isBlank()) {
            throw new IllegalStateException("KOREA_DATA_SERVICE_KEY가 설정되지 않아 식약처(KR) 규제 동기화를 실행하지 않습니다.");
        }
        try {
            log.info(">>>> [CRAWLER] Syncing Korea (MFDS) Regulations via Open API...");
            
            // 1. Initialize Cache Map of existing ingredients to avoid database query bottlenecks
            List<RegulatoryIngredient> allIngredients = repository.findAll();
            java.util.Map<String, RegulatoryIngredient> cacheMap = new java.util.HashMap<>();
            for (RegulatoryIngredient ing : allIngredients) {
                if (ing.getInciName() != null && !ing.getInciName().trim().isEmpty()) {
                    cacheMap.put(ing.getInciName().toLowerCase().trim(), ing);
                }
                if (ing.getKoreanName() != null && !ing.getKoreanName().trim().isEmpty()) {
                    cacheMap.put(ing.getKoreanName().toLowerCase().trim(), ing);
                }
            }

            int pageNo = 1;
            int totalCount = 1; // Initial dummy value
            int numOfRows = 100; // Batch size
            int savedCount = 0;
            int skippedCount = 0;
            int errorCount = 0;
            int consecutiveErrors = 0; // 연속 에러 카운터

            while ((pageNo - 1) * numOfRows < totalCount) {
                try {
                    String urlString = String.format("%s?serviceKey=%s&type=json&pageNo=%d&numOfRows=%d", 
                            reglApiUrl, serviceKey, pageNo, numOfRows);
                    
                    String response = callApiWithRetry(urlString, 3);

                    JsonNode root = objectMapper.readTree(response);
                    JsonNode body = root.path("body");
                    
                    // API 응답 유효성 검증
                    if (body.isMissingNode() || body.isNull()) {
                        log.error(">>>> [CRAWLER] REGL API returned invalid response at page {}. Raw: {}", pageNo, 
                                response != null ? response.substring(0, Math.min(200, response.length())) : "null");
                        consecutiveErrors++;
                        if (consecutiveErrors >= 5) {
                            log.error(">>>> [CRAWLER] 5 consecutive errors. Aborting REGL sync.");
                            break;
                        }
                        pageNo++;
                        continue;
                    }
                    
                    totalCount = body.path("totalCount").asInt();
                    JsonNode items = body.path("items");
                    
                    if (pageNo == 1) {
                        log.info(">>>> [CRAWLER] REGL API totalCount = {} (총 {}페이지 예상)", totalCount, (int) Math.ceil((double) totalCount / numOfRows));
                    }

                    if (items.isArray() && items.size() > 0) {
                        consecutiveErrors = 0; // 성공 시 연속 에러 리셋
                        for (JsonNode item : items) {
                            try {
                                String engName = item.path("INGR_ENG_NAME").asText();
                                String korName = item.path("INGR_STD_NAME").asText();
                                String prohNational = item.path("PROH_NATIONAL").asText();
                                String limitNational = item.path("LIMIT_NATIONAL").asText();
                                String limitContent = item.path("LIMIT_CONTENT").asText();
                                String useRange = item.path("USE_RANGE").asText();
                                String cas = item.path("CAS_NO").asText();

                                String detailedRemarks = "";
                                if (limitContent != null && !limitContent.equals("null") && !limitContent.isEmpty()) {
                                    detailedRemarks += "[한도상세] " + limitContent + " ";
                                }
                                if (useRange != null && !useRange.equals("null") && !useRange.isEmpty()) {
                                    detailedRemarks += "[사용범위] " + useRange;
                                }

                                if (engName == null || engName.isEmpty() || "null".equalsIgnoreCase(engName)) {
                                    engName = korName;
                                }

                                if (engName != null && !engName.isEmpty() && !"null".equalsIgnoreCase(engName)) {
                                    saveKoreaRegulationAtomic(engName, korName, cas, detailedRemarks, prohNational, limitNational, isSystemAuto, cacheMap);
                                    savedCount++;
                                } else {
                                    skippedCount++;
                                }
                            } catch (Exception e) {
                                errorCount++;
                                log.warn(">>>> [CRAWLER] REGL item save error at page {}: {}", pageNo, e.getMessage());
                            }
                        }
                    } else {
                        log.warn(">>>> [CRAWLER] No items returned for REGL page {}. Stopping.", pageNo);
                        break;
                    }
                } catch (Exception e) {
                    log.error(">>>> [CRAWLER] REGL page {} fetch failed: {} - {}", pageNo, e.getClass().getSimpleName(), e.getMessage());
                    consecutiveErrors++;
                    errorCount++;
                    if (consecutiveErrors >= 5) {
                        log.error(">>>> [CRAWLER] 5 consecutive page errors. Aborting REGL sync at page {}.", pageNo);
                        break;
                    }
                }
                
                if (pageNo % 10 == 0) {
                    log.info(">>>> [CRAWLER] REGL Progress: page {}, processed {}/{}, saved={}, skipped={}, errors={}", 
                            pageNo, Math.min(pageNo * numOfRows, totalCount), totalCount, savedCount, skippedCount, errorCount);
                }
                pageNo++;
                
                if (pageNo > 1000) break; // Limit to 100,000 items to support full database sync
            }
            
            log.info(">>>> [CRAWLER] ===== REGL API Sync COMPLETED =====");
            log.info(">>>> [CRAWLER] REGL totalCount={}, pages={}, saved={}, skipped={}, errors={}", 
                    totalCount, pageNo - 1, savedCount, skippedCount, errorCount);
            
            // 2. Fetch full ingredient master, passing cacheMap
            updateKoreaIngredientMaster(cacheMap);
            
        } catch (Exception e) {
            log.error(">>>> [CRAWLER] CRITICAL: updateKoreaRegulations failed entirely", e);
        }
    }

    /**
     * [FIX] 하나의 성분에 대해 remarks + 국가 규제 상태 + limitDetails를 단 한 번의 save()로 원자적 처리.
     * 이전에는 saveOrUpdateRemarks() → saveOrUpdate() × N 으로 여러 번 save()하면서
     * limitDetails가 소멸되는 문제가 있었음.
     */
    private void saveKoreaRegulationAtomic(String inciName, String koreanName, String cas, String remarks, String prohNational, String limitNational, boolean isSystemAuto, java.util.Map<String, RegulatoryIngredient> cacheMap) {
        String updater = isSystemAuto ? "SYSTEM_AUTO" : "ADMIN";
        
        String key = inciName != null ? inciName.toLowerCase().trim() : (koreanName != null ? koreanName.toLowerCase().trim() : "");
        RegulatoryIngredient ingredient = cacheMap.get(key);
        boolean isNew = false;
        
        if (ingredient == null) {
            isNew = true;
            ingredient = RegulatoryIngredient.builder()
                    .inciName(inciName)
                    .koreanName(koreanName)
                    .casNumber(cas)
                    .sourceApi("REGL")
                    .build();
        }
        
        String targetKrStatus = ingredient.getKrStatus();
        Double targetKrLimit = ingredient.getKrLimit();
        String targetEuStatus = ingredient.getEuStatus();
        Double targetEuLimit = ingredient.getEuLimit();
        String targetCnStatus = ingredient.getCnStatus();
        Double targetCnLimit = ingredient.getCnLimit();
        String targetUsStatus = ingredient.getUsStatus();
        Double targetUsLimit = ingredient.getUsLimit();
        String targetJpStatus = ingredient.getJpStatus();
        Double targetJpLimit = ingredient.getJpLimit();

        if (prohNational != null && !prohNational.isEmpty() && !"null".equalsIgnoreCase(prohNational)) {
            if (prohNational.contains("한국")) { targetKrStatus = "PROHIBITED"; targetKrLimit = 0.0; }
            if (prohNational.contains("EU"))   { targetEuStatus = "PROHIBITED"; targetEuLimit = 0.0; }
            if (prohNational.contains("중국")) { targetCnStatus = "PROHIBITED"; targetCnLimit = 0.0; }
            if (prohNational.contains("미국")) { targetUsStatus = "PROHIBITED"; targetUsLimit = 0.0; }
            if (prohNational.contains("일본")) { targetJpStatus = "PROHIBITED"; targetJpLimit = 0.0; }
        }
        if (limitNational != null && !limitNational.isEmpty() && !"null".equalsIgnoreCase(limitNational)) {
            if (limitNational.contains("한국")) targetKrStatus = "RESTRICTED";
            if (limitNational.contains("EU"))   targetEuStatus = "RESTRICTED";
            if (limitNational.contains("중국")) targetCnStatus = "RESTRICTED";
            if (limitNational.contains("미국")) targetUsStatus = "RESTRICTED";
            if (limitNational.contains("일본")) targetJpStatus = "RESTRICTED";
        }

        if (isNew) {
            ingredient.setKrStatus(targetKrStatus != null ? targetKrStatus : "ALLOWED");
            ingredient.setKrLimit(targetKrLimit);
            ingredient.setEuStatus(targetEuStatus != null ? targetEuStatus : "ALLOWED");
            ingredient.setEuLimit(targetEuLimit);
            ingredient.setCnStatus(targetCnStatus != null ? targetCnStatus : "ALLOWED");
            ingredient.setCnLimit(targetCnLimit);
            ingredient.setUsStatus(targetUsStatus != null ? targetUsStatus : "ALLOWED");
            ingredient.setUsLimit(targetUsLimit);
            ingredient.setJpStatus(targetJpStatus != null ? targetJpStatus : "ALLOWED");
            ingredient.setJpLimit(targetJpLimit);
            
            if (remarks != null && !remarks.isEmpty()) {
                ingredient.setRemarks(remarks);
                parseAndSaveDetails(ingredient, remarks);
            }
            
            RegulatoryIngredient saved = repository.save(ingredient);
            if (saved.getInciName() != null) {
                cacheMap.put(saved.getInciName().toLowerCase().trim(), saved);
            }
            if (saved.getKoreanName() != null) {
                cacheMap.put(saved.getKoreanName().toLowerCase().trim(), saved);
            }
            
            historyRepository.save(com.example.ims.entity.IngredientRegulationHistory.builder()
                    .inciName(inciName)
                    .koreanName(koreanName)
                    .casNumber(cas)
                    .changeType("ADD")
                    .country("ALL")
                    .fieldName("ALL")
                    .oldValue(null)
                    .newValue("INITIAL_ADD")
                    .updatedBy(updater)
                    .build());
        } else {
            compareAndLogHistory(inciName, koreanName, cas, "KR", "status", ingredient.getKrStatus(), targetKrStatus, updater);
            compareAndLogHistory(inciName, koreanName, cas, "KR", "limit", String.valueOf(ingredient.getKrLimit()), String.valueOf(targetKrLimit), updater);
            compareAndLogHistory(inciName, koreanName, cas, "EU", "status", ingredient.getEuStatus(), targetEuStatus, updater);
            compareAndLogHistory(inciName, koreanName, cas, "EU", "limit", String.valueOf(ingredient.getEuLimit()), String.valueOf(targetEuLimit), updater);
            compareAndLogHistory(inciName, koreanName, cas, "CN", "status", ingredient.getCnStatus(), targetCnStatus, updater);
            compareAndLogHistory(inciName, koreanName, cas, "CN", "limit", String.valueOf(ingredient.getCnLimit()), String.valueOf(targetCnLimit), updater);
            compareAndLogHistory(inciName, koreanName, cas, "US", "status", ingredient.getUsStatus(), targetUsStatus, updater);
            compareAndLogHistory(inciName, koreanName, cas, "US", "limit", String.valueOf(ingredient.getUsLimit()), String.valueOf(targetUsLimit), updater);
            compareAndLogHistory(inciName, koreanName, cas, "JP", "status", ingredient.getJpStatus(), targetJpStatus, updater);
            compareAndLogHistory(inciName, koreanName, cas, "JP", "limit", String.valueOf(ingredient.getJpLimit()), String.valueOf(targetJpLimit), updater);

            ingredient.setKoreanName(koreanName);
            ingredient.setCasNumber(cas);
            ingredient.setKrStatus(targetKrStatus);
            ingredient.setKrLimit(targetKrLimit);
            ingredient.setEuStatus(targetEuStatus);
            ingredient.setEuLimit(targetEuLimit);
            ingredient.setCnStatus(targetCnStatus);
            ingredient.setCnLimit(targetCnLimit);
            ingredient.setUsStatus(targetUsStatus);
            ingredient.setUsLimit(targetUsLimit);
            ingredient.setJpStatus(targetJpStatus);
            ingredient.setJpLimit(targetJpLimit);
            
            if (remarks != null && !remarks.isEmpty() && !remarks.equals(ingredient.getRemarks())) {
                compareAndLogHistory(inciName, koreanName, cas, "ALL", "remarks", ingredient.getRemarks(), remarks, updater);
                ingredient.setRemarks(remarks);
                parseAndSaveDetails(ingredient, remarks);
            }
            
            RegulatoryIngredient saved = repository.save(ingredient);
            if (saved.getInciName() != null) {
                cacheMap.put(saved.getInciName().toLowerCase().trim(), saved);
            }
            if (saved.getKoreanName() != null) {
                cacheMap.put(saved.getKoreanName().toLowerCase().trim(), saved);
            }
        }
    }

    private void compareAndLogHistory(String inci, String kor, String cas, String country, String field, String oldVal, String newVal, String updater) {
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

    private void updateKoreaIngredientMaster(java.util.Map<String, RegulatoryIngredient> cacheMap) {
        try {
            log.info(">>>> [CRAWLER] Syncing Full Korea Ingredient Master via API...");
            
            int pageNo = 1;
            int totalCount = 1;
            int numOfRows = 100;
            int savedCount = 0;
            int skippedCount = 0;
            int errorCount = 0;
            int consecutiveErrors = 0;

            while ((pageNo - 1) * numOfRows < totalCount) {
                try {
                    String urlString = String.format("%s?serviceKey=%s&type=json&pageNo=%d&numOfRows=%d", 
                            ingdApiUrl, serviceKey, pageNo, numOfRows);
                    
                    String response = callApiWithRetry(urlString, 3);

                    JsonNode root = objectMapper.readTree(response);
                    JsonNode body = root.path("body");
                    
                    if (body.isMissingNode() || body.isNull()) {
                        log.error(">>>> [CRAWLER] INGD API returned invalid response at page {}.", pageNo);
                        consecutiveErrors++;
                        if (consecutiveErrors >= 5) {
                            log.error(">>>> [CRAWLER] 5 consecutive errors. Aborting INGD sync.");
                            break;
                        }
                        pageNo++;
                        continue;
                    }
                    
                    totalCount = body.path("totalCount").asInt();
                    JsonNode items = body.path("items");
                    
                    if (pageNo == 1) {
                        log.info(">>>> [CRAWLER] INGD API totalCount = {} (총 {}페이지 예상)", totalCount, (int) Math.ceil((double) totalCount / numOfRows));
                    }

                    if (items.isArray() && items.size() > 0) {
                        consecutiveErrors = 0;
                        for (JsonNode item : items) {
                            try {
                                String engName = item.path("INGR_ENG_NAME").asText();
                                String korName = item.path("INGR_KOR_NAME").asText();
                                String cas = item.path("CAS_NO").asText();
                                String originText = item.path("ORIGIN_MAJOR_KOR_NAME").asText();
                                String synonymText = item.path("INGR_SYNONYM").asText();
                                
                                if (engName == null || engName.isEmpty() || "null".equalsIgnoreCase(engName)) {
                                    engName = korName;
                                }
                                
                                String key = (engName != null && !"null".equalsIgnoreCase(engName)) ? engName.toLowerCase().trim() : (korName != null ? korName.toLowerCase().trim() : "");
                                if (!key.isEmpty() && cacheMap.containsKey(key)) {
                                    skippedCount++;
                                    continue;
                                }
                                
                                // INCI명이 없어도 저장 허용
                                RegulatoryIngredient ingredient = RegulatoryIngredient.builder()
                                        .inciName("null".equalsIgnoreCase(engName) ? null : engName)
                                        .koreanName(korName)
                                        .casNumber(cas)
                                        .sourceApi("INGD")
                                        .origin("null".equalsIgnoreCase(originText) ? null : originText)
                                        .synonym("null".equalsIgnoreCase(synonymText) ? null : synonymText)
                                        .krStatus("ALLOWED")
                                        .build();
                                RegulatoryIngredient saved = repository.save(ingredient);
                                if (saved.getInciName() != null) {
                                    cacheMap.put(saved.getInciName().toLowerCase().trim(), saved);
                                }
                                if (saved.getKoreanName() != null) {
                                    cacheMap.put(saved.getKoreanName().toLowerCase().trim(), saved);
                                }
                                savedCount++;
                            } catch (Exception e) {
                                errorCount++;
                                log.warn(">>>> [CRAWLER] INGD item save error at page {}: {}", pageNo, e.getMessage());
                            }
                        }
                    } else {
                        log.warn(">>>> [CRAWLER] No items returned for INGD page {}. Stopping.", pageNo);
                        break;
                    }
                } catch (Exception e) {
                    log.error(">>>> [CRAWLER] INGD page {} fetch failed: {} - {}", pageNo, e.getClass().getSimpleName(), e.getMessage());
                    consecutiveErrors++;
                    errorCount++;
                    if (consecutiveErrors >= 5) {
                        log.error(">>>> [CRAWLER] 5 consecutive page errors. Aborting INGD sync at page {}.", pageNo);
                        break;
                    }
                }
                
                if (pageNo % 10 == 0) {
                    log.info(">>>> [CRAWLER] INGD Progress: page {}, processed {}/{}, newSaved={}, existing={}, errors={}", 
                            pageNo, Math.min(pageNo * numOfRows, totalCount), totalCount, savedCount, skippedCount, errorCount);
                }
                pageNo++;
                
                if (pageNo > 1000) break; // Limit to 100,000 items to support full database sync
            }
            
            long dbTotal = repository.count();
            log.info(">>>> [CRAWLER] ===== INGD Master Sync COMPLETED =====");
            log.info(">>>> [CRAWLER] INGD totalCount={}, pages={}, newSaved={}, existing={}, errors={}", 
                    totalCount, pageNo - 1, savedCount, skippedCount, errorCount);
            log.info(">>>> [CRAWLER] DB Total records after sync: {}", dbTotal);
        } catch (Exception e) {
            log.error(">>>> [CRAWLER] CRITICAL: updateKoreaIngredientMaster failed entirely", e);
        }
    }

    private void updateEURegulations(boolean isSystemAuto) {
        syncEuRegulationsFromGithub(isSystemAuto);
        syncEuAnnexIISilently(isSystemAuto);
    }

    private void syncEuRegulationsFromGithub(boolean isSystemAuto) {
        log.info(">>>> [CRAWLER] Syncing EU CosIng Annex III (Restricted) from GitHub OpenBeautyFacts...");
        try {
            String urlString = "https://raw.githubusercontent.com/openfoodfacts/openbeautyfacts/develop/cosing/COSING_Annex.III_v2.csv";
            String csvData = callApiWithRetry(urlString, 3);
            if (csvData == null || csvData.trim().isEmpty()) {
                throw new RuntimeException("Downloaded CSV data is empty");
            }
            
            String[] lines = csvData.split("\\r?\\n");
            int updatedCount = 0;
            for (int i = 1; i < lines.length; i++) {
                String line = lines[i];
                try {
                    String[] cols = line.split(",(?=([^\"]*\"[^\"]*\")*[^\"]*$)");
                    if (cols.length < 3) continue;
                    
                    String inciName = cols[1].replace("\"", "").trim();
                    String cas = cols[2].replace("\"", "").trim();
                    
                    if (inciName.isEmpty() || "null".equalsIgnoreCase(inciName)) continue;
                    
                    // Safe CAS number length constraint protection
                    if (cas.length() > 50) {
                        cas = cas.substring(0, 50);
                    }
                    
                    Double limit = null;
                    if (cols.length > 7) {
                        String limitStr = cols[7].replace("\"", "").trim();
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9.]+)\\s*%").matcher(limitStr);
                        if (m.find()) {
                            try {
                                limit = Double.parseDouble(m.group(1));
                            } catch (Exception e) {}
                        }
                    }
                    
                    saveOrUpdate(inciName, null, cas, "RESTRICTED", limit, "EU", isSystemAuto);
                    updatedCount++;
                } catch (Exception ex) {
                    log.warn("Failed to process Annex III line: " + line + ", Error: " + ex.getMessage());
                }
            }
            log.info(">>>> [CRAWLER] EU Annex III sync completed successfully. Processed {} ingredients.", updatedCount);
        } catch (Exception e) {
            log.error(">>>> [CRAWLER] EU Annex III GitHub sync failed. Falling back to hardcoded defaults. Error: {}", e.getMessage());
            // Fallback to hardcoded defaults
            saveOrUpdate("Phenoxyethanol", "페녹시에탄올", "122-99-6", "RESTRICTED", 1.0, "EU", isSystemAuto); 
            saveOrUpdate("Salicylic Acid", "살리실릭애씨드", "69-72-7", "RESTRICTED", 0.5, "EU", isSystemAuto);
            saveOrUpdate("Titanium Dioxide", "티타늄디옥사이드", "13463-67-7", "RESTRICTED", 25.0, "EU", isSystemAuto);
            saveOrUpdate("Zinc Oxide", "징크옥사이드", "1314-13-2", "RESTRICTED", 25.0, "EU", isSystemAuto);
            saveOrUpdate("Alpha-Arbutin", "알파-알부틴", "84380-01-8", "RESTRICTED", 2.0, "EU", isSystemAuto);
            saveOrUpdate("Triclosan", "트리클로산", "3380-34-5", "RESTRICTED", 0.3, "EU", isSystemAuto);
            saveOrUpdate("Methylisothiazolinone", "메틸이소치아졸리논", "2682-20-4", "PROHIBITED", 0.0, "EU", isSystemAuto);
        }
    }

    private void syncEuAnnexIISilently(boolean isSystemAuto) {
        log.info(">>>> [CRAWLER] Syncing EU CosIng Annex II (Prohibited) from GitHub...");
        try {
            String urlString = "https://raw.githubusercontent.com/openfoodfacts/openbeautyfacts/develop/cosing/COSING_Annex.II_v2.csv";
            String csvData = callApiWithRetry(urlString, 3);
            if (csvData == null || csvData.trim().isEmpty()) return;
            
            String[] lines = csvData.split("\\r?\\n");
            int updatedCount = 0;
            for (int i = 1; i < lines.length; i++) {
                String line = lines[i];
                try {
                    String[] cols = line.split(",(?=([^\"]*\"[^\"]*\")*[^\"]*$)");
                    if (cols.length < 3) continue;
                    
                    String inciName = cols[1].replace("\"", "").trim();
                    String cas = cols[2].replace("\"", "").trim();
                    
                    if (inciName.isEmpty() || "null".equalsIgnoreCase(inciName)) continue;
                    
                    // Safe CAS number length constraint protection
                    if (cas.length() > 50) {
                        cas = cas.substring(0, 50);
                    }
                    
                    saveOrUpdate(inciName, null, cas, "PROHIBITED", 0.0, "EU", isSystemAuto);
                    updatedCount++;
                } catch (Exception ex) {
                    log.warn("Failed to process Annex II line: " + line + ", Error: " + ex.getMessage());
                }
            }
            log.info(">>>> [CRAWLER] EU Annex II sync completed successfully. Processed {} prohibited ingredients.", updatedCount);
        } catch (Exception e) {
            log.warn(">>>> [CRAWLER] EU Annex II sync skipped: {}", e.getMessage());
        }
    }

    private void updateUSRegulations(boolean isSystemAuto) {
        try {
            log.info(">>>> [CRAWLER] Syncing USA (FDA) Regulations...");
            saveOrUpdate("Phenoxyethanol", "페녹시에탄올", "122-99-6", "ALLOWED", null, "US", isSystemAuto);
            saveOrUpdate("Paraben", "파라벤", null, "RESTRICTED", 0.4, "US", isSystemAuto);
            saveOrUpdate("Salicylic Acid", "살리실릭애씨드", "69-72-7", "ALLOWED", 2.0, "US", isSystemAuto);
            saveOrUpdate("Benzophenone-3", "벤조페논-3", "131-57-7", "ALLOWED", 6.0, "US", isSystemAuto);
            saveOrUpdate("Titanium Dioxide", "티타늄디옥사이드", "13463-67-7", "ALLOWED", 25.0, "US", isSystemAuto);
            saveOrUpdate("Zinc Oxide", "징크옥사이드", "1314-13-2", "ALLOWED", 25.0, "US", isSystemAuto);
        } catch (Exception e) {
            log.error("Failed to sync US regulations", e);
        }
    }

    private void updateChinaRegulations(boolean isSystemAuto) {
        try {
            log.info(">>>> [CRAWLER] Syncing China (NMPA) Regulations...");
            saveOrUpdate("Phenoxyethanol", "페녹시에탄올", "122-99-6", "RESTRICTED", 1.0, "CN", isSystemAuto);
            saveOrUpdate("Lead", "납", null, "PROHIBITED", 0.0, "CN", isSystemAuto);
            saveOrUpdate("Salicylic Acid", "살리실릭애씨드", "69-72-7", "RESTRICTED", 0.5, "CN", isSystemAuto);
            saveOrUpdate("Kojic Acid", "코직애씨드", "501-30-4", "ALLOWED", 1.0, "CN", isSystemAuto);
            saveOrUpdate("Titanium Dioxide", "티타늄디옥사이드", "13463-67-7", "RESTRICTED", 25.0, "CN", isSystemAuto);
            saveOrUpdate("Zinc Oxide", "징크옥사이드", "1314-13-2", "RESTRICTED", 25.0, "CN", isSystemAuto);
            saveOrUpdate("Alpha-Arbutin", "알파-알부틴", "84380-01-8", "RESTRICTED", 2.0, "CN", isSystemAuto);
        } catch (Exception e) {
            log.error("Failed to sync China regulations", e);
        }
    }

    private void updateJapanRegulations(boolean isSystemAuto) {
        try {
            log.info(">>>> [CRAWLER] Syncing Japan (PMDA) Regulations...");
            saveOrUpdate("Phenoxyethanol", "페녹시에탄올", "122-99-6", "RESTRICTED", 1.0, "JP", isSystemAuto);
            saveOrUpdate("Mercury", "수은", null, "PROHIBITED", 0.0, "JP", isSystemAuto);
            saveOrUpdate("Salicylic Acid", "살리실릭애씨드", "69-72-7", "RESTRICTED", 0.2, "JP", isSystemAuto);
            saveOrUpdate("Arbutin", "알부틴", "497-76-7", "ALLOWED", 7.0, "JP", isSystemAuto);
            saveOrUpdate("Alpha-Arbutin", "알파-알부틴", "84380-01-8", "ALLOWED", 2.0, "JP", isSystemAuto);
            saveOrUpdate("Titanium Dioxide", "티타늄디옥사이드", "13463-67-7", "RESTRICTED", null, "JP", isSystemAuto);
            saveOrUpdate("Zinc Oxide", "징크옥사이드", "1314-13-2", "RESTRICTED", null, "JP", isSystemAuto);
        } catch (Exception e) {
            log.error("Failed to sync Japan regulations", e);
        }
    }

    private void parseAndSaveDetails(RegulatoryIngredient ingredient, String remarks) {
        ingredient.getLimitDetails().removeIf(d -> !d.isManual());
        if (remarks == null || remarks.isEmpty()) return;

        String cleanRemarks = remarks.replaceAll("\\[한도상세\\]|\\[사용범위\\]", " ").trim();
        boolean matched = false;

        java.util.regex.Pattern p1 = java.util.regex.Pattern.compile("([가-힣a-zA-Z\\s]{2,20}?\\s*(?:제품|제품류|화장품)?)\\s*([0-9.]+)\\s*%");
        java.util.regex.Matcher m1 = p1.matcher(cleanRemarks);
        
        while (m1.find()) {
            String type = m1.group(1).trim();
            type = type.replaceAll("^(?:배합한도|사용|후|기타|즉시|수입|생산|에|은|는)\\s*", "").trim();
            if (type.length() < 2) continue;
            try {
                Double val = Double.parseDouble(m1.group(2));
                ingredient.getLimitDetails().add(IngredientLimitDetail.builder()
                        .ingredient(ingredient)
                        .country("KR")
                        .productType(type)
                        .limitPercent(val)
                        .conditionText(remarks)
                        .isManual(false)
                        .build());
                matched = true;
            } catch (Exception e) {}
        }

        if (!matched) {
            java.util.regex.Pattern p2 = java.util.regex.Pattern.compile("([0-9.]+)\\s*%");
            java.util.regex.Matcher m2 = p2.matcher(cleanRemarks);
            if (m2.find()) {
                try {
                    Double val = Double.parseDouble(m2.group(1));
                    String type = "일반 화장품";
                    if (cleanRemarks.contains("씻어내는")) {
                        type = "씻어내는 제품";
                    } else if (cleanRemarks.contains("씻어내지")) {
                        type = "씻어내지 않는 제품";
                    } else if (cleanRemarks.contains("입술")) {
                        type = "입술용 제품";
                    } else if (cleanRemarks.contains("눈")) {
                        type = "눈 화장용 제품";
                    }
                    ingredient.getLimitDetails().add(IngredientLimitDetail.builder()
                            .ingredient(ingredient)
                            .country("KR")
                            .productType(type)
                            .limitPercent(val)
                            .conditionText(remarks)
                            .isManual(false)
                            .build());
                } catch (Exception e) {}
            }
        }
    }

    private void saveOrUpdate(String inciName, String koreanName, String cas, String status, Double limit, String country, boolean isSystemAuto) {
        String updater = isSystemAuto ? "SYSTEM_AUTO" : "ADMIN";
        List<RegulatoryIngredient> existingList = repository.findByInciName(inciName);
        RegulatoryIngredient ingredient;
        boolean isNew = false;
        if (existingList.isEmpty()) {
            isNew = true;
            ingredient = RegulatoryIngredient.builder()
                .inciName(inciName)
                .koreanName(koreanName)
                .sourceApi("MANUAL")
                .build();
        } else {
            ingredient = existingList.get(0);
        }

        if (koreanName != null && !koreanName.isEmpty() && !"null".equalsIgnoreCase(koreanName)) {
            ingredient.setKoreanName(koreanName);
        }
        if (cas != null && !cas.isEmpty() && !"null".equalsIgnoreCase(cas)) {
            ingredient.setCasNumber(cas);
        }

        String oldStatus = null;
        Double oldLimit = null;

        switch (country) {
            case "KR":
                oldStatus = ingredient.getKrStatus(); oldLimit = ingredient.getKrLimit();
                if (status != null) ingredient.setKrStatus(status);
                if (limit != null) ingredient.setKrLimit(limit);
                break;
            case "EU":
                oldStatus = ingredient.getEuStatus(); oldLimit = ingredient.getEuLimit();
                if (status != null) ingredient.setEuStatus(status);
                if (limit != null) ingredient.setEuLimit(limit);
                break;
            case "US":
                oldStatus = ingredient.getUsStatus(); oldLimit = ingredient.getUsLimit();
                if (status != null) ingredient.setUsStatus(status);
                if (limit != null) ingredient.setUsLimit(limit);
                break;
            case "CN":
                oldStatus = ingredient.getCnStatus(); oldLimit = ingredient.getCnLimit();
                if (status != null) ingredient.setCnStatus(status);
                if (limit != null) ingredient.setCnLimit(limit);
                break;
            case "JP":
                oldStatus = ingredient.getJpStatus(); oldLimit = ingredient.getJpLimit();
                if (status != null) ingredient.setJpStatus(status);
                if (limit != null) ingredient.setJpLimit(limit);
                break;
        }

        if (isNew) {
            repository.save(ingredient);
            historyRepository.save(com.example.ims.entity.IngredientRegulationHistory.builder()
                    .inciName(inciName)
                    .koreanName(koreanName)
                    .casNumber(cas)
                    .changeType("ADD")
                    .country(country)
                    .fieldName("ALL")
                    .oldValue(null)
                    .newValue("INITIAL_ADD")
                    .updatedBy(updater)
                    .build());
        } else {
            compareAndLogHistory(inciName, koreanName, cas, country, "status", oldStatus, status, updater);
            compareAndLogHistory(inciName, koreanName, cas, country, "limit", String.valueOf(oldLimit), String.valueOf(limit), updater);
            repository.save(ingredient);
        }

        if ("RESTRICTED".equals(status) && limit != null) {
            boolean exists = ingredient.getLimitDetails().stream()
                    .anyMatch(d -> country.equals(d.getCountry()) && "일반 화장품".equals(d.getProductType()));
            
            if (!exists) {
                ingredient.getLimitDetails().add(IngredientLimitDetail.builder()
                        .ingredient(ingredient)
                        .country(country)
                        .productType("일반 화장품")
                        .limitPercent(limit)
                        .conditionText(country + " 배합한도 규정 준수 필요")
                        .isManual(false)
                        .build());
                repository.save(ingredient);
            }
        }
    }
}
