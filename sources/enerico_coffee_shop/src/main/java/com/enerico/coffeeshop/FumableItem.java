package com.enerico.coffeeshop;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Un produit à fumer. Clic droit MAINTENU = on inspire (la main monte à la bouche, la braise rougit) ;
 * on RELÂCHE = on souffle la fumée. Plus on a inspiré longtemps, plus il y a de fumée.
 * Chaque souffle use l'objet d'une bouffée.
 */
public class FumableItem extends Item {
    /** Inspiration minimale (ticks) pour que le souffle compte. */
    private static final int INSPIRATION_MIN = 8;
    private static final int RECHARGE_APRES_SOUFFLE = 14;

    public final Produit produit;

    public FumableItem(Produit produit, Properties proprietes) {
        super(proprietes.durability(produit.bouffees));
        this.produit = produit;
    }

    /**
     * Par défaut, Minecraft rejoue l'animation "on sort l'objet" dès que la durabilité change, donc à chaque
     * bouffée. On ne la rejoue que si on change vraiment d'objet.
     */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack ancienne, ItemStack nouvelle, boolean changementDeSlot) {
        return changementDeSlot || !ItemStack.isSameItem(ancienne, nouvelle);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        // La main monte à la bouche (comme un cor de chèvre) : visible aussi par les autres joueurs.
        return UseAnim.TOOT_HORN;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return produit.dureeMax;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        if (!level.isClientSide) {
            float variation = 0.94f + level.random.nextFloat() * 0.12f;
            level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), ModSounds.INSPIRATION.get(),
                    SoundSource.PLAYERS, 0.8f, produit.sonInspiration * variation);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        int tenu = getUseDuration(stack, entity) - remaining;
        if (level.isClientSide) {
            // Volute de fumée fine qui monte de la braise
            if (produit.brule && tenu % 3 == 0) {
                CoteClient.volute(entity, produit);
            }
        } else if (produit.brule && tenu == 5) {
            level.playSound(null, entity.getX(), entity.getEyeY(), entity.getZ(), ModSounds.CREPITEMENT.get(),
                    SoundSource.PLAYERS, 0.5f, 0.9f + level.random.nextFloat() * 0.2f);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        int tenu = getUseDuration(stack, entity) - remaining;
        if (tenu >= INSPIRATION_MIN) {
            souffler(stack, level, entity, tenu);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        // Inspiration à fond : on souffle automatiquement.
        souffler(stack, level, entity, getUseDuration(stack, entity));
        return stack;
    }

    private void souffler(ItemStack stack, Level level, LivingEntity entity, int tenu) {
        if (level.isClientSide || !(level instanceof ServerLevel serveur)) return;

        float force = Mth.clamp(0.35f + 0.65f * (tenu - INSPIRATION_MIN) / (float) (produit.dureeMax - INSPIRATION_MIN), 0.35f, 1.0f);
        float variation = 0.94f + level.random.nextFloat() * 0.12f;
        level.playSound(null, entity.getX(), entity.getEyeY(), entity.getZ(), ModSounds.SOUFFLE.get(),
                SoundSource.PLAYERS, 0.5f + 0.4f * force, produit.sonSouffle * variation);

        // Les clients (le joueur et ceux qui le voient) affichent la fumée.
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new SouffleFumeePayload(entity.getId(), produit.ordinal(), force));

        if (entity instanceof Player joueur) {
            joueur.getCooldowns().addCooldown(this, RECHARGE_APRES_SOUFFLE);
        }
        stack.hurtAndBreak(1, serveur, entity, objet -> {});
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext contexte, List<Component> lignes, TooltipFlag drapeau) {
        int restantes = stack.getMaxDamage() - stack.getDamageValue();
        lignes.add(Component.translatable("tooltip.enerico_coffee_shop.bouffees", restantes, stack.getMaxDamage())
                .withStyle(ChatFormatting.GRAY));
        lignes.add(Component.translatable("tooltip.enerico_coffee_shop.utilisation").withStyle(ChatFormatting.DARK_GREEN));
    }
}
