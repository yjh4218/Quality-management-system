package com.example.ims.storage;

import com.example.ims.service.FileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 내용 기반 형식 판별(Tika) 버전이 바뀌어도 업로드 허용·차단 결과가 같은지 확인한다.
 * OOXML(xlsx/docx)은 현재 "xml" 문자열 차단 규칙에 걸리는 기존 결함이 있어 여기서 다루지 않는다.
 */
class UploadDetectionTest {

    @TempDir
    Path uploadDir;

    private String upload(String name, byte[] data) {
        return new FileStorageService(uploadDir.toString(), null, null)
                .storeFile(new MockMultipartFile("file", name, null, data));
    }

    @Test
    void acceptsAllowedDocumentsAndImages() throws Exception {
        byte[] ole2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1, 0, 0, 0, 0};
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};
        byte[] jpg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0};
        byte[] webp = "RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1);

        assertThatCode(() -> {
            upload("a.xls", ole2);
            upload("a.doc", ole2);
            upload("a.hwp", ole2);
            upload("a.pdf", "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII));
            upload("a.png", png);
            upload("a.jpg", jpg);
            upload("a.gif", "GIF89a......".getBytes(StandardCharsets.US_ASCII));
            upload("a.webp", webp);
        }).doesNotThrowAnyException();
    }

    @Test
    void rejectsDisguisedScriptsAndMarkup() {
        for (String content : new String[]{
                "<!DOCTYPE html><html><script>alert(1)</script></html>",
                "<?xml version=\"1.0\"?><svg xmlns=\"http://www.w3.org/2000/svg\"/>",
                "#!/bin/sh\nrm -rf /\n"}) {
            assertThatThrownBy(() -> upload("a.pdf", content.getBytes(StandardCharsets.UTF_8)))
                    .as(content).isInstanceOf(RuntimeException.class);
        }
    }
}
