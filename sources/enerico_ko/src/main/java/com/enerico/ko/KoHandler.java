package com.enerico.ko;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Étape 1 : mort -> état KO (15 s) -> vraie mort.
 * L'état KO est stocké côté serveur : UUID du joueur -> ticks restants (20 ticks = 1 s).
 */
@EventBusSubscriber(modid = EnericoKo.MOD_ID)
public class KoHandler {
    public static final int KO_TICKS = 15 * 20;

    private static final Map<UUID, Integer> KO = new HashMap<>();

    /**
     * Marqueur d'état KO. Les attributs sont synchronisés par Minecraft vers tous les clients :
     * c'est ce modificateur qui permet à chaque client de savoir qu'un joueur est KO (voir KoClient),
     * sans avoir besoin d'un paquet réseau personnalisé.
     */
    public static final ResourceLocation KO_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(EnericoKo.MOD_ID, "ko");

    public static boolean hasKoMarker(Player player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(KO_MODIFIER_ID);
    }

    private static void applyKoMarker(ServerPlayer player) {
        // -80 % de vitesse, et impossible de sauter. "Transient" = non sauvegardé avec le joueur.
        addModifier(player, Attributes.MOVEMENT_SPEED, -0.8);
        addModifier(player, Attributes.JUMP_STRENGTH, -1.0);
    }

    private static void removeKoMarker(ServerPlayer player) {
        removeModifier(player, Attributes.MOVEMENT_SPEED);
        removeModifier(player, Attributes.JUMP_STRENGTH);
    }

