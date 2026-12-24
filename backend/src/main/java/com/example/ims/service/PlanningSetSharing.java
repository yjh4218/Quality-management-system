package com.example.ims.service;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.beans.BeanUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * 기획세트를 함께 생산하는 제조사의 조회 관계를 판단합니다.
 * OWNER 는 {@link ManufacturerScope} 판정 그대로(사내 계정 포함), SHARED 는 조회만 가능합니다.
 * 구성품에 따른 연결은 저장하지 않고 조회할 때마다 계산합니다.
 */
@Service
@RequiredArgsConstructor
public class PlanningSetSharing {

    public enum Access { OWNER, SHARED, NONE }

    private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "webp", "bmp");

    private final ProductRepository productRepository;
    private final ProductSharedManufacturerRepository sharedRepository;
    private final ManufacturerRepository manufacturerRepository;
    private final UserRepository userRepository;
    private final PackagingSpecificationRepository specRepository;
    private final PackagingSpecComponentRepository componentRepository;
    private final PackagingMethodImageRepository methodImageRepository;

    @Transactional(readOnly = true)
    public Access access(User user, Product product) {
        if (ManufacturerScope.canView(user, product)) {
            return Access.OWNER;
        }
        return isShared(user, product) ? Access.SHARED : Access.NONE;
    }

    @Transactional(readOnly = true)
    public boolean isShared(String username, Long productId) {
        User user = userRepository.findByUsername(username).orElse(null);
        Product product = productRepository.findById(productId).orElse(null);
        return user != null && product != null && access(user, product) == Access.SHARED;
    }

    private boolean isShared(User user, Product product) {
        if (!product.isPlanningSet() || !product.isActive() || product.isDeleted()) {
            return false;
        }
        Long manufacturerId = manufacturerId(user);
        if (manufacturerId != null
                && sharedRepository.existsByProductIdAndManufacturerId(product.getId(), manufacturerId)) {
            return true;
        }
        return componentProducts(componentCodes(product.getId())).values().stream()
                .anyMatch(component -> ManufacturerScope.owns(user, component));
    }

    /** 목록 조회 조건에 더할 세트 id. 조건이 비지 않도록 없으면 -1 하나를 돌려줍니다. */
    @Transactional(readOnly = true)
    public Set<Long> sharedSetIds(User user) {
        Set<Long> ids = sharedSets(user).stream().map(Product::getId).collect(Collectors.toSet());
        return ids.isEmpty() ? Set.of(-1L) : ids;
    }

    private List<Product> sharedSets(User user) {
        List<Product> sets = productRepository.findActivePlanningSets();
        if (sets.isEmpty()) {
            return List.of();
        }
        Long manufacturerId = manufacturerId(user);
        Set<Long> designated = manufacturerId == null ? Set.of()
                : sharedRepository.findByManufacturerId(manufacturerId).stream()
                        .map(ProductSharedManufacturer::getProductId)
                        .collect(Collectors.toSet());
        Map<String, Product> components = componentProducts(sets.stream()
                .flatMap(set -> set.getComponents().stream())
                .map(ProductComponent::getItemCode)
                .collect(Collectors.toSet()));
        return sets.stream()
                .filter(set -> designated.contains(set.getId()) || set.getComponents().stream()
                        .map(component -> components.get(component.getItemCode()))
                        .anyMatch(component -> component != null && ManufacturerScope.owns(user, component)))
                .toList();
    }

    private Long manufacturerId(User user) {
        return ManufacturerScope.manufacturerId(user, manufacturerRepository::findAll);
    }

    private Set<String> componentCodes(Long setId) {
        return productRepository.findById(setId)
                .map(set -> set.getComponents().stream()
                        .map(ProductComponent::getItemCode)
                        .collect(Collectors.toSet()))
                .orElse(Set.of());
    }

    /** 활성·미삭제 구성품 품목. 한 단계만 찾습니다. */
    private Map<String, Product> componentProducts(Collection<String> itemCodes) {
        Set<String> codes = itemCodes.stream().filter(c -> c != null && !c.isBlank()).collect(Collectors.toSet());
        if (codes.isEmpty()) {
            return Map.of();
        }
        return productRepository.findByItemCodeIn(codes).stream()
                .filter(p -> p.isActive() && !p.isDeleted())
                .collect(Collectors.toMap(Product::getItemCode, p -> p, (a, b) -> a));
    }

    // ----- SHARED 응답 -----

    /**
     * 함량과 문서 경로를 비운 복사본. 원본(영속 객체·캐시)은 바꾸지 않습니다.
     *
     * @param detail true 면 전성분명 등 상세 컬렉션을 담습니다(원본이 초기화돼 있어야 함).
     */
    public Product redactedCopy(Product source, boolean detail) {
        Product original = (Product) Hibernate.unproxy(source);
        Product copy = new Product();
        BeanUtils.copyProperties(original, copy);
        copy.setCertStandard(null);
        copy.setCertMsds(null);
        copy.setCertFunction(null);
        copy.setCertExpiry(null);
        copy.setCertificatePath(null);
        copy.setPackagingCertificates(new ArrayList<>());
        copy.setManufacturerInfo(nameOnly(original.getManufacturerInfo()));
        List<ProductIngredient> ingredients = new ArrayList<>();
        if (detail && original.getProductIngredients() != null) {
            for (ProductIngredient from : original.getProductIngredients()) {
                ProductIngredient to = new ProductIngredient();
                BeanUtils.copyProperties(from, to, "product", "contentPercent", "contentPpm", "contentPpb");
                ingredients.add(to);
            }
        }
        copy.setProductIngredients(ingredients);
        if (!detail) {
            copy.setImagePaths(new ArrayList<>());
            copy.setChannels(new ArrayList<>());
            copy.setComponents(new ArrayList<>());
        }
        return copy;
    }

    /** 대표 제조사는 id 와 이름만 담는다. */
    private static Manufacturer nameOnly(Manufacturer source) {
        if (source == null) {
            return null;
        }
        Manufacturer copy = new Manufacturer();
        copy.setId(source.getId());
        copy.setName(source.getName());
        return copy;
    }

    /** 품목코드로 찾은 공유 세트의 응답용 복사본 */
    @Transactional(readOnly = true)
    public Optional<Product> redactedByItemCode(String itemCode) {
        return productRepository.findByItemCode(itemCode).map(product -> {
            Hibernate.initialize(product.getBrand());
            Hibernate.initialize(product.getManufacturerInfo());
            Hibernate.initialize(product.getImagePaths());
            Hibernate.initialize(product.getProductIngredients());
            Hibernate.initialize(product.getChannels());
            Hibernate.initialize(product.getComponents());
            return redactedCopy(product, true);
        });
    }

    /** 형태만으로 소속을 알 수 없는 bomItems 는 비웁니다. */
    public PackagingSpecification redactedSpec(PackagingSpecification source) {
        PackagingSpecification copy = new PackagingSpecification();
        BeanUtils.copyProperties(source, copy);
        copy.setProduct(redactedCopy(source.getProduct(), false));
        copy.setBomItems(new ArrayList<>());
        return copy;
    }

    @Transactional(readOnly = true)
    public Predicate<PackagingSpecComponent> visibleRows(String username, Long setId) {
        return visibleRows(userRepository.findByUsername(username).orElseThrow(), setId);
    }

    /** SHARED 에게 보여도 되는 구성품 행: 자사 구성품의 행과 세트 자체의 행 */
    @Transactional(readOnly = true)
    public Predicate<PackagingSpecComponent> visibleRows(User user, Long setId) {
        Product set = productRepository.findById(setId).orElseThrow();
        Map<String, Product> products = componentProducts(
                set.getComponents().stream().map(ProductComponent::getItemCode).toList());
        Set<String> ownCodes = new HashSet<>();
        Set<String> otherCodes = new HashSet<>();
        Set<String> ownNames = new HashSet<>();
        Set<String> otherNames = new HashSet<>();
        Set<String> ownBoms = new HashSet<>();
        Set<String> otherBoms = new HashSet<>();
        for (ProductComponent component : set.getComponents()) {
            Product product = products.get(component.getItemCode());
            boolean own = product != null && ManufacturerScope.owns(user, product);
            if (component.getItemCode() != null) {
                (own ? ownCodes : otherCodes).add(component.getItemCode());
            }
            Set<String> names = own ? ownNames : otherNames;
            if (component.getProductName() != null) {
                names.add(component.getProductName().trim());
            }
            if (product != null) {
                names.add(product.getProductName().trim());
                (own ? ownBoms : otherBoms).addAll(bomCodes(product.getId()));
            }
        }
        ownNames.removeAll(otherNames);
        ownNames.remove("");
        otherNames.remove("");
        otherBoms.removeAll(ownBoms);
        return row -> rowVisible(row, ownCodes, otherCodes, ownNames, otherNames, otherBoms);
    }

    /**
     * 저장된 소속 품목, 비고의 출처, 이름 머리말, BOM 코드 순으로 확인합니다.
     * 하나라도 자사가 아닌 구성품을 가리키면(서로 어긋나는 경우 포함) 숨깁니다.
     */
    private boolean rowVisible(PackagingSpecComponent row, Set<String> ownCodes, Set<String> otherCodes,
            Set<String> ownNames, Set<String> otherNames, Set<String> otherBoms) {
        String parent = row.getParentItemCode();
        if (parent != null && !parent.isBlank() && !ownCodes.contains(parent)) {
            return false;
        }
        String remarks = Objects.toString(row.getRemarks(), "").trim();
        if (remarks.startsWith("[구성품:") && ownNames.stream().noneMatch(n -> remarks.startsWith("[구성품: " + n + "]"))) {
            return false;
        }
        if (remarks.endsWith("] 구성품 부자재") && ownNames.stream().noneMatch(n -> remarks.equals("[" + n + "] 구성품 부자재"))) {
            return false;
        }
        if (otherNames.stream().anyMatch(n -> remarks.startsWith("[" + n + "]"))) {
            return false;
        }
        String name = Objects.toString(row.getComponentName(), "").trim();
        if (name.startsWith("[") && ownNames.stream().noneMatch(n -> name.startsWith("[" + n + "]"))) {
            return false;
        }
        if (otherNames.contains(name)) {
            return false;
        }
        String bomCode = Objects.toString(row.getBomCode(), "").trim();
        if (bomCode.isEmpty()) {
            return true;
        }
        if (otherBoms.contains(bomCode)) {
            return false;
        }
        return otherCodes.stream().noneMatch(code -> bomCode.equals(code)
                || (bomCode.startsWith(code + "-") && !ownCodes.contains(bomCode)));
    }

    private Set<String> bomCodes(Long productId) {
        Set<String> codes = new HashSet<>();
        for (PackagingSpecification spec : specRepository.findByProductId(productId)) {
            componentRepository.findBySpecId(spec.getId()).forEach(row -> codes.add(row.getBomCode()));
            spec.getBomItems().forEach(item -> {
                if (item.getMasterMaterial() != null) {
                    codes.add(item.getMasterMaterial().getBomCode());
                }
            });
        }
        codes.removeIf(c -> c == null || c.isBlank());
        return codes;
    }

    // ----- 파일 -----

    /** 공유 세트의 제품·포장방법·라벨·3D 이미지인지 판정합니다. 문서 파일은 대상이 아닙니다. */
    @Transactional(readOnly = true)
    public boolean isSharedImage(User user, String key) {
        int dot = key.lastIndexOf('.');
        if (!ManufacturerScope.isManufacturer(user) || dot < 0
                || !IMAGE_EXTENSIONS.contains(key.substring(dot + 1).toLowerCase(Locale.ROOT))) {
            return false;
        }
        for (Product set : sharedSets(user)) {
            List<String> paths = new ArrayList<>(set.getImagePaths());
            paths.add(set.getImagePath());
            List<PackagingSpecification> specs = specRepository.findByProductId(set.getId());
            Predicate<PackagingSpecComponent> rows = specs.isEmpty() ? null : visibleRows(user, set.getId());
            for (PackagingSpecification spec : specs) {
                Collections.addAll(paths, spec.getInboxLayoutImage(), spec.getOutboxLayoutImage(),
                        spec.getOutboxLayoutImageFile(), spec.getPalletLayoutImage(),
                        spec.getPalletWrappedLayoutImage(), spec.getMarkingLocationImage(),
                        spec.getPackagingMethodImage(), spec.getChannelStickerImageUrl(), spec.getInboxLabelImage(),
                        spec.getZipperBagLabelImage(), spec.getOutboxLabelImage(), spec.getPalletLabelImage());
                methodImageRepository.findActiveBySpecId(spec.getId()).forEach(image -> {
                    paths.add(image.getImagePath());
                    paths.add(image.getImageUrl());
                });
                componentRepository.findBySpecId(spec.getId()).stream()
                        .filter(rows)
                        .forEach(row -> paths.add(row.getImagePath()));
            }
            if (paths.stream().anyMatch(path -> key.equals(uploadKey(path)))) {
                return true;
            }
        }
        return false;
    }

    private static String uploadKey(String path) {
        if (path == null) {
            return null;
        }
        String key = path.replace('\\', '/');
        int query = key.indexOf('?');
        if (query >= 0) {
            key = key.substring(0, query);
        }
        int uploads = key.indexOf("uploads/");
        if (uploads >= 0) {
            key = key.substring(uploads + "uploads/".length());
        }
        return key.replaceAll("^/+", "");
    }

    // ----- 쓰기 차단·지정 -----

    /** 기획세트의 등록·수정·삭제·업로드는 제조사 계정 중 자사만 할 수 있습니다. */
    @Transactional(readOnly = true)
    /** 제조사 계정은 자사 품목만 변경할 수 있다. 없는 품목도 같은 응답을 준다. */
    public void requireOwner(String username, Long productId) {
        User user = manufacturerUser(username);
        if (user == null) {
            return;
        }
        if (productId == null || productRepository.findById(productId).filter(product -> ManufacturerScope.owns(user, product)).isEmpty()) {
            throw new AccessDeniedException("이 품목을 변경할 권한이 없습니다.");
        }
    }

    /** 제조사 계정이면 그 계정, 사내 계정이면 null. 계정을 확인할 수 없으면 거부한다. */
    public User manufacturerUser(String username) {
        return ManufacturerScope.manufacturerOf(userRepository.findByUsername(username));
    }

    /** 제조사 계정의 자사 품목 id. 사내 계정은 null(제한 없음). */
    public Set<Long> ownProductIds(String username) {
        User user = manufacturerUser(username);
        if (user == null) {
            return null;
        }
        return productRepository.findAll().stream()
                .filter(product -> ManufacturerScope.owns(user, product))
                .map(Product::getId)
                .collect(java.util.stream.Collectors.toSet());
    }

    /** 지정·자동 연결 현황 (사내·대표 제조사 화면용) */
    public record Company(Long id, String name) {
    }

    public record Sharing(Access access, List<Company> designated, List<Company> automatic) {
    }

    @Transactional(readOnly = true)
    public Optional<Sharing> describe(String username, Long productId) {
        User user = userRepository.findByUsername(username).orElse(null);
        Product product = productRepository.findById(productId).orElse(null);
        if (user == null || product == null) {
            return Optional.empty();
        }
        Access access = access(user, product);
        if (access == Access.NONE) {
            return Optional.empty();
        }
        if (access == Access.SHARED) {
            return Optional.of(new Sharing(access, List.of(), List.of()));
        }
        List<Company> designated = manufacturerRepository.findAllById(designatedIds(productId)).stream()
                .map(m -> new Company(m.getId(), m.getName()))
                .toList();
        Long representative = product.getManufacturerInfo() != null ? product.getManufacturerInfo().getId() : null;
        List<Company> automatic = !product.isPlanningSet() ? List.of()
                : componentProducts(componentCodes(productId)).values().stream()
                        .map(Product::getManufacturerInfo)
                        .filter(m -> m != null && !m.getId().equals(representative))
                        .map(m -> new Company(m.getId(), m.getName()))
                        .distinct()
                        .toList();
        return Optional.of(new Sharing(access, designated, automatic));
    }

    private List<Long> designatedIds(Long productId) {
        return sharedRepository.findByProductId(productId).stream()
                .map(ProductSharedManufacturer::getManufacturerId)
                .toList();
    }

    public record Change(String before, String after) {
    }

    /**
     * 지정 제조사를 요청 목록으로 맞춥니다. null 은 변경 없음입니다.
     *
     * @return 바뀐 경우 이전·이후 회사명
     */
    @Transactional
    public Optional<Change> designate(Product set, List<Long> requested, User actor) {
        if (requested == null) {
            return Optional.empty();
        }
        Long representative = set.getManufacturerInfo() != null ? set.getManufacturerInfo().getId() : null;
        Set<Long> wanted = requested.stream()
                .filter(id -> id != null && !id.equals(representative))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<ProductSharedManufacturer> current = sharedRepository.findByProductId(set.getId());
        Set<Long> currentIds = current.stream()
                .map(ProductSharedManufacturer::getManufacturerId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (wanted.equals(currentIds)) {
            return Optional.empty();
        }
        if (ManufacturerScope.isManufacturer(actor)) {
            throw new AccessDeniedException("공동 제조사는 사내 담당자만 지정할 수 있습니다.");
        }
        Set<Long> added = new LinkedHashSet<>(wanted);
        added.removeAll(currentIds);
        if (!added.isEmpty() && !set.isPlanningSet()) {
            throw new IllegalArgumentException("공동 제조사는 기획세트에만 지정할 수 있습니다.");
        }
        List<Manufacturer> manufacturers = manufacturerRepository.findAllById(added);
        if (manufacturers.size() != added.size() || manufacturers.stream().anyMatch(m -> !m.isActive())) {
            throw new IllegalArgumentException("사용 중인 제조사만 지정할 수 있습니다.");
        }
        String before = names(currentIds);
        sharedRepository.deleteAll(current.stream()
                .filter(row -> !wanted.contains(row.getManufacturerId()))
                .toList());
        added.forEach(id -> sharedRepository.save(new ProductSharedManufacturer(
                null, set.getId(), id, actor.getUsername(), LocalDateTime.now())));
        return Optional.of(new Change(before, names(wanted)));
    }

    private String names(Collection<Long> ids) {
        return manufacturerRepository.findAllById(ids).stream()
                .map(Manufacturer::getName)
                .sorted()
                .collect(Collectors.joining(", "));
    }
}
