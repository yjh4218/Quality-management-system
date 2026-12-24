package com.example.ims.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * [기능 정의] 품목(제품) 마스터 엔티티
 * [매핑 테이블명] products
 * [주요 연관관계(FK)] Brand, Manufacturer, ProductComponent, ProductIngredient, PackagingSpecification 등
 * [감사/동시성 정책] LAZY 지연 로딩 및 Bean Validation 적용, 소프트 삭제/이력 연동
 */
@Entity
@Table(name = "products", indexes = {
        @Index(name = "idx_item_code", columnList = "itemCode", unique = true),
        @Index(name = "idx_products_active_created", columnList = "active, createdAt DESC"),
        @Index(name = "idx_products_dimensions_status", columnList = "status"),
        @Index(name = "idx_product_name", columnList = "productName")
})
@org.hibernate.annotations.SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")
@Getter
@Setter
@ToString(exclude = { "brand", "manufacturerInfo", "productIngredients", "channels", "components" })
@NoArgsConstructor
@AllArgsConstructor
@Builder
@lombok.EqualsAndHashCode(onlyExplicitlyIncluded = true)
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @lombok.EqualsAndHashCode.Include
    private Long id;

    @Version
    @Builder.Default
    private Long version = 0L;

    @org.springframework.data.annotation.CreatedDate
    private LocalDateTime createdAt;
 
    @org.springframework.data.annotation.LastModifiedDate
    private LocalDateTime updatedAt;

    /**
     * Unique identifier for the product (SKU).
     * 품목코드 (단품, 세트 등 고유 식별자)
     */
    @Column(unique = true, nullable = false)
    @jakarta.validation.constraints.NotBlank(message = "품목코드는 필수입니다.")
    @jakarta.validation.constraints.Size(max = 50, message = "품목코드는 50자 이내여야 합니다.")
    private String itemCode;

    /**
     * Korean product name.
     * 국문 제품명
     */
    @Column(nullable = false)
    @jakarta.validation.constraints.NotBlank(message = "제품명은 필수입니다.")
    @jakarta.validation.constraints.Size(max = 255, message = "제품명은 255자 이내여야 합니다.")
    private String productName;

    /**
     * English product name.
     * 영문 제품명
     */
    private String englishProductName;

    /**
     * Category of the product (PET병, 튜브 등 - Feature 1)
     */
    @jakarta.persistence.Convert(converter = com.example.ims.util.ProductTypeConverter.class)
    private ProductType productType;

    /**
     * 제품군 분류 (기본값 COSMETICS - 기존 화장품 호환성 100% 보존)
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "product_family", length = 30)
    @Builder.Default
    private ProductFamily productFamily = ProductFamily.COSMETICS;

    /**
     * Reference to the Brand entity.
     * 브랜드 정보와 연관 관계 매핑
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "brand_id")
    private Brand brand;

    /**
     * Reference to the Manufacturer entity.
     * 상세 제조사 정보 연관 관계 매핑
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "manufacturer_id")
    private Manufacturer manufacturerInfo;

    /**
     * Shelf life / Expiration period in months
     * 제품의 사용기한(월) - 최대 2자리 숫자
     */
    @Column(name = "shelf_life_months")
    private Integer shelfLifeMonths;

    /**
     * Opened Shelf life / Expiration period after opening in months
     * 개봉 후 사용기한(월) - 최대 2자리 숫자
     */
    @Column(name = "opened_shelf_life_months")
    private Integer openedShelfLifeMonths;

    /**
     * Product Barcode (제품 바코드)
     */
    @Column(name = "product_barcode")
    private String productBarcode;

    /**
     * Inbox Barcode (인박스 바코드)
     */
    @Column(name = "inbox_barcode")
    private String inboxBarcode;

    /**
     * Outbox Barcode (아웃박스 바코드)
     */
    @Column(name = "outbox_barcode")
    private String outboxBarcode;

    @Deprecated
    private String manufacturer; // Linked to User.companyName

    // ----- Specifications (제품 사양) -----

    /**
     * Capacity string, usually in mL or fl.oz.
     * 용량 (텍스트, 예: 30mL 등)
     */
    private String capacity;
    private Double capacityFlOz; // 계산된 fl.oz 값 저장 (Calculated fl.oz)

    /**
     * Net weight string, usually in grams.
     * 제품 중량 (텍스트, 예: 50g 등)
     */
    private String weight;
    private Double weightOz; // 계산된 oz 값 저장 (Calculated oz)

    /**
     * Embedded volumetric dimensions (width, height, length, outer/inner).
     * 제품, 아웃박스 등의 상세 체적(크기) 정보
     */
    @Embedded
    private Dimensions dimensions;

    // Embeddable Packaging Request
    @Embedded
    private PackagingRequest packagingRequest;

    @Embedded
    @Builder.Default
    private InboxInfo inboxInfo = new InboxInfo();

    @Embedded
    @Builder.Default
    private OutboxInfo outboxInfo = new OutboxInfo();

    @Embedded
    @Builder.Default
    private PalletInfo palletInfo = new PalletInfo();

    private String recycleGrade;
    private String recycleEvalNo; // 재활용 평가 번호
    private String recycleMaterial; // 재활용 재질구조분류

    @Embedded
    @Builder.Default
    private PackagingMaterial packagingMaterial = new PackagingMaterial();

    // File Paths
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "product_images", joinColumns = @JoinColumn(name = "product_id"))
    @Column(name = "image_path")
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    private java.util.List<String> imagePaths = new java.util.ArrayList<>();

    private String imagePath; // Selected representative image path
    private String certStandard; // 제품표준서
    private String certMsds; // MSDS
    private String certFunction; // 기능성보고서
    private String certExpiry; // 유통기한설정서류

    // Ingredients
    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String ingredients; // 전성분 요약 캐시 (List View용 역정규화 필드)

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    private java.util.List<ProductIngredient> productIngredients = new java.util.ArrayList<>();

    // ----- Component & History Info (구성품 및 식별 정보) -----

    /**
     * If the item is part of a set, this references the parent SKU.
     * 기획세트 등 모품목에 종속된 경우 모품목 코드를 기록
     */
    private String parentItemCode;

    /**
     * Indicates if this item acts as a parent (contains children).
     * 본 품목이 모품목인지 여부
     */
    @JsonProperty("isParent")
    private boolean isParent;

    /**
     * Indicates if this is the master blueprint product.
     * 기준이 되는 마스터 제품 여부
     */
    @JsonProperty("isMaster")
    private boolean isMaster;

    /**
     * True if the product is a promotional/planning set.
     * 특별 기획 세트 여부 표시
     */
    @JsonProperty("isPlanningSet")
    private boolean isPlanningSet;

    /**
     * List of distribution channels (ex: Olive Young, Amazon).
     * 유통 채널 목록 (올리브영, 자사몰 등)
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "product_sales_channels", joinColumns = @JoinColumn(name = "product_id"), inverseJoinColumns = @JoinColumn(name = "channel_id"))
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    private java.util.List<SalesChannel> channels = new java.util.ArrayList<>();

    /**
     * Soft delete indicator for the record.
     * 삭제 여부 플래그 (Soft delete 적용)
     */
    @Builder.Default
    private boolean active = true;

    @Builder.Default
    @Column(name = "is_deleted", columnDefinition = "boolean default false")
    private Boolean deleted = false;

    public boolean isDeleted() {
        return deleted != null && deleted;
    }

    public void setIsDeleted(boolean val) {
        this.deleted = val;
    }

    private LocalDateTime deletedAt;

    @Builder.Default
    private boolean photoAuditDisclosed = false;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    private java.util.List<ProductComponent> components = new java.util.ArrayList<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "product_packaging_certificates", joinColumns = @JoinColumn(name = "product_id"))
    @Column(name = "certificate_path")
    @org.hibernate.annotations.BatchSize(size = 50)
    @Builder.Default
    private java.util.List<String> packagingCertificates = new java.util.ArrayList<>();

    @Deprecated
    private String certificatePath;

    /** 저장 요청의 공동 제조사 id 목록. null 이면 변경 없음 */
    @Transient
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private java.util.List<Long> sharedManufacturerIds;

    @Column(name = "content_volume_ml")
    private Double contentVolumeMl;

    @Enumerated(EnumType.STRING)
    @Column(name = "content_type")
    private ContentType contentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "packaging_material_type")
    private PackagingMaterialType packagingMaterialType;
}
