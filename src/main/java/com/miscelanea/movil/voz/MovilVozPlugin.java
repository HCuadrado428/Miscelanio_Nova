package com.miscelanea.movil.voz;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.LocationalSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;
import com.miscelanea.movil.llamadas.Voz;

import java.util.Set;
import java.util.UUID;

/**
 * Plugin de Simple Voice Chat para las llamadas del móvil (lado servidor; dependencia OPCIONAL: esta clase solo la carga
 * el voicechat si está instalado, y nadie del mod la referencia). Va aparte del plugin de las voces
 * ({@code client/voz/plugin/MiscelaneaVozPlugin}), con su propio id.
 * <ul>
 *   <li>Cada paquete de micro de alguien en llamada se manda también a los demás de la llamada como sonido estático (sin
 *       posición: se oye a cualquier distancia o dimensión), salvo si se ha silenciado.</li>
 *   <li>La copia normal por proximidad que le llegaría a la pareja se cancela, para no oírlo doble.</li>
 *   <li>Si los dos están ya en el mismo grupo del voicechat no se hace nada (ya se oyen).</li>
 *   <li>Notas de voz: da el códec Opus del voicechat y, en el cliente, copia el micro del jugador mientras graba.</li>
 * </ul>
 */
@ForgeVoicechatPlugin
public class MovilVozPlugin implements VoicechatPlugin {
    private static volatile VoicechatServerApi api;

    @Override
    public String getPluginId() {
        return "miscelanea_movil";
    }

    /** Da al móvil el códec Opus del voicechat (para las notas de voz). */
    @Override
    public void initialize(VoicechatApi api) {
        MovilVoz.nuevoCodificador = () -> {
            OpusEncoder e = api.createEncoder();
            return new MovilVoz.Codificador() {
                @Override
                public byte[] codificar(short[] pcm) {
                    return e.encode(pcm);
                }

                @Override
                public void cerrar() {
                    e.close();
                }
            };
        };
        // para la mesa de DJ: el mismo códec en modo música (en modo voz, la música suena apagada y con menos volumen)
        try {
            api.createEncoder(de.maxhenkel.voicechat.api.opus.OpusEncoderMode.AUDIO).close();
            MovilVoz.nuevoCodificadorMusica = () -> {
                OpusEncoder e = api.createEncoder(de.maxhenkel.voicechat.api.opus.OpusEncoderMode.AUDIO);
                return new MovilVoz.Codificador() {
                    @Override
                    public byte[] codificar(short[] pcm) {
                        return e.encode(pcm);
                    }

                    @Override
                    public void cerrar() {
                        e.close();
                    }
                };
            };
        } catch (Throwable t) {
            MovilVoz.nuevoCodificadorMusica = null;   // voicechat antiguo: se queda el de voz
        }
        MovilVoz.nuevoDecodificador = () -> {
            OpusDecoder d = api.createDecoder();
            return new MovilVoz.Decodificador() {
                @Override
                public short[] decodificar(byte[] opus) {
                    return d.decode(opus);
                }

                @Override
                public void cerrar() {
                    d.close();
                }
            };
        };
    }

    @Override
    public void registerEvents(EventRegistration r) {
        // micro del jugador local (cliente) mientras graba una nota de voz
        r.registerEvent(ClientSoundEvent.class, e -> {
            var c = MovilVoz.microCliente;
            short[] a = e.getRawAudio();
            if (c != null && a != null && a.length > 0) c.accept(a.clone());
        });
        // cliente: cómo deja grabar el micro (desactivado, silenciado, pulsar para hablar) y qué micro tiene elegido
        r.registerEvent(de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent.class, e -> {
            de.maxhenkel.voicechat.api.VoicechatClientApi c = e.getVoicechat();
            MovilVoz.estadoMicro = () -> estadoMicro(c);
            MovilVoz.dispositivoMicro = () -> {
                try {
                    return c.getClientConfig().getString("microphone", "");
                } catch (Throwable t) {
                    return "";
                }
            };
        });
        r.registerEvent(VoicechatServerStartedEvent.class, e -> {
            api = e.getVoicechat();
            Voz.activar(MovilVozPlugin::conectado);
        });
        r.registerEvent(VoicechatServerStoppedEvent.class, e -> {
            api = null;
            Voz.desactivar();
        });
        r.registerEvent(MicrophonePacketEvent.class, MovilVozPlugin::micro);
        r.registerEvent(EntitySoundPacketEvent.class, MovilVozPlugin::quitarCopia);
        r.registerEvent(LocationalSoundPacketEvent.class, MovilVozPlugin::quitarCopia);
    }

    private static int estadoMicro(de.maxhenkel.voicechat.api.VoicechatClientApi c) {
        try {
            if (c.isDisabled()) return MovilVoz.MICRO_NADA;
            boolean porVoz = "VOICE".equalsIgnoreCase(c.getClientConfig().getString("microphone_activation_type", "PTT"));
            // el silencio de Simple Voice Chat solo cuenta con activación por voz (con pulsar para hablar, manda la tecla)
            if (porVoz && c.isMuted()) return MovilVoz.MICRO_NADA;
            if (!c.isDisconnected()) return MovilVoz.MICRO_SVC;
            return porVoz ? MovilVoz.MICRO_PROPIO : MovilVoz.MICRO_NADA;
        } catch (Throwable t) {
            return MovilVoz.MICRO_NADA;
        }
    }

    private static boolean conectado(UUID u) {
        VoicechatServerApi a = api;
        if (a == null) return false;
        VoicechatConnection c = a.getConnectionOf(u);
        return c != null && c.isInstalled() && !c.isDisabled();
    }

    private static boolean mismoGrupo(VoicechatConnection a, VoicechatConnection b) {
        Group ga = a.getGroup(), gb = b.getGroup();
        return ga != null && gb != null && ga.getId().equals(gb.getId());
    }

    /**
     * Lo que dice alguien que está en una llamada va también a los demás de la llamada (la regla está en {@link Voz},
     * Java puro y probada sin el chat de voz), como sonido estático. Lo que otro plugin haya cancelado (le ha silenciado,
     * por ejemplo) tampoco va por el móvil; a quien tiene el chat de voz apagado no se le manda.
     */
    private static void micro(MicrophonePacketEvent e) {
        VoicechatServerApi a = api;
        VoicechatConnection yo = e.getSenderConnection();
        if (a == null || yo == null || e.isCancelled()) return;
        UUID mio = yo.getPlayer().getUuid();
        Voz.marcarHabla(mio, System.currentTimeMillis());
        Set<UUID> destinos = Voz.destinos(mio);
        if (destinos.isEmpty()) return;
        StaticSoundPacket paquete = null;
        for (UUID otro : destinos) {
            VoicechatConnection c = a.getConnectionOf(otro);
            if (c == null || !c.isInstalled() || c.isDisabled() || mismoGrupo(yo, c)) continue;
            try {
                if (paquete == null) paquete = e.getPacket().toStaticSoundPacket();
                a.sendStaticSoundPacketTo(c, paquete);
            } catch (Throwable ignorado) {
                // un paquete que no se puede reenviar no corta la llamada
            }
        }
    }

    /** A quien ya le llega por el móvil se le quita la copia de cercanía: si están al lado, no lo oye dos veces. */
    private static void quitarCopia(PacketEvent<?> e) {
        VoicechatConnection de = e.getSenderConnection(), para = e.getReceiverConnection();
        if (de == null || para == null || mismoGrupo(de, para)) return;
        if (Voz.quitarCopia(de.getPlayer().getUuid(), para.getPlayer().getUuid())) e.cancel();
    }
}
