package com.enerico.horloge;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Caméra de la cinématique : les plans sont décrits dans la timeline. La caméra est un repère invisible
 * côté client ; le joueur ne bouge pas pendant la scène et reprend la main dès qu'elle s'arrête
 * (fin, touche « passer », ou dégâts).
 */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class HorlogeCamera {
    private static final KeyMapping SKIP = new KeyMapping("key.enerico_horloge.passer",
            InputConstants.KEY_RETURN, "key.categories.enerico_horloge");
    private static final float EXIT_TICKS = 14.0F;   // retour en douceur à la vue du joueur

    private static Entity camera;          // null hors cinématique
    private static CameraType previousType;
    private static boolean skipped;
    private static final int HOLD_TICKS = 60;        // 3 s de maintien pour passer
    private static final int HINT_TICKS = 100;       // l'indication reste 5 s
    private static int held;
    private static int sceneTicks;
    private static double lastTime;
    private static Vec3 position;
    private static float yaw, pitch, roll, shake;
    private static double fov;
    private static float leaving = -1.0F;  // ticks écoulés depuis le début du retour

    private HorlogeCamera() {}

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent event) {
        event.register(SKIP);
    }

    static boolean isFilming() {
        return camera != null;
    }

    /** L'indication « passer » : au début de la scène, et tant qu'on tient la touche. */
    static boolean showSkipHint() {
        return sceneTicks > 0 && (sceneTicks <= HINT_TICKS || held > 0);
    }

    static float skipProgress() {
        return Math.min(1.0F, held / (float) HOLD_TICKS);
    }

    static String skipKeyName() {
        return SKIP.getTranslatedKeyMessage().getString();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        SKIP.consumeClick();
        boolean dreaming = mc.player != null && Reve.isDreaming(mc.player);
        boolean inScene = dreaming || (camera != null && leaving < 0.0F);
        sceneTicks = inScene ? sceneTicks + 1 : 0;
        held = inScene && SKIP.isDown() ? held + 1 : 0;
        boolean pressed = held == HOLD_TICKS;
        if (pressed) PacketDistributor.sendToServer(new PasserPayload());
        double t = HorlogeClient.rewindTime(0.0F);
        LocalPlayer player = mc.player;

        if (player == null || mc.level == null || (camera != null && camera.level() != mc.level)
                || (camera != null && !player.isAlive())) {
            stop();
            return;
        }
        if (t < 0.0D) {
            skipped = false;
        } else if (t < lastTime - 0.5D) {
            skipped = false;               // la scène a été relancée
        }
        lastTime = t;

        if (camera != null && leaving < 0.0F) {
            boolean over = t < 0.0D || HorlogeClient.state().departAge() >= HorlogeEvenement.DEPART_TICKS;
            if (pressed || player.hurtTime > 0) skipped = true;
            if (over || skipped) leaving = 0.0F;
        } else if (camera != null) {
            if (++leaving >= EXIT_TICKS) stop();
        } else if (t >= 0.0D && !skipped && HorlogeClient.state().departAge() < 10
                && canFilm(player)) {
            start(mc, player);
        }
    }

    /** Pas de cinématique en pleine chute ou sur une monture : le joueur doit garder la main. */
    private static boolean canFilm(LocalPlayer player) {
        return player.isAlive() && !player.isPassenger()
                && (player.onGround() || player.getAbilities().flying || player.isInWater());
    }

    private static void start(Minecraft mc, LocalPlayer player) {
        camera = new Marker(EntityType.MARKER, mc.level);
        leaving = -1.0F;
        position = player.getEyePosition();
        camera.moveTo(position.x, position.y, position.z, player.getYRot(), player.getXRot());
        previousType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
        // Sans la caméra, le jeu ne relit plus les touches : on coupe l'élan, sinon le joueur marche tout seul.
        player.xxa = 0.0F;
        player.zza = 0.0F;
        player.setJumping(false);
        player.setSprinting(false);
    }

    private static void stop() {
        if (camera == null) return;
        Minecraft mc = Minecraft.getInstance();
        camera = null;
        leaving = -1.0F;
        if (mc.player != null) mc.setCameraEntity(mc.player);
        mc.options.setCameraType(previousType);
    }

    /** Place la caméra avant chaque image. Passe après HorlogeCiel, sans importance pour le résultat. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void beforeFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (camera == null || player == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eyes = player.getEyePosition(partial);

        if (leaving >= 0.0F) {
            float u = Mth.clamp((leaving + partial) / EXIT_TICKS, 0.0F, 1.0F);
            float ease = u * u * (3.0F - 2.0F * u);
            Vec3 p = position.lerp(eyes, ease);
            camera.moveTo(p.x, p.y, p.z, Mth.rotLerp(ease, yaw, player.getViewYRot(partial)),
                    Mth.lerp(ease, pitch, player.getViewXRot(partial)));
            return;
        }

        double t = HorlogeClient.rewindTime(partial);
        HorlogePayload state = HorlogeClient.state();
        Timeline timeline = HorlogeClient.timeline();
        if (t < 0.0D || timeline.shots().isEmpty()) return;

        Timeline.Shot shot = timeline.shots().get(0);
        double end = timeline.duration();
        for (int i = 0; i < timeline.shots().size(); i++) {
            if (t >= timeline.shots().get(i).start()) {
                shot = timeline.shots().get(i);
                end = i + 1 < timeline.shots().size() ? timeline.shots().get(i + 1).start() : timeline.duration();
            }
        }
        float u = (float) Mth.clamp((t - shot.start()) / Math.max(0.1D, end - shot.start()), 0.0D, 1.0D);
        float ease = u * u * (3.0F - 2.0F * u);
        if (state.departAge() >= 0) {
            // La fin repart exactement d'où le dernier plan s'est arrêté, et recule à toute vitesse.
            Timeline.Shot last = timeline.shots().get(timeline.shots().size() - 1);
            Timeline.Shot wide = timeline.implosion();
            shot = new Timeline.Shot(0.0D, false, last.to(), wide.to(), false, 0.0D,
                    new double[] {last.fov()[1], wide.fov()[1]}, new double[] {last.roll()[1], wide.roll()[1]});
            u = HorlogeCiel.implosion(partial);
            ease = 1.0F - (1.0F - u) * (1.0F - u) * (1.0F - u);
        }

        Vec3 clock = new Vec3(state.x(), state.y(), state.z());
        Vec3 base = shot.aroundPlayer() ? player.getPosition(partial) : clock;
        double angle = Mth.lerp(ease, shot.from()[0], shot.to()[0]) * Mth.DEG_TO_RAD;
        double distance = Math.min(Mth.lerp(ease, shot.from()[1], shot.to()[1]),
                mc.options.getEffectiveRenderDistance() * 16.0D * 0.75D);
        double height = Mth.lerp(ease, shot.from()[2], shot.to()[2]);
        // Même repère que le cadran : 0 degré vers 12 h.
        float clockYaw = state.yaw() * Mth.DEG_TO_RAD;
        double right = Math.sin(angle) * distance, up = Math.cos(angle) * distance;
        Vec3 wanted = base.add(-Math.cos(clockYaw) * right + Math.sin(clockYaw) * up, height,
                -Math.sin(clockYaw) * right - Math.cos(clockYaw) * up);
        if (wanted.y < player.getY() + 0.4D) wanted = new Vec3(wanted.x, player.getY() + 0.4D, wanted.z);

        // Un mur ou une colline entre le joueur et la caméra : on se rapproche.
        if (shot.aroundPlayer()) {
            HitResult hit = mc.level.clip(new ClipContext(eyes, wanted,
                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.MISS) wanted = eyes.lerp(hit.getLocation(), 0.85D);
        }

        Vec3 target = (shot.lookAtPlayer() ? eyes : clock).add(0.0D, shot.lookHeight(), 0.0D);
        Vec3 way = target.subtract(wanted);
        position = wanted;
        yaw = (float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG);
        pitch = (float) (-Mth.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z)) * Mth.RAD_TO_DEG);
        roll = (float) Mth.lerp(ease, shot.roll()[0], shot.roll()[1]);
        fov = Mth.lerp(ease, shot.fov()[0], shot.fov()[1]);
        camera.moveTo(position.x, position.y, position.z, yaw, pitch);
    }

    /** Roulis des plans, et secousse du rembobinage (même sans cinématique). */
    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        float partial = (float) event.getPartialTick();
        double t = HorlogeClient.rewindTime(partial);
        if (camera != null) {
            float fade = leaving < 0.0F ? 1.0F : 1.0F - Mth.clamp((leaving + partial) / EXIT_TICKS, 0.0F, 1.0F);
            event.setRoll(event.getRoll() + roll * fade);
        }
        if (t < 0.0D || HorlogeClient.state().departAge() >= HorlogeEvenement.DEPART_TICKS) return;
        shake = (float) HorlogeClient.timeline().value("secousse", t) + 1.2F * HorlogeCiel.implosion(partial);
        float time = (float) (t * 20.0D);
        event.setPitch(event.getPitch() + Mth.sin(time * 2.3F) * shake);
        event.setYaw(event.getYaw() + Mth.cos(time * 1.7F) * shake * 0.7F);
        event.setRoll(event.getRoll() + Mth.sin(time * 1.1F) * shake * 0.6F);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (camera == null || !event.usedConfiguredFov()) return;
        float partial = (float) event.getPartialTick();
        float u = leaving < 0.0F ? 0.0F : Mth.clamp((leaving + partial) / EXIT_TICKS, 0.0F, 1.0F);
        event.setFOV(Mth.lerp(u, fov, event.getFOV()));
    }

    /** Ecran de cinéma : ni main, ni barre d'objets. */
    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (camera != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (camera != null) event.setCanceled(true);
    }
}
