package com.example.ims;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 보완계획 3-4: 점검 때 손으로 재현한 CRUD·권한·타사 접근·업로드 방어를 회귀 테스트로 고정한다.
 * (읽기 IDOR·파일 다운로드·CSRF는 SecurityIdorIntegrationTest, P1*SecurityRegressionTest가 이미 본다.)
 */
@SpringBootTest(properties = "cors.allowed-origins=https://trusted.example.com")
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class ApiRegressionTest {

    private static final String ORIGIN = "https://trusted.example.com";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R',
            0, 0, 0, 1, 0, 0, 0, 1, 8, 2, 0, 0, 0};

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EntityManager entityManager;
    @Autowired private UserRepository userRepository;
    @Autowired private ManufacturerRepository manufacturerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ClaimRepository claimRepository;
    @Autowired private BrandRepository brandRepository;
    @Autowired private StoredFileRepository storedFileRepository;

    private Product otherProduct;
    private Claim otherClaim;

    private final RequestPostProcessor admin = user("api_admin").roles("ADMIN");
    private final RequestPostProcessor vendor = user("api_vendor").roles("MANUFACTURER");
    // 업로드 한도(IP별 분당 10회)를 서버를 공유하는 다른 테스트와 나눠 쓰지 않도록 주소를 따로 쓴다.
    private final RequestPostProcessor uploadIp = request -> {
        request.setRemoteAddr("10.0.0.30");
        return request;
    };

    @BeforeEach
    void setUp() {
        Manufacturer own = manufacturerRepository.save(Manufacturer.builder().name("회귀제조A").category("화장품").build());
        Manufacturer other = manufacturerRepository.save(Manufacturer.builder().name("회귀제조B").category("화장품").build());
        userRepository.save(User.builder().username("api_vendor").password("encoded").name("제조사A")
                .companyName(own.getName()).manufacturer(own).role("ROLE_MANUFACTURER").enabled(true).build());
        userRepository.save(User.builder().username("api_admin").password("encoded").name("관리자")
                .companyName("더파운더즈").role("ROLE_ADMIN").enabled(true).build());
        otherProduct = productRepository.save(Product.builder().itemCode("REG-B-001").productName("타사 제품")
                .manufacturerInfo(other).manufacturer(other.getName()).isMaster(true).active(true).build());
        otherClaim = claimRepository.save(Claim.builder().claimNumber("CLM-REG-B-001").country("KR").itemCode("REG-B-001")
                .productName("타사 제품").manufacturer(other.getName()).receiptDate(LocalDate.now())
                .complaintCategory("QUALITY_DEFECT").build());
    }

    private MockHttpServletRequestBuilder send(MockHttpServletRequestBuilder request, RequestPostProcessor who, Object body)
            throws Exception {
        request.with(who).with(csrf()).header("Origin", ORIGIN);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return request;
    }

    // ---- 업로드 방어 ----

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "icon.svg      | image/svg+xml            | <svg xmlns='http://www.w3.org/2000/svg'><script>1</script></svg>",
            "page.html     | text/html                | <!DOCTYPE html><script>alert(1)</script>",
            "tool.exe      | application/octet-stream | MZ-binary",
            "x.png.html    | image/png                | <html></html>",
            "fake.png      | image/png                | <!DOCTYPE html><html><body>x</body></html>",
            "../../up.png  | image/png                | <svg></svg>",
    })
    @DisplayName("위험한 업로드는 거부되고 저장되지 않는다")
    void dangerousUploadIsRejected(String name, String type, String content) throws Exception {
        assertRejected(new MockMultipartFile("file", name, type, content.getBytes()));
    }

    @Test
    @DisplayName("10MB를 넘는 업로드는 거부된다")
    void oversizedUploadIsRejected() throws Exception {
        byte[] big = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        assertRejected(new MockMultipartFile("file", "big.png", "image/png", big));
    }

    @Test
    @DisplayName("정상 PNG 업로드는 통과한다 (거부 시험이 모두 거부로 통과하는 것을 막는 대조군)")
    void validPngIsAccepted() throws Exception {
        mockMvc.perform(multipart("/api/quality/inbound/upload-coa").file(new MockMultipartFile("file", "ok.png", "image/png", PNG))
                        .with(admin).with(uploadIp).with(csrf()).header("Origin", ORIGIN))
                .andExpect(status().isOk());
    }

    private void assertRejected(MockMultipartFile file) throws Exception {
        int code = mockMvc.perform(multipart("/api/quality/inbound/upload-coa").file(file)
                        .with(admin).with(uploadIp).with(csrf()).header("Origin", ORIGIN))
                .andReturn().getResponse().getStatus();
        assertThat(code).isGreaterThanOrEqualTo(400).as("요청 한도 초과가 아니라 업로드 검사로 거부되어야 한다").isNotEqualTo(429);
        // 저장은 비동기라 행 수를 비교하지 않고, 이 파일이 저장되지 않았는지 크기와 내용으로 확인한다.
        byte[] content = file.getBytes();
        assertThat(storedFileRepository.findAll()).noneMatch(stored -> java.util.Arrays.equals(stored.getFileData(), content));
    }

    // ---- 타사 데이터 변경 차단 ----

    @Test
    @DisplayName("제조사는 타사 클레임·제품을 수정하거나 삭제할 수 없다")
    void vendorCannotMutateOtherCompanyData() throws Exception {
        Map<String, Object> claimBody = Map.of("itemCode", "REG-B-001", "productName", "변조", "country", "KR", "manufacturer", "회귀제조B",
                "receiptDate", LocalDate.now().toString(), "complaintCategory", "QUALITY_DEFECT");
        Map<String, Object> productBody = Map.of("itemCode", "REG-B-001", "productName", "변조");

        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[]{
                send(put("/api/claims/{id}", otherClaim.getId()), vendor, claimBody),
                send(delete("/api/claims/{id}", otherClaim.getId()), vendor, null),
                send(put("/api/products/{id}", otherProduct.getId()), vendor, productBody),
                send(delete("/api/products/{id}", otherProduct.getId()), vendor, null)}) {
            int code = mockMvc.perform(request).andReturn().getResponse().getStatus();
            assertThat(code).isIn(403, 404);
        }

        entityManager.flush();
        entityManager.clear();
        assertThat(claimRepository.findById(otherClaim.getId())).get()
                .extracting(Claim::getProductName).isEqualTo("타사 제품");
        assertThat(productRepository.findById(otherProduct.getId())).get()
                .extracting(Product::getProductName).isEqualTo("타사 제품");
    }

    // ---- 제조사의 생성 API 차단 ----

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/brands|{\"name\":\"차단브랜드\",\"type\":\"기타\"}",
            "/api/manufacturers|{\"name\":\"차단제조사\",\"category\":\"화장품\"}",
            "/api/manufacturer-categories|{\"name\":\"차단구분\"}",
            "/api/admin/bom-categories|{\"mainType\":\"용기\",\"subType\":\"차단\"}",
            "/api/claims|{\"itemCode\":\"REG-B-001\",\"productName\":\"차단\",\"country\":\"KR\",\"manufacturer\":\"회귀제조B\",\"receiptDate\":\"2026-01-01\"}",
            "/api/products|{\"itemCode\":\"REG-X-001\",\"productName\":\"차단\"}",
    })
    @DisplayName("제조사 계정의 생성 요청은 403")
    void vendorCannotCreate(String spec) throws Exception {
        String[] parts = spec.split("\\|", 2);
        mockMvc.perform(post(parts[0]).with(vendor).with(csrf()).header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON).content(parts[1]))
                .andExpect(status().isForbidden());
    }

    // ---- CRUD 왕복 (화면처럼 JSON을 보내는 저장) ----

    @ParameterizedTest
    @ValueSource(strings = {"/api/brands", "/api/manufacturer-categories", "/api/manufacturers"})
    @DisplayName("기준정보 생성·조회·수정·삭제 왕복")
    void masterDataCrudRoundTrip(String url) throws Exception {
        Map<String, Object> body = new java.util.HashMap<>(Map.of("name", "왕복-원본", "type", "기타", "category", "화장품"));
        String created = mockMvc.perform(send(post(url), admin, body))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).get("id").asLong();

        body.put("name", "왕복-수정");
        mockMvc.perform(send(put(url + "/{id}", id), admin, body)).andExpect(status().is2xxSuccessful());
        entityManager.flush();
        entityManager.clear();
        mockMvc.perform(get(url).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + id + ")].name").value("왕복-수정"));

        mockMvc.perform(send(delete(url + "/{id}", id), admin, null)).andExpect(status().is2xxSuccessful());
        entityManager.flush();
        entityManager.clear();
        mockMvc.perform(get(url).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + id + ")]").isEmpty());
    }
}
