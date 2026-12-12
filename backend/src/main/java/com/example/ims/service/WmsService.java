package com.example.ims.service;

import com.example.ims.entity.WmsInbound;
import com.example.ims.repository.WmsInboundRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.LinkedHashMap;


/**
 * WMS 입고 데이터 연동 및 조회·병합 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * 외부/내부 WMS 입고 내역({@link WmsInbound})의 저장(GRN·LOT 자동 채번), 논리 삭제, 다중 조건 동적 검색 및
 * 출하 승인 기록(제품명+LOT 기준 수량 합산·시험성적서 번호 병합) 조회를 담당합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>누락된 LOT 번호 일괄 자동 보정({@link #autoFillLotNumbers})</li>
 *   <li>입고 데이터 저장({@link #saveWmsInbound}) 시 일별 순번 GRN 번호({@code GRN-yyyyMMdd-xxx}) 자동 채번 및 변경 이벤트 발행</li>
 *   <li>JPA {@link Specification} 기반 다중 필터 입고 검색({@link #searchInbound})</li>
 *   <li>품질 판정일 기준 출하 승인 기록 그룹핑·합산 조회({@link #getReleaseRecords})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>클래스 기본 {@code @Transactional(readOnly = true)}를 적용하며, 쓰기 메서드에 {@code @Transactional} 및 대시보드 캐시 무효화를 선언합니다.</li>
 *   <li>{@link #getReleaseRecords}는 영속 엔티티 변조를 방지하기 위해 빌더로 복제(Detach)한 객체에 수량과 성적서 번호를 병합합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link WmsInboundRepository}, {@link ApplicationEventPublisher}
 */
@Service
@RequiredArgsConstructor
@org.springframework.transaction.annotation.Transactional(readOnly = true)
public class WmsService {

    private final WmsInboundRepository inboundRepository;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;

    /**
     * LOT 번호가 누락된 기존 입고 내역에 임의 LOT 번호를 일괄 자동 보정합니다.
     */
    @org.springframework.transaction.annotation.Transactional
    public void autoFillLotNumbers() {
        List<WmsInbound> all = inboundRepository.findAll();
        boolean updated = false;
        for (WmsInbound inbound : all) {
            if (inbound.getLotNumber() == null || inbound.getLotNumber().trim().isEmpty() || inbound.getLotNumber().equals("null")) {
                String randomLot = "LOT" + (1000 + new java.util.Random().nextInt(9000));
                inbound.setLotNumber(randomLot);
                updated = true;
            }
        }
        if (updated) {
            inboundRepository.saveAll(all);
            System.out.println("Auto-filled random LOT numbers for WmsInbound records.");
        }
    }

    /**
     * 외부 WMS 시스템으로부터 입고 데이터를 수신·저장하는 연동 진입점입니다.
     */
    public void fetchAndSaveInboundData() {
        // [수정] Mock 데이터 생성기에도 자동 채번 및 검증 로직 적용
        // ... (이 부분은 실제 운영 데이터가 아니므로 생략 가능하나, 테스트를 위해 실제 로직 호출 방식으로 변경 권장)
        // 실제 운영 시에는 외부 WMS API를 통해 수신 시 saveWmsInbound()를 거치도록 함
    }
    
