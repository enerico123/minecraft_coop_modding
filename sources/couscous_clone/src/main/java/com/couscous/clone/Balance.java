package com.couscous.clone;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.couscous.clone.data.DnaData;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * TOUT l'équilibrage du mod est ici. Modifie les constantes puis relance.
 */
public final class Balance {
    private Balance() {}

    // ===== DEBUG / TEST : à mettre à false avant la PR =====
    public static final boolean DEBUG = false;
    /** true : le clonage dure TEST_TIME_DIVISOR fois moins longtemps (pour tester vite). */
    public static final boolean MODE_TEST = false;
    public static final int TEST_TIME_DIVISOR = 20;

    // ===== Seringue =====
    /** Dégâts infligés à la cible lors du prélèvement (1.0 = un demi-coeur). Pas de dégâts sur les mobs multi-parties (dragon). */
    public static final float SAMPLE_DAMAGE = 1.0F;
    public static final int SAMPLE_COOLDOWN_MOB_TICKS = 0;
    public static final int SAMPLE_COOLDOWN_PLAYER_TICKS = 0;
    /** Entités qu'on ne peut pas prélever. */
    public static final Set<String> SAMPLE_BLACKLIST = Set.of("minecraft:armor_stand");

    // ===== Chambre de clonage =====
    public static final int MATERIAL_SLOTS = 6;
    public static final int MAX_STRUCTURE_SCAN = 64;
    public static final int STRUCTURE_CHECK_INTERVAL = 20;
    /** Plafond de la formule automatique (taille -> nombre de modules). Les overrides ci-dessous passent au-dessus. */
    public static final int MAX_MODULES_REQUIRED = 16;
    public static final int PLAYER_MIN_MODULES = 2;
    public static final Map<String, Integer> MODULE_OVERRIDES = Map.of(
            "minecraft:ender_dragon", 32,
            "minecraft:wither", 16,
            "minecraft:warden", 8);

    // ===== Durée =====
    public static final int BASE_CLONE_TICKS = 20 * 30;
    public static final int MAX_CLONE_TICKS = 20 * 60 * 10;
    public static final float PLAYER_TIME_MULTIPLIER = 1.5F;

    // ===== Clones (mobs) : anti-farm =====
    public static final boolean CLONES_DROP_LOOT = true;
    public static final boolean CLONES_DROP_XP = true;

    // ===== Clone de joueur =====
    public static final double CLONE_MAX_HEALTH = 20.0;
    public static final double CLONE_SPEED = 0.28;
    public static final double CLONE_ATTACK_DAMAGE = 1.0;

    // ===== IA de minage =====
    public static final int DEFAULT_MINE_BLOCKS = 100;
    public static final int MAX_MINE_BLOCKS = 500;
    /** Portée de minage du clone, en blocs. */
    public static final double REACH = 4.5;
    public static final float MINING_SPEED_MULTIPLIER = 1.0F;
    public static final int MAX_VEIN_BLOCKS = 128;
    public static final int MAX_VEIN_RADIUS = 10;
    public static final int STUCK_TIMEOUT_TICKS = 20 * 10;
    /** Portée (à travers les blocs) pour miner un filon, et rayon de détection des minerais autour du clone. */
    public static final double VEIN_REACH = 8.0;
    public static final int ORE_SCAN_RADIUS = 6;
    /** Temps max pour revenir à son point de départ. */
    public static final int RETURN_TIMEOUT_TICKS = 20 * 60;

    /** Blocs que le clone peut poser pour boucher un trou devant lui (dans son stockage). */
    public static final Set<String> FILL_BLOCKS = Set.of(
            "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:cobblestone", "minecraft:stone",
            "minecraft:cobbled_deepslate", "minecraft:deepslate", "minecraft:netherrack",
            "minecraft:andesite", "minecraft:diorite", "minecraft:granite", "minecraft:tuff");

    public static boolean isFillBlock(ItemStack stack) {
        return !stack.isEmpty() && FILL_BLOCKS.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    // ===== Calculs =====
    public record Cost(Item item, int count) {}

    public static EntityType<?> typeOf(DnaData dna) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(dna.entityType()).orElse(EntityType.PIG);
    }

    public static int requiredModules(DnaData dna) {
        Integer override = MODULE_OVERRIDES.get(dna.entityType().toString());
        if (override != null) {
            return override;
        }
        EntityType<?> type = typeOf(dna);
        double volume = type.getWidth() * type.getWidth() * type.getHeight();
        int n = Mth.smallestEncompassingPowerOfTwo((int) Math.ceil(volume));
        n = Math.max(1, Math.min(n, MAX_MODULES_REQUIRED));
        if (dna.isPlayer()) {
            n = Math.max(n, PLAYER_MIN_MODULES);
        }
        return n;
    }

    public static int cloneTicks(DnaData dna) {
        double t = (double) BASE_CLONE_TICKS * requiredModules(dna);
        if (dna.isPlayer()) {
            t *= PLAYER_TIME_MULTIPLIER;
        }
        t = Math.min(t, MAX_CLONE_TICKS);
        if (MODE_TEST) {
            t /= TEST_TIME_DIVISOR;
        }
        return Math.max(20, (int) t);
    }

    public static List<Cost> costs(DnaData dna) {
        int req = requiredModules(dna);
        List<Cost> list = new ArrayList<>();
        list.add(new Cost(Items.EGG, 1)); // l'ovule dont on retire le noyau
        list.add(new Cost(Items.REDSTONE, Math.min(64, 4 * req))); // l'impulsion électrique de fusion
        String id = dna.entityType().toString();
        if (dna.isPlayer()) {
            list.add(new Cost(Items.DIAMOND, 6));
            list.add(new Cost(Items.GOLDEN_APPLE, 1));
        } else if (id.equals("minecraft:ender_dragon")) {
            list.add(new Cost(Items.NETHER_STAR, 1));
            list.add(new Cost(Items.DIAMOND_BLOCK, 4));
        } else if (id.equals("minecraft:wither")) {
            list.add(new Cost(Items.NETHER_STAR, 1));
            list.add(new Cost(Items.DIAMOND_BLOCK, 2));
        } else if (id.equals("minecraft:warden")) {
            list.add(new Cost(Items.ECHO_SHARD, 4));
            list.add(new Cost(Items.DIAMOND_BLOCK, 2));
        } else {
            switch (typeOf(dna).getCategory()) {
                case MONSTER -> list.add(new Cost(Items.DIAMOND, Math.max(1, req)));
                case CREATURE -> list.add(new Cost(Items.GOLD_INGOT, 2 * req));
                case AMBIENT -> list.add(new Cost(Items.AMETHYST_SHARD, 4));
                case WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTLS ->
                    list.add(new Cost(Items.PRISMARINE_CRYSTALS, 2 * req));
                default -> list.add(new Cost(Items.GOLD_INGOT, 4));
            }
        }
        return list;
    }
}
