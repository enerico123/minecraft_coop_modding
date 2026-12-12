package com.enerico.kamehameha;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Couches « additives » : chaque couche ajoute sa lumière à ce qui est derrière, d'où l'effet lumineux. */
public final class KameRenderTypes extends RenderType {
    public static final RenderType GLOW = additive("glow");
    public static final RenderType RAYS = additive("rays");
    public static final RenderType ENERGY = additive("energy");

    private static RenderType additive(String texture) {
        var location = ResourceLocation.fromNamespaceAndPath(
                EnericoKamehameha.MOD_ID, "textures/effect/" + texture + ".png");
        return create("enerico_kamehameha_" + texture, DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 1536, false, true,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new TextureStateShard(location, true, false))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
    }

    // Jamais instanciée : l'héritage sert seulement à accéder aux réglages de RenderType.
    private KameRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size,
                            boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }
}
