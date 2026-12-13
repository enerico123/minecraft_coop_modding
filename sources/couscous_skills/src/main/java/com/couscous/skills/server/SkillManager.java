package com.couscous.skills.server;

import java.util.Locale;

import com.couscous.skills.CouscousSkills;
import com.couscous.skills.ModAttachments;
import com.couscous.skills.network.SyncPayload;
import com.couscous.skills.skills.PlayerSkills;
import com.couscous.skills.skills.Skill;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/** Achat de skills, effets (vitesse, minage) et synchronisation avec le client. */
public final class SkillManager {
    private static final ResourceLocation SPEED_ID =
            ResourceLocation.fromNamespaceAndPath(CouscousSkills.MODID, "skill_speed");
    private static final ResourceLocation MINING_ID =
            ResourceLocation.fromNamespaceAndPath(CouscousSkills.MODID, "skill_mining");

    private SkillManager() {}

    public static PlayerSkills data(Player player) {
        return player.getData(ModAttachments.SKILLS);
    }

    public static String fmt(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    /** Envoie l'état complet au client. */
    public static void sync(ServerPlayer player) {
        PlayerSkills data = data(player);
        data.dirty = false;
        PacketDistributor.sendToPlayer(player, new SyncPayload(data.money, data.levelList(), data.speedOn));
    }

    /** (Ré)applique les bonus de vitesse et de minage selon les niveaux du joueur. */
    public static void applyEffects(ServerPlayer player) {
        PlayerSkills data = data(player);

        double speedBonus = data.speedOn ? Skill.SPEED.bonusAt(data.levels[Skill.SPEED.ordinal()]) : 0.0;
        setModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID, speedBonus);

        double miningBonus = Skill.MINING.bonusAt(data.levels[Skill.MINING.ordinal()]);
        setModifier(player.getAttribute(Attributes.BLOCK_BREAK_SPEED), MINING_ID, miningBonus);
    }

    // Modificateur "transient" : il n'est pas sauvegardé, donc rien ne reste si on retire le mod.
    private static void setModifier(AttributeInstance attribute, ResourceLocation id, double bonus) {
        if (attribute == null) return;
        attribute.removeModifier(id);
        if (bonus > 0) {
            attribute.addTransientModifier(
                    new AttributeModifier(id, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    public static void buy(ServerPlayer player, int skillIndex) {
        Skill[] skills = Skill.values();
        if (skillIndex < 0 || skillIndex >= skills.length) return;

        Skill skill = skills[skillIndex];
        PlayerSkills data = data(player);
        int level = data.levels[skillIndex];

        if (level >= Skill.MAX_LEVEL) {
            player.displayClientMessage(Component.literal("Niveau maximum déjà atteint.").withStyle(ChatFormatting.GOLD), true);
            return;
        }

        double cost = skill.costForNext(level);
        if (data.money + 1e-9 < cost) {
            player.displayClientMessage(
                    Component.literal("Il te manque " + fmt(cost - data.money) + " $.").withStyle(ChatFormatting.RED), true);
            return;
        }

        data.money -= cost;
        data.levels[skillIndex] = level + 1;
        applyEffects(player);
        sync(player);
        player.displayClientMessage(
                Component.literal(skill.title + " : niveau " + (level + 1) + " (+" + Skill.percent(skill.bonusAt(level + 1)) + ")")
                        .withStyle(ChatFormatting.GREEN),
                true);
    }

    public static void toggleSpeed(ServerPlayer player) {
        PlayerSkills data = data(player);
        if (data.levels[Skill.SPEED.ordinal()] <= 0) {
            player.displayClientMessage(
                    Component.literal("Achète d'abord le skill de vitesse (touche K).").withStyle(ChatFormatting.RED), true);
            return;
        }
        data.speedOn = !data.speedOn;
        applyEffects(player);
        sync(player);
        player.displayClientMessage(
                Component.literal("Vitesse : " + (data.speedOn ? "ACTIVÉE" : "désactivée"))
                        .withStyle(data.speedOn ? ChatFormatting.GREEN : ChatFormatting.GRAY),
                true);
    }
}
