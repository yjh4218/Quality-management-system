package com.example.ims.controller;

import com.example.ims.entity.ChannelNoteCategory;
import com.example.ims.entity.ChannelSpecialNote;
import com.example.ims.entity.SalesChannel;
import com.example.ims.repository.ChannelNoteCategoryRepository;
import com.example.ims.repository.ChannelSpecialNoteRepository;
import com.example.ims.repository.SalesChannelRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 유통채널 포장 특이사항 카테고리와 채널별 필수 부착 스티커 이미지를 관리합니다.
 * [주요 역할] 채널 특이사항 항목 CRUD, 채널별 스티커 파일 업로드 및 특이사항 매핑
 * [접근 권한/격리 정책] 인증 사용자 조회 및 @perm.can('channelNoteConfig'/'salesChannels', 'EDIT') 통제
 * [연관 서비스/화면] ChannelNoteCategoryRepository, ChannelSpecialNoteRepository, SalesChannelRepository / ChannelNoteCategoryConfigPage.jsx, SalesChannelManagement.jsx
 */
@Tag(name = "02-유통채널 특이사항·스티커", description = "유통채널별 포장 특이사항 항목 설정 및 채널 스티커 이미지 관리 API")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class ChannelNoteConfigController {

    private final ChannelNoteCategoryRepository categoryRepository;
    private final ChannelSpecialNoteRepository noteRepository;
    private final SalesChannelRepository channelRepository;
    private final com.example.ims.service.FileStorageService fileStorageService;

    private static final String UPLOAD_DIR = "uploads/channel_stickers/";

    /**
     * 카테고리 항목 목록 조회 (활성만 or 전체)
     */
    @Operation(summary = "유통채널 특이사항·스티커 목록/상세 조회 (getCategories)", description = "유통채널 특이사항·스티커 GET 엔드포인트(/channel-note-categories) - 권한: isAuthenticated()")
    @GetMapping("/channel-note-categories")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getCategories(@RequestParam(required = false, defaultValue = "false") boolean all) {
        if (all) {
            return ResponseEntity.ok(categoryRepository.findAllByOrderByDisplayOrderAsc());
        }
        return ResponseEntity.ok(categoryRepository.findByIsActiveTrueOrderByDisplayOrderAsc());
    }

    /**
     * 카테고리 항목 생성 (관리자/품질팀)
     */
    @Operation(summary = "유통채널 특이사항·스티커 신규 등록/제출 (createCategory)", description = "유통채널 특이사항·스티커 POST 엔드포인트(/channel-note-categories) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping("/channel-note-categories")
    @PreAuthorize("@perm.can('channelNoteConfig', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> createCategory(@RequestBody ChannelNoteCategory category) {
        if (category.getCategoryKey() == null || category.getCategoryKey().trim().isEmpty()) {
            return ResponseEntity.badRequest().body("{\"message\": \"카테고리 Key는 필수입니다.\"}");
        }
        if (category.getCategoryLabel() == null || category.getCategoryLabel().trim().isEmpty()) {
            return ResponseEntity.badRequest().body("{\"message\": \"카테고리 라벨은 필수입니다.\"}");
        }

        if (categoryRepository.findByCategoryKey(category.getCategoryKey().trim()).isPresent()) {
            return ResponseEntity.badRequest().body("{\"message\": \"이미 존재하는 카테고리 Key입니다.\"}");
        }

        if (category.getDisplayOrder() == null) {
            category.setDisplayOrder(categoryRepository.findAll().size() + 1);
        }
        category.setIsActive(true);
        category.setId(null);

        ChannelNoteCategory saved = categoryRepository.save(category);
        return ResponseEntity.ok(saved);
    }

    /**
     * 카테고리 항목 수정 및 순서/비활성화 변경 (관리자/품질팀)
     */
    @Operation(summary = "유통채널 특이사항·스티커 수정/상태 전이 (updateCategory)", description = "유통채널 특이사항·스티커 PUT 엔드포인트(/channel-note-categories/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PutMapping("/channel-note-categories/{id}")
    @PreAuthorize("@perm.can('channelNoteConfig', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> updateCategory(@PathVariable Long id, @RequestBody ChannelNoteCategory updated) {
        ChannelNoteCategory category = categoryRepository.findById(id).orElse(null);
        if (category == null) {
            return ResponseEntity.notFound().build();
        }

        if (updated.getCategoryLabel() != null) category.setCategoryLabel(updated.getCategoryLabel().trim());
        if (updated.getDisplayOrder() != null) category.setDisplayOrder(updated.getDisplayOrder());
        if (updated.getIsActive() != null) category.setIsActive(updated.getIsActive());

        ChannelNoteCategory saved = categoryRepository.save(category);
        return ResponseEntity.ok(saved);
    }

    /**
     * 채널 스티커 이미지/PDF 파일 업로드 API
     */
    @Operation(summary = "유통채널 특이사항·스티커 파일 업로드/서빙 (uploadStickerFile)", description = "유통채널 특이사항·스티커 POST 엔드포인트(/sales-channels/upload-sticker-file) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping("/sales-channels/upload-sticker-file")
    @PreAuthorize("@perm.can('channelNoteConfig', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> uploadStickerFile(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body("{\"message\": \"업로드할 파일이 없습니다.\"}");
        }

        try {
            String originalName = file.getOriginalFilename();
            String ext = "";
            if (originalName != null && originalName.contains(".")) {
                ext = originalName.substring(originalName.lastIndexOf(".")).toLowerCase();
            }

            if (!List.of(".jpg", ".jpeg", ".png", ".webp", ".pdf").contains(ext)) {
                return ResponseEntity.badRequest().body("{\"message\": \"허용되지 않은 파일 형식입니다. (jpg, jpeg, png, webp, pdf만 허용)\"}");
            }

            String savedName = UUID.randomUUID().toString() + ext;
            String relativePath = "channel_stickers/" + savedName;
            fileStorageService.storeFileBytes(file.getBytes(), relativePath, file.getContentType(), originalName);

            String fileUrl = "/uploads/" + relativePath;
            String fileType = ext.contains("pdf") ? "PDF" : "IMAGE";

            return ResponseEntity.ok(Map.of(
                    "fileUrl", fileUrl,
                    "fileType", fileType,
                    "fileName", originalName != null ? originalName : savedName
            ));
        } catch (Exception e) {
            log.error("스티커 파일 업로드 실패:", e);
            return ResponseEntity.internalServerError().body("{\"message\": \"파일 업로드 실패: " + e.getMessage() + "\"}");
        }
    }

    /** 특이사항 조회 화면용. 제조사도 쓰므로 번호와 이름만 준다. */
    @Operation(summary = "특이사항 조회용 채널 이름 목록", description = "사용 중인 채널의 id, name - 권한: isAuthenticated()")
    @GetMapping("/sales-channels/names")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<Map<String, Object>>> getChannelNames() {
        return ResponseEntity.ok(channelRepository.findByActiveTrue().stream()
                .filter(c -> !Boolean.TRUE.equals(c.getIsDeleted()))
                .map(c -> Map.<String, Object>of("id", c.getId(), "name", c.getName()))
                .collect(Collectors.toList()));
    }

    /**
     * 특정 유통 채널의 항목별 특이사항 목록 조회
     */
    @Operation(summary = "유통채널 특이사항·스티커 목록/상세 조회 (getChannelSpecialNotes)", description = "유통채널 특이사항·스티커 GET 엔드포인트(/sales-channels/{channelId}/special-notes) - 권한: isAuthenticated()")
    @GetMapping("/sales-channels/{channelId}/special-notes")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getChannelSpecialNotes(@PathVariable Long channelId) {
        SalesChannel channel = channelRepository.findById(channelId).orElse(null);
        if (channel == null) {
            return ResponseEntity.notFound().build();
        }

        List<ChannelNoteCategory> activeCategories = categoryRepository.findByIsActiveTrueOrderByDisplayOrderAsc();
        List<ChannelSpecialNote> existingNotes = noteRepository.findByChannelId(channelId);

        Map<Long, ChannelSpecialNote> noteMap = existingNotes.stream()
                .collect(Collectors.toMap(n -> n.getCategory().getId(), n -> n));

        List<Map<String, Object>> result = activeCategories.stream().map(cat -> {
            Map<String, Object> item = new HashMap<>();
            item.put("categoryId", cat.getId());
            item.put("categoryKey", cat.getCategoryKey());
            item.put("categoryLabel", cat.getCategoryLabel());
            item.put("displayOrder", cat.getDisplayOrder());

            ChannelSpecialNote note = noteMap.get(cat.getId());
            if (note != null) {
                item.put("noteContent", note.getNoteContent() != null ? note.getNoteContent() : "");
                item.put("fileUrl", note.getFileUrl());
                item.put("fileType", note.getFileType());
                item.put("expiryOption", note.getExpiryOption());
                item.put("customExpiryFormat", note.getCustomExpiryFormat());
            } else {
                item.put("noteContent", "");
                item.put("fileUrl", null);
                item.put("fileType", null);
                item.put("expiryOption", null);
                item.put("customExpiryFormat", null);
            }

            return item;
        }).collect(Collectors.toList());

        return ResponseEntity.ok(Map.of(
                "channelId", channelId,
                "legacySpecialNotes", channel.getSpecialNotes() != null ? channel.getSpecialNotes() : "",
                "notes", result
        ));
    }

    /**
     * 특정 유통 채널의 항목별 특이사항 저장
     */
    @Operation(summary = "유통채널 특이사항·스티커 신규 등록/제출 (saveChannelSpecialNotes)", description = "유통채널 특이사항·스티커 POST 엔드포인트(/sales-channels/{channelId}/special-notes) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM')")
    @PostMapping("/sales-channels/{channelId}/special-notes")
    @PreAuthorize("@perm.can('channelNoteConfig', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> saveChannelSpecialNotes(
            @PathVariable Long channelId,
            @RequestBody List<NoteSavePayload> payloads,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails
    ) {
        SalesChannel channel = channelRepository.findById(channelId).orElse(null);
        if (channel == null) {
            return ResponseEntity.notFound().build();
        }

        String username = userDetails != null ? userDetails.getUsername() : "SYSTEM";

        for (NoteSavePayload payload : payloads) {
            if (payload.getCategoryId() == null) continue;
            ChannelNoteCategory category = categoryRepository.findById(payload.getCategoryId()).orElse(null);
            if (category == null) continue;

            Optional<ChannelSpecialNote> existingOpt = noteRepository.findByChannelIdAndCategoryId(channelId, payload.getCategoryId());
            if (existingOpt.isPresent()) {
                ChannelSpecialNote note = existingOpt.get();
                note.setNoteContent(payload.getNoteContent() != null ? payload.getNoteContent().trim() : "");
                note.setFileUrl(payload.getFileUrl());
                note.setFileType(payload.getFileType());
                note.setExpiryOption(payload.getExpiryOption());
                note.setCustomExpiryFormat(payload.getCustomExpiryFormat());
                note.setUpdatedBy(username);
                noteRepository.save(note);
            } else {
                ChannelSpecialNote note = ChannelSpecialNote.builder()
                        .channel(channel)
                        .category(category)
                        .noteContent(payload.getNoteContent() != null ? payload.getNoteContent().trim() : "")
                        .fileUrl(payload.getFileUrl())
                        .fileType(payload.getFileType())
                        .expiryOption(payload.getExpiryOption())
                        .customExpiryFormat(payload.getCustomExpiryFormat())
                        .updatedBy(username)
                        .build();
                noteRepository.save(note);
            }
        }

        return ResponseEntity.ok().body("{\"message\": \"채널 포장 특이사항이 성공적으로 저장되었습니다.\"}");
    }

    @Data
    public static class NoteSavePayload {
        private Long categoryId;
        private String noteContent;
        private String fileUrl;
        private String fileType;
        private String expiryOption;
        private String customExpiryFormat;
    }
}
