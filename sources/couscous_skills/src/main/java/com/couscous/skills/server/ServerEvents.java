package com.couscous.skills.server;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.couscous.skills.CouscousSkills;
import com.couscous.skills.skills.Balance;
import com.couscous.skills.skills.PlayerSkills;
import com.couscous.skills.skills.Skill;
import com.mojang.brigadier.arguments.DoubleArgumentType;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Tous les événements du jeu qui rapportent de l'argent ou appliquent les bonus. */
@EventBusSubscriber(modid = CouscousSkills.MODID)
public final class ServerEvents {
    private static final int MAX_PLACED = 100_000;

    /** Blocs posés par des joueurs (en mémoire) : les casser ne rapporte rien => pas de farm poser/casser. */
    private static final Map<ResourceKey<Level>, Set<Long>> PLACED = new HashMap<>();
    private static final Map<UUID, LastPos> LAST_POS = new HashMap<>();

    private record LastPos(ResourceKey<Level> dimension, double x, double z) {}

    private ServerEvents() {}

    /** Les joueurs en créatif/spectateur et les faux joueurs (machines) ne gagnent rien. */
    private static boolean canEarn(ServerPlayer player) {
        return !(player instanceof FakePlayer) && !player.isCreative() && !player.isSpectator();
    }

    private static void markPlaced(Level level, BlockPos pos) {
        Set<Long> set = PLACED.computeIfAbsent(level.dimension(), key -> new HashSet<>());
        if (set.size() >= MAX_PLACED) set.clear();
        set.add(pos.asLong());
    }

    private static boolean consumePlaced(Level level, BlockPos pos) {
        Set<Long> set = PLACED.get(level.dimension());
        return set != null && set.remove(pos.asLong());
    }

    // ------------------------------------------------------------ gains

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof Level level)) return;
        boolean playerPlaced = consumePlaced(level, event.getPos());
        if (playerPlaced) return;
        if (!(event.getPlayer() instanceof ServerPlayer player) || !canEarn(player)) return;

        double value = Balance.blockValue(event.getState(), level, event.getPos());
        Economy.give(player, value, "break", 0);
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        if (!(event.getLevel() instanceof Level level)) return;
        markPlaced(level, event.getPos());
        if (event.getEntity() instanceof ServerPlayer player && canEarn(player)) {
            Economy.give(player, Balance.PLACE_PER_BLOCK, "place", Balance.PLACE_CAP_PER_MIN);
        }
    }

    @SubscribeEvent
    public static void onMobKilled(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim instanceof Player) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !canEarn(player)) return;
        Economy.give(player, Balance.mobValue(victim), "kill", 0);
    }

    @SubscribeEvent
    public static void onPlayerHurt(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !canEarn(player)) return;
        float damage = event.getNewDamage();
        if (damage <= 0) return;
        Economy.give(player, Math.min(damage, 20.0f) * Balance.DAMAGE_PER_POINT, "damage", Balance.DAMAGE_CAP_PER_MIN);
    }

    @SubscribeEvent
    public static void onCraft(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;

        if (canEarn(player)) {
            Economy.give(player, Balance.CRAFT_PER_CRAFT, "craft", Balance.CRAFT_CAP_PER_MIN);
        }

        // Skill "crafts doublés" : chance d'obtenir un 2e exemplaire.
        int level = SkillManager.data(player).levels[Skill.CRAFT.ordinal()];
        if (level <= 0) return;
        ItemStack crafted = event.getCrafting();
        // Seulement les objets "simples" (sans données) : évite de dupliquer le contenu d'un shulker, une carte, un livre...
        if (crafted.isEmpty() || !crafted.getComponentsPatch().isEmpty()) return;
        if (player.getRandom().nextDouble() < Skill.CRAFT.bonusAt(level)) {
            player.getInventory().placeItemBackInInventory(crafted.copy());
        }
    }

    // ------------------------------------------------------------ bonus

    @SubscribeEvent
    public static void onDealDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player) return; // bonus contre les mobs uniquement
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        int level = SkillManager.data(player).levels[Skill.DAMAGE.ordinal()];
        if (level <= 0) return;
        event.setAmount((float) (event.getAmount() * (1.0 + Skill.DAMAGE.bonusAt(level))));
    }

    // ------------------------------------------------------------ tick (marche + synchro)

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        int tick = player.tickCount;

        if (tick % 20 == 0) {
            rewardWalking(player);
        }
        if (tick % 10 == 0 && SkillManager.data(player).dirty) {
            SkillManager.sync(player);
        }
    }

    private static void rewardWalking(ServerPlayer player) {
        LastPos last = LAST_POS.get(player.getUUID());
        LastPos now = new LastPos(player.level().dimension(), player.getX(), player.getZ());
        LAST_POS.put(player.getUUID(), now);

        if (last == null || !last.dimension().equals(now.dimension())) return;
        if (!canEarn(player)) return;
        // Seulement à pied : pas en monture/bateau, pas en vol, pas dans l'eau ou en l'air.
        if (player.isPassenger() || player.getAbilities().flying || player.isFallFlying() || !player.onGround()) return;

        double dx = now.x() - last.x();
        double dz = now.z() - last.z();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 0.5 || distance > 12.0) return; // immobile, ou téléportation

        Economy.give(player, distance * Balance.WALK_PER_BLOCK, "walk", Balance.WALK_CAP_PER_MIN);
    }

    // ------------------------------------------------------------ connexion / respawn

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillManager.applyEffects(player);
            SkillManager.sync(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillManager.applyEffects(player);
            SkillManager.sync(player);
        }
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SkillManager.applyEffects(player);
            SkillManager.sync(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        Economy.forget(id);
        LAST_POS.remove(id);
    }

    // ------------------------------------------------------------ commandes (op uniquement, pour tester)

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("skills")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("give")
                        .then(Commands.argument("montant", DoubleArgumentType.doubleArg(0))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    double amount = DoubleArgumentType.getDouble(context, "montant");
                                    SkillManager.data(player).money += amount;
                                    SkillManager.sync(player);
                                    context.getSource().sendSuccess(
                                            () -> Component.literal("+" + SkillManager.fmt(amount) + " $"), false);
                                    return 1;
                                })))
                .then(Commands.literal("reset")
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            PlayerSkills data = SkillManager.data(player);
                            data.money = 0;
                            data.speedOn = false;
                            Arrays.fill(data.levels, 0);
                            SkillManager.applyEffects(player);
                            SkillManager.sync(player);
                            context.getSource().sendSuccess(() -> Component.literal("Argent et skills remis à zéro."), false);
                            return 1;
                        })));
    }
}
