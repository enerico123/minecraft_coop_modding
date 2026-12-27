package com.enerico.coffeeshop.client;

import com.couscous.skills.client.SkillScreen;
import com.enerico.coffeeshop.EnericoCoffeeShop;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Le bouton « COFFEE SHOP » ajouté à l'écran de compétences de Malik (touche K), sans toucher à son mod.
 * Il est caché sous le bord de l'écran, en bas à droite, et SORT quand la souris s'approche du coin.
 */
@EventBusSubscriber(modid = EnericoCoffeeShop.MOD_ID, value = Dist.CLIENT)
public final class BoutonCoffeeShop {
    private static final ResourceLocation FEUILLE = ResourceLocation.fromNamespaceAndPath(EnericoCoffeeShop.MOD_ID, "textures/gui/feuille.png");

    private static final int LARGEUR = 136;
    private static final int HAUTEUR = 28;
    private static final int MARGE = 6;
    /** Partie toujours visible quand le bouton est rangé (un liseré vert, pour qu'on le devine). */
    private static final int LISERE = 3;
    /** Zone (en pixels autour du bouton) où l'approche de la souris le fait sortir. */
    private static final int ZONE = 64;

    /** 0 = rangé, 1 = sorti. */
    private static float sortie = 0.0f;
    private static long dernierMs = 0L;

    private BoutonCoffeeShop() {}

    private static int gauche(Screen ecran) {
        return ecran.width - LARGEUR - MARGE;
    }

    private static int haut(Screen ecran) {
        return Mth.floor(ecran.height - LISERE - sortie * (HAUTEUR - LISERE));
    }

    @SubscribeEvent
    public static void ouverture(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof SkillScreen) {
            sortie = 0.0f;
            dernierMs = Util.getMillis();
        }
    }

    @SubscribeEvent
    public static void rendu(ScreenEvent.Render.Post event) {
        Screen ecran = event.getScreen();
        if (!(ecran instanceof SkillScreen)) return;

        int mx = event.getMouseX();
        int my = event.getMouseY();

        // La souris est-elle près du coin bas-droit (ou déjà sur le bouton) ?
        boolean proche = mx >= gauche(ecran) - ZONE && my >= ecran.height - HAUTEUR - ZONE;
        long maintenant = Util.getMillis();
        float dt = Math.min(0.1f, (maintenant - dernierMs) / 1000.0f);
        dernierMs = maintenant;
        float cible = proche ? 1.0f : 0.0f;
        sortie += (cible - sortie) * (1.0f - (float) Math.exp(-dt * 13.0f));
        if (Math.abs(cible - sortie) < 0.002f) sortie = cible;

        int x = gauche(ecran);
        int y = haut(ecran);
        boolean survol = sortie > 0.4f && mx >= x && mx < x + LARGEUR && my >= y && my < y + HAUTEUR;

        dessiner(event.getGuiGraphics(), x, y, survol);
    }

    private static void dessiner(GuiGraphics g, int x, int y, boolean survol) {
        int w = LARGEUR;
        int h = HAUTEUR + 4;                       // dépasse sous l'écran : jamais de vide visible
        int bord = survol ? 0xFF7CFF8A : 0xFF2F8F3E;
        int haut = survol ? 0xF02F7A3A : 0xF01C4A26;
        int bas = survol ? 0xF01D5226 : 0xF010301A;

        // ombre
        g.fill(x - 1, y - 2, x + w + 1, y, 0x55000000);
        // corps avec coins du haut taillés
        g.fill(x + 2, y, x + w - 2, y + 1, bord);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, bord);
        g.fill(x, y + 2, x + w, y + h, bord);
        g.fillGradient(x + 2, y + 1, x + w - 2, y + 2, haut, haut);
        g.fillGradient(x + 1, y + 2, x + w - 1, y + h, haut, bas);

        // logo feuille
        g.blit(FEUILLE, x + 7, y + 3, 22, 22, 0f, 0f, 64, 64, 64, 64);

        // texte
        Minecraft mc = Minecraft.getInstance();
        g.drawString(mc.font, "COFFEE SHOP", x + 34, y + 10, survol ? 0xFFFFFFFF : 0xFFD8FFD8, true);
    }

    @SubscribeEvent
    public static void clic(ScreenEvent.MouseButtonPressed.Pre event) {
        Screen ecran = event.getScreen();
        if (!(ecran instanceof SkillScreen) || event.getButton() != 0) return;
        int x = gauche(ecran);
        int y = haut(ecran);
        double mx = event.getMouseX();
        double my = event.getMouseY();
        if (sortie > 0.4f && mx >= x && mx < x + LARGEUR && my >= y && my < y + HAUTEUR) {
            Minecraft mc = Minecraft.getInstance();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            mc.setScreen(new CoffeeShopScreen(ecran));
            event.setCanceled(true);
        }
    }
}
