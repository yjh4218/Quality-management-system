package com.example.ims.controller;

import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.ManufacturerScope;
import com.example.ims.service.RecipientGuard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 수신자 입력 화면에서 주소의 분류를 표시하기 위한 조회. 사내 계정만 쓴다. */
@Tag(name = "메일 수신자 확인")
@RestController
@RequestMapping("/api/mail-recipients")
@RequiredArgsConstructor
public class MailRecipientController {

    private final RecipientGuard recipientGuard;
    private final UserRepository userRepository;

    public record ClassifyRequest(List<String> manufacturers, List<String> emails) {}

    @Operation(summary = "메일 수신자 분류 조회 (classify)", description = "POST /api/mail-recipients/classify - 권한: isAuthenticated(), 제조사 계정 403")
    @PostMapping("/classify")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, RecipientGuard.Kind>> classify(@RequestBody ClassifyRequest body, Authentication auth) {
        boolean manufacturer = userRepository.findByUsername(auth.getName()).map(ManufacturerScope::isManufacturer).orElse(true);
        if (manufacturer) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        List<String> emails = body.emails() == null ? List.of() : body.emails();
        if (emails.size() > 300) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(recipientGuard.classify(
                body.manufacturers() == null ? List.of() : body.manufacturers(), emails));
    }
}
