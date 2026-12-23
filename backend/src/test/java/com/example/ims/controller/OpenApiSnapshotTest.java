package com.example.ims.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API 구조(/v3/api-docs)가 저장한 스냅샷과 다르면 실패한다.
 * 의도한 변경일 때 갱신: {@code ./mvnw test -Dtest=OpenApiSnapshotTest -Dopenapi.snapshot.update=true}
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
class OpenApiSnapshotTest {

    private static final Path SNAPSHOT = Path.of("src/test/resources/openapi/api-docs.json");
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("API 구조가 스냅샷과 같다")
    void apiStructureMatchesSnapshot() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        ObjectNode docs = (ObjectNode) objectMapper.readTree(body);
        docs.remove("servers"); // 접속 주소는 환경마다 다르다
        String actual = objectMapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(normalize("", docs)).replace("\r\n", "\n") + "\n";

        if (Boolean.getBoolean("openapi.snapshot.update")) {
            Files.createDirectories(SNAPSHOT.getParent());
            Files.writeString(SNAPSHOT, actual, StandardCharsets.UTF_8);
        }
        assertThat(SNAPSHOT).as("스냅샷 파일").exists();
        String expected = Files.readString(SNAPSHOT, StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertThat(actual.split("\n"))
                .as("API 구조가 바뀌었습니다. 의도한 변경이면 -Dopenapi.snapshot.update=true 로 갱신하세요")
                .containsExactly(expected.split("\n"));
    }

    /** 키를 정렬하고, 스캔 순서에 따라 달라질 수 있는 배열 순서와 operationId 번호를 정리한다. */
    private static JsonNode normalize(String name, JsonNode node) {
        if (node.isObject()) {
            ObjectNode sorted = JSON.objectNode();
            TreeSet<String> keys = new TreeSet<>();
            node.fieldNames().forEachRemaining(keys::add);
            keys.forEach(k -> sorted.set(k, normalize(k, node.get(k))));
            return sorted;
        }
        if (node.isArray()) {
            List<JsonNode> items = new ArrayList<>();
            node.forEach(item -> items.add(normalize("", item)));
            if (name.equals("tags") || name.equals("required") || name.equals("parameters")) {
                items.sort(Comparator.comparing(JsonNode::toString));
            }
            ArrayNode array = JSON.arrayNode();
            array.addAll(items);
            return array;
        }
        if (name.equals("operationId")) {
            return JSON.textNode(node.asText().replaceFirst("_\\d+$", ""));
        }
        return node;
    }
}
