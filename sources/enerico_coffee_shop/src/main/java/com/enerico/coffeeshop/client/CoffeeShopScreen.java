package com.enerico.coffeeshop.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.couscous.skills.client.ClientData;
import com.enerico.coffeeshop.AchatPayload;
import com.enerico.coffeeshop.EnericoCoffeeShop;
import com.enerico.coffeeshop.ModItems;
import com.enerico.coffeeshop.Produit;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** La boutique : une carte par produit, avec son modèle 3D qui tourne, son prix et un bouton Acheter. */
public class CoffeeShopScreen extends Screen {
    private static final ResourceLocation FEUILLE = ResourceLocation.fromNamespaceAndPath(EnericoCoffeeShop.MOD_ID, "textures/gui/feuille.png");

    private static final int GAP = 6;
    private static final int CARTE_H = 158;

    /** Agrandissement par produit dans la boutique (les objets fins sont agrandis). Ordre = Produit.values(). */
    private static final float[] ZOOM = {1.05f, 1.0f, 1.3f, 0.95f, 1.2f};

    private final Screen parent;
    private final List<Button> boutons = new ArrayList<>();
    private final List<ItemStack> piles = new ArrayList<>();

    public CoffeeShopScreen(Screen parent) {
        super(Component.translatable("gui.enerico_coffee_shop.titre"));
        this.parent = parent;
        for (Produit p : Produit.values()) piles.add(ModItems.pile(p));
    }

    private int carteL() {
        int n = Produit.values().length;
        return Math.max(62, Math.min(88, (this.width - 24 - (n - 1) * GAP) / n));
    }

    private int gauche() {
        int n = Produit.values().length;
        return (this.width - (n * carteL() + (n - 1) * GAP)) / 2;
    }

    private int haut() {
        return Math.max(40, (this.height - CARTE_H) / 2 + 6);
    }

    @Override
    protected void init() {
        boutons.clear();
        int cl = carteL();
        for (int i = 0; i < Produit.values().length; i++) {
            final int index = i;
            int x = gauche() + i * (cl + GAP);
            Button b = Button.builder(Component.translatable("gui.enerico_coffee_shop.acheter"),
                            btn -> PacketDistributor.sendToServer(new AchatPayload(index)))
                    .bounds(x + 6, haut() + CARTE_H - 26, cl - 12, 20)
                    .build();
            boutons.add(this.addRenderableWidget(b));
        }
        this.addRenderableWidget(Button.builder(Component.translatable("gui.enerico_coffee_shop.retour"), btn -> this.onClose())
                .bounds(this.width / 2 - 40, haut() + CARTE_H + 10, 80, 20).build());
        actualiser();
    }

    private void actualiser() {
        for (int i = 0; i < boutons.size(); i++) {
            boutons.get(i).active = ClientData.money + 1e-9 >= Produit.values()[i].prix;
        }
    }

    @Override
    public void tick() {
        actualiser();
    }

    /**
     * Screen.render() dessine d'abord le fond, PUIS les boutons : les cartes doivent donc être dessinées ici,
     * dans le fond, sinon elles recouvriraient les boutons « Acheter ».
     */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        dessinerBoutique(g, mouseX, mouseY);
    }

    private void dessinerBoutique(GuiGraphics g, int mouseX, int mouseY) {
        // en-tête : logo, titre, argent
        int cx = this.width / 2;
        int topTitre = haut() - 34;
        int largeurTitre = this.font.width(this.title);
        int debut = cx - (24 + 6 + largeurTitre) / 2;               // logo + titre, centrés ensemble
        g.blit(FEUILLE, debut, topTitre - 4, 24, 24, 0f, 0f, 64, 64, 64, 64);
        g.drawString(this.font, this.title, debut + 30, topTitre + 4, 0xFF7CFF8A, true);
        g.drawCenteredString(this.font,
                Component.translatable("gui.enerico_coffee_shop.argent", String.format(Locale.ROOT, "%.2f", ClientData.money)),
                cx, topTitre + 16, 0xFFFFD700);

        float temps = (Util.getMillis() % 100000L) / 1000.0f;
        int cl = carteL();
        Produit[] produits = Produit.values();
        for (int i = 0; i < produits.length; i++) {
            Produit p = produits[i];
            int x = gauche() + i * (cl + GAP);
            int y = haut();
            boolean survol = mouseX >= x && mouseX < x + cl && mouseY >= y && mouseY < y + CARTE_H;

            // carte
            int bord = survol ? 0xFF7CFF8A : 0xFF2F6B3A;
            g.fill(x - 1, y - 1, x + cl + 1, y + CARTE_H + 1, bord);
            g.fillGradient(x, y, x + cl, y + CARTE_H, survol ? 0xF0204A2A : 0xF0152E1B, 0xF00A160D);
            g.fill(x, y + 72, x + cl, y + 73, 0x55000000);

            // modèle 3D qui tourne (plus vite quand on le survole)
            float angle = temps * (survol ? 120.0f : 55.0f) + i * 50.0f;
            modele(g, piles.get(i), x + cl / 2.0f, y + 38.0f, Math.min(64.0f, cl * 0.80f) * ZOOM[i], angle);

            // nom, prix, bouffées, jauge de fumée
            g.drawCenteredString(this.font, piles.get(i).getHoverName(), x + cl / 2, y + 77, 0xFFFFFFFF);
            g.drawCenteredString(this.font, p.formatPrix(), x + cl / 2, y + 89,
                    ClientData.money + 1e-9 >= p.prix ? 0xFF55FF55 : 0xFFFF5555);
            g.drawCenteredString(this.font,
                    Component.translatable("gui.enerico_coffee_shop.bouffees", p.bouffees), x + cl / 2, y + 100, 0xFFAAAAAA);
            jaugeFumee(g, x + cl / 2, y + 112, p.niveauFumee());
        }
    }

    /** 5 petits nuages : plus il y en a de pleins, plus le produit fait de fumée. */
    private void jaugeFumee(GuiGraphics g, int centreX, int y, int niveau) {
        int largeur = 5 * 9 - 2;
        int x0 = centreX - largeur / 2;
        for (int k = 0; k < 5; k++) {
            int x = x0 + k * 9;
            int c = k < niveau ? 0xFFE8E8E8 : 0xFF3A4A3E;
            g.fill(x + 1, y, x + 6, y + 1, c);
            g.fill(x, y + 1, x + 7, y + 4, c);
            g.fill(x + 1, y + 4, x + 6, y + 5, c);
        }
        g.drawCenteredString(this.font, Component.translatable("gui.enerico_coffee_shop.fumee"), centreX, y + 7, 0xFF8FA896);
    }

    /** Dessine l'objet en 3D, centré en (cx, cy), tournant sur lui-même. */
    private void modele(GuiGraphics g, ItemStack pile, float cx, float cy, float taille, float angle) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel modele = mc.getItemRenderer().getModel(pile, mc.level, mc.player, 0);
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(cx, cy, 150.0f);
        ps.scale(taille, -taille, taille);                    // l'axe Y de l'écran est inversé
        ps.mulPose(Axis.XP.rotationDegrees(-16.0f));
        ps.mulPose(Axis.YP.rotationDegrees(angle));
        RenderSystem.enableDepthTest();
        boolean plat = !modele.usesBlockLight();
        if (plat) Lighting.setupForFlatItems();
        else Lighting.setupFor3DItems();
        mc.getItemRenderer().render(pile, ItemDisplayContext.NONE, false, ps, g.bufferSource(),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, modele);
        g.flush();
        if (plat) Lighting.setupFor3DItems();
        RenderSystem.enableDepthTest();
        ps.popPose();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
