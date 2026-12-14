package com.enerico.horloge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Effets posés sur l'écran : vignette qui bat, bandes de cinéma, flash blanc final. */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class HorlogeEcran {
    private static final double FLASH_RISE = 0.3D;      // secondes avant la fin
    private static final float FLASH_FADE_TICKS = 30.0F;

    private HorlogeEcran() {}

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        skipHint(event.getGuiGraphics());
        double t = HorlogeClient.rewindTime(partial);
        if (t < 0.0D) return;
        Timeline timeline = HorlogeClient.timeline();
        HorlogePayload state = HorlogeClient.state();
        GuiGraphics gui = event.getGuiGraphics();
        int width = gui.guiWidth(), height = gui.guiHeight();
        boolean leaving = state.departAge() >= 0;

        if (!leaving) {
            vignette(gui, width, height, (float) timeline.value("vignette", t)
                    * (0.8F + 0.2F * Mth.sin((float) (timeline.total("pulsations", t) * Mth.TWO_PI))));
        }
        if (HorlogeCamera.isFilming() && !leaving) {
            int bar = (int) (height * 0.09F * Mth.clamp((float) t, 0.0F, 1.0F));
            gui.fill(0, 0, width, bar, 0xFF000000);
            gui.fill(0, height - bar, width, height, 0xFF000000);
            skipHint(gui);   // redessinée par-dessus la bande noire
        }
        if (timeline.showTime() && !leaving) {
            gui.drawString(Minecraft.getInstance().font, String.format("Rembobinage %.1f s", t), 6, 6, 0xFFFFE08A);
        }

        // Flash blanc au sommet de la montée, qui s'efface pendant que tout redevient normal.
        if (t >= timeline.duration() - 0.6D) {
            float white = leaving
                    ? 1.0F - (state.departAge() + partial) / FLASH_FADE_TICKS
                    : (float) ((t - (timeline.duration() - FLASH_RISE)) / FLASH_RISE);
            int alpha = (int) (255 * Mth.clamp(white, 0.0F, 1.0F));
            if (alpha > 3) gui.fill(0, 0, width, height, alpha << 24 | 0xFFFFFF);
        }
    }

    private static void skipHint(GuiGraphics gui) {
        if (!HorlogeCamera.showSkipHint()) return;
        var font = Minecraft.getInstance().font;
        String hint = "Maintiens [" + HorlogeCamera.skipKeyName() + "] pour passer";
        int x = gui.guiWidth() - font.width(hint) - 6, y = gui.guiHeight() - 14;
        gui.drawString(font, hint, x, y, 0xC0FFFFFF);
        int filled = (int) (font.width(hint) * HorlogeCamera.skipProgress());
        if (filled > 0) gui.fill(x, y + 10, x + filled, y + 12, 0xFFFFFFFF);
    }

    /** Bords assombris et violacés, plus épais quand la tension monte. */
    private static void vignette(GuiGraphics gui, int width, int height, float strength) {
        if (strength <= 0.01F) return;
        int depth = height / 3;
        int edge = (int) (210 * Mth.clamp(strength, 0.0F, 1.0F)) << 24 | 0x14042E;
        int clear = 0x0014042E;
        gui.fillGradient(0, 0, width, depth, edge, clear);
        gui.fillGradient(0, height - depth, width, height, clear, edge);
        // Les côtés : fillGradient ne sait faire que du vertical, on empile des bandes.
        int steps = 24;
        for (int i = 0; i < steps; i++) {
            float fade = 1.0F - i / (float) steps;
            int color = (int) (210 * Mth.clamp(strength, 0.0F, 1.0F) * fade * fade) << 24 | 0x14042E;
            int from = i * depth / steps, to = (i + 1) * depth / steps;
            gui.fill(from, 0, to, height, color);
            gui.fill(width - to, 0, width - from, height, color);
        }
    }
}
