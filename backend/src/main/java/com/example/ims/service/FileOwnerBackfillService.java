package com.example.ims.service;

import com.example.ims.entity.Manufacturer;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.StoredFileRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 소유 제조사가 없는 저장 파일(stored_files)에 업무 데이터의 제조사를 채웁니다.
 * 제조사 화면에 이미 노출되는 자료만 연결하며, 두 제조사 이상이 참조하는 파일은 건너뜁니다.
 * 제조사 계정이 직접 값을 쓸 수 있는 자료(시험성적서, 입고 성적서, 클레임, 생산 감리)만 근거인 파일은
 * 자동으로 연결하지 않고, 관리자가 경로를 승인해야 연결합니다.
 * 기존 소유자는 변경하지 않습니다.
 */
@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class FileOwnerBackfillService {

    private final EntityManager em;
    private final ManufacturerRepository manufacturerRepository;
    private final StoredFileRepository storedFileRepository;
    private final FileStorageService fileStorageService;

    public record Assignment(String path, Long manufacturerId, String manufacturerName) {}
    public record Review(String path, Long manufacturerId, String manufacturerName, String source) {}
    public record Conflict(String path, List<String> manufacturerNames) {}
    public record Report(boolean applied, int unownedFiles, int assignable, int updated,
                         List<Assignment> assignments, List<Review> reviewRequired,
                         List<Conflict> conflicts,
                         List<String> unmatchedManufacturerNames) {}

    /** 참조에 적힌 회사를 확정할 수 없을 때의 가짜 소유자. 다른 제조사에게 연결되지 않도록 막습니다. */
    private static final Long UNKNOWN = -1L;

    /** 참조의 성격. TRUSTED: 사내 계정만 씀, REVIEW: 제조사도 씀, BLOCK: 제조사 화면에 없음(충돌 판정용) */
    private enum Kind { TRUSTED, REVIEW, BLOCK }

    /** 파일 하나를 참조하는 제조사들 */
    private static class Ref {
        final Set<Long> owners = new TreeSet<>();
        boolean trusted;
        String reviewSource;
    }

    private class Scan {
        final Map<String, Ref> refs = new HashMap<>();
        final Map<Long, String> names = new HashMap<>();
        final Map<String, Set<Long>> idsByName = new HashMap<>();
        final Set<String> unmatched = new TreeSet<>();

        Scan() {
            for (Manufacturer m : manufacturerRepository.findAll()) {
                names.put(m.getId(), m.getName());
                idsByName.computeIfAbsent(nameKey(m.getName()), k -> new HashSet<>()).add(m.getId());
            }
        }

        Long byName(String name) {
            if (name == null || name.isBlank()) return null;
            Set<Long> ids = idsByName.get(nameKey(name));
            if (ids == null || ids.size() != 1) {
                unmatched.add(name.trim());
                return UNKNOWN;
            }
            return ids.iterator().next();
        }

        /** 회사명이 비어 있는 참조도 다른 회사에 연결되지 않도록 막습니다(제품은 byName 사용). */
        Long byRequiredName(String name) {
            Long id = byName(name);
            return id != null ? id : UNKNOWN;
        }

        /** 입고 내역은 화면에서 회사명이 정확히 같아야 보이므로 같은 기준을 적용합니다. */
        Long byExactName(String name) {
            Long id = byRequiredName(name);
            if (id == null || id.equals(UNKNOWN) || name.trim().equals(names.get(id).trim())) return id;
            unmatched.add(name.trim());
            return UNKNOWN;
        }

        void add(Collection<Long> owners, Kind kind, String source, Object value) {
            if (owners.isEmpty() || value == null) return;
            String path = toKey(value.toString());
            if (path.isEmpty()) return;
            Ref ref = refs.computeIfAbsent(path, k -> new Ref());
            ref.owners.addAll(owners);
            if (kind == Kind.TRUSTED) ref.trusted = true;
            if (kind == Kind.REVIEW && ref.reviewSource == null) ref.reviewSource = source;
        }

        void add(Long owner, Kind kind, String source, Object value) {
            if (owner != null) add(Set.of(owner), kind, source, value);
        }
    }

    private static String nameKey(String name) {
        if (name == null) return "";
        int idx = name.indexOf('•');
        if (idx != -1) name = name.substring(0, idx);
        return name.replace("(주)", "").replace("주식회사", "").trim().toLowerCase();
    }

    /** DB에 저장된 URL/경로 값을 stored_files 키 형식으로 바꿉니다. */
    private String toKey(String value) {
        String v = value.trim();
        int idx = v.indexOf("/uploads/");
        if (idx != -1) v = v.substring(idx);
        int query = v.indexOf('?');
        if (query != -1) v = v.substring(0, query);
        if (v.contains("%")) {
            try {
                v = URLDecoder.decode(v.replace("+", "%2B"), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ignored) {
                // 인코딩이 아닌 '%' 가 파일명에 있으면 원문 그대로 비교한다.
            }
        }
        try {
            return fileStorageService.normalizeRelativePath(v);
        } catch (SecurityException e) {
            return "";
        }
    }

    private List<Object[]> rows(String jpql) {
        return em.createQuery(jpql, Object[].class).getResultList();
    }

    private Scan scan() {
        Scan s = new Scan();

        // 제품: 첨부 컬렉션과 인증 서류
        Map<Long, Set<Long>> productOwners = new HashMap<>();
        for (Object[] r : rows("select p.id, m.id, p.manufacturer from Product p left join p.manufacturerInfo m")) {
            Set<Long> owners = new HashSet<>();
            if (r[1] != null) owners.add((Long) r[1]);
            Long named = s.byName((String) r[2]);
            // manufacturerInfo 가 있으면 이름 오기는 무시하고, 다른 회사로 확인되면 충돌로 남긴다.
            if (named != null && (r[1] == null || !named.equals(UNKNOWN))) owners.add(named);
            productOwners.put((Long) r[0], owners);
        }
        for (Object[] r : rows("select p.id, p.imagePath, p.certStandard, p.certMsds, p.certFunction, "
                + "p.certExpiry, p.certificatePath from Product p")) {
            for (int i = 1; i < r.length; i++) {
                s.add(productOwners.getOrDefault(r[0], Set.of()), Kind.TRUSTED, "Product#" + r[0], r[i]);
            }
        }
        for (String collection : List.of("imagePaths", "packagingCertificates")) {
            for (Object[] r : rows("select p.id, v from Product p join p." + collection + " v")) {
                s.add(productOwners.getOrDefault(r[0], Set.of()), Kind.TRUSTED, "Product#" + r[0], r[1]);
            }
        }
        for (Object[] r : rows("select t.product.id, t.filePath from ProductTestReport t")) {
            s.add(productOwners.getOrDefault(r[0], Set.of()), Kind.REVIEW, "시험성적서(Product#" + r[0] + ")", r[1]);
        }

        // 포장사양서
        Map<Long, Set<Long>> specOwners = new HashMap<>();
        for (Object[] r : rows("select sp.id, sp.product.id, sp.outboxLayoutImage, sp.markingLocationImage, "
                + "sp.inboxLayoutImage, sp.outboxLayoutImageFile, sp.palletLayoutImage, sp.palletWrappedLayoutImage, "
                + "sp.packagingMethodImage, sp.channelStickerImageUrl, sp.inboxLabelImage, sp.zipperBagLabelImage, "
                + "sp.outboxLabelImage, sp.palletLabelImage from PackagingSpecification sp")) {
            Set<Long> owners = productOwners.getOrDefault(r[1], Set.of());
            specOwners.put((Long) r[0], owners);
            for (int i = 2; i < r.length; i++) s.add(owners, Kind.TRUSTED, "PackagingSpec#" + r[0], r[i]);
        }
        for (Object[] r : rows("select c.specId, c.imagePath from PackagingSpecComponent c")) {
            s.add(specOwners.getOrDefault(r[0], Set.of()), Kind.TRUSTED, "PackagingSpec#" + r[0], r[1]);
        }
        for (Object[] r : rows("select i.packagingSpecId, i.imageUrl, i.imagePath, i.thumbnailUrl "
                + "from PackagingMethodImage i where i.deletedAt is null")) {
            for (int i = 1; i < r.length; i++) {
                s.add(specOwners.getOrDefault(r[0], Set.of()), Kind.TRUSTED, "PackagingSpec#" + r[0], r[i]);
            }
        }

        // 클레임: 제조사에 공유된 건만
        for (Object[] r : rows("select c.manufacturer, c.sharedWithManufacturer, c.manufacturerResponsePdf, c.id from Claim c")) {
            s.add(s.byRequiredName((String) r[0]), claimKind(r[1]), "Claim#" + r[3], r[2]);
        }
        for (Object[] r : rows("select c.manufacturer, c.sharedWithManufacturer, v, c.id from Claim c join c.claimPhotos v")) {
            s.add(s.byRequiredName((String) r[0]), claimKind(r[1]), "Claim#" + r[3], r[2]);
        }

        // 입고 성적서
        for (Object[] r : rows("select w.manufacturer, w.coaFileUrl, w.coaFileUrlEng, w.id from WmsInbound w")) {
            Long owner = s.byExactName((String) r[0]);
            s.add(owner, Kind.REVIEW, "입고#" + r[3], r[1]);
            s.add(owner, Kind.REVIEW, "입고#" + r[3], r[2]);
        }

        // 생산 감리: 공개된 건만. 사진은 쉼표로 구분된 URL 목록
        for (Object[] r : rows("select a.manufacturerName, a.isDisclosed, a.containerImages, a.boxImages, "
                + "a.loadImages, a.inboxImages, a.outboxImages, a.palletImages, a.id from ProductionAudit a")) {
            Long owner = s.byRequiredName((String) r[0]);
            Kind kind = Boolean.TRUE.equals(r[1]) ? Kind.REVIEW : Kind.BLOCK;
            for (int i = 2; i < r.length - 1; i++) {
                if (r[i] == null) continue;
                for (String url : ((String) r[i]).split(",")) s.add(owner, kind, "생산감리#" + r[r.length - 1], url);
            }
        }

        // 제조사 정기 감사, 제조사 서류, 품질 계약: 제조사 화면에 열리지 않으므로 충돌 판정에만 쓴다.
        for (Object[] r : rows("select a.manufacturer.id, a.reportFileUrl from ManufacturerAudit a")) {
            s.add((Long) r[0], Kind.BLOCK, null, r[1]);
        }
        for (String collection : List.of("positivePhotos", "negativePhotos")) {
            for (Object[] r : rows("select a.manufacturer.id, v from ManufacturerAudit a join a." + collection + " v")) {
                s.add((Long) r[0], Kind.BLOCK, null, r[1]);
            }
        }
        for (Object[] r : rows("select f.manufacturer.id, f.filePath from ManufacturerFile f")) {
            s.add((Long) r[0], Kind.BLOCK, null, r[1]);
        }
        for (Object[] r : rows("select q.manufacturer.id, q.agreementDocUrl from QualityAgreement q")) {
            s.add((Long) r[0], Kind.BLOCK, null, r[1]);
        }
        return s;
    }

    private static Kind claimKind(Object shared) {
        return Boolean.TRUE.equals(shared) ? Kind.REVIEW : Kind.BLOCK;
    }

    @Transactional(readOnly = true)
    public Report preview() {
        return run(false, Set.of());
    }

    @Transactional
    public Report apply(Set<String> approvedPaths) {
        return run(true, approvedPaths);
    }

    private Report run(boolean apply, Set<String> approvedPaths) {
        Scan s = scan();
        List<String> unowned = storedFileRepository.findUnownedPaths();
        List<Assignment> assignments = new ArrayList<>();
        List<Review> reviews = new ArrayList<>();
        List<Conflict> conflicts = new ArrayList<>();
        int updated = 0;
        for (String path : unowned.stream().sorted().toList()) {
            Ref ref = s.refs.get(path);
            if (ref == null || isInternalPath(path)) continue;
            if (ref.owners.size() > 1) {
                conflicts.add(new Conflict(path, ref.owners.stream()
                        .map(id -> s.names.getOrDefault(id, "(회사 확인 불가)")).collect(Collectors.toList())));
                continue;
            }
            Long owner = ref.owners.iterator().next();
            if (!s.names.containsKey(owner)) continue;
            if (ref.trusted || (ref.reviewSource != null && approvedPaths.contains(path))) {
                assignments.add(new Assignment(path, owner, s.names.get(owner)));
                if (apply && storedFileRepository.assignOwnerIfMissing(path, owner) == 1) {
                    updated++;
                    // 잘못 연결했을 때 되돌릴 수 있도록 건별로 남긴다.
                    log.info("[FILE-OWNER-BACKFILL] path={} manufacturerId={}", path, owner);
                }
            } else if (ref.reviewSource != null) {
                reviews.add(new Review(path, owner, s.names.get(owner), ref.reviewSource));
            }
        }
        return new Report(apply, unowned.size(), assignments.size(), updated,
                assignments, reviews, conflicts, new ArrayList<>(s.unmatched));
    }

    /** FileServingController가 제조사에게 항상 차단하는 경로 */
    private boolean isInternalPath(String path) {
        String p = "/" + path.toLowerCase();
        return List.of("/dms/", "/audits/internal/", "/internal/", "/users/", "/feedback/", "/bug-reports/")
                .stream().anyMatch(p::contains);
    }
}
