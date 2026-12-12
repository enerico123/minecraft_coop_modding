package com.enerico.divinite;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Entity;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.LightTexture;

/** Dessine la divinité avec le modèle du joueur (bras larges) et notre texture. */
public class DivineRenderer extends EntityRenderer<DivineEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(EnericoDivinite.MOD_ID, "textures/entity/divinite.png");

    private final ModelPart model;

    public DivineRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = context.bakeLayer(ModelLayers.PLAYER);
        // Parties propres au joueur (oreilles de Deadmau5, cape) : pas sur la divinité.
        model.getChild("ear").visible = false;
        model.getChild("cloak").visible = false;
    }

    @Override
    public void render(DivineEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        poseHead(entity, yaw, partialTick);
        poseArms(entity.armSpread(partialTick));
        if (!entity.isLeaving()) renderBeam(entity, partialTick, pose, buffers);

        pose.pushPose();
        if (entity.isLanded()) { // léger flottement
            pose.translate(0.0, Math.sin((entity.tickCount + partialTick) * 0.08) * 0.08, 0.0);
        }
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        pose.scale(-1.0F, -1.0F, 1.0F);      // les modèles de Minecraft sont à l'envers
        pose.translate(0.0F, -1.501F, 0.0F);
        // FULL_BRIGHT : elle brille, même la nuit.
        model.render(pose, buffers.getBuffer(RenderType.entityTranslucent(TEXTURE)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    /** Rayon de lumière doré, du sol vers le ciel (le même dessin que celui d'une balise). */
    private void renderBeam(DivineEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        pose.pushPose();
        double toGround = entity.groundHeight() - entity.getPosition(partialTick).y;
        pose.translate(-0.5, toGround, -0.5); // le dessin de la balise se centre sur +0,5
        // Coeur quasi invisible (0.01) pour ne pas cacher la divinité, halo large autour.
        BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partialTick, 1.0F,
                entity.level().getGameTime(), 0, 64, 0xFFFFD24A, 0.01F, 0.9F);
        pose.popPose();
    }

    /** Sans ça, le rayon disparaîtrait dès que la divinité sort de l'écran. */
    @Override
    public boolean shouldRender(DivineEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    /** La tête suit le joueur qui l'a invoquée (dans les limites d'un cou normal). */
    private void poseHead(DivineEntity entity, float bodyYaw, float partialTick) {
        float headYaw = 0.0F;
        float headPitch = 0.0F;
        Entity target = entity.invoker();
        if (target != null) {
            Vec3 look = target.getEyePosition(partialTick)
                    .subtract(entity.getPosition(partialTick).add(0.0, 1.62, 0.0));
            float yawToTarget = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90.0F;
            headYaw = Mth.clamp(Mth.wrapDegrees(yawToTarget - bodyYaw), -80.0F, 80.0F);
            float pitch = (float) -(Mth.atan2(look.y, look.horizontalDistance()) * Mth.RAD_TO_DEG);
            headPitch = Mth.clamp(pitch, -60.0F, 60.0F);
        }
        ModelPart head = model.getChild("head");
        head.yRot = headYaw * Mth.DEG_TO_RAD;
        head.xRot = headPitch * Mth.DEG_TO_RAD;
        model.getChild("hat").copyFrom(head);
    }

    /** Bras tendus sur les côtés, légèrement vers l'avant ; progress va de 0 à 1. */
    private void poseArms(float progress) {
        pose(model.getChild("right_arm"), model.getChild("right_sleeve"), 1.35F * progress, -0.35F * progress);
        pose(model.getChild("left_arm"), model.getChild("left_sleeve"), -1.35F * progress, -0.35F * progress);
    }

    private static void pose(ModelPart arm, ModelPart sleeve, float zRot, float xRot) {
        arm.zRot = zRot;
        arm.xRot = xRot;
        sleeve.copyFrom(arm);
    }

    @Override
    public ResourceLocation getTextureLocation(DivineEntity entity) {
        return TEXTURE;
    }
}
