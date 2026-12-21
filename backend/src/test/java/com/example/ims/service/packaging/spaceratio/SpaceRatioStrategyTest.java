package com.example.ims.service.packaging.spaceratio;

import com.example.ims.entity.ContentType;
import com.example.ims.entity.Dimensions;
import com.example.ims.entity.OutboxInfo;
import com.example.ims.entity.PackagingComponent;
import com.example.ims.entity.PackagingLayer;
import com.example.ims.entity.PackagingSpaceRule;
import com.example.ims.entity.Product;
import com.example.ims.repository.PackagingSpaceRuleRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
class SpaceRatioStrategyTest {

    @Autowired
    private SpaceRatioRuleService ruleService;

    @Autowired
    private SpaceRatioService spaceRatioService;

    @Autowired
    private PackagingSpaceRuleRepository ruleRepository;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private Product product(double volMl, double w, double l, double h, boolean planningSet, String name) {
        Product p = new Product();
        p.setContentVolumeMl(volMl);
        p.setContentType(ContentType.LIQUID);
        p.setPlanningSet(planningSet);
        p.setProductName(name);
        Dimensions d = new Dimensions();
        d.setWidth(w);
        d.setLength(l);
        d.setHeight(h);
        p.setDimensions(d);
        return p;
    }

    private List<PackagingComponent> components(double w, double l, double h, int numLayers) {
        PackagingComponent comp = new PackagingComponent();
        comp.setComponentName("테스트 용기");
        List<PackagingLayer> layers = new java.util.ArrayList<>();
        for (int i = 1; i <= numLayers; i++) {
            layers.add(PackagingLayer.builder()
                    .layerOrder(i)
                    .layerType("CONTAINER")
                    .innerLengthMm(l)
                    .innerWidthMm(w)
                    .innerHeightMm(h)
                    .outerLengthMm(l)
                    .outerWidthMm(w)
                    .outerHeightMm(h)
                    .usesCushioningMaterial(false)
                    .build());
        }
        comp.setLayers(layers);
        return List.of(comp);
    }

    @Test
    void koreaStrategy_enforcesTiersAndExemptions() {
        Map<String, PackagingSpaceRule> ruleMap = ruleService.getRuleMap();

        // 1. 30mL 이하 단일 화장품 제외
        KoreaSpaceRatioStrategy stdStrategy = new KoreaSpaceRatioStrategy(ruleMap, false, false, false);
        RatioResult smallRes = stdStrategy.calculate(
                product(30.0, 50.0, 50.0, 100.0, false, "미니 에센스"),
                components(50.0, 50.0, 100.0, 1)
        );
        assertEquals("PASS", smallRes.getStatus());
        assertTrue(smallRes.getFlags().stream().anyMatch(f -> f.contains("적용 제외")));

        // 2. 일반 화장품 50mL (10% 이하 기준) - 55,000 mm3 박스 -> ~9.1% PASS
        RatioResult generalPassRes = stdStrategy.calculate(
                product(50.0, 50.0, 55.0, 20.0, false, "에센스"),
                components(50.0, 55.0, 20.0, 1)
        );
        assertEquals("PASS", generalPassRes.getStatus());

        // 3. 세정용 100mL (15% 이하 기준) - 115,000 mm3 -> ~13.0% PASS
        RatioResult cleansingRes = stdStrategy.calculate(
                product(100.0, 50.0, 50.0, 46.0, false, "클렌징 폼"),
                components(50.0, 50.0, 46.0, 1)
        );
        assertEquals("PASS", cleansingRes.getStatus());

        // 4. 기획세트 100mL (구성품 50x50x40 = 100,000 mm3), 세트 박스 50x50x52 = 130,000 mm3 (공간비율 23.1%)
        // 일반 완충재(25% 이하) -> PASS, 복합합성수지/PVC 완충재(20% 이하) -> FAIL
        Product setProd = product(100.0, 50.0, 50.0, 52.0, true, "기획세트");
        List<PackagingComponent> setComp = components(50.0, 50.0, 40.0, 1);
        assertEquals("PASS", stdStrategy.calculate(setProd, setComp).getStatus());

        KoreaSpaceRatioStrategy pvcStrategy = new KoreaSpaceRatioStrategy(ruleMap, true, false, false);
        assertEquals("FAIL", pvcStrategy.calculate(setProd, setComp).getStatus());

        // 5. 수송용 택배 (50% 이하 기준) - 100mL, 박스 180,000 mm3 (~44.4%) -> PASS
        KoreaSpaceRatioStrategy parcelStrategy = new KoreaSpaceRatioStrategy(ruleMap, false, true, false);
        assertEquals("PASS", parcelStrategy.calculate(
                product(100.0, 60.0, 60.0, 50.0, false, "택배"),
                components(60.0, 60.0, 50.0, 1)
        ).getStatus());
    }

