package com.example.ims.service;

import com.example.ims.entity.PaletteType;
import com.example.ims.entity.Product;
import com.example.ims.entity.SalesChannel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

/** 유통 채널에 따른 기본 팔레트 판정의 현재 동작 고정. 서버를 띄우지 않는다. */
class DefaultPalettePinTest {

    private final PackagingSpecService service = mock(PackagingSpecService.class, CALLS_REAL_METHODS);

    private static SalesChannel channel(String palletSpec, String palletType) {
        SalesChannel channel = new SalesChannel();
        channel.setPalletSpec(palletSpec);
        channel.setPalletType(palletType);
        return channel;
    }

    private PaletteType palletOf(SalesChannel... channels) {
        Product product = new Product();
        product.setChannels(new ArrayList<>(List.of(channels)));
        return ReflectionTestUtils.invokeMethod(service, "calculateDefaultPalette", product);
    }

    @Test
    @DisplayName("1,100×1,100 이나 아주팔레트로 적힌 채널은 아주팔레트다")
    void ajuByChannelText() {
        assertThat(palletOf(channel("아주팔레트", null))).isEqualTo(PaletteType.AJU);
        assertThat(palletOf(channel("1,100 x 1,100 mm", null))).isEqualTo(PaletteType.AJU);
        assertThat(palletOf(channel("1100*1100", null))).isEqualTo(PaletteType.AJU);
        assertThat(palletOf(channel(null, "아주팔레트"))).isEqualTo(PaletteType.AJU);
        assertThat(PaletteType.AJU.getDescription()).isEqualTo("아주팔레트 1,100 x 1,100 mm");
    }

    @Test
    @DisplayName("목재·GMA·1219 로 적힌 채널은 훈증 목재 팔레트다")
    void woodenByChannelText() {
        for (String text : List.of("목재", "GMA", "1219 x 1016")) {
            assertThat(palletOf(channel(text, null))).as(text).isEqualTo(PaletteType.WOODEN_FUMIGATED);
        }
    }

    @Test
    @DisplayName("값이 없거나 해당하는 글자가 없으면 1,100 이 아니라 수출용 일회용 팔레트다")
    void defaultWhenNothingMatches() {
        assertThat((Object) ReflectionTestUtils.invokeMethod(service, "calculateDefaultPalette", (Product) null))
                .isEqualTo(PaletteType.DISPOSABLE_EXPORT);
        assertThat(palletOf()).isEqualTo(PaletteType.DISPOSABLE_EXPORT);
        assertThat(palletOf(channel(null, null))).isEqualTo(PaletteType.DISPOSABLE_EXPORT);
        assertThat(palletOf(channel("1200 x 800", null))).isEqualTo(PaletteType.DISPOSABLE_EXPORT);
    }

    @Test
    @DisplayName("채널의 규격 칸이 있으면 종류 칸은 보지 않고, 여러 채널은 먼저 해당하는 채널을 따른다")
    void specWinsAndFirstMatchingChannelWins() {
        assertThat(palletOf(channel("", "아주팔레트"))).isEqualTo(PaletteType.DISPOSABLE_EXPORT);
        assertThat(palletOf(channel("일회용", "아주팔레트"))).isEqualTo(PaletteType.DISPOSABLE_EXPORT);
        assertThat(palletOf(channel("목재", null), channel("아주팔레트", null))).isEqualTo(PaletteType.WOODEN_FUMIGATED);
        assertThat(palletOf(channel("일회용", null), channel("아주팔레트", null))).isEqualTo(PaletteType.AJU);
    }
}
