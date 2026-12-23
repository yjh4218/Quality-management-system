package com.example.ims.service;

import com.example.ims.entity.*;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.SalesChannelRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class ProductionAuditContextTest {

    @Autowired
    private ProductionAuditService productionAuditService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private PackagingSpecificationRepository specRepository;

    @Autowired
    private SalesChannelRepository salesChannelRepository;

    @Test
    void hasInboxOrZipperBag_strictlyExcludesUnusedAndNoneStrings() {
        Product p = new Product();
        p.setItemCode("TEST-NO-INBOX-01");
        p.setProductName("인박스 미사용 테스트");
        InboxInfo inboxInfo = new InboxInfo();
        inboxInfo.setHasInbox(true); // UI 기본값 true여도 spec이 미사용이면 false여야 함
        p.setInboxInfo(inboxInfo);
        p = productRepository.save(p);

        PackagingSpecification spec = new PackagingSpecification();
        spec.setProduct(p);
        spec.setInboxUseYn("미사용");
        spec.setZipperBagSpec("없음");
        spec.setInboxSpec("-");
        specRepository.save(spec);

        ProductionAuditService.PackagingAuditContext ctx = productionAuditService.getPackagingContext("TEST-NO-INBOX-01");
        assertFalse(ctx.hasInboxOrZipperBag(), "inboxUseYn='미사용' 및 zipperBagSpec='없음'이면 false여야 합니다.");
    }

    @Test
    void hasInboxOrZipperBag_returnsTrueWhenInboxAppliedAndIncludesEuChannelGuidance() {
        SalesChannel euChannel = new SalesChannel();
        euChannel.setChannelCode("EU-TEST");
        euChannel.setName("유럽(EU) 테스트");
        euChannel.setChannelStickerRequired(true);
        euChannel.setPadAndFrameRequired(true);
        euChannel.setExpDateFormat("DDMMYYYY");
        euChannel.setUnitBoxMarkingRule("착인 기준: LOT / EXP DDMMYYYY");
        euChannel.setSpecialNotes("EU 수출용 단측면 채널스티커 및 각대 필수");
        euChannel = salesChannelRepository.save(euChannel);

        Product p = new Product();
        p.setItemCode("TEST-EU-INBOX-02");
        p.setProductName("EU 채널 및 인박스 적용 품목");
        p.setChannels(List.of(euChannel));
        p = productRepository.save(p);

        PackagingSpecification spec = new PackagingSpecification();
        spec.setProduct(p);
        spec.setInboxUseYn("Y");
        spec.setZipperBagSpec("200x300mm");
        spec.setApplyChannelSticker(true);
        spec.setCornerPostUseYn("Y");
        specRepository.save(spec);

        ProductionAuditService.PackagingAuditContext ctx = productionAuditService.getPackagingContext("TEST-EU-INBOX-02");
        assertTrue(ctx.hasInboxOrZipperBag());
        assertTrue(ctx.hasChannelSticker());
        assertTrue(ctx.hasCornerPost());
        assertEquals("EU-TEST", ctx.channelCode());
        assertNotNull(ctx.channelGuidance());

        @SuppressWarnings("unchecked")
        Map<String, Object> container = (Map<String, Object>) ctx.channelGuidance().get("container");
        @SuppressWarnings("unchecked")
        Map<String, Object> outbox = (Map<String, Object>) ctx.channelGuidance().get("outbox");
        @SuppressWarnings("unchecked")
        Map<String, Object> pallet = (Map<String, Object>) ctx.channelGuidance().get("pallet");

        assertTrue(String.valueOf(container.get("markingStandard")).contains("DDMMYYYY"));
        assertEquals(true, outbox.get("applyChannelSticker"));
        assertEquals("Y", pallet.get("cornerPostUseYn"));
    }
}
