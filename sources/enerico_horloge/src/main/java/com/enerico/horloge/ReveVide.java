package com.enerico.horloge;

import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Le vide du rêve, entièrement dessiné chez le dormeur : on efface l'image du monde et on dessine
 * une autre scène. Le vrai corps ne bouge pas ; la nage déplace seulement une marionnette, et la
 * souris oriente la caméra d'épaule.
 */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class ReveVide {
    private static final double SHOULDER_BACK = 4.2D, SHOULDER_RIGHT = 0.95D, SHOULDER_UP = 0.55D;
    private static final double STAR_FAR = 48.0D, STAR_NEAR = 22.0D;
    private static final double LIMIT = 30.0D;          // sphère invisible autour de l'étoile
    private static final double TOO_CLOSE = 5.0D;
    private static final double DRAG = 0.93D;           // inertie de la nage
    private static final int DUST = 260;

    private static boolean inside;                      // la scène est préparée
    private static Timeline timeline;
    private static Vec3 position, previous, velocity, star;
    private static Vec3 forward;                        // direction du début, vers l'étoile
    private static float bodyYaw, previousBodyYaw, moving, previousMoving, stroke, previousStroke;
    private static int ticks;
    private static CameraType cameraType;
    private static float savedYaw, savedPitch;
    private static PlayerModel<AbstractClientPlayer> wide, slim;

    private ReveVide() {}

    /** Vrai quand le monde n'est plus là (à partir du « TK- »). */
    static boolean isShowing() {
        return ReveClient.dreamAge() >= HorlogeEvenement.DEPART_TICKS;
    }

    /** Garde les réglages : le client les oublie peu après la disparition de l'horloge. */
    static void remember(Timeline current) {
        if (current != null) timeline = current;
    }

    // ------------------------------------------------------------------ nage

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || ReveClient.dreamAge() < 0) {
            leave(mc);
            return;
        }
        remember(HorlogeClient.timeline());
        if (mc.isPaused() || !isShowing()) return;
        if (timeline == null) timeline = Timeline.parse(Timeline.builtIn());

        double age = ReveClient.dreamAge() / 20.0D;
        if (age < timeline.revealAt()) return;
        if (!inside) enter(mc, player);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        ticks++;

        // L'étoile approche pendant que la caméra se met en place.
        double arrive = smooth((age - timeline.revealAt()) / (timeline.cameraAt() - timeline.revealAt()));
        star = forward.scale(Mth.lerp(arrive, STAR_FAR, STAR_NEAR));

        Vec3 look = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
        Vec3 right = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F);
        Vec3 wish = Vec3.ZERO;
        Options keys = mc.options;
        if (age >= timeline.cameraAt() && mc.screen == null) {
            if (keys.keyUp.isDown()) wish = wish.add(look);
            if (keys.keyDown.isDown()) wish = wish.subtract(look.scale(0.6D));
            if (keys.keyRight.isDown()) wish = wish.add(right.scale(0.7D));
            if (keys.keyLeft.isDown()) wish = wish.subtract(right.scale(0.7D));
            if (keys.keyJump.isDown()) wish = wish.add(0.0D, 0.8D, 0.0D);
            if (keys.keyShift.isDown()) wish = wish.add(0.0D, -0.8D, 0.0D);
        }
        double top = timeline.swimSpeed() / 20.0D;
        if (wish.lengthSqr() > 1.0E-4D) velocity = velocity.add(wish.normalize().scale(top * (1.0D - DRAG)));
        velocity = velocity.scale(DRAG);

        // Limite douce : on est ramené vers l'étoile, sans jamais heurter un mur.
        Vec3 toStar = star.subtract(position);
        double distance = toStar.length();
        if (distance > LIMIT) velocity = velocity.add(toStar.normalize().scale((distance - LIMIT) * 0.0025D));
        if (distance < TOO_CLOSE) velocity = velocity.subtract(toStar.normalize().scale((TOO_CLOSE - distance) * 0.01D));

        previous = position;
        position = position.add(velocity);

        previousMoving = moving;
        moving += ((float) Mth.clamp(velocity.length() / top, 0.0D, 1.0D) - moving) * 0.08F;
        previousStroke = stroke;
        stroke += 0.06F + 0.07F * moving;
        previousBodyYaw = bodyYaw;
        bodyYaw = Mth.rotLerp(0.12F, bodyYaw, player.getYRot());
    }

    private static void enter(Minecraft mc, LocalPlayer player) {
        inside = true;
        ticks = 0;
        cameraType = mc.options.getCameraType();
        savedYaw = player.getYRot();
        savedPitch = player.getXRot();
        player.setXRot(0.0F);
        player.xRotO = 0.0F;
        forward = Vec3.directionFromRotation(0.0F, player.getYRot());
        position = previous = velocity = Vec3.ZERO;
        star = forward.scale(STAR_FAR);
        bodyYaw = previousBodyYaw = player.getYRot();
        moving = previousMoving = stroke = previousStroke = 0.0F;
    }

    /** Retour à la réalité : la vue d'avant. */
    private static void leave(Minecraft mc) {
        if (!inside) return;
        inside = false;
        if (cameraType != null) mc.options.setCameraType(cameraType);
        if (mc.player != null) {
            mc.player.setYRot(savedYaw);
            mc.player.setXRot(savedPitch);
        }
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (isShowing()) event.setCanceled(true);
    }

    /** Pas d'inventaire dans un rêve (le menu pause et le tchat restent disponibles). */
    @SubscribeEvent
    public static void onScreen(ScreenEvent.Opening event) {
        if (isShowing() && (event.getNewScreen() instanceof InventoryScreen
                || event.getNewScreen() instanceof CreativeModeInventoryScreen)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ image

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !isShowing()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        // Le monde disparaît : on repart d'une image noire.
        RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 1.0F);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        if (!inside) return;                       // noir et silence

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double age = (ReveClient.dreamAge() + partial) / 20.0D;
        float arrive = (float) smooth((age - timeline.revealAt()) / (timeline.cameraAt() - timeline.revealAt()));
        Camera camera = event.getCamera();
        Vec3 body = previous.lerp(position, partial);
        Vec3 look = new Vec3(camera.getLookVector());
        Vec3 left = new Vec3(camera.getLeftVector());
        Vec3 up = new Vec3(camera.getUpVector());

        // Des yeux du personnage à la vue d'épaule, en glissant.
        Vec3 eye = body.add(0.0D, 1.45D, 0.0D)
                .add(look.scale(-SHOULDER_BACK * arrive))
                .add(left.scale(-SHOULDER_RIGHT * arrive))
                .add(up.scale(SHOULDER_UP * arrive));

        FogRenderer.setupNoFog();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = new PoseStack();

        if (arrive > 0.25F) {
            Lighting.setupLevel();
            puppet(pose, buffers, player, body.subtract(eye), partial);
            buffers.endBatch();
        }

        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        dust(pose.last(), glow, eye, camera, partial, arrive);
        star(pose.last(), glow, star.add(0.0D, 1.0D, 0.0D).subtract(eye), camera, arrive, partial);
        buffers.endBatch(RenderType.lightning());

        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    // ------------------------------------------------------------------ la marionnette

    private static void puppet(PoseStack pose, MultiBufferSource buffers, LocalPlayer player, Vec3 at, float partial) {
        boolean thin = player.getSkin().model() == PlayerSkin.Model.SLIM;
        var models = Minecraft.getInstance().getEntityModels();
        if (wide == null) {
            wide = new PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER), false);
            slim = new PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }
        PlayerModel<AbstractClientPlayer> model = thin ? slim : wide;

        float time = ticks + partial;
        float m = Mth.lerp(partial, previousMoving, moving);
        float phase = Mth.lerp(partial, previousStroke, stroke);
        float lookPitch = player.getViewXRot(partial);
        float tilt = 10.0F + (55.0F + lookPitch * 0.6F) * m;          // il s'allonge quand il avance

        animate(model, time, phase, m, tilt, lookPitch);

        pose.pushPose();
        pose.translate(at.x, at.y + Mth.sin(time * 0.045F) * 0.09F, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(partial, previousBodyYaw, bodyYaw)));
        pose.translate(0.0F, 0.95F, 0.0F);
        pose.mulPose(Axis.XP.rotationDegrees(-tilt));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.031F) * 4.0F));
        pose.translate(0.0F, -0.95F, 0.0F);
        pose.scale(-0.9375F, -0.9375F, 0.9375F);
        pose.translate(0.0F, -1.501F, 0.0F);

        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(player.getSkin().texture()));
        // Une lumière un peu froide, comme éclairé par les étoiles.
        model.renderToBuffer(pose, out, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFDDE6FF);
        pose.popPose();
    }

    /** Nage lente : il godille sur place, et fait de grandes brasses en avançant. */
    private static void animate(PlayerModel<AbstractClientPlayer> model, float time, float phase, float m,
                                float tilt, float lookPitch) {
        float sweep = (1.0F - Mth.cos(phase * 2.0F)) / 2.0F;          // 0 : bras devant, 1 : le long du corps
        float open = Mth.sin(phase * 2.0F);

        model.young = false;
        set(model.head, (-tilt * 0.75F + lookPitch * 0.4F) * Mth.DEG_TO_RAD, 0.0F, Mth.sin(time * 0.027F) * 0.06F);
        set(model.body, 0.0F, 0.0F, 0.0F);

        float idleArmX = -0.30F + Mth.cos(time * 0.055F) * 0.18F;
        float idleArmZ = 0.60F + Mth.sin(time * 0.055F) * 0.22F;
        float swimArmX = Mth.lerp(sweep, -2.75F, -0.15F);
        float swimArmZ = 0.12F + 1.25F * open * open;
        set(model.rightArm, Mth.lerp(m, idleArmX, swimArmX), 0.0F, Mth.lerp(m, idleArmZ, swimArmZ));
        set(model.leftArm, Mth.lerp(m, idleArmX + 0.08F, swimArmX), 0.0F, -Mth.lerp(m, idleArmZ, swimArmZ));

        float kick = Mth.sin(phase * 3.0F) * 0.42F;
        float drift = Mth.sin(time * 0.06F) * 0.17F;
        set(model.rightLeg, Mth.lerp(m, drift + 0.08F, kick), 0.0F, 0.06F);
        set(model.leftLeg, Mth.lerp(m, -drift - 0.05F, -kick), 0.0F, -0.06F);

        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private static void set(ModelPart part, float x, float y, float z) {
        part.xRot = x;
        part.yRot = y;
        part.zRot = z;
    }

    // ------------------------------------------------------------------ lumières

    /** Une poussière très discrète : sans repères, on ne sentirait pas qu'on avance. */
    private static void dust(PoseStack.Pose pose, VertexConsumer out, Vec3 eye, Camera camera, float partial,
                             float arrive) {
        float time = ticks + partial;
        for (int i = 0; i < DUST; i++) {
            Vec3 p = new Vec3((noise(i, 1) - 0.5D) * 70.0D, (noise(i, 2) - 0.5D) * 45.0D,
                    (noise(i, 3) - 0.5D) * 70.0D).subtract(eye);
            float twinkle = 0.6F + 0.4F * Mth.sin(time * 0.05F + i);
            int alpha = (int) (110 * arrive * twinkle);
            disc(pose, out, p, camera, 0.035F + 0.04F * noise(i, 4), alpha << 24 | 0xBFD4FF, 6);
        }
    }

    /** L'étoile condensée (provisoire : elle pulsera et éclora à l'étape suivante). */
    private static void star(PoseStack.Pose pose, VertexConsumer out, Vec3 at, Camera camera, float arrive,
                             float partial) {
        float time = ticks + partial;
        float breath = 1.0F + 0.08F * Mth.sin(time * 0.09F);
        float appear = Mth.clamp(time / 30.0F, 0.0F, 1.0F);
        float size = (0.45F + 0.55F * arrive) * breath * appear;
        disc(pose, out, at, camera, 0.35F * size, 0xFFFFFFFF, 24);
        disc(pose, out, at, camera, 0.9F * size, 0xD0FFFFFF, 24);
        disc(pose, out, at, camera, 2.6F * size, 0x60BFD8FF, 32);
        disc(pose, out, at, camera, 7.0F * size, 0x1C8FA8FF, 40);
        // Quatre aigrettes de lumière.
        Vector3f left = camera.getLeftVector(), up = camera.getUpVector();
        for (int i = 0; i < 4; i++) {
            float a = i * Mth.HALF_PI + time * 0.004F;
            float length = (i % 2 == 0 ? 6.0F : 4.0F) * size;
            Vec3 way = new Vec3(left).scale(Mth.cos(a)).add(new Vec3(up).scale(Mth.sin(a)));
            Vec3 side = new Vec3(left).scale(-Mth.sin(a)).add(new Vec3(up).scale(Mth.cos(a))).scale(0.09D * size);
            Vec3 tip = at.add(way.scale(length));
            vertex(pose, out, at.subtract(side), 0xC0FFFFFF);
            vertex(pose, out, at.add(side), 0xC0FFFFFF);
            vertex(pose, out, tip, 0x00CFE4FF);
            vertex(pose, out, tip, 0x00CFE4FF);
        }
    }

    /** Disque de lumière face à la caméra, qui s'efface vers le bord. */
    private static void disc(PoseStack.Pose pose, VertexConsumer out, Vec3 at, Camera camera, float radius,
                             int color, int steps) {
        Vector3f left = camera.getLeftVector(), up = camera.getUpVector();
        int edge = color & 0x00FFFFFF;
        float step = Mth.TWO_PI / steps;
        for (int i = 0; i < steps; i++) {
            float a = i * step, b = a + step;
            Vec3 from = at.add((left.x * Mth.cos(a) + up.x * Mth.sin(a)) * radius,
                    (left.y * Mth.cos(a) + up.y * Mth.sin(a)) * radius,
                    (left.z * Mth.cos(a) + up.z * Mth.sin(a)) * radius);
            Vec3 to = at.add((left.x * Mth.cos(b) + up.x * Mth.sin(b)) * radius,
                    (left.y * Mth.cos(b) + up.y * Mth.sin(b)) * radius,
                    (left.z * Mth.cos(b) + up.z * Mth.sin(b)) * radius);
            vertex(pose, out, at, color);
            vertex(pose, out, from, edge);
            vertex(pose, out, to, edge);
            vertex(pose, out, at, color);
            // L'autre face, pour ne pas dépendre du sens de dessin.
            vertex(pose, out, at, color);
            vertex(pose, out, to, edge);
            vertex(pose, out, from, edge);
            vertex(pose, out, at, color);
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, Vec3 p, int color) {
        out.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color);
    }

    private static float noise(int i, int salt) {
        float v = Mth.sin(i * 12.9898F + salt * 78.233F) * 43758.547F;
        return v - Mth.floor(v);
    }

    private static double smooth(double u) {
        u = Mth.clamp(u, 0.0D, 1.0D);
        return u * u * (3.0D - 2.0D * u);
    }
}
