package com.example.ims.service;

import com.example.ims.entity.StoredFile;
import com.example.ims.repository.StoredFileRepository;
import com.example.ims.storage.ObjectStorage;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.Set;

/**
 * <p>파일 업로드 검증, 다중 스토리지 저장(로컬/DB/S3) 및 자가 복구(Self-Healing) 서비스.</p>
 * <ul>
 *   <li>[기능 정의] Multipart/바이트/Base64 이미지 저장, 다중 파일 일괄 DB 복원, 리소스 로드 및 삭제, DB 스토리지 용량 임계치 모니터링을 제공합니다.</li>
 *   <li>[주요 역할] Apache Tika 매직 넘버 및 확장자 화이트리스트 기반 보안 검증, Path Traversal 차단, SVG/XML 격리(PostConstruct), 로컬 캐시 미스 시 PostgreSQL(stored_files) 또는 S3에서 자동 복원을 수행합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 최대 업로드 용량 10MB 제한, 비동기 데몬 스레드풀(4 스레드)을 통한 DB 백업, 부팅 시 3초 지연 후 벌크 Set 기반 O(1) 초기 동기화 및 배치 복원({@code batchRestoreFilesFromDb})을 지원합니다.</li>
 *   <li>[연관 컴포넌트] {@link StoredFileRepository}, {@link ObjectStorage}, Apache {@link Tika}</li>
 * </ul>
 */
@Service
@Slf4j
public class FileStorageService {

    private final Path fileStorageLocation;
    private final ObjectStorage objectStorage;
    private final StoredFileRepository storedFileRepository;
    private final Tika tika = new Tika();
    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10MB

    @Value("${storage.type:local}")
    private String storageType;