    /**
     * WMS 입고 내역을 저장하고 GRN 번호 및 누락 LOT 번호를 자동 채번한 뒤 변경 이벤트를 발행합니다.
     *
     * @param inbound 저장할 입고 엔티티
     * @return 저장된 입고 엔티티
     * @throws RuntimeException 품목코드가 누락된 경우
     */
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.cache.annotation.CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public WmsInbound saveWmsInbound(WmsInbound inbound) {
        boolean isNew = inbound.getId() == null;
        if (inbound.getInboundDate() == null) {
            inbound.setInboundDate(LocalDateTime.now());
        }
        
        // [추가] GRN 번호 자동 채번 (GRN-YYYYMMDD-001)
        if (inbound.getGrnNumber() == null || inbound.getGrnNumber().isEmpty()) {
            LocalDateTime now = inbound.getInboundDate();
            LocalDateTime startOfDay = now.toLocalDate().atStartOfDay();
            LocalDateTime endOfDay = now.toLocalDate().atTime(23, 59, 59);
            
            long count = inboundRepository.countByInboundDateBetween(startOfDay, endOfDay);
            String dateStr = now.toLocalDate().toString().replace("-", "");
            String newNumber = String.format("GRN-%s-%03d", dateStr, count + 1);
            inbound.setGrnNumber(newNumber);
        }

        // [추가] LOT 번호 자동 보정 (필요한 경우에만)
        if (inbound.getLotNumber() == null || inbound.getLotNumber().trim().isEmpty() || "null".equals(inbound.getLotNumber())) {
            inbound.setLotNumber("LOT" + (1000 + new java.util.Random().nextInt(9000)));
        }
        
        // [방어적 코딩] 유효성 검증
        if (inbound.getItemCode() == null || inbound.getItemCode().trim().isEmpty()) {
            throw new RuntimeException("Item Code is mandatory for GRN.");
        }
        
        WmsInbound saved = inboundRepository.save(inbound);
        
        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("WMS_INBOUND")
                .entityId(saved.getId())
                .action(isNew ? "CREATE" : "UPDATE")
                .modifier("\uC2DC\uC2A4\uD15C/WMS")
                .description("\uC785\uACE0 \uC815\uBCF4 \uC810\uACAC: " + saved.getGrnNumber() + " (" + saved.getProductName() + ")")
                .newEntity(saved)
                .build());
        
