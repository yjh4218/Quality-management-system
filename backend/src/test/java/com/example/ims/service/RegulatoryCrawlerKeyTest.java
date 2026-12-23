package com.example.ims.service;

import com.example.ims.repository.IngredientRegulationHistoryRepository;
import com.example.ims.repository.RegulatoryIngredientRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

@ExtendWith(OutputCaptureExtension.class)
class RegulatoryCrawlerKeyTest {

    private RegulatoryCrawlerService crawler(String key, String url) {
        RegulatoryCrawlerService service = new RegulatoryCrawlerService(mock(RegulatoryIngredientRepository.class),
                mock(IngredientRegulationHistoryRepository.class), mock(BugReportService.class));
        ReflectionTestUtils.setField(service, "serviceKey", key);
        ReflectionTestUtils.setField(service, "reglApiUrl", url);
        ReflectionTestUtils.setField(service, "ingdApiUrl", url);
        return service;
    }

    @Test
    void missingKeyIsReportedAndNoApiIsCalled(CapturedOutput output) throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
        try {
            crawler("", "http://127.0.0.1:" + server.getAddress().getPort() + "/api").syncByCountries(List.of("KR"));
        } finally {
            server.stop(0);
        }

        assertThat(calls).hasValue(0);
        assertThat(output).contains("KOREA_DATA_SERVICE_KEY");
    }

    @Test
    void failedCallDoesNotLogTheKey(CapturedOutput output) {
        // 닫힌 포트: 예외 메시지에 요청 URL 전체가 담긴다.
        RegulatoryCrawlerService service = crawler("unit-test-secret-key", "http://127.0.0.1:1/api");

        String message = "";
        try {
            ReflectionTestUtils.invokeMethod(service, "callApiWithRetry",
                    "http://127.0.0.1:1/api?serviceKey=unit-test-secret-key&type=json", 2);
        } catch (RuntimeException e) {
            java.io.StringWriter trace = new java.io.StringWriter();
            e.printStackTrace(new java.io.PrintWriter(trace));
            message = trace.toString();
        }

        assertThat(output.getAll() + message).contains("API call failed after 2 attempts").doesNotContain("unit-test-secret-key");
    }

    @Test
    void httpsFailureIsNotRetriedOverPlainHttp(CapturedOutput output) throws Exception {
        AtomicInteger plainRequests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            plainRequests.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            String url = "https://127.0.0.1:" + server.getAddress().getPort() + "/api?serviceKey=unit-test-secret-key";
            assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(crawler("unit-test-secret-key", url),
                    "callApiWithRetry", url, 2)).hasMessageContaining("API call failed after 2 attempts");
        } finally {
            server.stop(0);
        }

        assertThat(plainRequests).hasValue(0);
        assertThat(output).contains("API call attempt 2/2 failed").doesNotContain("unit-test-secret-key");
    }
}
