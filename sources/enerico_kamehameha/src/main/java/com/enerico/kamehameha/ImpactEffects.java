package com.enerico.kamehameha;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Compléments : débris du bloc touché, et flash à l'écran du lanceur au moment du tir. */
@EventBusSubscriber(modid = EnericoKamehameha.MOD_ID, value = Dist.CLIENT)
public class ImpactEffects {
    private static final float FLASH_TICKS = 9.0F;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        if (level == null || Minecraft.getInstance().isPaused()) return;
        for (AbstractClientPlayer player : level.players()) {
            int ticks = ClientCasts.ticks(player.getUUID());
            if (ticks < Timeline.FIRE) continue;
            HitResult hit = Beam.trace(player, 1.0F, ticks);
            if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) continue;
            var state = level.getBlockState(block.getBlockPos());
            Vec3 normal = Vec3.atLowerCornerOf(block.getDirection().getNormal());
            Vec3 at = hit.getLocation().add(normal.scale(0.2));
            var debris = new BlockParticleOption(ParticleTypes.BLOCK, state);
            for (int i = 0; i < 6; i++) {
                level.addParticle(debris, true,
                        at.x + level.random.nextGaussian() * 0.5,
                        at.y + level.random.nextGaussian() * 0.5,
                        at.z + level.random.nextGaussian() * 0.5,
                        normal.x, normal.y + 0.5, normal.z);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int ticks = ClientCasts.ticks(player.getUUID());
        if (ticks < Timeline.FIRE) return;
        float age = ticks - Timeline.FIRE + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (age >= FLASH_TICKS) return;
        int alpha = (int) (170 * Mth.clamp(1.0F - age / FLASH_TICKS, 0, 1));
        var gui = event.getGuiGraphics();
        gui.fill(0, 0, gui.guiWidth(), gui.guiHeight(), (alpha << 24) | 0xD8F6FF);
    }
}
