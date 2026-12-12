package com.enerico.relance;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Boutons et compte à rebours ajoutés sous l'écran de déconnexion. */
@EventBusSubscriber(modid = EnericoRelance.MOD_ID, value = Dist.CLIENT)
public class DisconnectButtons {
    private static final int COUNTDOWN_TICKS = 5 * 20;
    private static final int RETRY_TICKS = 10 * 20;

    private static Screen screen;                 // l'écran de déconnexion suivi
    private static final List<Button> buttons = new ArrayList<>();
    private static List<AbstractWidget> vanilla = List.of();
    private static boolean restart;               // le kick contenait le marqueur
    private static boolean retrying;              // connexion ratée juste après une relance
    private static int remaining;                 // ticks avant relance, -1 = pas de compte à rebours
    private static Component notice;              // message affiché sous les boutons
    private static Relauncher.Plan plan;          // comment relancer, ou pourquoi c'est impossible
    private static int textY;                     // hauteur de ce message

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof DisconnectedScreen disconnected)) return;

        if (screen != disconnected) {
            screen = disconnected;
            restart = disconnected.details.reason().getString().contains(EnericoRelance.RESTART_MARKER);
            retrying = !restart && Retry.shouldRetry(disconnected.details.reason());
            plan = Relauncher.plan();
            if (retrying) {
                remaining = RETRY_TICKS;
                notice = null;
            } else {
                remaining = restart && plan.possible() ? COUNTDOWN_TICKS : -1;
                notice = plan.possible() ? null : Component.translatable(plan.problem());
                if (Retry.gaveUp()) notice = Component.translatable("enerico_relance.gave_up");
            }
        }

        List<AbstractWidget> existing = new ArrayList<>();
        for (GuiEventListener listener : event.getListenersList()) {
            if (listener instanceof AbstractWidget widget) existing.add(widget);
        }
        vanilla = existing;

        buttons.clear();
        if (restart || retrying) {
            buttons.add(Button.builder(
                            Component.translatable(retrying ? "enerico_relance.retry_now" : "enerico_relance.now"),
                            b -> act())
                    .size(150, 20).build());
            Button cancel = Button.builder(Component.translatable("enerico_relance.cancel"), b -> {
                remaining = -1;
                b.active = false;
                if (retrying) Retry.stop();
            }).size(100, 20).build();
            cancel.active = remaining > 0;
            buttons.add(cancel);
        } else {
            buttons.add(Button.builder(Component.translatable("enerico_relance.restart_game"), b -> relaunch())
                    .size(200, 20).build());
        }
        // Bouton de relance grisé, explication dessous.
        if (!retrying && !plan.possible()) buttons.get(0).active = false;
        place();
        buttons.forEach(event::addListener);
    }

    /**
     * Placement (refait à chaque image, au cas où la fenêtre change de taille).
     * Après un redémarrage, « Relancer maintenant » prend la première place et le bouton d'origine
     * (retour à la liste des serveurs) n'apparaît qu'une fois la relance automatique annulée.
     * Pour une autre déconnexion, notre bouton vient simplement sous ceux du jeu.
     */
    private static void place() {
        List<AbstractWidget> originals = vanilla.stream().filter(w -> w instanceof Button).toList();
        int width = buttons.stream().mapToInt(Button::getWidth).sum() + 6 * (buttons.size() - 1);
        int x = (screen.width - width) / 2;
        boolean first = restart || retrying;
        int y = first
                ? originals.stream().mapToInt(AbstractWidget::getY).min().orElse(screen.height / 2)
                : vanilla.stream().mapToInt(w -> w.getY() + w.getHeight()).max().orElse(screen.height / 2) + 6;
        y = Math.min(y, screen.height - 70);
        for (Button button : buttons) {
            button.setPosition(x, y);
            x += button.getWidth() + 6;
        }
        textY = y + 26;
        if (first) {
            boolean counting = remaining > 0;
            int below = y + 24;
            for (AbstractWidget original : originals) {
                original.visible = !counting;
                original.setPosition((screen.width - original.getWidth()) / 2, below);
                below += original.getHeight() + 4;
            }
            if (!counting) textY = below + 4;
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        // Le décompte n'avance que tant que le joueur reste sur cet écran.
        if (remaining <= 0 || Minecraft.getInstance().screen != screen) return;
        if (--remaining == 0) act();
    }

    @SubscribeEvent
    public static void onRenderPre(ScreenEvent.Render.Pre event) {
        if (event.getScreen() == screen && !buttons.isEmpty()) place();
    }

    @SubscribeEvent
    public static void onRenderPost(ScreenEvent.Render.Post event) {
        if (event.getScreen() != screen || buttons.isEmpty()) return;
        Component line = notice;
        if (line == null && retrying) {
            line = remaining > 0
                    ? Component.translatable("enerico_relance.retrying", (remaining + 19) / 20)
                    : Component.translatable("enerico_relance.retry_cancelled");
        }
        if (line == null && restart) {
            line = remaining > 0
                    ? Component.translatable("enerico_relance.countdown", (remaining + 19) / 20)
                    : Component.translatable("enerico_relance.cancelled");
        }
        if (line == null) return;
        event.getGuiGraphics().drawCenteredString(Minecraft.getInstance().font, line, screen.width / 2, textY, 0xFFD27F);
    }

    private static void act() {
        if (retrying) {
            remaining = -1;
            Retry.connect();
        } else {
            relaunch();
        }
    }

    private static void relaunch() {
        remaining = -1;
        if (!Relauncher.relaunch(plan)) notice = Component.translatable("enerico_relance.problem.failed");
    }
}
