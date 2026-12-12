package com.enerico.kamehameha;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * La caméra du lanceur (les autres joueurs gardent la leur) :
 * orbite pendant la charge, vue par-dessus l'épaule au tir, retour en douceur à la vue d'origine.
 */
@EventBusSubscriber(modid = EnericoKamehameha.MOD_ID, value = Dist.CLIENT)
public class CameraDirector {
    // ---- Réglages ----
    private static final float ORBIT_START_DISTANCE = 5.5F;
    private static final float ORBIT_END_DISTANCE = 2.8F;
    private static final float SHOULDER_BACK = 3.2F;
    private static final float SHOULDER_SIDE = 1.1F;
    private static final float SHOULDER_UP = 0.25F;
    private static final float SHAKE_AT_FIRE = 2.2F;    // degrés
    private static final float SHAKE_WHILE_FIRING = 0.7F;
    private static final float FOV_BOOST = 14.0F;
    private static final int INTRO = 12;                // fondu d'entrée (ticks)
    private static final int OUTRO = 18;                // retour à la vue d'origine (ticks)

    /** Ce que filme la caméra à un instant donné. */
    private record Shot(Vec3 position, float yaw, float pitch, float roll, float fov) {}

    private static CameraType previousView;  // non null tant que la caméra est dirigée
    private static Shot current;             // plan de l'image en cours
    private static Shot last;                // dernier plan de la séquence, point de départ du retour
    private static int outroTicks;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            release();
            return;
        }
        if (mc.isPaused()) return;

        if (ClientCasts.ticks(player.getUUID()) > 0) {
            if (previousView == null) previousView = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); // il faut voir son personnage
            outroTicks = 0;
        } else if (previousView != null) {
            outroTicks++;
            if (outroTicks >= OUTRO || player.isDeadOrDying() || last == null) release();
        }
    }

    private static void release() {
        if (previousView != null) Minecraft.getInstance().options.setCameraType(previousView);
        previousView = null;
        current = null;
        last = null;
        outroTicks = 0;
    }

    /** 1) Minecraft demande l'orientation : on calcule le plan de cette image. */
    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        current = null;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || previousView == null) return;

        float partialTick = (float) event.getPartialTick();
        int ticks = ClientCasts.ticks(player.getUUID());
        if (ticks > 0) {
            current = sequenceShot(player, partialTick, ticks + partialTick);
            last = current;
        } else if (last != null) {
            float t = smooth((outroTicks + partialTick) / OUTRO);
            current = blend(last, normalShot(player, partialTick), t);
        }
        if (current == null) return;
        event.setYaw(current.yaw);
        event.setPitch(current.pitch);
        event.setRoll(current.roll);
    }

    /** 2) Juste après, au moment du champ de vision : on place la caméra et on élargit la vue. */
    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (current == null || !event.usedConfiguredFov()) return;
        event.getCamera().setPosition(current.position);
        event.setFOV(event.getFOV() + current.fov);
    }

    private static Shot sequenceShot(LocalPlayer player, float partialTick, float time) {
        float yaw = Mth.rotLerp(partialTick, player.yRotO, player.getYRot());
        float pitch = player.getViewXRot(partialTick);
        Vec3 feet = player.getPosition(partialTick);
        Vec3 eye = player.getEyePosition(partialTick);

        // Orbite : un tour complet en se rapprochant, qui finit derrière le joueur.
        float turn = smooth(time / Timeline.AIM_START);
        float orbitYaw = yaw + 360.0F * turn;
        float orbitPitch = Mth.lerp(turn, 22.0F, 8.0F);
        Vec3 orbitTarget = feet.add(0, 1.0, 0);
        float distance = Mth.lerp(smooth(time / Timeline.FIRE), ORBIT_START_DISTANCE, ORBIT_END_DISTANCE);
        Vec3 orbit = orbitTarget.subtract(Vec3.directionFromRotation(orbitPitch, orbitYaw).scale(distance));

        // Épaule : derrière et à droite, dans l'axe du faisceau.
        float rad = yaw * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
        Vec3 shoulder = eye.add(right.scale(SHOULDER_SIDE)).add(0, SHOULDER_UP, 0)
                .subtract(Vec3.directionFromRotation(pitch, yaw).scale(SHOULDER_BACK));

        float settle = smooth((time - Timeline.AIM_START) / (Timeline.FIRE - Timeline.AIM_START));
        Shot shot = new Shot(
                orbit.lerp(shoulder, settle),
                Mth.rotLerp(settle, orbitYaw, yaw),
                Mth.lerp(settle, orbitPitch, pitch),
                0.0F, 0.0F);

        // Tremblement et champ de vision élargi pendant le tir ; petit tremblement qui monte avant.
        float fade = Mth.clamp((Timeline.END - time) / Timeline.BEAM_FADE, 0, 1);
        float age = time - Timeline.FIRE;
        float shake;
        float fov = 0.0F;
        if (age < 0) {
            shake = 0.25F * Mth.clamp((time - Timeline.BALL_START) / (Timeline.FIRE - Timeline.BALL_START), 0, 1);
        } else {
            shake = Mth.lerp(Mth.clamp(age / 20.0F, 0, 1), SHAKE_AT_FIRE, SHAKE_WHILE_FIRING) * fade;
            fov = FOV_BOOST * smooth(age / 6.0F) * fade;
        }
        Vec3 position = clipToWalls(player, feet.add(0, 1.3, 0), shot.position)
                .add(wave(time, 3.1F) * shake * 0.02, wave(time, 4.3F) * shake * 0.02, wave(time, 2.3F) * shake * 0.02);
        shot = new Shot(position,
                shot.yaw + wave(time, 2.7F) * shake,
                shot.pitch + wave(time, 3.7F) * shake,
                wave(time, 1.9F) * shake * 0.8F,
                fov);

        // Entrée en douceur depuis les yeux.
        float intro = smooth(time / INTRO);
        return intro >= 1.0F ? shot : blend(new Shot(eye, yaw, pitch, 0, 0), shot, intro);
    }

    /** La vue que le joueur avait avant la séquence. */
    private static Shot normalShot(LocalPlayer player, float partialTick) {
        float yaw = Mth.rotLerp(partialTick, player.yRotO, player.getYRot());
        float pitch = player.getViewXRot(partialTick);
        Vec3 eye = player.getEyePosition(partialTick);
        if (previousView == CameraType.FIRST_PERSON) return new Shot(eye, yaw, pitch, 0, 0);
        if (previousView == CameraType.THIRD_PERSON_FRONT) {
            yaw += 180.0F;
            pitch = -pitch;
        }
        Vec3 back = eye.subtract(Vec3.directionFromRotation(pitch, yaw).scale(4.0));
        return new Shot(clipToWalls(player, eye, back), yaw, pitch, 0, 0);
    }

    private static Shot blend(Shot a, Shot b, float t) {
        return new Shot(a.position.lerp(b.position, t), Mth.rotLerp(t, a.yaw, b.yaw), Mth.lerp(t, a.pitch, b.pitch),
                Mth.lerp(t, a.roll, b.roll), Mth.lerp(t, a.fov, b.fov));
    }

    /** La caméra ne traverse pas les murs. */
    private static Vec3 clipToWalls(LocalPlayer player, Vec3 from, Vec3 to) {
        HitResult hit = player.level().clip(new ClipContext(from, to,
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) return to;
        return hit.getLocation().add(from.subtract(to).normalize().scale(0.25));
    }

    private static float wave(float time, float speed) {
        return Mth.sin(time * speed) * 0.6F + Mth.sin(time * speed * 1.73F + 1.3F) * 0.4F;
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
