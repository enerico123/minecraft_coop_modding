package com.enerico.concert;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

import javax.sound.sampled.AudioFormat;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundSource;

/**
 * La musique, posée à l'emplacement de la scène (elle s'entend de loin, puis s'atténue).
 * Minecraft ne sait pas démarrer un OGG au milieu : on saute donc le début nous-mêmes,
 * pour caler la musique sur le spectacle (reprise, /concert seek, joueur qui arrive en retard).
 */
final class MusiqueInstance extends AbstractSoundInstance {
    private final double sauter;

    MusiqueInstance(double x, double y, double z, double sauterSecondes) {
        super(ModSounds.CONCERT.get(), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.x = x;
        this.y = y;
        this.z = z;
        this.volume = 1.0F;
        this.pitch = 1.0F;
        this.looping = false;
        this.attenuation = Attenuation.LINEAR;
        this.relative = false;
        this.sauter = sauterSecondes;
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary bibliotheque, Sound son, boolean boucle) {
        CompletableFuture<AudioStream> flux = super.getStream(bibliotheque, son, boucle);
        if (sauter <= 0.05D) return flux;
        // thenApply tourne hors du fil de rendu : le décodage du début n'accroche pas le jeu.
        return flux.thenApply(this::sauter);
    }

    private AudioStream sauter(AudioStream flux) {
        AudioFormat format = flux.getFormat();
        long octets = (long) (sauter * format.getSampleRate()) * format.getFrameSize();
        ByteBuffer reste = null;
        try {
            while (octets > 0) {
                ByteBuffer morceau = flux.read((int) Math.min(octets, 16384L));
                if (morceau == null || !morceau.hasRemaining()) break;
                int pris = (int) Math.min(octets, morceau.remaining());
                octets -= pris;
                if (pris < morceau.remaining()) {
                    morceau.position(morceau.position() + pris);
                    reste = morceau;
                    break;
                }
            }
        } catch (IOException e) {
            // On joue depuis l'endroit atteint.
        }
        return new Decale(flux, reste);
    }

    /** Un flux dont le début a déjà été consommé. */
    private static final class Decale implements AudioStream {
        private final AudioStream flux;
        private ByteBuffer reste;

        Decale(AudioStream flux, ByteBuffer reste) {
            this.flux = flux;
            this.reste = reste;
        }

        @Override
        public AudioFormat getFormat() {
            return flux.getFormat();
        }

        @Override
        public ByteBuffer read(int taille) throws IOException {
            if (reste != null) {
                ByteBuffer rendu = reste;
                reste = null;
                return rendu;
            }
            return flux.read(taille);
        }

        @Override
        public void close() throws IOException {
            flux.close();
        }
    }
}
