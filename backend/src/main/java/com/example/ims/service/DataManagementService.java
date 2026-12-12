package com.example.ims.service;

import com.example.ims.dto.TrashItemDto;
import com.example.ims.repository.ClaimRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.WmsInboundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 휴지통(Trash) 통합 조회, 소프트 삭제 데이터 복원 및 영구 삭제(Hard Delete)를 관리하는 관리자 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 제품, 클레임, 생산감리, 제조사, 입고검사, 제조사감사 등 6개 주요 도메인의 소프트 삭제 데이터를
 * 통합 휴지통 목록으로 제공하고 복원 또는 영구 삭제를 수행합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>6개 도메인별 삭제 레코드 조회 및 {@link TrashItemDto} 통합 변환</li>
 *   <li>유형별 복원 처리(제품 품목코드 및 제조사명 중복 충돌 시 409 성격의 {@link IllegalStateException} 차단)</li>
 *   <li>유형별 영구 삭제(제품은 첨부파일 정리를 위해 {@link ProductService#hardDeleteProduct} 위임)</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)}, 복원/영구삭제는 {@code @Transactional} 적용</li>
 *   <li>휴지통 목록 조회 시 도메인별 예외를 격리하여 일부 조회 실패가 전체 목록을 중단시키지 않도록 처리</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link ProductRepository}, {@link ClaimRepository}, {@link ProductionAuditRepository},
 * {@link ManufacturerRepository}, {@link WmsInboundRepository}, {@link ProductService}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DataManagementService {

    private final ProductRepository productRepository;
    private final ClaimRepository claimRepository;
    private final ProductionAuditRepository auditRepository;
    private final ManufacturerRepository manufacturerRepository;
    private final WmsInboundRepository inboundRepository;
    private final com.example.ims.repository.ManufacturerAuditRepository mfrAuditRepository;
    private final ProductService productService; // For hard delete file cleanup

    /**
     * 모든 도메인에서 소프트 삭제된 항목들을 통합 휴지통 목록으로 조회합니다.
     *
     * @return 삭제된 항목 DTO 목록
     */
    @Transactional(readOnly = true)
    public List<TrashItemDto> getTrashItems() {
        List<TrashItemDto> trash = new ArrayList<>();

        // 1. Products (is_deleted = true or active = false)
        try {
            trash.addAll(productRepository.findDeletedProducts().stream()
                    .map(p -> TrashItemDto.builder()
                            .id(p.getId())
                            .entityType("PRODUCT")
                            .displayTitle(p.getProductName())
                            .identifier(p.getItemCode())
                            .deletedAt(p.getDeletedAt() != null ? p.getDeletedAt() : p.getUpdatedAt())
                            .build())
                    .collect(Collectors.toList()));
        } catch (Exception e) {
            log.error("[TRASH] Error fetching deleted products: {}", e.getMessage());
        }

        // 2. Claims (isDeleted = true)
        try {
            trash.addAll(claimRepository.findDeletedClaims().stream()
                    .map(c -> TrashItemDto.builder()
                            .id(c.getId())
                            .entityType("CLAIM")
                            .displayTitle(c.getProductName() != null ? c.getProductName() : "Unknown Product")
                            .identifier(c.getClaimNumber())
                            .deletedAt(c.getDeletedAt() != null ? c.getDeletedAt() : c.getUpdatedAt())
                            .build())
                    .collect(Collectors.toList()));
        } catch (Exception e) {
            log.error("[TRASH] Error fetching deleted claims: {}", e.getMessage());
        }

        // 3. Photo Audits (isDeleted = true)
        try {
            trash.addAll(auditRepository.findDeletedAudits().stream()
                    .map(a -> TrashItemDto.builder()
                            .id(a.getId())
                            .entityType("AUDIT")
                            .displayTitle(a.getProductName())
                            .identifier(a.getItemCode())
                            .deletedAt(a.getDeletedAt() != null ? a.getDeletedAt() : a.getUploadDate()) 
                            .build())
                    .collect(Collectors.toList()));
        } catch (Exception e) {
            log.error("[TRASH] Error fetching deleted audits: {}", e.getMessage());
        }

        // 4. Manufacturers (isDeleted = true or active = false)
        try {
            trash.addAll(manufacturerRepository.findDeletedManufacturers().stream()
                    .map(m -> TrashItemDto.builder()
                            .id(m.getId())
                            .entityType("MANUFACTURER")
                            .displayTitle(m.getName())
                            .identifier(m.getIdentificationCode())
                            .deletedAt(m.getDeletedAt() != null ? m.getDeletedAt() : m.getUpdatedAt())
                            .build())
                    .collect(Collectors.toList()));
        } catch (Exception e) {
            log.error("[TRASH] Error fetching deleted manufacturers: {}", e.getMessage());
        }

        // 5. WMS Inbounds (isDeleted = true)
        try {
            trash.addAll(inboundRepository.findDeletedInbounds().stream()
                    .map(i -> TrashItemDto.builder()
                            .id(i.getId())
                            .entityType("INBOUND")
                            .displayTitle(i.getProductName())
                            .identifier(i.getGrnNumber())
                            .deletedAt(i.getDeletedAt() != null ? i.getDeletedAt() : i.getLastModifiedAt())
                            .build())
                    .collect(Collectors.toList()));
        } catch (Exception e) {
            log.error("[TRASH] Error fetching deleted inbounds: {}", e.getMessage());
        }

        // 6. Manufacturer Audits (isDeleted = true)
        try {
            trash.addAll(mfrAuditRepository.findDeletedAudits().stream()
                    .map(a -> TrashItemDto.builder()
                            .id(a.getId())
                            .entityType("MANUFACTURER_AUDIT")
                            .displayTitle(a.getManufacturer() != null ? a.getManufacturer().getName() : "Unknown Mfr")
                            .identifier(a.getAuditDate() != null ? a.getAuditDate().toString() : "No Date")
                            .deletedAt(a.getDeletedAt() != null ? a.getDeletedAt() : java.time.LocalDateTime.now())
                            .build())
                    .collect(Collectors.toList()));
        } catch (Exception e) {
            log.error("[TRASH] Error fetching deleted mfr audits: {}", e.getMessage());
        }

        return trash;
    }

    /**
     * 휴지통에 있는 특정 도메인 항목을 활성 상태로 복원합니다.
     * 제품 품목코드 또는 제조사명이 이미 활성 데이터와 충돌하면 복원을 차단합니다.
     *
     * @param type 엔티티 유형 (PRODUCT, CLAIM, AUDIT, MANUFACTURER, INBOUND, MANUFACTURER_AUDIT)
     * @param id   복원할 엔티티 ID
     * @throws IllegalArgumentException 복구 대상이 없거나 알 수 없는 유형인 경우
     * @throws IllegalStateException    동일 식별자(품목코드/제조사명)를 가진 활성 데이터가 이미 존재하는 경우
     */
    @Transactional
    public void restoreItem(String type, Long id) {
        log.info("[TRASH] Restoring {} ID: {}", type, id);
        switch (type.toUpperCase()) {
            case "PRODUCT":
                com.example.ims.entity.Product deletedProduct = productRepository.findProductIncludingDeleted(id).orElseThrow(() -> new IllegalArgumentException("복구할 제품을 찾을 수 없습니다. (ID: " + id + ")"));
                if (deletedProduct.getItemCode() != null) {
                    boolean activeExists = productRepository.findByItemCode(deletedProduct.getItemCode())
                            .filter(p -> !p.getId().equals(id) && p.isActive() && !p.isDeleted())
                            .isPresent();
                    if (activeExists) {
                        throw new IllegalStateException("동일한 품목코드(" + deletedProduct.getItemCode() + ")를 가진 활성 제품이 이미 등록되어 있어 복구할 수 없습니다. (409 Conflict)");
                    }
                }
                productRepository.restoreProduct(id);
                break;
            case "CLAIM":
                claimRepository.restoreClaim(id);
                break;
            case "AUDIT":
                auditRepository.restoreAudit(id);
                break;
            case "MANUFACTURER":
                com.example.ims.entity.Manufacturer deletedMfr = manufacturerRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("복구할 제조사를 찾을 수 없습니다. (ID: " + id + ")"));
                if (deletedMfr.getName() != null) {
                    boolean activeExists = manufacturerRepository.findByName(deletedMfr.getName())
                            .filter(m -> !m.getId().equals(id) && m.isActive() && !m.isDeleted())
                            .isPresent();
                    if (activeExists) {
                        throw new IllegalStateException("동일한 제조사명(" + deletedMfr.getName() + ")을 가진 활성 제조사가 이미 등록되어 있어 복구할 수 없습니다. (409 Conflict)");
                    }
                }
                manufacturerRepository.restoreManufacturer(id);
                break;
            case "INBOUND":
                inboundRepository.restoreInbound(id);
                break;
            case "MANUFACTURER_AUDIT":
                mfrAuditRepository.restoreAudit(id);
                break;
            default:
                throw new IllegalArgumentException("Unknown entity type: " + type);
        }
    }

    /**
     * 휴지통 항목을 데이터베이스에서 영구 삭제(Hard Delete)합니다.
     *
     * @param type     엔티티 유형
     * @param id       삭제할 엔티티 ID
     * @param username 작업 수행자 계정명
     * @throws IllegalArgumentException 알 수 없는 엔티티 유형인 경우
     */
    @Transactional
    public void hardDelete(String type, Long id, String username) {
        log.info("[TRASH] Hard deleting {} ID: {} by {}", type, id, username);
        switch (type.toUpperCase()) {
            case "PRODUCT":
                productService.hardDeleteProduct(id, username);
                break;
            case "CLAIM":
                claimRepository.deleteById(id);
                break;
            case "AUDIT":
                auditRepository.deleteById(id);
                break;
            case "MANUFACTURER":
                manufacturerRepository.deleteById(id);
                break;
            case "INBOUND":
                inboundRepository.deleteById(id);
                break;
            case "MANUFACTURER_AUDIT":
                mfrAuditRepository.deleteById(id);
                break;
            default:
                throw new IllegalArgumentException("Unknown entity type: " + type);
        }
    }
}
