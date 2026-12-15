package com.enerico.horloge;

import org.joml.Matrix4fStack;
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

    private static Vec3 lastEye = Vec3.ZERO;            // œil virtuel de la dernière image

    static Timeline timeline() {
        return timeline;
    }

    static float moving() {
        return moving;
    }

    static Vec3 starCenter() {
        return star == null ? Vec3.ZERO : star.add(0.0D, 1.0D, 0.0D);
    }

    /** Un point du vide, placé autour de la vraie tête du joueur : le son vient du bon côté. */
    static Vec3 toWorld(Vec3 virtual) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().add(virtual.subtract(lastEye));
    }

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
        float panic = ReveReveil.ramp(ReveReveil.since(age), 2.0D, 4.0D);
        if (panic > 0.0F) wish = Vec3.ZERO;             // on ne contrôle plus rien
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
        stroke += 0.06F + 0.07F * moving + 0.16F * panic;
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

        double since = ReveReveil.since(age);
        float shake = 0.09F * ReveReveil.ramp(since, 4.0D, 10.0D);      // la chute secoue la vue

        // Des yeux du personnage à la vue d'épaule, en glissant.
        Vec3 eye = body.add(0.0D, 1.45D, 0.0D)
                .add(look.scale(-SHOULDER_BACK * arrive))
                .add(left.scale(-SHOULDER_RIGHT * arrive))
                .add(up.scale(SHOULDER_UP * arrive + Math.sin(age * 37.0D) * shake))
                .add(left.scale(Math.cos(age * 29.0D) * shake));

        lastEye = eye;
        FogRenderer.setupNoFog();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = new PoseStack();

        if (arrive > 0.25F) {
            Lighting.setupLevel();
            puppet(pose, buffers, player, body.subtract(eye), partial, ReveLumieres.beat(timeline, age));
            buffers.endBatch();
        }

        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        ReveLumieres lights = new ReveLumieres(pose.last(), glow, eye, camera);
        float time = ticks + partial;
        Vec3 center = starCenter();
        lights.listen(age - timeline.musicAt());
        lights.wake(since);
        lights.nebulae(center, timeline, age, time);
        lights.dust(timeline, age, arrive, time);
        lights.field(center, body, timeline, age, time);
        lights.star(center, timeline, age, arrive, time);
        lights.dawn();
        buffers.endBatch(RenderType.lightning());

        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    // ------------------------------------------------------------------ la marionnette

    private static void puppet(PoseStack pose, MultiBufferSource buffers, LocalPlayer player, Vec3 at, float partial, float beat) {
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

        double since = ReveReveil.since((ReveClient.dreamAge() + partial) / 20.0D);
        float agitated = ReveReveil.ramp(since, 2.0D, 3.5D);
        float doggy = ReveReveil.ramp(since, 3.8D, 4.8D);
        float windmill = ReveReveil.ramp(since, 6.2D, 7.0D);
        m = Mth.lerp(agitated, m, 1.0F);                        // nage de plus en plus agitée
        tilt = Mth.lerp(doggy, Mth.lerp(agitated, tilt, 45.0F), 28.0F);
        tilt = Mth.lerp(windmill, tilt, 4.0F);                  // debout, à pédaler dans le vide

        animate(model, time, phase, m, tilt, lookPitch);
        if (doggy > 0.0F) paddle(model, time, doggy);
        if (windmill > 0.0F) windmill(model, time, windmill);
        dress(model);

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
        // Une lumière un peu froide, qui monte au blanc quand l'étoile bat.
        float lit = Math.min(1.0F, beat);
        int color = 0xFF000000 | (int) Mth.lerp(lit, 0xC8, 0xFF) << 16 | (int) Mth.lerp(lit, 0xD4, 0xFF) << 8 | 0xFF;
        model.renderToBuffer(pose, out, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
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

    }

    /** La nage du petit chien : mains devant, qui moulinent vite et court. */
    private static void paddle(PlayerModel<AbstractClientPlayer> model, float time, float weight) {
        float beat = time * 0.85F;
        blend(model.rightArm, -1.45F + Mth.sin(beat) * 0.55F, 0.10F + Mth.cos(beat) * 0.18F, weight);
        blend(model.leftArm, -1.45F - Mth.sin(beat) * 0.55F, -0.10F + Mth.cos(beat) * 0.18F, weight);
        blend(model.rightLeg, -0.35F - Mth.sin(beat) * 0.6F, 0.08F, weight);
        blend(model.leftLeg, -0.35F + Mth.sin(beat) * 0.6F, -0.08F, weight);
        blend(model.head, -0.45F, 0.0F, weight);
    }

    /** La panique : les bras font des tours complets et les jambes courent dans le vide. */
    private static void windmill(PlayerModel<AbstractClientPlayer> model, float time, float weight) {
        float turn = time * 0.95F;
        blend(model.rightArm, -turn, 0.45F, weight);
        blend(model.leftArm, -turn + Mth.PI * 0.8F, -0.45F, weight);
        blend(model.rightLeg, Mth.sin(time * 1.05F) * 1.15F, 0.14F, weight);
        blend(model.leftLeg, -Mth.sin(time * 1.05F) * 1.15F, -0.14F, weight);
        blend(model.head, 0.55F * Mth.sin(time * 0.22F), Mth.sin(time * 0.7F) * 0.25F, weight);
    }

    /** Passe d'une pose à l'autre par le plus court chemin, sans faire tourner le membre à l'envers. */
    private static void blend(ModelPart part, float x, float z, float weight) {
        float turn = x - part.xRot;
        turn -= Mth.TWO_PI * Math.round(turn / Mth.TWO_PI);
        part.xRot += turn * weight;
        part.zRot += (z - part.zRot) * weight;
    }

    /** La deuxième couche du skin suit les membres. */
    private static void dress(PlayerModel<AbstractClientPlayer> model) {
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

    private static double smooth(double u) {
        u = Mth.clamp(u, 0.0D, 1.0D);
        return u * u * (3.0D - 2.0D * u);
    }
}
