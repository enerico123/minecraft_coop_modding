package com.enerico.horloge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Rendu de l'horloge geante (echelle x75 : rayon ~70 blocs, soit ~140 blocs de diametre, face au sol). */
public class HorlogeRenderer extends EntityRenderer<HorlogeEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, "textures/entity/horloge.png");
    private static final float MODEL_SCALE = 75.0F;

    private final HorlogeModel model;

    public HorlogeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
        this.model = new HorlogeModel(context.bakeLayer(HorlogeModel.LAYER_LOCATION));
    }

    @Override
    public void render(HorlogeEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        model.setAngles(-entity.bigHandAngle(partialTick), -entity.smallHandAngle(partialTick));

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F)); // couchee face au sol
        pose.scale(-MODEL_SCALE, -MODEL_SCALE, MODEL_SCALE);
        model.root().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();

        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    /** Empeche la disparition de l'horloge quand son centre sort du champ de vision. */
    @Override
    public boolean shouldRender(HorlogeEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public ResourceLocation getTextureLocation(HorlogeEntity entity) {
        return TEXTURE;
    }
}
