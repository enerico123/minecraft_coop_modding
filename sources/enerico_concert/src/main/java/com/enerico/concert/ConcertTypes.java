package com.enerico.concert;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderType;

/**
 * Les « pinceaux » du concert : de la couleur pure (pas de texture, pas de shader maison),
 * mélangée de trois façons. Hérite de RenderType seulement pour accéder aux états protégés.
 */
final class ConcertTypes extends RenderType {
    private ConcertTypes() {
        super("enerico_concert", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
                () -> {}, () -> {});
    }

    /** La lumière s'ajoute à l'image : les faisceaux brillent et se cumulent. */
    private static final TransparencyStateShard ADDITIF = new TransparencyStateShard("enerico_concert_additif",
            () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            },
            () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    /** L'image est multipliée par la couleur : sert à assombrir le monde comme une salle de concert. */
    private static final TransparencyStateShard MULTIPLIE = new TransparencyStateShard("enerico_concert_multiplie",
            () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.SRC_COLOR);
            },
            () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    /** Assombrit tout ce qui est déjà dessiné (plein écran, sans test de profondeur). */
    static final RenderType ASSOMBRIR = create("enerico_concert_assombrir", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 256, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(MULTIPLIE)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    /** La scène elle-même : couleurs pleines, cachées par les blocs devant elles. */
    static final RenderType SOLIDE = create("enerico_concert_solide", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 4096, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .createCompositeState(false));

    /** Faisceaux, halos, écran : additif, caché par les blocs, sans écrire la profondeur. */
    static final RenderType LUMIERE = create("enerico_concert_lumiere", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1 << 18, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(ADDITIF)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    /** Éclairs sur tout l'écran (stroboscopes). */
    static final RenderType ECRAN = create("enerico_concert_ecran", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 256, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(ADDITIF)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
}
