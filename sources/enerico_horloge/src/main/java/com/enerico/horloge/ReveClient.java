package com.enerico.horloge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Les rêveurs vus du monde réel : ils flottent, endormis, entourés de poussière d'étoiles. */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class ReveClient {
    private static final float FLOAT_HEIGHT = 0.75F;    // hauteur du dos au-dessus du sol
    private static final float HEAD_TURN = 38.0F;       // tête posée sur le côté
    private static final float HEAD_DOWN = 14.0F;       // menton légèrement rentré

    /** Orientation du corps figée au moment de l'endormissement : la souris ne fait plus tourner le dormeur. */
    private static final Map<UUID, Float> SLEEP_YAW = new HashMap<>();

    // Ce qu'on modifie le temps de dessiner le dormeur, pour le remettre juste après.
    private static float bodyRot, bodyRotO, headRot, headRotO, xRot, xRotO, walk;
    private static int tickCount;

    private static final float BLACK_FROM = HorlogeEvenement.DEPART_TICKS;   // le « TK- »
    private static final float BLACK_UNTIL = 90.0F;    // puis le noir laisse voir le vide
    private static final float BLACK_FADE = 20.0F;

    private static final String MUSIC_TITLE = "Tame Impala - Nangs";
    private static final ResourceLocation MUSIC_FILE =
            ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, "sounds/music_dream.ogg");

    private static int dreamAge = -1;

    private ReveClient() {}

    static void recevoir(RevePayload payload) {
        // On ne se recale que sur un vrai saut (début, passer, seek).
        if (dreamAge < 0 || Math.abs(payload.age() - dreamAge) > 20) dreamAge = payload.age();
    }

    static int dreamAge() {
        return dreamAge;
    }

    /** Aucun bruit du monde pendant tout le rêve. */
    static boolean isMuted() {
        return dreamAge >= BLACK_FROM;
    }

    /** Dans le noir, ni barre d'objets, ni vie, ni tchat. */
    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (dreamAge >= BLACK_FROM) event.setCanceled(true);
    }

    /** Le nom du morceau, en bas à gauche, quelques secondes après l'éclosion. */
    private static void musicTitle(net.minecraft.client.gui.GuiGraphics gui, double seconds) {
        Timeline timeline = ReveVide.timeline();
        if (timeline == null || Minecraft.getInstance().getResourceManager().getResource(MUSIC_FILE).isEmpty()) return;
        double since = seconds - timeline.bloomAt() - 1.0D;
        float shown = (float) Mth.clamp(Math.min(since / 1.5D, (8.0D - since) / 1.5D), 0.0D, 1.0D);
        int alpha = (int) (200 * shown);
        if (alpha > 4) {
            gui.drawString(Minecraft.getInstance().font, MUSIC_TITLE, 8, gui.guiHeight() - 16,
                    alpha << 24 | 0xFFFFFF, false);
        }
    }

    /** « TK- » : tout disparaît. Passe avant les autres dessins, pour laisser « passer » lisible. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onGui(RenderGuiEvent.Post event) {
        if (dreamAge < 0) return;
        float age = dreamAge + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        musicTitle(event.getGuiGraphics(), age / 20.0D);
        if (age < BLACK_FROM || age >= BLACK_UNTIL + BLACK_FADE) return;
        int alpha = (int) (255 * Mth.clamp((BLACK_UNTIL + BLACK_FADE - age) / BLACK_FADE, 0.0F, 1.0F));
        var gui = event.getGuiGraphics();
        if (alpha > 3) gui.fill(0, 0, gui.guiWidth(), gui.guiHeight(), alpha << 24);
    }

    /** Mon propre corps ne répond plus pendant le rêve. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (!Reve.isDreaming(event.getEntity())) return;
        Input input = event.getInput();
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = input.down = input.left = input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
        if (event.getEntity() instanceof LocalPlayer player) {
            player.setSprinting(false);
            player.setDeltaMovement(Vec3.ZERO);
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !Reve.isDreaming(mc.player)) dreamAge = -1;
        if (mc.level == null || mc.isPaused()) return;
        if (dreamAge >= 0) dreamAge++;
        RandomSource random = mc.level.random;
        for (Player player : mc.level.players()) {
            if (!Reve.isDreaming(player)) {
                SLEEP_YAW.remove(player.getUUID());
                continue;
            }
            if (player.tickCount % 3 != 0) continue;
            // Sa propre poussière en vue subjective gênerait : on ne la montre qu'en vue extérieure.
            if (player == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
            mc.level.addParticle(ParticleTypes.END_ROD,
                    player.getX() + (random.nextDouble() - 0.5D) * 2.2D,
                    player.getY() + 0.3D + random.nextDouble() * 1.4D,
                    player.getZ() + (random.nextDouble() - 0.5D) * 2.2D,
                    0.0D, 0.01D, 0.0D);
        }
    }

    /** En dernier : si un autre mod annule l'affichage, on ne laisse pas la pose empilée. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforePlayer(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!Reve.isDreaming(player)) return;
        PoseStack pose = event.getPoseStack();
        float yaw = SLEEP_YAW.computeIfAbsent(player.getUUID(), id -> player.yBodyRot);
        float breath = Mth.sin((player.tickCount + event.getPartialTick()) * 0.05F) * 0.025F;

        bodyRot = player.yBodyRot;
        bodyRotO = player.yBodyRotO;
        headRot = player.yHeadRot;
        headRotO = player.yHeadRotO;
        xRot = player.getXRot();
        xRotO = player.xRotO;
        walk = player.walkAnimation.speed();
        tickCount = player.tickCount;

        player.yBodyRot = player.yBodyRotO = yaw;
        player.yHeadRot = player.yHeadRotO = yaw + HEAD_TURN;
        player.setXRot(HEAD_DOWN);
        player.xRotO = HEAD_DOWN;
        player.walkAnimation.setSpeed(0.0F);
        player.tickCount = 0;           // fige le balancement des bras au repos

        pose.pushPose();
        // Allongé à plat sur le dos, autour du milieu du corps.
        pose.translate(0.0F, FLOAT_HEIGHT + breath, 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(0.0F, -0.9F, 0.0F);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterPlayer(RenderPlayerEvent.Post event) {
        Player player = event.getEntity();
        if (!Reve.isDreaming(player)) return;
        event.getPoseStack().popPose();
        player.yBodyRot = bodyRot;
        player.yBodyRotO = bodyRotO;
        player.yHeadRot = headRot;
        player.yHeadRotO = headRotO;
        player.setXRot(xRot);
        player.xRotO = xRotO;
        player.walkAnimation.setSpeed(walk);
        player.tickCount = tickCount;
    }

    /** Le pseudo suivrait la pose et s'afficherait de travers : on le cache pendant le sommeil. */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Player player && Reve.isDreaming(player)) {
            event.setCanRender(TriState.FALSE);
        }
    }
}
