package com.example.ims.storage;

import com.example.ims.config.StorageConfig;
import com.example.ims.service.FileStorageService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;

/** AWS 없이 로컬 HTTP 서버를 S3 호환 엔드포인트로 사용해 요청 형식과 저장 동작을 확인한다. */
class S3ObjectStorageTest {

    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();
    private final Map<String, String> dispositions = new ConcurrentHashMap<>();
    private final Map<String, String> types = new ConcurrentHashMap<>();
    private final List<String> requests = new ArrayList<>();
    private final List<String> authorizations = new ArrayList<>();
    private HttpServer server;
    private ObjectStorage storage;

    @TempDir
    Path uploadDir;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            requests.add(method + " " + path);
            authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = exchange.getRequestBody().readAllBytes();
            if (method.equals("PUT")) {
                objects.put(path, body);
                types.put(path, exchange.getRequestHeaders().getFirst("Content-Type"));
                String disposition = exchange.getRequestHeaders().getFirst("Content-Disposition");
                if (disposition != null) dispositions.put(path, disposition);
                exchange.sendResponseHeaders(200, -1);
            } else if (method.equals("DELETE")) {
                objects.remove(path);
                exchange.sendResponseHeaders(204, -1);
            } else if (!objects.containsKey(path)) {
                exchange.sendResponseHeaders(404, -1);
            } else if (method.equals("HEAD")) {
                exchange.sendResponseHeaders(200, -1);
            } else {
                exchange.sendResponseHeaders(200, objects.get(path).length);
                exchange.getResponseBody().write(objects.get(path));
            }
            exchange.close();
        });
        server.start();

        StorageConfig config = new StorageConfig();
        ReflectionTestUtils.setField(config, "storageType", "s3");
        ReflectionTestUtils.setField(config, "endpoint", "http://127.0.0.1:" + server.getAddress().getPort());
        ReflectionTestUtils.setField(config, "region", "ap-northeast-2");
        ReflectionTestUtils.setField(config, "bucket", "qms-bucket");
        ReflectionTestUtils.setField(config, "accessKey", "test-access");
        ReflectionTestUtils.setField(config, "secretKey", "test-secret");
        storage = config.objectStorage();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void localModeHasNoRemoteStorage() {
        StorageConfig config = new StorageConfig();
        ReflectionTestUtils.setField(config, "storageType", "local");

        assertThat(config.objectStorage()).isNull();
    }

    @Test
    void putGetExistsDeleteUsePathStyleKeys() throws Exception {
        byte[] data = "payload".getBytes(StandardCharsets.UTF_8);

        storage.put("coa/report 1.pdf", data, "application/pdf", "attachment; filename=\"report_1.pdf\"");

        String path = "/qms-bucket/coa/report 1.pdf";
        assertThat(objects.get(path)).isEqualTo(data); // 청크 서명·체크섬 트레일러 없이 원본 그대로
        assertThat(types.get(path)).isEqualTo("application/pdf");
        assertThat(dispositions.get(path)).isEqualTo("attachment; filename=\"report_1.pdf\"");
        assertThat(storage.exists("coa/report 1.pdf")).isTrue();
        assertThat(storage.exists("missing.pdf")).isFalse();
        try (InputStream in = storage.open("coa/report 1.pdf")) {
            assertThat(in.readAllBytes()).isEqualTo(data);
        }
        storage.delete("coa/report 1.pdf");
        assertThat(objects).isEmpty();
    }

    @Test
    void blankKeysUseDefaultCredentialChain() throws Exception {
        System.setProperty("aws.accessKeyId", "role-access");
        System.setProperty("aws.secretAccessKey", "role-secret");
        try {
            StorageConfig config = new StorageConfig();
            ReflectionTestUtils.setField(config, "storageType", "s3");
            ReflectionTestUtils.setField(config, "endpoint", "http://127.0.0.1:" + server.getAddress().getPort());
            ReflectionTestUtils.setField(config, "region", "ap-northeast-2");
            ReflectionTestUtils.setField(config, "bucket", "qms-bucket");
            ReflectionTestUtils.setField(config, "accessKey", "");
            ReflectionTestUtils.setField(config, "secretKey", "");

            config.objectStorage().delete("x.pdf");

            assertThat(authorizations).last().asString().contains("Credential=role-access/");
        } finally {
            System.clearProperty("aws.accessKeyId");
            System.clearProperty("aws.secretAccessKey");
        }
    }

    @Test
    void fileServiceUploadsRestoresAndDeletesThroughStorage() throws Exception {
        FileStorageService service = new FileStorageService(uploadDir.toString(), storage, null);
        ReflectionTestUtils.setField(service, "storageType", "s3");
        byte[] data = "%PDF-1.4 test".getBytes(StandardCharsets.UTF_8);

        service.storeFileBytes(data, "claim.pdf", "application/pdf", "claim.pdf");
        assertThat(dispositions.get("/qms-bucket/claim.pdf")).isEqualTo("attachment; filename=\"claim.pdf\"");

        Files.delete(uploadDir.resolve("claim.pdf"));
        try (InputStream in = service.loadResourceOrRestore("claim.pdf").getInputStream()) {
            assertThat(in.readAllBytes()).isEqualTo(data);
        }

        assertThat(service.deleteFile("claim.pdf")).isTrue();
        assertThat(objects).isEmpty();
    }
}