    private static void addModifier(ServerPlayer player, Holder<Attribute> attribute, double amount) {
        var instance = player.getAttribute(attribute);
        if (instance != null && !instance.hasModifier(KO_MODIFIER_ID)) {
            instance.addTransientModifier(new AttributeModifier(
                    KO_MODIFIER_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void removeModifier(ServerPlayer player, Holder<Attribute> attribute) {
        var instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(KO_MODIFIER_ID);
    }

    /**
     * Le temps restant est aussi écrit dans les données persistantes du joueur (sauvegardées avec lui).
     * Ainsi un KO survit à une déconnexion, à un kick de redéploiement ou à un crash du serveur.
     */
    private static final String SAVE_TAG = "enerico_ko_left";

    private static void saveState(ServerPlayer player, int left) {
        player.getPersistentData().putInt(SAVE_TAG, left);
    }

    private static void clearState(ServerPlayer player) {
        player.getPersistentData().remove(SAVE_TAG);
    }

    // ---- Abandon volontaire : maintenir Shift 3 s ----
    public static final int ABANDON_TICKS = 3 * 20;
    private static final Map<UUID, Integer> ABANDON = new HashMap<>();

    /** Joue un son de ce mod (déclaré dans assets/enerico_ko/sounds.json), audible autour du joueur. */
    private static void playSound(ServerPlayer player, String name) {
        var event = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(EnericoKo.MOD_ID, name));
        player.level().playSound(null, player.blockPosition(), event, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    private static void broadcast(ServerPlayer player, String text) {
        player.server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }

    public static boolean isKo(ServerPlayer player) {
        return KO.containsKey(player.getUUID());
    }

    /** Dégâts mortels -> on les annule et on met le joueur KO. Pendant le KO, plus aucun dégât. */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        // /kill, le vide, etc. : mort directe (choix du projet).
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        if (isKo(player)) {
            event.setCanceled(true);
            return;
        }

        if (player.getHealth() - event.getAmount() <= 0) {
            event.setCanceled(true);
            player.setHealth(1.0F);
            KO.put(player.getUUID(), KO_TICKS);
            saveState(player, KO_TICKS);
            applyKoMarker(player);
            dropAggro(player);
            playSound(player, "ko");
            broadcast(player, player.getGameProfile().getName() + " est K.O. !");
        }
    }

    // ---- Réanimation : maintenir le clic droit sur le joueur KO ----------------------------

    public static final int REVIVE_TICKS = 3 * 20;
    /** Maintenir le clic droit relance l'interaction toutes les ~4 ticks ; au-delà de ce trou, on considère que c'est relâché. */
    private static final int MAX_GAP_TICKS = 8;

    /** Une réanimation en cours : qui est soigné, depuis quand, et dernier tick de clic. */
    private record Rescue(UUID target, long startTick, long lastTick) {}

    private static final Map<UUID, Rescue> RESCUES = new HashMap<>();

    @SubscribeEvent
    public static void onInteractEntity(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer rescuer)) return;

        // Un joueur KO ne peut rien faire.
        if (isKo(rescuer)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }

        if (!(event.getTarget() instanceof ServerPlayer victim) || !isKo(victim)) return;
        // Les deux mains déclenchent l'événement : on ne compte que la main principale.
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;

        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);

        long now = rescuer.serverLevel().getGameTime();
        Rescue current = RESCUES.get(rescuer.getUUID());
        if (current == null || !current.target().equals(victim.getUUID()) || now - current.lastTick() > MAX_GAP_TICKS) {
            current = new Rescue(victim.getUUID(), now, now); // nouvelle réanimation
        }
        current = new Rescue(current.target(), current.startTick(), now);
        RESCUES.put(rescuer.getUUID(), current);

        long progress = now - current.startTick();
        if (progress >= REVIVE_TICKS) {
            RESCUES.remove(rescuer.getUUID());
            revive(victim, rescuer);
        } else {
            int percent = (int) (progress * 100 / REVIVE_TICKS);
            rescuer.displayClientMessage(Component.literal("Réanimation : " + percent + " %"), true);
        }
    }

    /** Il revit avec 3 cœurs et peu de nourriture. */
    private static void revive(ServerPlayer victim, ServerPlayer rescuer) {
        KO.remove(victim.getUUID());
        clearState(victim);
        removeKoMarker(victim);
        victim.setPose(Pose.STANDING);
        victim.setHealth(6.0F); // 6 points de vie = 3 cœurs
        victim.getFoodData().setFoodLevel(6);
        victim.getFoodData().setSaturation(0.0F);
        ABANDON.remove(victim.getUUID());
        playSound(victim, "revive");
        broadcast(victim, victim.getGameProfile().getName() + " a été réanimé par " + rescuer.getGameProfile().getName() + " !");
    }

    /** Un joueur KO ne peut ni frapper, ni poser/casser de blocs, ni utiliser d'objets. */
    @SubscribeEvent
    public static void onKoAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && isKo(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onKoRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer p && isKo(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onKoRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer p && isKo(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onKoLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer p && isKo(p)) event.setCanceled(true);
    }

    /** Les monstres qui visaient déjà ce joueur lâchent leur cible. */
    private static void dropAggro(ServerPlayer player) {
        var box = player.getBoundingBox().inflate(40);
        for (Mob mob : player.serverLevel().getEntitiesOfClass(Mob.class, box, m -> m.getTarget() == player)) {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
        }
    }

    /** Aucun monstre ne peut choisir un joueur KO comme cible : il est ignoré. */
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer player && isKo(player)) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    /** Compte à rebours : une fois par tick et par joueur, côté serveur uniquement. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Integer left = KO.get(player.getUUID());
        if (left == null) return;

        if (left <= 1) {
            killForGood(player);
            return;
        }
        KO.put(player.getUUID(), left - 1);
        if (left % 20 == 0) saveState(player, left - 1); // filet de sécurité en cas de crash
        player.setPose(Pose.SWIMMING); // couché (le client fait pareil, voir KoClient)
        player.setSprinting(false);
        if (player.isShiftKeyDown()) {
            int held = ABANDON.merge(player.getUUID(), 1, Integer::sum);
            if (held >= ABANDON_TICKS) {
                broadcast(player, player.getGameProfile().getName() + " a abandonné.");
                killForGood(player);
                return;
            }
            player.displayClientMessage(Component.literal("Abandon : " + (held * 100 / ABANDON_TICKS) + " %"), true);
        } else {
            ABANDON.remove(player.getUUID());
            player.displayClientMessage(Component.literal("K.O. : " + (left / 20 + 1) + " s  (Shift 3 s = abandonner)"), true);
        }
    }

    /** Un joueur KO qui se déconnecte reste KO : on garde son temps restant, il le retrouvera à la reconnexion. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        RESCUES.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player && isKo(player)) {
            saveState(player, KO.get(player.getUUID()));
            KO.remove(player.getUUID());
            ABANDON.remove(player.getUUID());
            removeKoMarker(player);
        }
    }

    /** À la reconnexion, un joueur qui était KO l'est toujours, avec le temps qui lui restait. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var data = player.getPersistentData();
        if (!data.contains(SAVE_TAG) || player.isDeadOrDying()) return;
        KO.put(player.getUUID(), Math.max(data.getInt(SAVE_TAG), 20));
        applyKoMarker(player);
        player.sendSystemMessage(Component.literal("Tu es toujours K.O. !"));
    }

    /** Mort directe d'un joueur KO (vide, /kill...) : on efface son état pour qu'il ne le garde pas après réapparition. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            KO.remove(player.getUUID());
            ABANDON.remove(player.getUUID());
            clearState(player);
            removeKoMarker(player);
        }
    }

    private static void killForGood(ServerPlayer player) {
        KO.remove(player.getUUID());
        ABANDON.remove(player.getUUID());
        clearState(player);
        removeKoMarker(player);
        // genericKill contourne l'invulnérabilité : il n'est donc pas annulé plus haut.
        player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
    }
}
