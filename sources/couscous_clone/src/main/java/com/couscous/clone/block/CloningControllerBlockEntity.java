package com.couscous.clone.block;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.couscous.clone.Balance;
import com.couscous.clone.data.DnaData;
import com.couscous.clone.menu.CloningMenu;
import com.couscous.clone.registry.ModBlockEntities;
import com.couscous.clone.registry.ModComponents;
import com.couscous.clone.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Chambre de clonage. Slot 0 : seringue d'ADN. Slots 1..6 : matériaux.
 * Cycle : IDLE -> (bouton Lancer) RUNNING -> DONE -> (filet vide) IDLE.
 */
public class CloningControllerBlockEntity extends BlockEntity implements MenuProvider {
    public static final int STATE_IDLE = 0;
    public static final int STATE_RUNNING = 1;
    public static final int STATE_DONE = 2;

    private final SimpleContainer inventory = new SimpleContainer(CloningMenu.MACHINE_SLOTS);
    private int state = STATE_IDLE;
    private int progress;
    private int total;
    private int modulesFound;
    @Nullable
    private DnaData running;
    @Nullable
    private DnaData result;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> state;
                case 1 -> progress;
                case 2 -> total;
                case 3 -> modulesFound;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // lecture seule côté client
        }

        @Override
        public int getCount() {
            return 4;
        }
    };

    public CloningControllerBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlockEntities.CLONING_CONTROLLER.get(), pos, blockState);
        inventory.addListener(c -> setChanged());
    }

    public SimpleContainer getInventory() {
        return inventory;
    }

    public ContainerData getData() {
        return data;
    }

    // ===== Tick serveur =====
    public static void serverTick(Level level, BlockPos pos, BlockState state, CloningControllerBlockEntity be) {
        if (level.getGameTime() % Balance.STRUCTURE_CHECK_INTERVAL == 0) {
            be.modulesFound = ChamberStructure.count(level, pos);
        }
        if (be.state != STATE_RUNNING || be.running == null) {
            return;
        }
        if (be.modulesFound >= Balance.requiredModules(be.running)) {
            be.progress++;
            if (level instanceof ServerLevel sl && be.progress % 20 == 0) {
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0.02);
            }
            if (be.progress >= be.total) {
                be.state = STATE_DONE;
                be.result = be.running;
                be.running = null;
                level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 1.2F);
            }
            be.setChanged();
        }
    }

    // ===== Actions (serveur) =====
    public void tryStart(Player player) {
        if (state != STATE_IDLE) {
            msg(player, "message.couscous_clone.busy");
            return;
        }
        ItemStack syringe = inventory.getItem(0);
        DnaData dna = syringe.is(ModItems.DNA_SYRINGE.get()) ? syringe.get(ModComponents.DNA.get()) : null;
        if (dna == null) {
            msg(player, "message.couscous_clone.no_dna");
            return;
        }
        int required = Balance.requiredModules(dna);
        int found = level != null ? ChamberStructure.count(level, worldPosition) : 0;
        modulesFound = found;
        if (found < required) {
            player.displayClientMessage(Component.translatable("message.couscous_clone.chamber_small", found, required), true);
            return;
        }
        List<Balance.Cost> costs = Balance.costs(dna);
        for (Balance.Cost cost : costs) {
            if (count(cost.item()) < cost.count()) {
                msg(player, "message.couscous_clone.missing_materials");
                return;
            }
        }
        for (Balance.Cost cost : costs) {
            consume(cost.item(), cost.count());
        }
        inventory.setItem(0, new ItemStack(ModItems.EMPTY_SYRINGE.get()));
        running = dna;
        total = Balance.cloneTicks(dna);
        progress = 0;
        state = STATE_RUNNING;
        setChanged();
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        msg(player, "message.couscous_clone.started");
    }

    public void tryExtract(Player player, InteractionHand hand) {
        if (state != STATE_DONE || result == null) {
            msg(player, state == STATE_RUNNING ? "message.couscous_clone.not_ready" : "message.couscous_clone.nothing_to_extract");
            return;
        }
        ItemStack net = new ItemStack(ModItems.CLONE_NET_FULL.get());
        net.set(ModComponents.DNA.get(), result);
        ItemStack held = player.getItemInHand(hand);
        held.shrink(1);
        if (held.isEmpty()) {
            player.setItemInHand(hand, net);
        } else if (!player.getInventory().add(net)) {
            player.drop(net, false);
        }
        result = null;
        state = STATE_IDLE;
        progress = 0;
        total = 0;
        setChanged();
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0F, 0.8F);
        }
        msg(player, "message.couscous_clone.extracted");
    }

    private static void msg(Player player, String key) {
        player.displayClientMessage(Component.translatable(key), true);
    }

    private int count(Item item) {
        int n = 0;
        for (int i = 1; i < inventory.getContainerSize(); i++) {
            ItemStack s = inventory.getItem(i);
            if (s.is(item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private void consume(Item item, int amount) {
        int left = amount;
        for (int i = 1; i < inventory.getContainerSize() && left > 0; i++) {
            ItemStack s = inventory.getItem(i);
            if (s.is(item)) {
                int take = Math.min(left, s.getCount());
                s.shrink(take);
                left -= take;
            }
        }
        inventory.setChanged();
    }

    // ===== Sauvegarde =====
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", inventory.createTag(registries));
        tag.putInt("State", state);
        tag.putInt("Progress", progress);
        tag.putInt("Total", total);
        if (running != null) {
            tag.put("Running", DnaData.CODEC.encodeStart(NbtOps.INSTANCE, running).getOrThrow());
        }
        if (result != null) {
            tag.put("Result", DnaData.CODEC.encodeStart(NbtOps.INSTANCE, result).getOrThrow());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        inventory.fromTag(tag.getList("Inventory", Tag.TAG_COMPOUND), registries);
        state = tag.getInt("State");
        progress = tag.getInt("Progress");
        total = tag.getInt("Total");
        running = tag.contains("Running") ? DnaData.CODEC.parse(NbtOps.INSTANCE, tag.get("Running")).result().orElse(null) : null;
        result = tag.contains("Result") ? DnaData.CODEC.parse(NbtOps.INSTANCE, tag.get("Result")).result().orElse(null) : null;
    }

    // ===== Menu =====
    @Override
    public Component getDisplayName() {
        return Component.translatable("block.couscous_clone.cloning_controller");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new CloningMenu(containerId, playerInventory, this);
    }
}
