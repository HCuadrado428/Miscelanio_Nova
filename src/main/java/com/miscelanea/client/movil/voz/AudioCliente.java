package com.miscelanea.client.movil.voz;

import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.voz.MovilVoz;
import com.miscelanea.movil.voz.SonidoMvz;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Hace sonar lo grabado con el micro ({@link SonidoMvz}): las notas de voz y el sonido de los vídeos (y de la pantalla de
 * vídeo de la rave). Se descomprime con el códec de Simple Voice Chat y suena con un sonido propio en streaming (en la
 * categoría Voz, sin posición), así que solo lo oye quien lo reproduce. Suena una sola cosa a la vez: empezar otra para
 * la anterior.
 */
public final class AudioCliente {

    private AudioCliente() {}

    private static final AudioFormat FORMATO = new AudioFormat(MicroCliente.HZ, 16, 1, true, false);

    private static SoundInstance sonando;
    /** Quién ha puesto lo que suena (una nota, un vídeo...), cuándo empezó y lo que dura (ms). */
    private static Object duenoSonando;
    private static long empezo;
    private static int dura;

    /** Si se puede oír algo grabado (hace falta el códec de Simple Voice Chat). */
    public static boolean disponible() {
        return MovilVoz.nuevoDecodificador != null;
    }

    /** Descomprime un sonido entero (PCM a 48 kHz, mono), o null si no se puede. */
    public static short[] descomprimir(byte[] b) {
        var f = MovilVoz.nuevoDecodificador;
        List<byte[]> paquetes = SonidoMvz.paquetes(b);
        if (f == null || paquetes == null) return null;
        MovilVoz.Decodificador d = null;
        try {
            d = f.get();
            short[] out = new short[paquetes.size() * MicroCliente.TRAMA];
            int pos = 0;
            for (byte[] p : paquetes) {
                short[] s = d.decodificar(p.length == 0 ? null : p);
                if (s == null) continue;
                int q = Math.min(s.length, out.length - pos);
                System.arraycopy(s, 0, out, pos, q);
                pos += q;
            }
            return pos == out.length ? out : java.util.Arrays.copyOf(out, pos);
        } catch (Throwable t) {
            return null;
        } finally {
            if (d != null) d.cerrar();
        }
    }

    /**
     * Hace sonar ese PCM desde {@code desdeMs}, de parte de {@code dueno} (para saber luego si es suyo lo que suena).
     * @return si ha empezado
     */
    public static boolean sonar(Object dueno, short[] pcm, int desdeMs) {
        parar();
        if (pcm == null) return false;
        int desde = (int) Math.min(pcm.length, (long) Math.max(0, desdeMs) * MicroCliente.HZ / 1000L);
        if (desde >= pcm.length) return false;
        sonando = new Sonido(pcm, desde);
        duenoSonando = dueno;
        empezo = Util.getMillis() - Math.max(0, desdeMs);
        dura = (int) ((long) pcm.length * 1000L / MicroCliente.HZ);
        Minecraft.getInstance().getSoundManager().play(sonando);
        return true;
    }

    /** Para lo que suene (sea de quien sea). */
    public static void parar() {
        if (sonando != null) Minecraft.getInstance().getSoundManager().stop(sonando);
        sonando = null;
        duenoSonando = null;
    }

    /** Para lo que suene si es de ese dueño. */
    public static void parar(Object dueno) {
        if (dueno != null && dueno.equals(duenoSonando)) parar();
    }

    /** Si ahora suena algo de ese dueño. */
    public static boolean suena(Object dueno) {
        if (sonando == null || dueno == null || !dueno.equals(duenoSonando)) return false;
        if (Util.getMillis() - empezo > dura + 300L || (Util.getMillis() - empezo > 600L && !Minecraft.getInstance().getSoundManager().isActive(sonando))) {
            sonando = null;
            duenoSonando = null;
            return false;
        }
        return true;
    }

    /** Lo que va sonando de lo de ese dueño (0 a 1). */
    public static float progreso(Object dueno) {
        if (!suena(dueno) || dura <= 0) return 0;
        return Math.min(1, (Util.getMillis() - empezo) / (float) dura);
    }

    /** Sonido sin posición que lee el PCM ya descomprimido (Forge deja que un SoundInstance dé su propio flujo). */
    private static final class Sonido extends AbstractSoundInstance {
        private final short[] pcm;
        private final int desde;

        Sonido(short[] pcm, int desde) {
            super(MovilRegistro.NOTA_VOZ.get(), SoundSource.VOICE, RandomSource.create());
            this.pcm = pcm;
            this.desde = desde;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 1.0F;
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
            return CompletableFuture.completedFuture(new Flujo(pcm, desde));
        }
    }

    private static final class Flujo implements AudioStream {
        private final short[] pcm;
        private int pos;

        Flujo(short[] pcm, int desde) {
            this.pcm = pcm;
            this.pos = desde;
        }

        @Override
        public AudioFormat getFormat() {
            return FORMATO;
        }

        @Override
        public ByteBuffer read(int size) {
            int n = Math.max(0, Math.min(size / 2, pcm.length - pos));
            ByteBuffer b = BufferUtils.createByteBuffer(n * 2);
            for (int i = 0; i < n; i++) b.putShort(pcm[pos + i]);
            pos += n;
            b.flip();
            return b;
        }

        @Override
        public void close() {}
    }
}
