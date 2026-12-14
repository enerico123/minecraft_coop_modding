package com.enerico.horloge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import org.joml.Vector3f;

/** Côté joueur : garde l'état reçu, dessine l'horloge, secoue la caméra, fait la poussière. */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class HorlogeClient {
    private static final double FULL_SHAKE_RANGE = 60.0D;
    private static final double MAX_SHAKE_RANGE = 160.0D;
    private static final int TAC_SHAKE_TICKS = 9;
    private static final int TAHHH_SHAKE_TICKS = 24;
    private static final int FLASH_TICKS = 14;
    private static final DustParticleOptions CLOCK_DUST =
            new DustParticleOptions(new Vector3f(0.78F, 0.74F, 0.66F), 1.8F);

    private static ClientLevel level;          // monde dans lequel l'état a été reçu
    private static HorlogePayload state;
    private static HorlogePayload previous;
    private static int silentTicks;

    private static int shakeLeft;
    private static int shakeDuration = TAC_SHAKE_TICKS;
    private static float shakeStrength;
    private static int flashLeft;

    private static Timeline timeline;          // réglages du rembobinage envoyés par le serveur
    private static boolean spectator;          // assez près au début du rembobinage pour le vivre

    private HorlogeClient() {}

    static void recevoir(HorlogePayload payload) {
        ClientLevel current = Minecraft.getInstance().level;
        boolean sameWorld = state != null && level == current;
        level = current;
        previous = sameWorld ? state : payload;
        state = payload;
        silentTicks = 0;
        boolean started = payload.phase2Age() >= 0 && (!sameWorld || previous.phase2Age() < 0);
        if (payload.phase2Age() < 0) spectator = false;
        if (started) spectator = isNear(payload);
        if (sameWorld && payload.beat() > previous.beat()) coup(payload);
    }

    static void recevoir(TimelinePayload payload) {
        if (timeline != null && timeline.json().equals(payload.json())) return;
        try {
            timeline = Timeline.parse(payload.json());
        } catch (RuntimeException e) {
            LogUtils.getLogger().error("Timeline reçue illisible", e);
        }
    }

    private static boolean isNear(HorlogePayload p) {
        Player player = Minecraft.getInstance().player;
        Timeline settings = timeline != null ? timeline : Timeline.parse(Timeline.builtIn());
        return player != null
                && Math.hypot(player.getX() - p.x(), player.getZ() - p.z()) <= settings.radius();
    }

    /** Instant du rembobinage en secondes, ou -1 si ce joueur ne le vit pas. */
    static double rewindTime(float partial) {
        if (state == null || timeline == null || !spectator || state.phase2Age() < 0) return -1.0D;
        // Pendant le départ, le temps du rembobinage est figé.
        // Le dernier paquet du rembobinage vaut « durée - 1 tick » : la fin est bien la fin.
        if (state.departAge() >= 0) return timeline.duration() - 0.05D;
        return (state.phase2Age() + partial) / 20.0D;
    }

    static HorlogePayload state() {
        return state;
    }

    static Timeline timeline() {
        return timeline;
    }

    /** 0 pendant la scène, 1 après le « TK- » : retour à la vraie heure. */
    static float returnToNormal(float partial) {
        // La scène reste entière jusqu'au « TK- », puis tout redevient normal d'un coup.
        return state != null && state.departAge() >= HorlogeEvenement.DEPART_TICKS ? 1.0F : 0.0F;
    }

    private static void coup(HorlogePayload p) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        double distance = Math.hypot(player.getX() - p.x(), player.getZ() - p.z());
        if (distance >= MAX_SHAKE_RANGE) return;

        boolean isFinal = p.beat() >= HorlogeEvenement.TOTAL_BEATS;
        float falloff = (float) Mth.clamp((MAX_SHAKE_RANGE - distance)
                / (MAX_SHAKE_RANGE - FULL_SHAKE_RANGE), 0.0D, 1.0D);
        shakeDuration = isFinal ? TAHHH_SHAKE_TICKS : TAC_SHAKE_TICKS;
        shakeLeft = shakeDuration;
        shakeStrength = (isFinal ? 2.2F : 0.7F) * falloff;
        if (isFinal) flashLeft = FLASH_TICKS;
        poussiere(player, p, isFinal);
    }

    private static void poussiere(Player player, HorlogePayload p, boolean isFinal) {
        RandomSource random = level.random;
        for (int i = 0; i < (isFinal ? 90 : 36); i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double radius = 15.0D + random.nextDouble() * 55.0D;
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                    p.x() + Math.cos(angle) * radius, p.y() - 5.0D - random.nextDouble() * 4.0D,
                    p.z() + Math.sin(angle) * radius, 0.0D, -0.08D, 0.0D);
        }
        for (int i = 0; i < (isFinal ? 40 : 12); i++) {
            level.addParticle(i % 2 == 0 ? CLOCK_DUST : ParticleTypes.WHITE_ASH,
                    player.getX() + (random.nextDouble() - 0.5D) * 14.0D,
                    player.getY() + 0.1D + random.nextDouble() * 1.2D,
                    player.getZ() + (random.nextDouble() - 0.5D) * 14.0D, 0.0D, 0.02D, 0.0D);
        }
    }

    private static void oublier() {
        state = null;
        previous = null;
        level = null;
        shakeLeft = 0;
        flashLeft = 0;
        timeline = null;
        spectator = false;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (shakeLeft > 0) shakeLeft--;
        if (flashLeft > 0) flashLeft--;
        // Plus de nouvelles (horloge partie, ou changement de dimension) : on l'efface.
        if (state != null && (mc.level != level || ++silentTicks > 10)) oublier();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        oublier();
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (state == null || mc.level != level || state.departAge() >= HorlogeEvenement.DEPART_TICKS) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();

        double x = state.x() - camera.x;
        double y = Mth.lerp(partial, previous.y(), state.y()) - camera.y;
        double z = state.z() - camera.z;
        // Trop loin pour être dessinée ? On la rapproche de la caméra en la réduisant d'autant :
        // à l'écran c'est identique, et elle échappe au brouillard.
        double reach = mc.options.getEffectiveRenderDistance() * 16.0D * 0.9D;
        float k = (float) Math.min(1.0D, reach / (Math.sqrt(x * x + y * y + z * z) + HorlogeEvenement.RADIUS));

        pose.pushPose();
        pose.scale(k, k, k);
        double rewind = rewindTime(partial);
        float turns = 0.0F;
        float tremble = 0.0F;
        if (rewind >= 0.0D) {
            // Ajusté pour finir sur un multiple de 12 tours : les deux aiguilles s'arrêtent net sur midi.
            double end = timeline.total("vitesse_aiguilles", timeline.duration() - 0.05D);
            double noon = Math.max(12.0D, Math.round(end / 12.0D) * 12.0D);
            turns = (float) (timeline.total("vitesse_aiguilles", rewind) * (end > 0.0D ? noon / end : 0.0D));
            // Condensation : 24 tours de plus, en accélérant ; 24 retombe aussi pile sur midi.
            float c = HorlogeCiel.implosion(partial);
            turns += 15.0F * c + 9.0F * c * c;
            if (rewind < timeline.tremble()) {
                // Les aiguilles hésitent avant de repartir : tremblement qui grossit.
                tremble = (float) (rewind / timeline.tremble() * 2.5D * Math.sin(rewind * 55.0D));
            }
        }
        float speed = 0.0F;      // tours par seconde, pour les traînées
        float pulse = -1.0F;     // avancement de l'anneau en cours, -1 s'il n'y en a pas
        float vibration = 0.0F;
        if (rewind >= 0.0D) {
            float c = HorlogeCiel.implosion(partial);
            speed = (float) timeline.value("vitesse_aiguilles", rewind) + 8.0F * c;
            vibration = (float) timeline.value("vibration", rewind) + 3.0F * c;
            double beats = timeline.total("pulsations", rewind) + 8.0D * c * c;
            if (beats > 0.0D) pulse = (float) (beats - Math.floor(beats));
        }
        HorlogeDessin dessin = new HorlogeDessin(state, partial, x, y, z, state.solY() - camera.y,
                new HorlogeDessin.Rewind(turns, tremble, speed, pulse, vibration));
        dessin.solide(pose.last(), buffers.getBuffer(HorlogeDessin.SOLID));
        buffers.endBatch(HorlogeDessin.SOLID);
        dessin.lumiere(pose.last(), buffers.getBuffer(RenderType.lightning()));
        buffers.endBatch(RenderType.lightning());
        pose.popPose();
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (shakeLeft <= 0) return;
        float remaining = Math.max(0.0F, shakeLeft - (float) event.getPartialTick());
        float norm = remaining / shakeDuration;
        float envelope = norm * norm * shakeStrength;
        float t = (shakeDuration - remaining) * 2.2F;
        event.setPitch(event.getPitch() + Mth.sin(t) * envelope);
        event.setYaw(event.getYaw() + Mth.cos(t * 1.3F) * envelope * 0.65F);
        event.setRoll(event.getRoll() + Mth.sin(t * 0.9F + 1.0F) * envelope * 0.85F);
    }

    /** Eclair blanc doux au TAHHH. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        if (flashLeft <= 0) return;
        int alpha = 110 * flashLeft / FLASH_TICKS;
        event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(),
                alpha << 24 | 0xFFF2D0);
    }
}
