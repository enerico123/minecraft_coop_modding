package com.enerico.horloge;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Modele en code de l'horloge (cadran, fond, 12 reperes, moyeu et deux aiguilles).
 * Texture 128x128 divisee en 4 carres de 64x64 :
 *  - (0, 0)   : ardoise sombre (cadran)
 *  - (64, 0)  : ivoire (fond du cadran)
 *  - (0, 64)  : or (reperes, moyeu, petite aiguille)
 *  - (64, 64) : rouge sombre (grande aiguille)
 */
public final class HorlogeModel {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, "horloge"), "main");

    private final ModelPart root;
    private final ModelPart bigHand;
    private final ModelPart smallHand;

    public HorlogeModel(ModelPart root) {
        this.root = root;
        this.bigHand = root.getChild("big_hand");
        this.smallHand = root.getChild("small_hand");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Fond du cadran (6 bandes pivotées formant un disque plein a 12 cotes)
        PartDefinition face = root.addOrReplaceChild("face", CubeListBuilder.create(), PartPose.ZERO);
        for (int i = 0; i < 6; i++) {
            float angle = i * (Mth.PI / 6.0F);
            face.addOrReplaceChild("face_" + i,
                    CubeListBuilder.create()
                            .texOffs(64, 0)
                            .addBox(-3.9F, -14.2F, -0.5F, 7.8F, 28.4F, 1.0F),
                    PartPose.rotation(0.0F, 0.0F, angle));
        }

        // Bordure exterieure (12 segments formant un cercle de rayon 15 px = 30 blocs, soit 60 blocs de diametre)
        PartDefinition rim = root.addOrReplaceChild("rim", CubeListBuilder.create(), PartPose.ZERO);
        for (int i = 0; i < 12; i++) {
            float angle = i * (Mth.TWO_PI / 12.0F);
            rim.addOrReplaceChild("rim_" + i,
                    CubeListBuilder.create()
                            .texOffs(0, 0)
                            .addBox(-4.2F, -15.2F, -1.1F, 8.4F, 1.5F, 2.2F),
                    PartPose.rotation(0.0F, 0.0F, angle));
        }

        // 12 reperes horaires en or (les deux faces pour qu'elle reste lisible des deux cotes)
        PartDefinition markers = root.addOrReplaceChild("markers", CubeListBuilder.create(), PartPose.ZERO);
        for (int i = 0; i < 12; i++) {
            float angle = i * (Mth.TWO_PI / 12.0F);
            boolean major = (i % 3 == 0);
            float w = major ? 0.9F : 0.55F;
            float h = major ? 2.4F : 1.5F;
            markers.addOrReplaceChild("marker_" + i,
                    CubeListBuilder.create()
                            .texOffs(0, 64)
                            .addBox(-w * 0.5F, -13.3F, -0.85F, w, h, 1.7F),
                    PartPose.rotation(0.0F, 0.0F, angle));
        }

        // Moyeu central
        root.addOrReplaceChild("hub",
                CubeListBuilder.create()
                        .texOffs(0, 64)
                        .addBox(-1.1F, -1.1F, -1.3F, 2.2F, 2.2F, 2.6F),
                PartPose.ZERO);

        // Petite aiguille (heures)
        root.addOrReplaceChild("small_hand",
                CubeListBuilder.create()
                        .texOffs(0, 64)
                        .addBox(-0.55F, -7.8F, -1.15F, 1.1F, 9.0F, 2.3F),
                PartPose.ZERO);

        // Grande aiguille (principale, devant)
        root.addOrReplaceChild("big_hand",
                CubeListBuilder.create()
                        .texOffs(64, 64)
                        .addBox(-0.4F, -12.2F, -1.25F, 0.8F, 13.8F, 2.5F),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 128, 128);
    }

    public void setAngles(float bigAngle, float smallAngle) {
        this.bigHand.zRot = bigAngle;
        this.smallHand.zRot = smallAngle;
    }

    public ModelPart root() {
        return root;
    }
}
