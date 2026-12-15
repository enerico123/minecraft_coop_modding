package com.enerico.horloge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Phase 3 côté serveur. Le vrai corps ne bouge pas : il est seulement intouchable et immobile pendant
 * que le client montre le vide. Au réveil, il retombe de quelques blocs.
 * La position d'origine est aussi écrite dans les données du joueur, pour le rendre à la réalité
 * après une déconnexion, un redémarrage ou un plantage.
 */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID)
public final class Reve {
    /** Marqueur sur un attribut (sans effet) : Minecraft l'envoie à tous les clients. */
    private static final ResourceLocation MARKER =
            ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, "reve");
    private static final ResourceLocation KO_MARKER = ResourceLocation.fromNamespaceAndPath("enerico_ko", "ko");
    private static final String TAG = "enerico_horloge_reve";

    private static final int WAKE_HEIGHT = 5;
    private static final float MIN_DAMAGE = 2.0F;          // 1 cœur
    private static final float MAX_DAMAGE = 4.0F;          // 2 cœurs
    private static final float HEALTH_FLOOR = 4.0F;        // la chute ne descend jamais sous 2 cœurs
    private static final int MAX_FALL_TICKS = 100;

    private static final class Dormeur {
        Vec3 origin;
        int age, food;
        float saturation;
    }

    private static final class Chute {
        double startY;
        int ticks;
    }

    private static final Map<UUID, Dormeur> DORMEURS = new HashMap<>();
    private static final Map<UUID, Chute> CHUTES = new HashMap<>();

    private Reve() {}

    /** Valable des deux côtés (le client reconnaît ainsi les rêveurs). */
    static boolean isDreaming(Player player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.hasModifier(MARKER);
    }

    static boolean isEmpty() {
        return DORMEURS.isEmpty() && CHUTES.isEmpty();
    }

    static void commencer(ServerPlayer player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null || !player.isAlive() || player.isSpectator() || speed.hasModifier(KO_MARKER)
                || DORMEURS.containsKey(player.getUUID())) return;

        player.stopRiding();
        if (player.isSleeping()) player.stopSleeping();
        if (player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
        CHUTES.remove(player.getUUID());

        Dormeur dormeur = new Dormeur();
        dormeur.origin = ground(player);
        dormeur.food = player.getFoodData().getFoodLevel();
        dormeur.saturation = player.getFoodData().getSaturationLevel();
        DORMEURS.put(player.getUUID(), dormeur);
        save(player, dormeur.origin);
        speed.addOrUpdateTransientModifier(new AttributeModifier(MARKER, 0.0D, AttributeModifier.Operation.ADD_VALUE));
        dropAggro(player);
    }

    /** Un rêve commencé en plein saut est posé au sol, sinon le joueur resterait suspendu en l'air. */
    private static Vec3 ground(ServerPlayer player) {
        Vec3 here = player.position();
        if (player.onGround() || player.isInWater()) return here;
        for (double down = 0.25D; down <= 64.0D; down += 0.25D) {
            if (!isFree(player, here.add(0.0D, -down, 0.0D))) return here.add(0.0D, -down + 0.25D, 0.0D);
        }
        return here;
    }

    private static boolean isFree(ServerPlayer player, Vec3 at) {
        return player.level().noCollision(player, player.getDimensions(Pose.STANDING).makeBoundingBox(at));
    }

    /** Un tick de rêve ; « duration » : moment du réveil, en ticks. */
    static void tick(MinecraftServer server, int duration) {
        for (UUID id : DORMEURS.keySet().toArray(UUID[]::new)) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            Dormeur dormeur = DORMEURS.get(id);
            if (player == null) {
                DORMEURS.remove(id);
                continue;
            }
            if (++dormeur.age >= duration) {
                reveiller(player);
                continue;
            }
            if (player.position().distanceToSqr(dormeur.origin) > 0.25D) {
                player.connection.teleport(dormeur.origin.x, dormeur.origin.y, dormeur.origin.z,
                        player.getYRot(), player.getXRot());
            }
            player.fallDistance = 0.0F;
            player.getFoodData().setFoodLevel(dormeur.food);
            player.getFoodData().setSaturation(dormeur.saturation);
            player.setAirSupply(player.getMaxAirSupply());
            player.clearFire();
            PacketDistributor.sendToPlayer(player, new RevePayload(dormeur.age));
        }

        for (UUID id : CHUTES.keySet().toArray(UUID[]::new)) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            Chute chute = CHUTES.get(id);
            if (player == null) {
                CHUTES.remove(id);
                continue;
            }
            chute.ticks++;
            boolean fallen = player.getY() < chute.startY - 0.5D || chute.ticks > 20;
            if (chute.ticks >= MAX_FALL_TICKS
                    || (chute.ticks > 5 && fallen && (player.onGround() || player.isInWater()))) {
                atterrir(player);
            }
        }
    }

    private static void reveiller(ServerPlayer player) {
        Dormeur dormeur = DORMEURS.remove(player.getUUID());
        unmark(player);
        Vec3 spot = wakeSpot(player, dormeur.origin);
        player.connection.teleport(spot.x, spot.y, spot.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;
        Chute chute = new Chute();
        chute.startY = spot.y;
        CHUTES.put(player.getUUID(), chute);
    }

    /** Jusqu'à 5 blocs au-dessus sans traverser de plafond ; sinon la place libre la plus proche. */
    private static Vec3 wakeSpot(ServerPlayer player, Vec3 origin) {
        if (isFree(player, origin)) {
            Vec3 spot = origin;
            for (double up = 0.5D; up <= WAKE_HEIGHT; up += 0.5D) {
                if (!isFree(player, origin.add(0.0D, up, 0.0D))) break;
                spot = origin.add(0.0D, up, 0.0D);
            }
            return spot;
        }
        for (int r = 1; r <= 8; r++) {
            for (int dy = 0; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        Vec3 spot = origin.add(dx, dy, dz);
                        if (isFree(player, spot)) return spot;
                    }
                }
            }
        }
        return origin;
    }

    /** Les dégâts sont appliqués à la main : ni armure ni autre mod ne peut les rendre mortels. */
    private static void atterrir(ServerPlayer player) {
        CHUTES.remove(player.getUUID());
        player.getPersistentData().remove(TAG);
        player.fallDistance = 0.0F;
        if (!player.getAbilities().invulnerable) {
            float wanted = MIN_DAMAGE + player.getRandom().nextFloat() * (MAX_DAMAGE - MIN_DAMAGE);
            float damage = Math.min(wanted, player.getHealth() - HEALTH_FLOOR);
            if (damage > 0.0F) player.setHealth(player.getHealth() - damage);
        }
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_BIG_FALL,
                SoundSource.PLAYERS, 1.0F, 0.8F);
    }

    /** La touche « passer » : on saute directement au réveil. */
    static void avancer(UUID id, int age) {
        Dormeur dormeur = DORMEURS.get(id);
        if (dormeur != null) dormeur.age = Math.max(dormeur.age, age);
    }

    static void avancerTous(int age) {
        DORMEURS.keySet().forEach(id -> avancer(id, age));
    }

    /** Commande de test : place tous les rêveurs à un instant précis (en avant comme en arrière). */
    static void placer(int age) {
        DORMEURS.values().forEach(dormeur -> dormeur.age = age);
    }

    static boolean hasSleepers() {
        return !DORMEURS.isEmpty();
    }

    /** Arrête tout proprement, sans chute (une autre scène est relancée). */
    static void annuler(MinecraftServer server) {
        for (UUID id : DORMEURS.keySet().toArray(UUID[]::new)) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) restaurer(player);
        }
        DORMEURS.clear();
        CHUTES.clear();
    }

    private static void save(ServerPlayer player, Vec3 origin) {
        CompoundTag tag = new CompoundTag();
        tag.putString("monde", player.level().dimension().location().toString());
        tag.putDouble("x", origin.x);
        tag.putDouble("y", origin.y);
        tag.putDouble("z", origin.z);
        player.getPersistentData().put(TAG, tag);
    }

    private static void unmark(ServerPlayer player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(MARKER);
    }

    /** Remet le joueur où il s'est endormi, sans dégâts. */
    private static void restaurer(ServerPlayer player) {
        unmark(player);
        CompoundTag tag = player.getPersistentData().getCompound(TAG);
        player.getPersistentData().remove(TAG);
        if (!tag.contains("monde")) return;
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("monde")));
        ServerLevel level = player.server.getLevel(key);
        if (level == null) return;
        player.teleportTo(level, tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"),
                player.getYRot(), player.getXRot());
        player.fallDistance = 0.0F;
    }

    private static boolean isProtected(Player player) {
        return DORMEURS.containsKey(player.getUUID()) || CHUTES.containsKey(player.getUUID());
    }

    private static void dropAggro(ServerPlayer player) {
        for (Mob mob : player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48),
                m -> m.getTarget() == player)) {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
        }
    }

    // ---- Intouchable ----

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isProtected(player)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer player && isProtected(player)) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    // ---- Un dormeur ne fait rien ----

    private static void block(ICancellableEvent event, Player player) {
        if (isDreaming(player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        block(event, event.getEntity());
    }

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        block(event, event.getEntity());
    }

    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        block(event, event.getEntity());
    }

    @SubscribeEvent
    public static void onUseEntity(PlayerInteractEvent.EntityInteract event) {
        block(event, event.getEntity());
    }

    @SubscribeEvent
    public static void onHitBlock(PlayerInteractEvent.LeftClickBlock event) {
        block(event, event.getEntity());
    }

    // ---- Personne ne reste bloqué ----

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getPersistentData().contains(TAG)
                && !player.isDeadOrDying()) {
            restaurer(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DORMEURS.remove(player.getUUID());
        CHUTES.remove(player.getUUID());
        unmark(player);       // la sauvegarde reste : le joueur sera replacé à sa reconnexion
    }

    /** /kill ou le vide : le rêve s'arrête là. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isProtected(player)) {
            DORMEURS.remove(player.getUUID());
            CHUTES.remove(player.getUUID());
            unmark(player);
            player.getPersistentData().remove(TAG);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DORMEURS.clear();
        CHUTES.clear();
    }
}
