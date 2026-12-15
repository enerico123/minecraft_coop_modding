package com.couscous.clone.entity;

import java.util.Optional;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.couscous.clone.Balance;
import com.couscous.clone.data.DnaData;
import com.couscous.clone.menu.CloneMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Clone d'un joueur : porte son skin, a un inventaire (équipement + stockage) et exécute des ordres.
 * Permanent, mais s'il meurt il est perdu (il lâche son inventaire).
 */
public class PlayerCloneEntity extends PathfinderMob {
    public static final int EQUIP_SLOTS = 6;
    public static final int STORAGE_SLOTS = 27;
    public static final int TOTAL_SLOTS = EQUIP_SLOTS + STORAGE_SLOTS;
    /** Ordre des 6 premiers slots du conteneur. */
    public static final EquipmentSlot[] SLOT_ORDER = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

    private static final EntityDataAccessor<String> DATA_SKIN_NAME =
            SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Optional<UUID>> DATA_SKIN_UUID =
            SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> DATA_STATUS =
            SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_REMAINING =
            SynchedEntityData.defineId(PlayerCloneEntity.class, EntityDataSerializers.INT);

    private final SimpleContainer inventory = new SimpleContainer(TOTAL_SLOTS);
    private boolean syncingEquipment;

    @Nullable
    private UUID ownerUuid;
    private OrderType orderType = OrderType.NONE;
    private Direction orderDir = Direction.NORTH;
    @Nullable
    private BlockPos nextColumn;
    private int orderVersion;
    @Nullable
    private BlockPos homePos;
    private boolean hasLayer;
    private int layerY;

