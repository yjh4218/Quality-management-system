package com.example.ims.service;

import com.example.ims.entity.PackagingMethodImage;
import com.example.ims.entity.PackagingSpecComponent;
import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.PackagingMethodImageRepository;
import com.example.ims.repository.PackagingSpecComponentRepository;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.StoredFileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 제조사 계정이 저장하거나 지우는 파일 경로의 소유 확인.
 * 이미 저장돼 있던 값은 그대로 둘 수 있고, 새 값은 자사가 올린 파일이어야 한다.
 */
@Component
@RequiredArgsConstructor
public class ManufacturerFileGuard {

    private final StoredFileRepository storedFiles;
    private final ManufacturerRepository manufacturers;
    private final FileStorageService fileStorage;
    private final ProductRepository products;
    private final PackagingSpecificationRepository specs;
    private final PackagingSpecComponentRepository rows;
    private final PackagingMethodImageRepository images;

    public void require(User manufacturer, List<String> submitted, Set<String> existing) {
        Long ownerId = ownerId(manufacturer);
        for (String value : submitted) {
            if (value == null || value.isBlank() || existing.contains(value)) {
                continue;
            }
            // 경로 해석은 파일 서빙과 같은 방식
            String path = FileStorageService.storedPath(value);
            if (ownerId == null || path == null || !ownerId.equals(storedFiles.findOwnerId(path))) {
                throw new AccessDeniedException("사용할 수 없는 파일 경로입니다.");
            }
        }
    }

    /** 지울 대상이 자사가 올린 파일인지. 실제로 지워지는 키로 확인한다. */
    public boolean mayDelete(User manufacturer, String value) {
        Long ownerId = ownerId(manufacturer);
        if (ownerId == null || value == null) {
            return false;
        }
        try {
            return ownerId.equals(storedFiles.findOwnerId(fileStorage.normalizeRelativePath(value)));
        } catch (SecurityException e) {
            return false;
        }
    }

    private Long ownerId(User manufacturer) {
        return ManufacturerScope.manufacturerId(manufacturer, manufacturers::findAll);
    }

    /** 품목과 그 포장사양에 지금 저장돼 있는 파일 경로 */
    @Transactional(readOnly = true)
    public Set<String> storedPathsOf(Long productId) {
        Set<String> paths = new HashSet<>();
        if (productId == null) {
            return paths;
        }
        products.findById(productId).ifPresent(product -> paths.addAll(pathsOf(product)));
        for (PackagingSpecification spec : specs.findByProductId(productId)) {
            paths.addAll(pathsOf(spec));
            rows.findBySpecId(spec.getId()).forEach(row -> paths.add(row.getImagePath()));
            images.findActiveBySpecId(spec.getId()).forEach(image -> paths.addAll(pathsOf(image)));
        }
        paths.remove(null);
        return paths;
    }

    public static List<String> pathsOf(Product product) {
        List<String> paths = new ArrayList<>(Stream.of(product.getImagePath(), product.getCertStandard(),
                product.getCertMsds(), product.getCertFunction(), product.getCertExpiry(),
                product.getCertificatePath()).filter(Objects::nonNull).toList());
        if (product.getImagePaths() != null) {
            paths.addAll(product.getImagePaths());
        }
        if (product.getPackagingCertificates() != null) {
            paths.addAll(product.getPackagingCertificates());
        }
        return paths;
    }

    public static List<String> pathsOf(PackagingSpecification spec) {
        return Stream.of(spec.getOutboxLayoutImage(), spec.getMarkingLocationImage(), spec.getPackagingMethodImage(),
                spec.getInboxLayoutImage(), spec.getOutboxLayoutImageFile(), spec.getPalletLayoutImage(),
                spec.getPalletWrappedLayoutImage(), spec.getChannelStickerImageUrl(), spec.getInboxLabelImage(),
                spec.getZipperBagLabelImage(), spec.getOutboxLabelImage(), spec.getPalletLabelImage())
                .filter(Objects::nonNull).toList();
    }

    public static List<String> pathsOf(PackagingMethodImage image) {
        return Stream.of(image.getImageUrl(), image.getImagePath(), image.getThumbnailUrl())
                .filter(Objects::nonNull).toList();
    }

    public static List<String> pathsOfRows(List<PackagingSpecComponent> components) {
        return components == null ? List.of()
                : components.stream().map(PackagingSpecComponent::getImagePath).filter(Objects::nonNull).toList();
    }
}