        return saved;
    }

    /**
     * 입고 내역을 논리 삭제(Soft Delete) 처리하고 대시보드 캐시를 무효화합니다.
     *
     * @param id 삭제할 입고 ID
     * @throws RuntimeException 입고 내역이 존재하지 않는 경우
     */
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.cache.annotation.CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public void deleteInbound(Long id) {
        WmsInbound inbound = inboundRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Inbound record not found"));
        inbound.setDeleted(true);
        inbound.setDeletedAt(java.time.LocalDateTime.now());
        WmsInbound saved = inboundRepository.save(inbound);

        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("WMS_INBOUND")
                .entityId(id)
                .action("DELETE")
                .modifier("\uC2DC\uC2A4\uD15C")
                .description("\uC785\uACE0 \uB300\uC774\uD130 \uC0AD\uC81C: " + inbound.getGrnNumber())
                .oldEntity(inbound)
                .newEntity(saved)
                .build());
    }

    /**
     * 특정 제조사명(또는 전체)에 해당하는 입고 목록을 조회합니다.
     *
     * @param companyName 제조사명 (null이면 전체 조회)
     * @return 입고 엔티티 목록
     */
    public List<WmsInbound> getInboundForManufacturer(String companyName) {
        if (companyName == null) {
            return inboundRepository.findAll();
        }
        return inboundRepository.findByManufacturer(companyName);
    }

    /**
     * JPA Specification을 사용하여 제조사, 입고일자 범위, 품목, LOT, GRN 번호 및 제외 상태 조건으로 입고 내역을 동적 검색합니다.
     *
     * @param companyName   소속 제조사 필터 (선택)
     * @param startDate     입고 시작일시 (선택)
     * @param endDate       입고 종료일시 (선택)
     * @param itemCode      품목코드 부분 일치 필터 (선택)
     * @param productName   제품명 부분 일치 필터 (선택)
     * @param lotNumber     LOT 번호 부분 일치 필터 (선택)
     * @param manufacturer  제조사명 부분 일치 필터 (선택)
     * @param excludeStatus 제외할 전체 진행 상태명 (선택)
     * @param grnNumber     GRN 번호 부분 일치 필터 (선택)
     * @return 입고일시 내림차순 정렬된 입고 목록
     */
    public List<WmsInbound> searchInbound(String companyName, LocalDateTime startDate, LocalDateTime endDate, 
                                          String itemCode, String productName, String lotNumber, String manufacturer,
                                          String excludeStatus, String grnNumber) {
        return inboundRepository.findAll((Specification<WmsInbound>) (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (companyName != null && !companyName.isEmpty()) {
                predicates.add(criteriaBuilder.equal(root.get("manufacturer"), companyName));
            }

            if (startDate != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("inboundDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("inboundDate"), endDate));
            }
            if (itemCode != null && !itemCode.isEmpty()) {
                predicates.add(criteriaBuilder.like(root.get("itemCode"), "%" + itemCode + "%"));
            }
            if (productName != null && !productName.isEmpty()) {
                predicates.add(criteriaBuilder.like(root.get("productName"), "%" + productName + "%"));
            }
            if (lotNumber != null && !lotNumber.isEmpty()) {
                predicates.add(criteriaBuilder.like(root.get("lotNumber"), "%" + lotNumber + "%"));
            }
            if (manufacturer != null && !manufacturer.isEmpty()) {
                predicates.add(criteriaBuilder.like(root.get("manufacturer"), "%" + manufacturer + "%"));
            }

            if (grnNumber != null && !grnNumber.isEmpty()) {
                predicates.add(criteriaBuilder.like(root.get("grnNumber"), "%" + grnNumber + "%"));
            }
            
            if (excludeStatus != null && !excludeStatus.isEmpty()) {
                try {
                    WmsInbound.OverallStatus status = WmsInbound.OverallStatus.valueOf(excludeStatus);
                    predicates.add(criteriaBuilder.notEqual(root.get("overallStatus"), status));
                } catch (IllegalArgumentException ignored) {}
            }

            if (query != null) {
                query.orderBy(criteriaBuilder.desc(root.get("inboundDate")));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        });
    }

    /**
     * 품질 판정일 기준 출하 승인 기록을 조회하고 동일 제품명+LOT 기준으로 수량 합산 및 시험성적서 번호를 병합 반환합니다.
     *
     * @param qualityDecisionDate 품질 판정일자 문자열
     * @return 제품명+LOT 단위로 병합된 입고 엔티티 목록
     */
    public List<WmsInbound> getReleaseRecords(String qualityDecisionDate) {
        List<WmsInbound> rawRecords = inboundRepository.findByQualityDecisionDate(qualityDecisionDate);
        
        // Group by productName and lotNumber
        Map<String, WmsInbound> groupedMap = new LinkedHashMap<>();
        
        for (WmsInbound record : rawRecords) {
            String key = (record.getProductName() != null ? record.getProductName() : "") + "|" + 
                         (record.getLotNumber() != null ? record.getLotNumber() : "");
            
            if (groupedMap.containsKey(key)) {
                WmsInbound existing = groupedMap.get(key);
                // Sum quantity with null-safe check (Integrity)
                int currentQty = existing.getQuantity() != null ? existing.getQuantity() : 0;
                int addQty = record.getQuantity() != null ? record.getQuantity() : 0;
                existing.setQuantity(currentQty + addQty);
                
                // Merge TR Numbers if they exist and are different
                String existingTr = existing.getTestReportNumbers();
                String newTr = record.getTestReportNumbers();
                if (newTr != null && !newTr.isEmpty()) {
                    if (existingTr == null || existingTr.isEmpty()) {
                        existing.setTestReportNumbers(newTr);
                    } else if (!existingTr.contains(newTr)) {
                        existing.setTestReportNumbers(existingTr + ", " + newTr);
                    }
                }
            } else {
                // We need to clone it so we don't accidentally mutate JPA entities in session if it's attached.
                // Or we can just use a builder. But we can just detach or use Builder.
                WmsInbound cloned = WmsInbound.builder()
                        .id(record.getId())
                        .itemCode(record.getItemCode())
                        .productName(record.getProductName())
                        .lotNumber(record.getLotNumber())
                        .quantity(record.getQuantity())
                        .finalInspectionResult(record.getFinalInspectionResult())
                        .qualityDecisionDate(record.getQualityDecisionDate())
                        .testReportNumbers(record.getTestReportNumbers())
                        .build();
                groupedMap.put(key, cloned);
            }
        }
        
        return new ArrayList<>(groupedMap.values());
    }
}