    public PlayerCloneEntity(EntityType<? extends PlayerCloneEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (EquipmentSlot slot : SLOT_ORDER) {
            setDropChance(slot, 0.0F);
        }
        inventory.addListener(c -> pushEquipment());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, Balance.CLONE_MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, Balance.CLONE_SPEED)
                .add(Attributes.ATTACK_DAMAGE, Balance.CLONE_ATTACK_DAMAGE)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(2, new ExecuteOrderGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SKIN_NAME, "");
        builder.define(DATA_SKIN_UUID, Optional.empty());
        builder.define(DATA_STATUS, 0);
        builder.define(DATA_REMAINING, 0);
    }

    // ===== Inventaire / équipement =====
    public SimpleContainer getInventory() {
        return inventory;
    }

    /** Le conteneur est la référence : on pousse son contenu vers l'équipement réel. */
    private void pushEquipment() {
        if (level().isClientSide || syncingEquipment) {
            return;
        }
        syncingEquipment = true;
        try {
            for (int i = 0; i < EQUIP_SLOTS; i++) {
                ItemStack stack = inventory.getItem(i);
                if (getItemBySlot(SLOT_ORDER[i]) != stack) {
                    setItemSlot(SLOT_ORDER[i], stack);
                }
            }
        } finally {
            syncingEquipment = false;
        }
    }

    /** Si l'équipement réel a changé de son côté (objet cassé...), on aligne le conteneur. */
    private void reconcileEquipment() {
        for (int i = 0; i < EQUIP_SLOTS; i++) {
            ItemStack real = getItemBySlot(SLOT_ORDER[i]);
            if (real != inventory.getItem(i)) {
                inventory.setItem(i, real);
            }
        }
    }

    /** Range un objet dans le stockage (slots 6..32). Renvoie ce qui n'a pas pu être rangé. */
    public ItemStack addToStorage(ItemStack stack) {
        ItemStack rest = stack.copy();
        for (int i = EQUIP_SLOTS; i < TOTAL_SLOTS && !rest.isEmpty(); i++) {
            ItemStack slot = inventory.getItem(i);
            if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, rest) && slot.getCount() < slot.getMaxStackSize()) {
                int moved = Math.min(rest.getCount(), slot.getMaxStackSize() - slot.getCount());
                slot.grow(moved);
                rest.shrink(moved);
            }
        }
        for (int i = EQUIP_SLOTS; i < TOTAL_SLOTS && !rest.isEmpty(); i++) {
            if (inventory.getItem(i).isEmpty()) {
                inventory.setItem(i, rest.copy());
                rest = ItemStack.EMPTY;
            }
        }
        inventory.setChanged();
        return rest;
    }

    /** Cherche dans la main + le stockage le meilleur outil pour ce bloc et le met en main. */
    public ItemStack equipBestToolFor(net.minecraft.world.level.block.state.BlockState state) {
        int best = 0;
        float bestSpeed = score(inventory.getItem(0), state);
        for (int i = EQUIP_SLOTS; i < TOTAL_SLOTS; i++) {
            float s = score(inventory.getItem(i), state);
            if (s > bestSpeed) {
                bestSpeed = s;
                best = i;
            }
        }
        if (best != 0) {
            ItemStack main = inventory.getItem(0);
            ItemStack other = inventory.getItem(best);
            inventory.setItem(0, other);
            inventory.setItem(best, main);
        }
        return inventory.getItem(0);
    }

    private static float score(ItemStack stack, net.minecraft.world.level.block.state.BlockState state) {
        if (stack.isEmpty()) {
            return state.requiresCorrectToolForDrops() ? -1.0F : 1.0F;
        }
        if (state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state)) {
            return -1.0F;
        }
        return stack.getDestroySpeed(state);
    }

    /** Usure simple de l'outil en main (l'enchantement Solidité est ignoré). */
    public void damageTool(int amount) {
        ItemStack tool = inventory.getItem(0);
        if (tool.isDamageableItem()) {
            tool.setDamageValue(tool.getDamageValue() + amount);
            if (tool.getDamageValue() >= tool.getMaxDamage()) {
                level().playSound(null, blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.NEUTRAL, 0.8F, 1.0F);
                inventory.setItem(0, ItemStack.EMPTY);
            }
        }
    }

    // ===== Skin / propriétaire =====
    public void setSkin(@Nullable UUID uuid, String name) {
        entityData.set(DATA_SKIN_NAME, name);
        entityData.set(DATA_SKIN_UUID, Optional.ofNullable(uuid));
        setCustomName(Component.translatable("entity.couscous_clone.player_clone.named", name));
        setCustomNameVisible(true);
    }

    public String getSkinName() {
        return entityData.get(DATA_SKIN_NAME);
    }

    @Nullable
    public UUID getSkinUuid() {
        return entityData.get(DATA_SKIN_UUID).orElse(null);
    }

    public DnaData getDna() {
        return new DnaData(EntityType.getKey(EntityType.PLAYER), Optional.ofNullable(getSkinUuid()), getSkinName());
    }

    public void setOwner(Player player) {
        ownerUuid = player.getUUID();
    }

    public boolean isOwnedBy(Player player) {
        return player.getUUID().equals(ownerUuid) || player.hasPermissions(2);
    }

    @Nullable
    public ServerPlayer getOwnerPlayer() {
        if (ownerUuid == null || getServer() == null) {
            return null;
        }
        return getServer().getPlayerList().getPlayer(ownerUuid);
    }

    public void notifyOwner(Component message) {
        ServerPlayer owner = getOwnerPlayer();
        if (owner != null) {
            owner.sendSystemMessage(Component.translatable("message.couscous_clone.clone_says", getSkinName(), message));
        }
    }

    // ===== Ordres =====
    public void giveOrder(OrderType type, int amount, Direction dir, @Nullable Integer layer) {
        if (type == OrderType.RETURN) {
            startReturn(Component.translatable("message.couscous_clone.order_return"));
            return;
        }
        orderType = type;
        orderDir = dir;
        orderVersion++;
        getNavigation().stop();
        switch (type) {
            case MINE_FORWARD -> {
                homePos = blockPosition();
                hasLayer = layer != null;
                layerY = layer != null ? layer : 0;
                nextColumn = blockPosition().relative(dir);
                setRemaining(Math.max(1, Math.min(amount, Balance.MAX_MINE_BLOCKS)));
                setStatus(CloneStatus.MINING);
            }
            case FOLLOW -> {
                nextColumn = null;
                setRemaining(0);
                setStatus(CloneStatus.FOLLOWING);
            }
            case STAY -> {
                nextColumn = null;
                setRemaining(0);
                setStatus(CloneStatus.STAYING);
            }
            default -> {
                nextColumn = null;
                setRemaining(0);
                setStatus(CloneStatus.IDLE);
            }
        }
    }

    public void finishOrder(Component message) {
        orderType = OrderType.NONE;
        nextColumn = null;
        setRemaining(0);
        setStatus(CloneStatus.IDLE);
        notifyOwner(message);
    }

    public void blockOrder(Component reason) {
        orderType = OrderType.NONE;
        setStatus(CloneStatus.BLOCKED);
        notifyOwner(reason);
    }

    /** Revient sur ses pas jusqu'au point de départ de l'ordre de minage. */
    public void startReturn(Component message) {
        if (homePos == null) {
            finishOrder(message);
            return;
        }
        orderType = OrderType.RETURN;
        orderVersion++;
        nextColumn = null;
        setRemaining(0);
        getNavigation().stop();
        setStatus(CloneStatus.RETURNING);
        notifyOwner(message);
    }

    /** Couche (Y des pieds) à laquelle miner, si demandée. */
    public boolean hasLayer() {
        return hasLayer;
    }

    public int getLayerY() {
        return layerY;
    }

    /** Index (dans le stockage) d'un bloc posable pour boucher un trou, ou -1. */
    public int findFillBlock() {
        for (int i = EQUIP_SLOTS; i < TOTAL_SLOTS; i++) {
            if (Balance.isFillBlock(inventory.getItem(i))) {
                return i;
            }
        }
        return -1;
    }

    @Nullable
    public BlockPos getHomePos() {
        return homePos;
    }

    public OrderType getOrderType() {
        return orderType;
    }

    public Direction getOrderDir() {
        return orderDir;
    }

    @Nullable
    public BlockPos getNextColumn() {
        return nextColumn;
    }

    public void setNextColumn(@Nullable BlockPos pos) {
        nextColumn = pos;
    }

    public int getOrderVersion() {
        return orderVersion;
    }

    public int getRemaining() {
        return entityData.get(DATA_REMAINING);
    }

    public void setRemaining(int n) {
        entityData.set(DATA_REMAINING, Math.max(0, n));
    }

    public CloneStatus getStatus() {
        return CloneStatus.byId(entityData.get(DATA_STATUS));
    }

    /** Renvoie true si le statut a changé. Prévient le propriétaire quand il manque une pioche. */
    public boolean setStatus(CloneStatus status) {
        if (getStatus() == status) {
            return false;
        }
        entityData.set(DATA_STATUS, status.ordinal());
        if (status == CloneStatus.NEEDS_TOOL && !level().isClientSide) {
            notifyOwner(Component.translatable("message.couscous_clone.needs_tool"));
        }
        return true;
    }

    // ===== Interaction =====
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (!isOwnedBy(serverPlayer)) {
                serverPlayer.displayClientMessage(Component.translatable("message.couscous_clone.not_yours"), true);
            } else {
                serverPlayer.openMenu(
                        new SimpleMenuProvider((id, inv, p) -> new CloneMenu(id, inv, this), getDisplayName()),
                        buf -> buf.writeVarInt(getId()));
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount % 20 == 0) {
            reconcileEquipment();
        }
    }

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
        super.dropAllDeathLoot(level, source);
        Containers.dropContents(level, blockPosition(), inventory);
        inventory.clearContent();
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    // ===== Sauvegarde =====
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("CloneInventory", inventory.createTag(registryAccess()));
        tag.putString("SkinName", getSkinName());
        UUID skin = getSkinUuid();
        if (skin != null) {
            tag.putUUID("SkinUuid", skin);
        }
        if (ownerUuid != null) {
            tag.putUUID("CloneOwner", ownerUuid);
        }
        tag.putInt("OrderType", orderType.ordinal());
        tag.putInt("OrderDir", orderDir.get3DDataValue());
        tag.putInt("OrderRemaining", getRemaining());
        if (homePos != null) {
            tag.putLong("OrderHome", homePos.asLong());
        }
        tag.putBoolean("OrderHasLayer", hasLayer);
        tag.putInt("OrderLayer", layerY);
        if (nextColumn != null) {
            tag.putLong("OrderColumn", nextColumn.asLong());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        inventory.fromTag(tag.getList("CloneInventory", Tag.TAG_COMPOUND), registryAccess());
        entityData.set(DATA_SKIN_NAME, tag.getString("SkinName"));
        entityData.set(DATA_SKIN_UUID, tag.hasUUID("SkinUuid") ? Optional.of(tag.getUUID("SkinUuid")) : Optional.empty());
        ownerUuid = tag.hasUUID("CloneOwner") ? tag.getUUID("CloneOwner") : null;
        orderType = OrderType.byId(tag.getInt("OrderType"));
        orderDir = Direction.from3DDataValue(tag.getInt("OrderDir"));
        if (orderDir.getAxis().isVertical()) {
            orderDir = Direction.NORTH;
        }
        setRemaining(tag.getInt("OrderRemaining"));
        nextColumn = tag.contains("OrderColumn") ? BlockPos.of(tag.getLong("OrderColumn")) : null;
        homePos = tag.contains("OrderHome") ? BlockPos.of(tag.getLong("OrderHome")) : null;
        hasLayer = tag.getBoolean("OrderHasLayer");
        layerY = tag.getInt("OrderLayer");
        switch (orderType) {
            case MINE_FORWARD -> setStatus(CloneStatus.MINING);
            case FOLLOW -> setStatus(CloneStatus.FOLLOWING);
            case STAY -> setStatus(CloneStatus.STAYING);
            case RETURN -> setStatus(CloneStatus.RETURNING);
            default -> setStatus(CloneStatus.IDLE);
        }
        orderVersion++;
    }
}