    /**
     * FileStorageService 생성자: 업로드 루트 디렉터리를 초기화합니다.
     *
     * @param uploadDir            로컬 파일 저장 기본 경로
     * @param objectStorage        원격 객체 저장소 (선택)
     * @param storedFileRepository DB 영구 백업용 리포지토리 (선택)
     */
    public FileStorageService(@Value("${file.upload-dir:uploads}") String uploadDir,
            @org.springframework.lang.Nullable ObjectStorage objectStorage,
            @org.springframework.lang.Nullable StoredFileRepository storedFileRepository) {
        this.objectStorage = objectStorage;
        this.storedFileRepository = storedFileRepository;
        this.fileStorageLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.fileStorageLocation);
        } catch (Exception ex) {
            throw new RuntimeException("Could not create the directory where the uploaded files will be stored.", ex);
        }
    }

    /**
     * 애플리케이션 기동 직후 업로드 루트 내 기존 SVG/XML 파일을 스캔하여 {@code isolated} 폴더로 격리합니다.
     */
    @jakarta.annotation.PostConstruct
    public void initAndQuarantineExistingSvgFiles() {
        try {
            Path isolatedDir = this.fileStorageLocation.resolve("isolated");
            if (!Files.exists(isolatedDir)) {
                Files.createDirectories(isolatedDir);
            }

            try (java.util.stream.Stream<Path> stream = Files.walk(this.fileStorageLocation, 1)) {
                stream.filter(Files::isRegularFile)
                        .filter(path -> {
                            String name = path.getFileName().toString().toLowerCase();
                            if (name.endsWith(".svg") || name.endsWith(".xml")) {
                                return true;
                            }
                            try {
                                String type = tika.detect(path);
                                return type.equalsIgnoreCase("image/svg+xml") || type.contains("xml");
                            } catch (Exception e) {
                                return false;
                            }
                        })
                        .forEach(path -> {
                            try {
                                Path target = isolatedDir.resolve(path.getFileName());
                                Files.move(path, target, StandardCopyOption.REPLACE_EXISTING);
                                log.warn("[SECURITY QUARANTINE] Isolated malicious/SVG file: {} -> {}", path.getFileName(), target);
                            } catch (Exception e) {
                                log.error("[SECURITY QUARANTINE FAILED] Could not isolate file {}: {}", path.getFileName(), e.getMessage());
                            }
                        });
            }
        } catch (Exception e) {
            log.error("[SECURITY QUARANTINE ERROR] Failed during SVG scan: {}", e.getMessage());
        }
    }

    /**
     * [Task 6 & 보안 강화] 파일 MIME 타입 및 무결성 검증 (Whitelist 방식)
     * [보안] SVG/XML 차단, 실행 파일 및 알 수 없는 바이너리(octet-stream) 차단
     */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            ".xlsx", ".xls", ".doc", ".docx", ".hwp", ".pdf",
            ".jpg", ".jpeg", ".png", ".gif", ".webp"
    );

    private static final Set<String> DANGEROUS_MIME_TYPES = Set.of(
            "application/x-msdownload", "application/x-executable", "application/x-sh",
            "application/x-bat", "application/x-msdos-program", "application/javascript",
            "text/javascript", "text/html", "application/xhtml+xml", "application/x-php",
            "application/x-httpd-php", "application/java-archive"
    );

    /**
     * [Task 6 & 보안 강화 S-5] 파일 MIME 타입 및 무결성 검증 (Strict Whitelist 방식)
     * [보안] SVG/XML 차단, 실행 파일 및 알 수 없는 스크립트 차단, 확장자 사전 검증 강제
     */
    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new RuntimeException("업로드할 파일이 비어있습니다.");
        }

        // 1. 서비스 레이어 용량 재검증 (10MB)
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new RuntimeException("보안 경고: 파일 크기가 허용 범위를 초과했습니다. (Max 10MB)");
        }

        // 2. 확장자 사전 엄격 검증 (Whitelist)
        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.trim().isEmpty()) {
            throw new RuntimeException("파일명이 존재하지 않습니다.");
        }
        validateByExtension(originalName);

        try {
            // 3. Tika를 이용한 실제 컨텐츠 매직 넘버/MIME 분석
            String detectedType = tika.detect(file.getInputStream());
            log.debug("[SECURITY] Content detection: {}", detectedType);

            if (detectedType != null) {
                String lowerType = detectedType.toLowerCase();

                // 위험 MIME 타입 또는 SVG/XML/스크립트 즉시 차단
                if (lowerType.contains("svg") || lowerType.contains("xml") || lowerType.contains("html")
                        || DANGEROUS_MIME_TYPES.contains(lowerType)) {
                    log.warn("[SECURITY] Blocked dangerous file upload attempt: {} (MIME: {})", originalName, detectedType);
                    throw new RuntimeException("보안 경고: 허용되지 않는 위험 파일 형식입니다. (MIME: " + detectedType + ")");
                }
            }

            Set<String> safeTypes = Set.of(
                    "application/pdf",
                    "image/jpeg", "image/png", "image/gif", "image/webp",
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/x-hwp", "application/haansofthwp",
                    "application/x-tika-msoffice", "application/x-tika-ooxml",
                    "application/zip" // Tika sometimes detects .docx/.xlsx as zip
            );

            // 4. MIME 타입 허용 목록 또는 안전한 이미지 확인
            if (detectedType != null && !safeTypes.contains(detectedType) && !detectedType.startsWith("image/")) {
                log.warn("[SECURITY] Blocked unrecognized MIME type: {} for file: {}", detectedType, originalName);
                throw new RuntimeException("허용되지 않은 파일 규격입니다. (PDF, 이미지, 엑셀, Word, HWP만 가능)");
            }
        } catch (IOException e) {
            log.error("[SECURITY] File validation failed: {}", e.getMessage());
            throw new RuntimeException("파일 무결성 검증 중 오류가 발생했습니다.");
        }
    }

    /**
     * 확장자 이중 검증 (MIME 추론 전/후 필수 검증)
     */
    private void validateByExtension(String originalFilename) {
        if (originalFilename == null) throw new RuntimeException("파일명이 존재하지 않습니다.");
        String ext = originalFilename.toLowerCase();
        if (ext.endsWith(".svg") || ext.endsWith(".xml") || ext.endsWith(".html") || ext.endsWith(".htm") || ext.endsWith(".exe") || ext.endsWith(".sh")) {
            throw new RuntimeException("보안 위험: 실행 파일, 스크립트 및 SVG/XML 파일은 업로드할 수 없습니다.");
        }

        boolean allowed = ALLOWED_EXTENSIONS.stream().anyMatch(ext::endsWith);
        if (!allowed) {
            throw new RuntimeException("보안 위험: 허용되지 않은 파일 확장자입니다. (허용: xlsx, docx, pdf, jpg, png, webp 등)");
        }
    }

    public String storeFile(MultipartFile file) {
        return storeFile(file, com.example.ims.util.UploadType.GENERAL, null, null);
    }

    public String storeFile(MultipartFile file, String prefix) {
        return storeFile(file, com.example.ims.util.UploadType.GENERAL, prefix, null);
    }

    public String storeFile(MultipartFile file, com.example.ims.util.UploadType uploadType, String prefix) {
        return storeFile(file, uploadType, prefix, null);
    }

    /**
     * 업로드 유형(UploadType) 및 접두사 규칙에 따라 안전한 파일명을 생성하고 로컬/DB/S3에 저장합니다.
     *
     * @param file       업로드된 MultipartFile
     * @param uploadType 업로드 업무 구분
     * @param prefix     파일명 접두사
     * @param extraInfo  추가 메타 정보 (LOT, 서류유형 등)
     * @return 저장된 상대 파일명
     */
    public String storeFile(MultipartFile file, com.example.ims.util.UploadType uploadType, String prefix, String extraInfo) {
        validateFile(file);

        String rawFilename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload_file";
        String originalFileName = displayableName(StringUtils.cleanPath(rawFilename));
        try {
            if (originalFileName.contains("..") || originalFileName.contains("/") || originalFileName.contains("\\")) {
                throw new RuntimeException("Invalid path sequence in filename: " + originalFileName);
            }

            String extension = "";
            int dotIndex = originalFileName.lastIndexOf('.');
            if (dotIndex > 0) {
                extension = originalFileName.substring(dotIndex).toLowerCase();
            }

            // 파일명 길이 제한 및 특수문자 제거
            String safePrefix = "";
            if (prefix != null && !prefix.trim().isEmpty()) {
                safePrefix = prefix.replaceAll("[\\\\/:*?\"<>|\\s]", "_").trim();
                if (safePrefix.length() > 50) {
                    safePrefix = safePrefix.substring(0, 50);
                }
            }

            String safeExtra = "";
            if (extraInfo != null && !extraInfo.trim().isEmpty()) {
                safeExtra = extraInfo.replaceAll("[\\\\/:*?\"<>|\\s]", "_").trim();
                if (safeExtra.length() > 50) {
                    safeExtra = safeExtra.substring(0, 50);
                }
            }

            String timeStamp = java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
            String uuidPart = UUID.randomUUID().toString().substring(0, 8);

            String fileName;
            switch (uploadType) {
                case AUDIT_PHOTO:
                    fileName = String.format("%s_사진감리_%s_%s%s", safePrefix, timeStamp, uuidPart, extension);
                    break;
                case TEST_REPORT:
                    String lot = safeExtra.isEmpty() ? "LOT" : safeExtra;
                    String dateOnly = timeStamp.substring(0, 8);
                    fileName = String.format("%s_%s_%s_%s%s", safePrefix, lot, dateOnly, uuidPart, extension);
                    break;
                case CLAIM_ATTACHMENT:
                    fileName = String.format("claim_%s_%s_%s%s", safePrefix, timeStamp, uuidPart, extension);
                    break;
                case MANUFACTURER_DOC:
                    String docType = safeExtra.isEmpty() ? "doc" : safeExtra;
                    String docDate = timeStamp.substring(0, 8);
                    fileName = String.format("%s_%s_%s_%s%s", safePrefix, docType, docDate, uuidPart, extension);
                    break;
                case COA_FILE:
                    fileName = String.format("coa_%s_%s_%s%s", safePrefix, timeStamp, uuidPart, extension);
                    break;
                default:
                    if (!safePrefix.isEmpty()) {
                        fileName = String.format("%s_%s_%s%s", safePrefix, timeStamp, uuidPart, extension);
                    } else {
                        String base = (dotIndex > 0) ? originalFileName.substring(0, dotIndex) : originalFileName;
                        if (base.length() > 50) base = base.substring(0, 50);
                        fileName = String.format("%s_%s_%s%s", base.replaceAll("[\\\\/:*?\"<>|\\s]", "_"), timeStamp, uuidPart, extension);
                    }
                    break;
            }

            byte[] fileBytes = file.getBytes();
            Long ownerId = currentManufacturerId();
            saveToLocal(fileBytes, fileName);
            persist(fileBytes, fileName, originalFileName, file.getContentType(), ownerId);

            if ("s3".equalsIgnoreCase(storageType) && objectStorage != null) {
                uploadToS3(fileBytes, fileName, file.getContentType());
            }
            return fileName;
        } catch (IOException ex) {
            throw new RuntimeException("Could not store file " + originalFileName + ". Please try again!", ex);
        }
    }

    private static final java.util.concurrent.ExecutorService DB_FILE_BACKUP_EXECUTOR = 
        java.util.concurrent.Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "file-db-backup");
            t.setDaemon(true);
            return t;
        });

    /**
     * 다수의 StoredFile 엔티티를 전용 스레드풀에서 비동기로 DB에 일괄 저장합니다.
     *
     * @param storedFiles 저장할 StoredFile 목록
     */
    public void saveToDatabaseBatchAsync(List<StoredFile> storedFiles) {
        if (storedFileRepository == null || storedFiles == null || storedFiles.isEmpty()) return;
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                storedFileRepository.saveAll(storedFiles);
                log.info("[FILE-PERSISTENCE] Batch stored in DB: {} files", storedFiles.size());
            } catch (Exception e) {
                log.error("[FILE-PERSISTENCE-ERROR] Failed to batch save to DB: {}", e.getMessage());
            }
        }, DB_FILE_BACKUP_EXECUTOR);
    }

    /**
     * 상대 경로 문자열을 정규화하고 상위 디렉터리 이동({@code ..}) 시도를 차단합니다.
     *
     * @param path 원본 경로 문자열
     * @return 정규화된 상대 경로
     * @throws SecurityException 상위 디렉터리 접근 시퀀스 포함 시
     */
    public String normalizeRelativePath(String path) {
        if (path == null) return "";
        String clean = path.trim().replace('\\', '/');
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        if (clean.toLowerCase().startsWith("uploads/")) {
            clean = clean.substring("uploads/".length());
        }
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        clean = StringUtils.cleanPath(clean);
        if (clean.contains("..")) {
            throw new SecurityException("보안 위험: 상위 디렉터리 접근(..)이 차단되었습니다.");
        }
        return clean;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.example.ims.repository.UserRepository userRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.example.ims.repository.ManufacturerRepository manufacturerRepository;

    /**
     * 업로드한 파일의 소유 제조사 ID. 제조사 계정이 아니고 연결된 제조사도 없으면 null.
     * 제조사 계정인데 회사를 한 곳으로 정할 수 없으면 업로드를 거부한다.
     */
    private Long currentManufacturerId() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (userRepository == null || auth == null) return null;
        var user = userRepository.findByUsername(auth.getName()).orElse(null);
        if (user == null) return null;
        if (user.getManufacturer() != null) return user.getManufacturer().getId();
        if (!ManufacturerScope.isManufacturer(user) || manufacturerRepository == null) return null;
        Long ownerId = ManufacturerScope.manufacturerId(user, manufacturerRepository::findAll);
        if (ownerId == null) {
            throw new com.example.ims.exception.BusinessException(
                    "소속 제조사를 확인할 수 없어 파일을 올릴 수 없습니다. 담당자에게 문의해 주세요.");
        }
        return ownerId;
    }

    /**
     * 제조사 계정이 올린 파일이면 원래 파일명을 돌려줍니다.
     *
     * @param url      화면이 보낸 파일 주소
     * @param user     제조사 계정
     * @param prefixes 인정하는 주소 앞부분 (예: {@code /uploads/})
     * @return 자사 파일이 아니거나 없으면 빈 값
     */
    public java.util.Optional<String> ownedFileName(String url, com.example.ims.entity.User user, String... prefixes) {
        if (url == null || storedFileRepository == null || manufacturerRepository == null) return java.util.Optional.empty();
        Long ownerId = ManufacturerScope.manufacturerId(user, manufacturerRepository::findAll);
        if (ownerId == null) return java.util.Optional.empty();
        for (String prefix : prefixes) {
            if (!url.startsWith(prefix)) continue;
            String path = url.substring(prefix.length());
            String name = storedFileRepository.findOwnedFileName(path, ownerId);
            if (name == null && path.contains("%")) {
                name = storedFileRepository.findOwnedFileName(
                        org.springframework.web.util.UriUtils.decode(path, StandardCharsets.UTF_8), ownerId);
            }
            return java.util.Optional.ofNullable(name);
        }
        return java.util.Optional.empty();
    }

    /**
     * 파일 주소에 해당하는 업로드 당시의 파일명. 따로 남은 이름이 없으면(저장 이름과 같으면) 빈 값.
     *
     * @param url `/uploads/...` 주소, 전체 URL 또는 저장 경로
     */
    public java.util.Optional<String> originalFileName(String url) {
        String path = storedPath(url);
        if (path == null || storedFileRepository == null) return java.util.Optional.empty();
        String name = storedFileRepository.findFileName(path);
        if (name == null || name.equals(path.substring(path.lastIndexOf('/') + 1))) return java.util.Optional.empty();
        return java.util.Optional.of(name);
    }

    /** 파일 주소를 저장 경로로 바꿉니다. 저장 경로로 볼 수 없으면 null. */
    public static String storedPath(String url) {
        if (url == null || url.isBlank()) return null;
        String path = url.trim().replace('\\', '/');
        int query = path.indexOf('?');
        if (query >= 0) path = path.substring(0, query);
        int uploads = path.indexOf("/uploads/");
        if (uploads >= 0) path = path.substring(uploads + "/uploads/".length());
        if (path.contains("%")) {
            try {
                path = org.springframework.web.util.UriUtils.decode(path, StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ignored) {}
        }
        path = path.replaceAll("^/+", "");
        if (path.startsWith("uploads/")) path = path.substring("uploads/".length());
        return path.isEmpty() || path.contains("..") ? null : path;
    }

    /** 제어 문자를 빼고, 저장 칸(255자)을 넘는 이름은 확장자를 남기고 줄입니다. */
    private static String displayableName(String name) {
        String clean = name.replaceAll("\\p{Cntrl}", "");
        if (clean.length() <= 255) return clean;
        int dot = clean.lastIndexOf('.');
        String extension = dot > 0 && clean.length() - dot <= 20 ? clean.substring(dot) : "";
        return clean.substring(0, 255 - extension.length()) + extension;
    }

    /** 업로드한 파일을 DB 에 저장합니다. 실패하면 예외가 올라가 업로드도 실패합니다. */
    private void persist(byte[] data, String relativePath, String originalFileName, String contentType, Long ownerId) {
        if (storedFileRepository == null || data == null || data.length == 0) return;
        String normalizedPath = normalizeRelativePath(relativePath);
        String detectedType = contentType;
        if (detectedType == null || detectedType.isBlank() || "application/octet-stream".equals(detectedType)) {
            try {
                detectedType = tika.detect(data, originalFileName);
            } catch (Exception ignored) {}
        }
        StoredFile storedFile = StoredFile.builder()
                .filePath(normalizedPath)
                .fileName(originalFileName != null ? originalFileName : Paths.get(normalizedPath).getFileName().toString())
                .contentType(detectedType)
                .fileSize((long) data.length)
                .fileData(data)
                // 소유자를 알 수 없는 재저장(로컬 복원, 내부 사용자 덮어쓰기)은 기존 소유자를 유지한다.
                .manufacturerId(ownerId != null ? ownerId : storedFileRepository.findOwnerId(normalizedPath))
                .build();
        storedFileRepository.save(storedFile);
        log.info("[FILE-PERSISTENCE] Stored in DB: {} ({} bytes)", normalizedPath, data.length);
    }

    private void saveToDatabase(byte[] data, String relativePath, String originalFileName, String contentType, Long ownerId) {
        try {
            persist(data, relativePath, originalFileName, contentType, ownerId);
            String normalizedPath = normalizeRelativePath(relativePath);
            String detectedType = contentType;
            if (detectedType == null || detectedType.isBlank() || "application/octet-stream".equals(detectedType)) {
                try {
                    detectedType = tika.detect(data, originalFileName);
                } catch (Exception ignored) {}
            }
            StoredFile storedFile = StoredFile.builder()
                    .filePath(normalizedPath)
                    .fileName(originalFileName != null ? originalFileName : Paths.get(normalizedPath).getFileName().toString())
                    .contentType(detectedType)
                    .fileSize((long) data.length)
                    .fileData(data)
                    // 소유자를 알 수 없는 재저장(로컬 복원, 내부 사용자 덮어쓰기)은 기존 소유자를 유지한다.
                    .manufacturerId(ownerId != null ? ownerId : storedFileRepository.findOwnerId(normalizedPath))
                    .build();
            storedFileRepository.save(storedFile);
            log.info("[FILE-PERSISTENCE] Stored in DB: {} ({} bytes)", normalizedPath, data.length);
        } catch (Exception e) {
            log.error("[FILE-PERSISTENCE-ERROR] Failed to save {} to DB: {}", relativePath, e.getMessage());
        }
    }

    /**
     * 바이트 배열 데이터를 지정된 상대 경로로 로컬/DB/S3에 저장합니다.
     *
     * @param bytes        파일 바이트 배열
     * @param relativePath 저장할 상대 경로
     * @param contentType  MIME 콘텐츠 타입
     * @param originalName 원본 파일명
     * @return 정규화된 저장 경로
     */
    public String storeFileBytes(byte[] bytes, String relativePath, String contentType, String originalName) {
        if (bytes == null || bytes.length == 0) {
            throw new RuntimeException("업로드할 파일 내용이 비어있습니다.");
        }
        if (bytes.length > MAX_FILE_SIZE) {
            throw new RuntimeException("보안 경고: 파일 크기가 허용 범위를 초과했습니다. (Max 10MB)");
        }
        try {
            String normalizedPath = normalizeRelativePath(relativePath);
            Long ownerId = currentManufacturerId();
            saveToLocal(bytes, normalizedPath);
            persist(bytes, normalizedPath, originalName != null ? originalName : Paths.get(normalizedPath).getFileName().toString(), contentType, ownerId);
            if ("s3".equalsIgnoreCase(storageType) && objectStorage != null) {
                uploadToS3(bytes, normalizedPath, contentType);
            }
            return normalizedPath;
        } catch (IOException e) {
            throw new RuntimeException("파일 저장 중 오류가 발생했습니다: " + relativePath, e);
        }
    }

    private String uploadToS3(byte[] data, String fileName, String mimeType) throws IOException {
        String contentType = mimeType;
        if (contentType == null || contentType.isEmpty() || "application/octet-stream".equals(contentType)) {
            try {
                contentType = tika.detect(data, fileName);
            } catch (Exception ignored) {}
        }
        if (contentType == null || contentType.isEmpty()) {
            contentType = "application/octet-stream";
        }

        // 비이미지 파일(PDF, 엑셀, Word, HWP 등)은 강제 다운로드(attachment) 설정
        boolean isImage = contentType.startsWith("image/") && !contentType.contains("svg");
        String disposition = isImage ? "inline"
                : "attachment; filename=\"" + fileName.replaceAll("[^a-zA-Z0-9._-]", "_") + "\"";

        objectStorage.put(fileName, data, contentType, disposition);
        return fileName;
    }

    private String saveToLocal(byte[] data, String fileName) throws IOException {
        String normalizedPath = normalizeRelativePath(fileName);
        Path targetLocation = this.fileStorageLocation.resolve(normalizedPath).normalize();
        if (!targetLocation.startsWith(this.fileStorageLocation)) {
            throw new RuntimeException("보안 위험: 지정된 업로드 경로를 벗어날 수 없습니다.");
        }
        if (targetLocation.getParent() != null && !Files.exists(targetLocation.getParent())) {
            Files.createDirectories(targetLocation.getParent());
        }

        Files.write(targetLocation, data, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        return normalizedPath;
    }

    /**
     * Base64 인코딩된 이미지 문자열을 디코딩하여 PNG 파일로 저장합니다.
     *
     * @param base64Data Base64 이미지 데이터 (Data URI 헤더 포함 가능)
     * @param prefix     파일명 접두사
     * @return 저장된 PNG 파일명
     */
    public String storeBase64Image(String base64Data, String prefix) {
        if (base64Data == null || base64Data.trim().isEmpty()) {
            throw new RuntimeException("Base64 image data is empty.");
        }
        try {
            String cleanData = base64Data;
            if (cleanData.contains(",")) {
                cleanData = cleanData.substring(cleanData.indexOf(",") + 1);
            }
            byte[] bytes = java.util.Base64.getDecoder().decode(cleanData.trim());

            String safePrefix = (prefix != null && !prefix.trim().isEmpty())
                    ? prefix.replaceAll("[\\\\/:*?\"<>|\\s]", "_").trim() : "img";
            String timeStamp = java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
            String uuidPart = UUID.randomUUID().toString().substring(0, 8);
            String fileName = String.format("%s_%s_%s.png", safePrefix, timeStamp, uuidPart);

            Long ownerId = currentManufacturerId();
            saveToLocal(bytes, fileName);
            persist(bytes, fileName, fileName, "image/png", ownerId);
            if ("s3".equalsIgnoreCase(storageType) && objectStorage != null) {
                uploadToS3(bytes, fileName, "image/png");
            }
            return fileName;
        } catch (com.example.ims.exception.BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new RuntimeException("Could not store base64 image.", ex);
        }
    }

    public StoredFileRepository getStoredFileRepository() {
        return this.storedFileRepository;
    }

    /**
     * [성능 최적화] 다중 파일 일괄 복원: DB StoredFile 1회 배치 조회 후 로컬 디스크에 사전 복원
     */
    public void batchRestoreFilesFromDb(java.util.Collection<String> paths) {
        if (storedFileRepository == null || paths == null || paths.isEmpty()) return;
        try {
            java.util.Set<String> queryKeys = new java.util.HashSet<>();
            for (String p : paths) {
                if (p == null || p.isBlank()) continue;
                String norm = normalizeRelativePath(p);
                if (!norm.isBlank()) {
                    queryKeys.add(norm);
                    if (norm.contains("%")) {
                        try {
                            queryKeys.add(URLDecoder.decode(norm, StandardCharsets.UTF_8));
                        } catch (Exception ignored) {}
                    }
                    if (norm.contains("/")) {
                        String fn = Paths.get(norm).getFileName().toString();
                        queryKeys.add(fn);
                    }
                }
            }
            if (queryKeys.isEmpty()) return;
            java.util.List<StoredFile> files = storedFileRepository.findAllById(queryKeys);
            for (StoredFile sf : files) {
                if (sf.getFileData() != null && sf.getFileData().length > 0) {
                    try {
                        saveToLocal(sf.getFileData(), sf.getFilePath());
                        String decoded = sf.getFilePath();
                        if (decoded.contains("%")) {
                            try {
                                decoded = URLDecoder.decode(decoded, StandardCharsets.UTF_8);
                                saveToLocal(sf.getFileData(), decoded);
                            } catch (Exception ignored) {}
                        }
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            log.warn("[BATCH-RESTORE-ERROR] Failed to batch restore files: {}", e.getMessage());
        }
    }

    /**
     * 로컬 디스크 캐시에서 리소스를 조회하고, 누락 시 DB(stored_files) 또는 S3에서 로컬로 자가 복원(Self-Healing) 후 반환합니다.
     *
     * @param relativePath 조회할 파일의 상대 경로
     * @return 파일 Resource 객체 (없거나 보안 검증 실패 시 null)
     */
    public Resource loadResourceOrRestore(String relativePath) {
        if (relativePath == null || relativePath.trim().isEmpty()) {
            return null;
        }
        try {
            String normalizedPath = normalizeRelativePath(relativePath);
            String decodedPath = normalizedPath;
            if (normalizedPath.contains("%")) {
                try {
                    decodedPath = URLDecoder.decode(normalizedPath, StandardCharsets.UTF_8);
                } catch (Exception ignored) {}
            }

            Path targetLocation = this.fileStorageLocation.resolve(normalizedPath).normalize();
            Path decodedLocation = this.fileStorageLocation.resolve(decodedPath).normalize();
            if (!targetLocation.startsWith(this.fileStorageLocation) || !decodedLocation.startsWith(this.fileStorageLocation)) {
                log.warn("[SECURITY] Path traversal attempt detected: {}", relativePath);
                return null;
            }

            // 1. Check local disk cache (fast path, 0 DB queries) - Check decoded path first, then raw path
            if (Files.exists(decodedLocation) && Files.isReadable(decodedLocation)) {
                try {
                    return new UrlResource(decodedLocation.toUri());
                } catch (MalformedURLException e) {
                    log.error("Malformed URL for existing file: {}", decodedLocation, e);
                }
            }
            if (Files.exists(targetLocation) && Files.isReadable(targetLocation)) {
                try {
                    return new UrlResource(targetLocation.toUri());
                } catch (MalformedURLException e) {
                    log.error("Malformed URL for existing file: {}", targetLocation, e);
                }
            }

            // 2. Cache miss: check DB and self-heal
            if (storedFileRepository != null) {
                try {
                    Optional<StoredFile> storedOpt = storedFileRepository.findById(decodedPath);
                    if (storedOpt.isEmpty()) {
                        storedOpt = storedFileRepository.findById(normalizedPath);
                    }
                    if (storedOpt.isEmpty() && decodedPath.contains("/")) {
                        String fileNameOnly = Paths.get(decodedPath).getFileName().toString();
                        storedOpt = storedFileRepository.findById(fileNameOnly);
                    }
                    if (storedOpt.isEmpty() && normalizedPath.contains("/")) {
                        String fileNameOnly = Paths.get(normalizedPath).getFileName().toString();
                        storedOpt = storedFileRepository.findById(fileNameOnly);
                    }

                    if (storedOpt.isPresent()) {
                        StoredFile stored = storedOpt.get();
                        byte[] data = stored.getFileData();
                        if (data != null && data.length > 0) {
                            if (decodedLocation.getParent() != null && !Files.exists(decodedLocation.getParent())) {
                                Files.createDirectories(decodedLocation.getParent());
                            }
                            Files.write(decodedLocation, data, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                            if (!targetLocation.equals(decodedLocation)) {
                                try {
                                    Files.write(targetLocation, data, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                                } catch (Exception ignored) {}
                            }
                            log.info("[SELF-HEALING] Restored file from DB to local disk: {} ({} bytes)", decodedPath, data.length);
                            return new UrlResource(decodedLocation.toUri());
                        }
                    }
                } catch (Exception e) {
                    log.error("[SELF-HEALING-ERROR] Failed to restore file from DB: {}", normalizedPath, e);
                }
            }

            // 3. Fallback: S3 check (if configured)
            if ("s3".equalsIgnoreCase(storageType) && objectStorage != null) {
                try {
                    String fileName = Paths.get(decodedPath).getFileName().toString();
                    if (!objectStorage.exists(fileName)) {
                        fileName = Paths.get(normalizedPath).getFileName().toString();
                    }
                    if (objectStorage.exists(fileName)) {
                        try (var is = objectStorage.open(fileName)) {
                            if (decodedLocation.getParent() != null && !Files.exists(decodedLocation.getParent())) {
                                Files.createDirectories(decodedLocation.getParent());
                            }
                            Files.copy(is, decodedLocation, StandardCopyOption.REPLACE_EXISTING);
                            log.info("[SELF-HEALING] Restored file from S3 to local disk: {}", decodedPath);
                            return new UrlResource(decodedLocation.toUri());
                        }
                    }
                } catch (Exception e) {
                    log.error("[SELF-HEALING-ERROR] Failed to restore file from S3: {}", normalizedPath, e);
                }
            }
        } catch (Exception e) {
            log.warn("[FILE-LOAD-ERROR] Error loading resource {}: {}", relativePath, e.getMessage());
        }

        return null;
    }

    /**
     * S3, 로컬 디스크 및 DB에서 지정된 파일을 삭제합니다.
     *
     * @param fileName 삭제할 파일명 또는 상대 경로
     * @return 하나 이상의 저장소에서 삭제 성공 여부
     */
    public boolean deleteFile(String fileName) {
        if (fileName == null || fileName.isEmpty()) return false;

        try {
            String normalizedPath = normalizeRelativePath(fileName);
            boolean deleted = false;
            if ("s3".equalsIgnoreCase(storageType) && objectStorage != null) {
                try {
                    objectStorage.delete(normalizedPath);
                    deleted = true;
                } catch (Exception e) {
                    log.warn("S3 delete failed for {}: {}", normalizedPath, e.getMessage());
                }
            }

            Path targetLocation = this.fileStorageLocation.resolve(normalizedPath).normalize();
            if (targetLocation.startsWith(this.fileStorageLocation)) {
                deleted = Files.deleteIfExists(targetLocation) || deleted;
            }

            if (storedFileRepository != null) {
                try {
                    storedFileRepository.deleteById(normalizedPath);
                    deleted = true;
                } catch (Exception e) {
                    log.warn("DB delete failed for {}: {}", normalizedPath, e.getMessage());
                }
            }
            return deleted;
        } catch (Exception e) {
            log.error("[FILE] Failed to delete file {}: {}", fileName, e.getMessage());
            return false;
        }
    }

    @org.springframework.beans.factory.annotation.Value("${app.storage.db-limit-mb:500}")
    private double dbLimitMb = 500.0;

    @org.springframework.beans.factory.annotation.Value("${app.storage.warn-threshold-percent:70}")
    private double warnThresholdPercent = 70.0;

    @org.springframework.beans.factory.annotation.Value("${app.storage.critical-threshold-percent:85}")
    private double criticalThresholdPercent = 85.0;

    /**
     * DB(stored_files)에 백업된 파일 수, 총 용량(MB), 한도 대비 사용률 및 상태(OK/WARNING/CRITICAL)를 조회합니다.
     *
     * @return 스토리지 사용량 통계 맵
     */
    public java.util.Map<String, Object> getStorageStats() {
        java.util.Map<String, Object> stats = new java.util.HashMap<>();
        if (storedFileRepository != null) {
            long count = storedFileRepository.count();
            Long totalBytesObj = storedFileRepository.getTotalStorageSize();
            long totalBytes = totalBytesObj != null ? totalBytesObj : 0L;
            double usedMb = Math.round((totalBytes / (1024.0 * 1024.0)) * 100.0) / 100.0;
            double limitMb = dbLimitMb > 0 ? dbLimitMb : 500.0;
            double usagePercent = Math.round((usedMb / limitMb) * 1000.0) / 10.0;
            String status = "OK";
            if (usagePercent >= criticalThresholdPercent) {
                status = "CRITICAL";
                log.error("[STORAGE-CRITICAL] stored_files DB usage {}% ({} MB / {} MB) exceeded {}% threshold!",
                        usagePercent, String.format("%.2f", usedMb), String.format("%.0f", limitMb), criticalThresholdPercent);
            } else if (usagePercent >= warnThresholdPercent) {
                status = "WARNING";
                log.warn("[STORAGE-WARNING] stored_files DB usage {}% ({} MB / {} MB) exceeded {}% threshold.",
                        usagePercent, String.format("%.2f", usedMb), String.format("%.0f", limitMb), warnThresholdPercent);
            }
            stats.put("totalFiles", count);
            stats.put("totalSizeBytes", totalBytes);
            stats.put("totalSizeMB", String.format("%.2f MB", usedMb));
            stats.put("usedMb", usedMb);
            stats.put("limitMb", limitMb);
            stats.put("usagePercent", usagePercent);
            stats.put("status", status);
            stats.put("formattedUsage", String.format("%.2f MB / %.0f MB", usedMb, limitMb));
        }
        return stats;
    }

    /**
     * [영구 보존 초기 동기화] 로컬 디스크에 이미 존재하는 파일들을 비동기 백그라운드로 DB에 영구 백업합니다.
     * 부팅 경합 방지를 위해 3초 지연 후 1회 벌크 조회 Set을 활용해 O(1)로 고속 동기화합니다.
     */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void syncExistingLocalFilesToDatabase() {
        if (storedFileRepository == null) return;
        new Thread(() -> {
            try {
                Thread.sleep(3000); // 서버 초기 기동 트랜잭션 경합 방지
                log.info("[FILE-SYNC] Starting scan of local upload directory for DB backup sync...");
                java.util.Set<String> existingPaths = new java.util.HashSet<>(storedFileRepository.findAllFilePaths());
                
                try (java.util.stream.Stream<Path> stream = Files.walk(this.fileStorageLocation)) {
                    stream.filter(Files::isRegularFile)
                            .filter(p -> !p.toString().contains("isolated"))
                            .forEach(path -> {
                                try {
                                    Path relPath = this.fileStorageLocation.relativize(path);
                                    String relativePathStr = relPath.toString().replace('\\', '/');
                                    String normalizedPath = normalizeRelativePath(relativePathStr);
                                    if (!existingPaths.contains(normalizedPath)) {
                                        byte[] bytes = Files.readAllBytes(path);
                                        saveToDatabase(bytes, normalizedPath, path.getFileName().toString(), null, null);
                                        existingPaths.add(normalizedPath);
                                    }
                                } catch (Exception e) {
                                    log.debug("[FILE-SYNC-SKIP] Skipped file {}: {}", path.getFileName(), e.getMessage());
                                }
                            });
                }
                log.info("[FILE-SYNC] Completed local upload directory sync to DB. Current status: {}", getStorageStats());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                log.warn("[FILE-SYNC-ERROR] Could not complete sync: {}", e.getMessage());
            }
        }, "FileStorageSyncThread").start();
    }
}
