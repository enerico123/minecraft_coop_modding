package com.mateo.miguel;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;

public class MiguelStickItem extends Item {
    public MiguelStickItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            List<Player> targets = serverLevel.getEntitiesOfClass(
                    Player.class,
                    player.getBoundingBox().inflate(6.0D),
                    candidate -> candidate != player && candidate.isAlive()
            );

            targets.stream()
                    .min(Comparator.comparingDouble(candidate -> candidate.distanceToSqr(player)))
                    .ifPresentOrElse(
                            target -> MiguelSceneManager.start(serverLevel, target),
                            () -> player.displayClientMessage(Component.literal("Aucune cible proche de Miguel."), true)
                    );
        }

        player.getCooldowns().addCooldown(this, 200);
        return InteractionResultHolder.success(stack);
    }
}
