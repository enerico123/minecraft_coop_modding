package com.enerico.horloge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/** Le son de la fin : l'aspiration par-dessus la musique, puis « TK- » qui coupe tout. */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID, value = Dist.CLIENT)
public final class HorlogeFin {
    private static final SoundEvent IMPLOSION = event("implosion");
    private static final SoundEvent TK = event("tk");

    private static final int IMPLOSION_LEAD = 20;     // le son démarre 1 s avant la fin du rembobinage

    private static boolean sucking, cut;

    private HorlogeFin() {}

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, name));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.player == null) return;
        double t = HorlogeClient.rewindTime(0.0F);
        if (t < 0.0D) {
            sucking = cut = false;
            return;
        }
        int end = HorlogeClient.state().departAge();
        boolean soon = end >= 0 || t * 20.0D >= HorlogeClient.timeline().duration() * 20.0D - IMPLOSION_LEAD;
        if (!soon) {
            sucking = cut = false;
            return;
        }
        // L'aspiration arrive par-dessus la musique du rembobinage, et culmine au « TK- ».
        if (!sucking && end < HorlogeEvenement.DEPART_TICKS) {
            sucking = true;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(IMPLOSION, 1.0F, 1.0F));
        }
        if (!cut && end >= HorlogeEvenement.DEPART_TICKS) {
            cut = true;
            mc.getSoundManager().stop();                 // la seule coupure nette : tout, d'un coup
            mc.getSoundManager().play(SimpleSoundInstance.forUI(TK, 1.0F, 1.0F));
        }
    }

    /** Le silence : aucun bruit du monde dans le noir du rêve. */
    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (event.getSound() != null && ReveClient.isMuted()
                && !event.getSound().getLocation().getNamespace().equals(EnericoHorloge.MOD_ID)) {
            event.setSound(null);
        }
    }
}
