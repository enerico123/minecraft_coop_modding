package com.couscous.skills.skills;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * TOUT L'ÉQUILIBRAGE EST ICI. Change les chiffres, recompile, c'est tout.
 * Les montants sont en dollars. Le rythme est volontairement LENT (survie).
 */
public final class Balance {
    // --- Gains "répétables" : limités par minute pour empêcher le farm ---
    public static final double WALK_PER_BLOCK = 0.001;
    public static final double WALK_CAP_PER_MIN = 0.30;

    public static final double PLACE_PER_BLOCK = 0.002;
    public static final double PLACE_CAP_PER_MIN = 0.20;

    public static final double DAMAGE_PER_POINT = 0.01; // 1 point = un demi-coeur
    public static final double DAMAGE_CAP_PER_MIN = 0.30;

    public static final double CRAFT_PER_CRAFT = 0.01;
    public static final double CRAFT_CAP_PER_MIN = 0.30;

    // --- Minerais : valeur fixe (le préfixe "deepslate_" est ignoré) ---
    private static final Map<String, Double> SPECIAL_BLOCKS = Map.ofEntries(
            Map.entry("coal_ore", 0.08),
            Map.entry("copper_ore", 0.06),
            Map.entry("iron_ore", 0.12),
            Map.entry("lapis_ore", 0.12),
            Map.entry("redstone_ore", 0.10),
            Map.entry("gold_ore", 0.20),
            Map.entry("nether_gold_ore", 0.10),
            Map.entry("nether_quartz_ore", 0.08),
            Map.entry("gilded_blackstone", 0.30),
            Map.entry("diamond_ore", 1.00),
            Map.entry("emerald_ore", 1.00),
            Map.entry("ancient_debris", 3.00),
            Map.entry("spawner", 1.00));

    // --- Mobs : valeur fixe pour les boss (sinon : vie max x 0,05) ---
    private static final Map<String, Double> SPECIAL_MOBS = Map.ofEntries(
            Map.entry("elder_guardian", 40.0),
            Map.entry("warden", 100.0),
            Map.entry("wither", 150.0),
            Map.entry("ender_dragon", 250.0));

    private Balance() {}

    /** Argent gagné en cassant ce bloc. Les autres blocs : proportionnel à la dureté. */
    public static double blockValue(BlockState state, BlockGetter level, BlockPos pos) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().replace("deepslate_", "");
        Double special = SPECIAL_BLOCKS.get(path);
        if (special != null) return special;
        if (state.is(BlockTags.LOGS)) return 0.02;
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0) return 0.0; // incassable
        return Math.min(0.30, Math.max(0.003, hardness * 0.01));
    }

    /** Argent gagné en tuant ce mob. */
    public static double mobValue(LivingEntity entity) {
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        Double special = SPECIAL_MOBS.get(path);
        if (special != null) return special;
        if (entity instanceof AbstractVillager) return 0.0;
        if (entity instanceof TamableAnimal pet && pet.isTame()) return 0.0;
        double value = entity.getMaxHealth() * 0.05;
        if (entity instanceof Animal) value *= 0.3; // les animaux de ferme rapportent moins
        return Math.max(0.05, value);
    }
}
