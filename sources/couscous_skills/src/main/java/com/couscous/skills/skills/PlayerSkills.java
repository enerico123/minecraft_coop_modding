package com.couscous.skills.skills;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Données d'un joueur : argent, niveau de chaque skill, switch de vitesse. */
public class PlayerSkills {
    public static final Codec<PlayerSkills> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("money", 0.0).forGetter(d -> d.money),
            Codec.INT.listOf().optionalFieldOf("levels", List.of()).forGetter(PlayerSkills::levelList),
            Codec.BOOL.optionalFieldOf("speedOn", false).forGetter(d -> d.speedOn)
    ).apply(instance, (money, levels, speedOn) -> new PlayerSkills(money, levels, speedOn)));

    public double money;
    public final int[] levels = new int[Skill.values().length];
    public boolean speedOn;
    /** Non sauvegardé : true quand le client doit recevoir une mise à jour. */
    public transient boolean dirty;

    public PlayerSkills() {}

    public PlayerSkills(double money, List<Integer> savedLevels, boolean speedOn) {
        this.money = money;
        this.speedOn = speedOn;
        for (int i = 0; i < levels.length && i < savedLevels.size(); i++) {
            levels[i] = Math.max(0, Math.min(Skill.MAX_LEVEL, savedLevels.get(i)));
        }
    }

    public List<Integer> levelList() {
        List<Integer> list = new ArrayList<>();
        for (int level : levels) list.add(level);
        return list;
    }
}
