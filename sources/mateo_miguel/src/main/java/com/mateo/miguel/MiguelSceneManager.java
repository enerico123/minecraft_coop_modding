package com.mateo.miguel;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = MateoMiguelMod.MODID)
public final class MiguelSceneManager {
    private static final int DURATION = 200;
    private static final Map<UUID, SceneState> ACTIVE = new HashMap<>();

    private MiguelSceneManager() {}

    public static void start(ServerLevel level, Player target) {
        stopMusic(level);
        ACTIVE.put(target.getUUID(), new SceneState(level, target.getUUID(), DURATION));
        target.addEffect(new MobEffectInstance(ModEffects.MIGUEL_CAMERA, DURATION, 0, false, false, false));
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                ModSounds.MIGUEL_MUSIC.get(), SoundSource.RECORDS, 1.0F, 1.0F);
    }

    private static void stopMusic(ServerLevel level) {
        ClientboundStopSoundPacket packet = new ClientboundStopSoundPacket(
                ModSounds.MIGUEL_MUSIC.getId(), SoundSource.RECORDS
        );
        level.getServer().getPlayerList().broadcastAll(packet);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Iterator<Map.Entry<UUID, SceneState>> iterator = ACTIVE.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<UUID, SceneState> entry = iterator.next();
            SceneState state = entry.getValue();
            Player target = state.level.getPlayerByUUID(entry.getKey());

            if (target == null || !target.isAlive() || state.ticksLeft <= 0) {
                if (target != null) {
                    target.removeEffect(ModEffects.MIGUEL_CAMERA);
                }
                iterator.remove();
                if (ACTIVE.isEmpty()) {
                    stopMusic(state.level);
                }
                continue;
            }

            state.tick(target);
            state.ticksLeft--;
        }
    }

    private static final class SceneState {
        private final ServerLevel level;
        private final UUID targetId;
        private int ticksLeft;
        private int tick;

        private SceneState(ServerLevel level, UUID targetId, int duration) {
            this.level = level;
            this.targetId = targetId;
            this.ticksLeft = duration;
        }

        private void tick(Player target) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 10, false, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 3, false, false, false));

            double shake = (tick % 2 == 0) ? 3.5D : -3.5D;
            target.setYRot((float) (target.getYRot() + shake));
            target.setYHeadRot(target.getYRot());
            target.setDeltaMovement(0.0D, Math.min(0.0D, target.getDeltaMovement().y), 0.0D);
            target.hurtMarked = true;

            DustParticleOptions brown = new DustParticleOptions(new Vector3f(0.35F, 0.20F, 0.08F), 1.2F);
            level.sendParticles(brown, target.getX(), target.getY() + 0.15D, target.getZ(),
                    18, 0.55D, 0.15D, 0.55D, 0.0D);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    target.getX(), target.getY() + 0.2D, target.getZ(),
                    6, 0.4D, 0.1D, 0.4D, 0.01D);

            if (tick % 12 == 0) {
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        ModSounds.FART.get(), SoundSource.PLAYERS,
                        1.0F, 0.75F + level.random.nextFloat() * 0.5F);
            }

            if (tick % 25 == 0) {
                target.displayClientMessage(net.minecraft.network.chat.Component.literal("Miguel..."), true);
            }

            tick++;
        }
    }
}
