package com.enerico.horloge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Le réveil. Dans le vide : battement qui accélère et souffle de chute (l'image est dans ReveVide et
 * ReveLumieres). Puis la coupure : le monde sort du brouillard, on tombe, BOUM, et tout redevient net.
 */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class ReveReveil {
    private static final SoundEvent HEART = event("heartbeat");
    private static final SoundEvent WHOOSH = event("fall_whoosh");
    private static final SoundEvent GASP = event("gasp");
    private static final SoundEvent THUD = event("land_thud");

    private static final int FOG_TICKS = 34;             // le monde sort du brouillard
    private static final int IMPACT_TICKS = 32;          // flou et vignette après l'atterrissage
    private static final int MAX_FALL_TICKS = 100;

    private static double lastSince = -1.0D;             // secondes depuis le début du réveil, -1 avant
    private static double nextHeart;
    private static boolean wasWaking;
    private static int fall = -1;                        // ticks depuis la coupure, -1 hors chute
    private static int impact;

    private ReveReveil() {}

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, name));
    }

    /** Secondes écoulées depuis le début du réveil ; négatif avant. */
    static double since(double age) {
        Timeline timeline = ReveVide.timeline();
        return timeline == null ? -1.0D : age - timeline.wakeAt();
    }

    /** 0 → 1 entre deux instants du réveil, en douceur. */
    static float ramp(double since, double from, double to) {
        float u = (float) Mth.clamp((since - from) / (to - from), 0.0D, 1.0D);
        return u * u * (3.0F - 2.0F * u);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.isPaused()) return;
        if (player == null) {
            wasWaking = false;
            fall = -1;
            impact = 0;
            return;
        }
        if (impact > 0) impact--;

        int age = ReveClient.dreamAge();
        double since = age < 0 ? -1.0D : since(age / 20.0D);
        if (since >= 0.0D) {
            wakingSounds(mc, since);
            wasWaking = true;
        } else if (age < 0 && wasWaking) {
            wasWaking = false;                          // coupure : on est de retour dans son corps
            fall = 0;
        }
        lastSince = since;

        if (fall >= 0) {
            fall++;
            boolean landed = fall > 6 && (player.onGround() || player.isInWater());
            if (landed || fall > MAX_FALL_TICKS) {
                fall = -1;
                impact = IMPACT_TICKS;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(THUD, 1.0F, 1.0F));
            }
        }
    }

    /** Le cœur accélère, l'air siffle, puis la grande inspiration juste avant la coupure. */
    private static void wakingSounds(Minecraft mc, double since) {
        Timeline timeline = ReveVide.timeline();
        double length = timeline.dreamDuration() - timeline.wakeAt();
        if (lastSince < 0.0D) nextHeart = since;
        if (since >= nextHeart && since < length - 0.6D) {
            float hurry = ramp(since, 0.0D, length - 1.0D);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(HEART, 0.95F + 0.2F * hurry, 0.25F + 0.75F * hurry));
            nextHeart = since + Mth.lerp(hurry, 1.35F, 0.42F);
        }
        if (crossed(2.0D, since)) mc.getSoundManager().play(SimpleSoundInstance.forUI(WHOOSH, 0.9F, 0.6F));
        if (crossed(5.6D, since)) mc.getSoundManager().play(SimpleSoundInstance.forUI(WHOOSH, 1.15F, 1.0F));
        if (crossed(length - 0.55D, since)) mc.getSoundManager().play(SimpleSoundInstance.forUI(GASP, 1.0F, 1.0F));
    }

    private static boolean crossed(double mark, double since) {
        return since >= mark && lastSince < mark && since - mark < 0.5D;
    }

    /** La barre d'objets ne revient qu'une fois les pieds sur terre. */
    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (fall >= 0) event.setCanceled(true);
    }

    /** Le monde réapparaît : on voit d'abord à peine à quelques blocs, puis tout. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onFog(ViewportEvent.RenderFog event) {
        if (fall < 0 && impact <= 0) return;
        int ticks = fall >= 0 ? fall : FOG_TICKS;
        float u = Mth.clamp((ticks + (float) event.getPartialTick()) / FOG_TICKS, 0.0F, 1.0F);
        if (u >= 1.0F) return;
        float open = u * u;
        event.setNearPlaneDistance(Mth.lerp(open, -4.0F, event.getNearPlaneDistance()));
        event.setFarPlaneDistance(Mth.lerp(open, 2.0F, event.getFarPlaneDistance()));
        event.setCanceled(true);
    }

    /** Secousse de l'atterrissage. */
    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        if (impact <= 0) return;
        float left = Math.max(0.0F, impact - (float) event.getPartialTick()) / IMPACT_TICKS;
        float strength = left * left * left * 7.0F;
        float t = (1.0F - left) * 60.0F;
        event.setPitch(event.getPitch() + Mth.sin(t) * strength);
        event.setRoll(event.getRoll() + Mth.cos(t * 0.8F) * strength * 0.7F);
    }

    /** La vue est floue au choc, puis les bords sombres s'effacent. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        if (impact <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float left = Math.max(0.0F, impact - partial) / IMPACT_TICKS;
        if (left > 0.55F) {
            mc.gameRenderer.processBlurEffect(partial);
            mc.getMainRenderTarget().bindWrite(false);
        }
        var gui = event.getGuiGraphics();
        int width = gui.guiWidth(), height = gui.guiHeight(), depth = height / 2;
        int dark = (int) (230 * left) << 24;
        gui.fillGradient(0, 0, width, depth, dark, 0);
        gui.fillGradient(0, height - depth, width, height, 0, dark);
        for (int i = 0; i < 24; i++) {
            float fade = 1.0F - i / 24.0F;
            int color = (int) (230 * left * fade * fade) << 24;
            int from = i * depth / 24, to = (i + 1) * depth / 24;
            gui.fill(from, 0, to, height, color);
            gui.fill(width - to, 0, width - from, height, color);
        }
    }
}