    @Test
    void euStrategy_enforcesPpwrTransportLimitAndVoidFillNotice() {
        Map<String, PackagingSpaceRule> ruleMap = ruleService.getRuleMap();
        EuSpaceRatioStrategy strategy = new EuSpaceRatioStrategy(ruleMap, true);

        Product passProd = product(100.0, 50.0, 50.0, 40.0, false, "수송포장"); // 100,000 mm3
        OutboxInfo passOb = new OutboxInfo();
        passOb.setOutboxWidth(60.0);
        passOb.setOutboxLength(60.0);
        passOb.setOutboxHeight(50.0); // 180,000 mm3 -> 공극률 44.4% <= 50%
        passProd.setOutboxInfo(passOb);

        RatioResult passRes = strategy.calculate(passProd, components(50.0, 50.0, 40.0, 2));
        assertEquals("PASS", passRes.getStatus());
        assertTrue(passRes.getFlags().stream().anyMatch(f -> f.contains("Void fill") || f.contains("50")));

        Product failProd = product(100.0, 50.0, 50.0, 40.0, false, "과대수송포장"); // 100,000 mm3
        OutboxInfo failOb = new OutboxInfo();
        failOb.setOutboxWidth(100.0);
        failOb.setOutboxLength(100.0);
        failOb.setOutboxHeight(50.0); // 500,000 mm3 -> 공극률 80% > 50%
        failProd.setOutboxInfo(failOb);

        RatioResult failRes = strategy.calculate(failProd, components(50.0, 50.0, 40.0, 2));
        assertEquals("FAIL", failRes.getStatus());
    }

    @Test
    void chinaStrategy_enforcesQTiersAndMaxFourLayers() {
        assertEquals(85.0, ChinaSpaceRatioStrategy.resolveGb23350MaxRatio(1.0));
        assertEquals(70.0, ChinaSpaceRatioStrategy.resolveGb23350MaxRatio(5.0));
        assertEquals(60.0, ChinaSpaceRatioStrategy.resolveGb23350MaxRatio(15.0));
        assertEquals(50.0, ChinaSpaceRatioStrategy.resolveGb23350MaxRatio(30.0));
        assertEquals(40.0, ChinaSpaceRatioStrategy.resolveGb23350MaxRatio(50.0));
        assertEquals(30.0, ChinaSpaceRatioStrategy.resolveGb23350MaxRatio(51.0));

        // 5층 초과 시 공극률 무관하게 FAIL
        SpaceRatioRequest layerFailReq = new SpaceRatioRequest();
        layerFailReq.setContentVolumeMl(50.0);
        layerFailReq.setContentType(ContentType.LIQUID);
        layerFailReq.setPackagingWidth(50.0);
        layerFailReq.setPackagingLength(50.0);
        layerFailReq.setPackagingHeight(200.0);
        layerFailReq.setNumberOfLayers(5);
        List<SpaceRatioResult> results = spaceRatioService.calculateSpaceRatio(layerFailReq, "test");
        SpaceRatioResult cnRes = results.stream()
                .filter(r -> r.getCountry() != null && (r.getCountry().contains("중국") || r.getCountry().contains("China") || r.getCountry().equalsIgnoreCase("CN")))
                .findFirst()
                .orElseThrow();
        assertEquals("FAIL", cnRes.getStatus());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void spaceRatioRulesEndpoint_getAndPutWorkWithAudit() throws Exception {
        mockMvc.perform(get("/api/space-ratio/rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ruleKey").exists());

        PackagingSpaceRule krGeneral = ruleRepository.findByRuleKey("KR_GENERAL").orElseThrow();
        Double origRatio = krGeneral.getMaxRatioPct();

        String body = objectMapper.writeValueAsString(Map.of(
                "maxRatioPct", 10.0,
                "lawName", krGeneral.getLawName(),
                "notes", krGeneral.getNotes() != null ? krGeneral.getNotes() : ""
        ));

        mockMvc.perform(put("/api/space-ratio/rules/" + krGeneral.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxRatioPct").value(10.0));

        // restore original
        PackagingSpaceRule updated = ruleRepository.findById(krGeneral.getId()).orElseThrow();
        updated.setMaxRatioPct(origRatio);
        ruleRepository.save(updated);
    }

    @Test
    @WithMockUser(username = "user", roles = {"USER"})
    void spaceRatioRulesEndpoint_putForbiddenForNormalUser() throws Exception {
        PackagingSpaceRule krGeneral = ruleRepository.findByRuleKey("KR_GENERAL").orElseThrow();
        mockMvc.perform(put("/api/space-ratio/rules/" + krGeneral.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxRatioPct\": 12.0}"))
                .andExpect(status().isForbidden());
    }
}
