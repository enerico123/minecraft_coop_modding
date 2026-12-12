package com.enerico.kamehameha;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Déclenchement par le chat, délai d'attente et déroulé de la séquence (côté serveur). */
@EventBusSubscriber(modid = EnericoKamehameha.MOD_ID)
public class KameSequence {
    /** « ka » puis encore au moins deux « a » (KAAA, kaaaa, KaAaA...), ponctuation finale tolérée. */
    private static final Pattern SHOUT = Pattern.compile("\\s*ka{3,}[\\s!.…]*", Pattern.CASE_INSENSITIVE);

    private static final ResourceLocation SOUND =
            ResourceLocation.fromNamespaceAndPath(EnericoKamehameha.MOD_ID, "kamehameha");

    private static final Map<UUID, Integer> CASTS = new HashMap<>();      // ticks écoulés
    private static final Map<UUID, BeamDamage> BEAMS = new HashMap<>();  // effets du faisceau
    private static final Map<UUID, Integer> READY_AT = new HashMap<>();   // tick serveur

    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        if (!SHOUT.matcher(event.getRawText()).matches()) return;
        ServerPlayer player = event.getPlayer();
        // Le message n'est pas annulé : il s'affiche normalement pour tout le monde.
        player.server.execute(() -> tryStart(player));
    }

    private static void tryStart(ServerPlayer player) {
        if (!player.getItemInHand(InteractionHand.MAIN_HAND).is(EnericoKamehameha.ORB)) return;
        if (!player.isAlive() || player.isSpectator() || Casting.isKo(player)) return;
        if (CASTS.containsKey(player.getUUID())) return;

        int now = player.server.getTickCount();
        int wait = READY_AT.getOrDefault(player.getUUID(), 0) - now;
        if (wait > 0) {
            player.displayClientMessage(
                    Component.literal("Ton énergie se recharge (" + (wait / 20 + 1) + " s)"), true);
            return;
        }

        READY_AT.put(player.getUUID(), now + Timeline.COOLDOWN);
        CASTS.put(player.getUUID(), 0);
        freeze(player, Attributes.MOVEMENT_SPEED);
        freeze(player, Attributes.JUMP_STRENGTH);
        player.setSprinting(false);
        // Un seul son pour toute la séquence, attaché au lanceur.
        player.level().playSound(null, player,
                SoundEvent.createFixedRangeEvent(SOUND, Timeline.SOUND_RANGE), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Integer elapsed = CASTS.get(player.getUUID());
        if (elapsed == null) return;

        if (Casting.isKo(player) || !player.isAlive()) {
            stop(player, true);
            return;
        }
        int tick = elapsed + 1;
        if (tick >= Timeline.END) {
            stop(player, false);
            return;
        }
        CASTS.put(player.getUUID(), tick);
        if (tick >= Timeline.FIRE) {
            BEAMS.computeIfAbsent(player.getUUID(), id -> new BeamDamage()).tick(player, tick);
        }

        if (tick >= Timeline.BALL_START && tick % 3 == 0) LightTrail.update(player, tick);
    }

    /** Fin de la séquence ; interrupted = K.O., mort ou déconnexion (le son est alors coupé). */
    private static void stop(ServerPlayer player, boolean interrupted) {
        if (CASTS.remove(player.getUUID()) == null) return;
        BEAMS.remove(player.getUUID());
        LightTrail.clear(player);
        unfreeze(player, Attributes.MOVEMENT_SPEED);
        unfreeze(player, Attributes.JUMP_STRENGTH);
        // Couper le son coupe tous les kamehameha : on ne le fait que si personne d'autre n'en lance un.
        if (interrupted && CASTS.isEmpty()) {
            var packet = new ClientboundStopSoundPacket(SOUND, SoundSource.PLAYERS);
            for (ServerPlayer other : List.copyOf(player.server.getPlayerList().getPlayers())) {
                other.connection.send(packet);
            }
        }
    }

    private static void freeze(ServerPlayer player, Holder<Attribute> attribute) {
        var instance = player.getAttribute(attribute);
        if (instance != null && !instance.hasModifier(Casting.MARKER)) {
            instance.addTransientModifier(new AttributeModifier(
                    Casting.MARKER, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void unfreeze(ServerPlayer player, Holder<Attribute> attribute) {
        var instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(Casting.MARKER);
    }

    // ---- Pendant la séquence, les mains sont occupées ----
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (Casting.isCasting(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (Casting.isCasting(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (Casting.isCasting(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (Casting.isCasting(event.getEntity())) event.setCanceled(true);
    }

    // ---- Interruptions ----
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) stop(player, true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) stop(player, true);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        CASTS.clear();
        BEAMS.clear();
        READY_AT.clear();
    }
}
