package com.enerico.divinite;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Détection du totem et verrou « une seule divinité à la fois » (côté serveur). */
@EventBusSubscriber(modid = EnericoDivinite.MOD_ID)
public class Invocation {
    private static final int SPAWN_HEIGHT = 30;
    /** Elle lévite à un bloc au-dessus du sol. */
    private static final double HOVER_HEIGHT = 1.0;

    /** La divinité en cours. Le verrou est libre dès qu'elle n'existe plus, quelle qu'en soit la raison. */
    private static DivineEntity current;

    @SubscribeEvent
    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!Totem.isTotemBlock(event.getPlacedBlock())) return;

        Totem.Found totem = Totem.find(level, event.getPos());
        if (totem == null) return;

        // Une seule à la fois : le totem reste en place, il n'est pas consommé.
        if (current != null && !current.isRemoved()) return;

        summon(level, player, totem);
    }

    private static void summon(ServerLevel level, ServerPlayer player, Totem.Found totem) {
        BlockPos base = totem.base();
        Direction front = frontOf(totem, player);
        BlockPos spot = base.relative(front, 2);
        double ground = groundY(level, spot, base.getY());
        double landingY = ground + HOVER_HEIGHT;

        DivineEntity divinity = EnericoDivinite.DIVINITE.get().create(level);
        if (divinity == null) return;
        divinity.moveTo(spot.getX() + 0.5, landingY + SPAWN_HEIGHT, spot.getZ() + 0.5, front.toYRot(), 0.0F);
        divinity.start(ground, landingY, totem.parts(), player);
        if (level.addFreshEntity(divinity)) current = divinity;
    }

    /** Le côté du totem où se trouve le joueur (perpendiculaire à la rangée du bas). */
    private static Direction frontOf(Totem.Found totem, ServerPlayer player) {
        // Les 3 derniers blocs de la liste forment la rangée du bas.
        BlockPos a = totem.parts().get(2).pos();
        BlockPos b = totem.parts().get(4).pos();
        BlockPos base = totem.base();
        if (a.getX() != b.getX()) { // rangée est-ouest : devant = nord ou sud
            return player.getZ() >= base.getZ() + 0.5 ? Direction.SOUTH : Direction.NORTH;
        }
        return player.getX() >= base.getX() + 0.5 ? Direction.EAST : Direction.WEST;
    }

    /** Hauteur du sol à l'endroit de l'atterrissage (cherchée autour de la base du totem). */
    private static double groundY(ServerLevel level, BlockPos spot, int baseY) {
        for (int y = baseY + 2; y >= baseY - 8; y--) {
            BlockPos pos = new BlockPos(spot.getX(), y - 1, spot.getZ());
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (!shape.isEmpty()) return pos.getY() + shape.max(Direction.Axis.Y);
        }
        return baseY;
    }

    private static boolean isProtected(LevelAccessor level, BlockPos pos) {
        return current != null && !current.isRemoved() && current.level() == level && current.protects(pos);
    }

    /** Personne ne peut casser le totem pendant que la divinité est là. */
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (isProtected(event.getLevel(), event.getPos())) event.setCanceled(true);
    }

    /** Ni les explosions. */
    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos -> isProtected(event.getLevel(), pos));
    }

    /** Le verrou ne doit pas survivre à l'arrêt du serveur (ou à la fermeture d'un monde solo). */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        current = null;
    }
}
