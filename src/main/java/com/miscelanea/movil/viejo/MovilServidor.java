package com.miscelanea.movil.viejo;

import com.miscelanea.movil.MovilConfig;
import com.miscelanea.movil.MovilItem;
import com.miscelanea.movil.MovilRegistro;

import com.miscelanea.Miscelanea;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lado servidor del móvil de antes, en lo que aún no se ha rehecho (hasta {@code nova-movil-2} y {@code nova-movil-3}):
 * perfiles y números para las llamadas, la galería de fotos de cada jugador, la pose de "mirar el móvil" para los demás
 * y el reparto de los paquetes. Las llamadas están en {@link Llamadas}. Los chats, el banco, los ajustes, la linterna y
 * las caras ya son del móvil nuevo ({@code com.miscelanea.movil}, {@code com.miscelanea.banco}): aquí solo quedan los
 * ganchos para que lo viejo use lo nuevo (tono y silencio de Ajustes, el flash de la Linterna). Los chats viejos siguen
 * en {@link MovilDatos} (no se borran) pero ya no se atienden; las notas de voz, que iban en ellos, vuelven con los
 * chats nuevos en {@code nova-movil-3}.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class MovilServidor {
    private MovilServidor() {}

    public static final int MAX_TEXTO = 256, MAX_NOMBRE_GRUPO = 24, MAX_MIEMBROS = 16;
    private static final Map<UUID, Integer> POSES = new HashMap<>();
    private static final Map<UUID, Long> ULT_MENSAJE = new HashMap<>(), ULT_FOTO = new HashMap<>();

    /** Lo viejo se entera de lo nuevo: si cambian los ajustes (tono, silencio), se le vuelve a mandar al jugador lo de antes. */
    public static void enganchar() {
        com.miscelanea.movil.apps.Ajustes.alCambiar = com.miscelanea.movil.apps.Ajustes.alCambiar.andThen(MovilServidor::sync);
    }

    public static boolean tieneMovil(ServerPlayer p) {
        return p.getInventory().hasAnyMatching(MovilRegistro::esMovil);
    }

    /**
     * Nombre que se ve en el móvil: el que muestra el juego (si un mod como Fake Name le ha puesto otro, ese), sin
     * colores ni equipos.
     */
    public static String nombre(ServerPlayer p) {
        String n;
        try {
            n = net.minecraftforge.event.ForgeEventFactory.getPlayerDisplayName(p, net.minecraft.network.chat.Component.literal(p.getGameProfile().getName())).getString();
        } catch (RuntimeException e) {
            n = p.getGameProfile().getName();
        }
        n = limpiar(n.replaceAll("§.", ""), 32);
        return n.isEmpty() ? p.getGameProfile().getName() : n;
    }

    /** Pone al día el nombre guardado (si se lo ha cambiado con Fake Name, por ejemplo). Devuelve si cambió. */
    public static boolean refrescarNombre(ServerPlayer p) {
        MovilDatos.Perfil pf = datos(p.server).perfil(p.getUUID(), nombre(p));
        String n = nombre(p);
        if (n.equals(pf.nombre)) return false;
        pf.nombre = n;
        datos(p.server).setDirty();
        return true;
    }

    public static MovilDatos datos(MinecraftServer s) {
        return MovilDatos.de(s);
    }

    public static String nombreDe(MinecraftServer s, UUID u) {
        MovilDatos.Perfil p = datos(s).perfiles.get(u);
        return p == null ? "?" : p.nombre;
    }

    /** Texto de un mensaje: sin códigos de formato, sin emojis (pares sustitutos) ni caracteres raros, y recortado. */
    public static String limpiar(String s, int max) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length() && b.length() < max; i++) {
            char c = s.charAt(i);
            if (Character.isSurrogate(c) || c == '§' || !SharedConstants.isAllowedChatCharacter(c)) continue;
            b.append(c);
        }
        return b.toString().trim();
    }

    // ------------------------------------------------------------------ eventos
    @SubscribeEvent
    public static void entrar(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            datos(p.server).perfil(p.getUUID(), nombre(p));
            sync(p);
        }
    }

    @SubscribeEvent
    public static void salir(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Llamadas.salir(p);
            NotasVoz.salir(p);
            Clips.salir(p);
            Ubicaciones.salir(p);
            POSES.remove(p.getUUID());
            ULT_MENSAJE.remove(p.getUUID());
            ULT_FOTO.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void verJugador(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer otro && e.getEntity() instanceof ServerPlayer yo) {
            Integer m = POSES.get(otro.getUUID());
            if (m != null && m != MovilRed.POSE_NADA)
                MovilRed.aJugador(yo, MovilRed.S_POSE, b -> {
                    b.writeVarInt(otro.getId());
                    b.writeByte(m);
                });
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.getServer() != null) {
            Llamadas.tick(e.getServer());
            if (e.getServer().getTickCount() % 100 == 37) {
                boolean cambio = false;
                for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) cambio |= refrescarNombre(p);
                if (cambio) for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) if (tieneMovil(p)) sync(p);
            }
            Ubicaciones.tick(e.getServer());
        }
    }

    // ------------------------------------------------------------------ paquetes

    /**
     * De qué app es cada paquete del canal viejo: si esa app está apagada ({@code movil.<id>.activa}), no se atiende. Los
     * que no están aquí no son de ninguna app, pero también piden llevar el móvil.
     */
    private static final Map<Integer, com.miscelanea.movil.AppMovil> APP_DE = Map.ofEntries(
            Map.entry(MovilRed.C_FOTO_SUBIR, AppsViejas.CAMARA), Map.entry(MovilRed.C_CLIP_TROZO, AppsViejas.CAMARA),
            Map.entry(MovilRed.C_FLASH, AppsViejas.CAMARA),
            Map.entry(MovilRed.C_FOTOS, AppsViejas.FOTOS), Map.entry(MovilRed.C_FOTO_BORRAR, AppsViejas.FOTOS),
            Map.entry(MovilRed.C_CLIP_PEDIR, AppsViejas.FOTOS),
            Map.entry(MovilRed.C_LLAMAR, AppsViejas.LLAMADAS), Map.entry(MovilRed.C_LLAMAR_NUMERO, AppsViejas.LLAMADAS),
            Map.entry(MovilRed.C_LLAMAR_GRUPO, AppsViejas.LLAMADAS), Map.entry(MovilRed.C_SILENCIAR, AppsViejas.LLAMADAS),
            Map.entry(MovilRed.C_CAMBIAR_LLAMADA, AppsViejas.LLAMADAS), Map.entry(MovilRed.C_CONTESTAR, AppsViejas.LLAMADAS),
            Map.entry(MovilRed.C_VIDEO, AppsViejas.LLAMADAS),
            Map.entry(MovilRed.C_UBI_COMPARTIR, AppsViejas.MAPA),
            Map.entry(MovilRed.C_MG_FEED, AppsViejas.MINEGRAM), Map.entry(MovilRed.C_MG_PUBLICAR, AppsViejas.MINEGRAM),
            Map.entry(MovilRed.C_MG_LIKE, AppsViejas.MINEGRAM), Map.entry(MovilRed.C_MG_POST, AppsViejas.MINEGRAM),
            Map.entry(MovilRed.C_MG_COMENTAR, AppsViejas.MINEGRAM), Map.entry(MovilRed.C_MG_BORRAR, AppsViejas.MINEGRAM),
            Map.entry(MovilRed.C_MG_PERFIL, AppsViejas.MINEGRAM), Map.entry(MovilRed.C_MG_SEGUIR, AppsViejas.MINEGRAM),
            Map.entry(MovilRed.C_MG_NOTIS, AppsViejas.MINEGRAM),
            // las notas de voz iban en los chats viejos, que ya no se abren
            Map.entry(MovilRed.C_VOZ_PEDIR, com.miscelanea.movil.chats.Chats.APP));
    /** Los que se atienden sin más (no hay forma de abusar de ellos y sí de quedarse colgado sin ellos): no son de ninguna app. */
    private static final java.util.Set<Integer> SIEMPRE = java.util.Set.of(MovilRed.C_COLGAR, MovilRed.C_UBI_PARAR);
    /** Los que se entienden, aunque no sean de ninguna app. */
    private static final java.util.Set<Integer> SIN_APP = java.util.Set.of(MovilRed.C_POSE, MovilRed.C_SYNC, MovilRed.C_FOTO_PEDIR,
            MovilRed.C_VOZ_TROZO);

    /**
     * Si a ese jugador se le atiende ahora ese paquete del canal viejo, con las mismas reglas que el canal nuevo: su app
     * está activa, lleva el móvil y no lo tiene bloqueado ni retenido por un admin. Se atienden siempre: colgar, dejar de
     * compartir la ubicación, dejar la pose de mirar el móvil y pedir la foto de un marco (los marcos se ven sin móvil; el
     * servidor mira después quién puede verla).
     */
    public static boolean seAtiende(ServerPlayer p, int tipo, FriendlyByteBuf b) {
        if (SIEMPRE.contains(tipo)) return true;
        boolean primeroCero = b.isReadable() && b.getByte(b.readerIndex()) == 0;
        if (tipo == MovilRed.C_POSE && primeroCero) return true;
        if (tipo == MovilRed.C_FOTO_PEDIR && b.isReadable() && b.getByte(b.readerIndex()) == MovilRed.FOTO_ADJUNTA) return true;
        com.miscelanea.movil.AppMovil app = APP_DE.get(tipo);
        if (tipo == MovilRed.C_FOTO_PEDIR) app = b.isReadable() && b.getByte(b.readerIndex()) == MovilRed.FOTO_MINEGRAM ? AppsViejas.MINEGRAM : AppsViejas.FOTOS;
        if (app == null && !SIN_APP.contains(tipo)) return false;
        if (app != null && !AppsViejas.activa(app)) return false;
        return com.miscelanea.movil.red.MovilRed.llevaMovil.test(p) && !com.miscelanea.movil.red.MovilRed.CANAL.bloqueado.test(p)
                && !com.miscelanea.movil.red.MovilRed.retenido.test(p);
    }

    public static void recibir(ServerPlayer p, int tipo, FriendlyByteBuf b) {
        try {
            if (!seAtiende(p, tipo, b)) return;
            switch (tipo) {
                case MovilRed.C_POSE -> pose(p, b.readByte());
                case MovilRed.C_SYNC -> sync(p);
                case MovilRed.C_FOTO_SUBIR -> subirFoto(p, b.readByteArray(MovilConfig.TOPE_BYTES_FOTO + 16));
                case MovilRed.C_FOTOS -> enviarFotos(p);
                case MovilRed.C_FOTO_PEDIR -> pedirFoto(p, b.readByte(), b.readVarInt());
                case MovilRed.C_FOTO_BORRAR -> borrarFoto(p, b.readVarInt());
                case MovilRed.C_LLAMAR -> Llamadas.llamar(p, b.readUUID(), b.readBoolean(), b.readBoolean());
                case MovilRed.C_LLAMAR_NUMERO -> {
                    String num = b.readUtf(8);
                    boolean video = b.readBoolean(), oculto = b.readBoolean();
                    MovilDatos.Perfil o = datos(p.server).porNumero(num);
                    if (o == null) aviso(p, "movil.miscelanea.aviso.no_existe", num);
                    else Llamadas.llamar(p, o.id, video, oculto);
                }
                case MovilRed.C_LLAMAR_GRUPO -> Llamadas.llamarGrupo(p, b.readVarInt(), b.readBoolean());
                case MovilRed.C_SILENCIAR -> Llamadas.silenciar(p, b.readBoolean());
                case MovilRed.C_CAMBIAR_LLAMADA -> Llamadas.cambiar(p);
                case MovilRed.C_CLIP_TROZO -> Clips.trozo(p, b);
                case MovilRed.C_CLIP_PEDIR -> Clips.pedir(p, b.readByte(), b.readVarInt());
                case MovilRed.C_FLASH -> flash(p);
                case MovilRed.C_CONTESTAR -> Llamadas.contestar(p, b.readBoolean());
                case MovilRed.C_COLGAR -> Llamadas.colgar(p);
                case MovilRed.C_VIDEO -> Llamadas.video(p, b.readByteArray(32000));
                // las notas de voz iban en los chats viejos: vuelven con los chats nuevos en nova-movil-3
                case MovilRed.C_VOZ_TROZO -> {
                }
                case MovilRed.C_VOZ_PEDIR -> NotasVoz.pedir(p, b.readVarInt());
                case MovilRed.C_UBI_COMPARTIR -> Ubicaciones.compartir(p, b);
                case MovilRed.C_UBI_PARAR -> Ubicaciones.parar(p, b);
                case MovilRed.C_MG_FEED, MovilRed.C_MG_PUBLICAR, MovilRed.C_MG_LIKE, MovilRed.C_MG_POST, MovilRed.C_MG_COMENTAR,
                     MovilRed.C_MG_BORRAR, MovilRed.C_MG_PERFIL, MovilRed.C_MG_SEGUIR, MovilRed.C_MG_NOTIS -> Minegram.recibir(p, tipo, b);
                default -> {
                }
            }
        } catch (RuntimeException ex) {
            // paquete mal formado: se ignora
        }
    }

    /** Clave de traducción + argumentos para una notificación ({@code \u0001clave\u0001arg...}; la traduce el cliente). */
    public static String tr(String clave, Object... args) {
        StringBuilder b = new StringBuilder("\u0001").append(clave);
        for (Object a : args) b.append('\u0001').append(a);
        return b.toString();
    }

    /** Notificación genérica (banner dentro del móvil o aviso con él cerrado): icono de app, título y texto. */
    public static void noti(ServerPlayer p, int app, String titulo, String texto, boolean sonar) {
        if (!tieneMovil(p)) return;
        MovilRed.aJugador(p, MovilRed.S_NOTI, b -> {
            b.writeByte(app);
            b.writeUtf(titulo);
            b.writeUtf(texto);
            b.writeBoolean(sonar);
        });
        if (sonar)
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), MovilRegistro.VIBRAR.get(), SoundSource.PLAYERS, com.miscelanea.movil.apps.Ajustes.silencio(p) ? 0.25F : 0.4F, 1.0F);
    }

    public static void aviso(ServerPlayer p, String clave, String arg) {
        MovilRed.aJugador(p, MovilRed.S_AVISO, b -> {
            b.writeUtf(clave);
            b.writeUtf(arg == null ? "" : arg);
        });
    }

    private static void pose(ServerPlayer p, int modo) {
        if (modo < 0 || modo > 2) return;
        Integer antes = POSES.put(p.getUUID(), modo);
        if (antes != null && antes == modo) return;
        MovilRed.aQuienLoVe(p, MovilRed.S_POSE, b -> {
            b.writeVarInt(p.getId());
            b.writeByte(modo);
        });
    }

    // ------------------------------------------------------------------ sync
    public static void sync(ServerPlayer p) {
        refrescarNombre(p);
        Llamadas.reenviar(p);
        MovilDatos d = datos(p.server);
        MovilDatos.Perfil yo = d.perfil(p.getUUID(), nombre(p));
        MovilRed.aJugador(p, MovilRed.S_SYNC, b -> {
            b.writeUtf(yo.numero);
            // los ajustes ya son del móvil nuevo: las llamadas de antes usan su tono y su silencio
            b.writeBoolean(com.miscelanea.movil.apps.Ajustes.silencio(p));
            b.writeByte(com.miscelanea.movil.apps.Ajustes.tono(p));
            b.writeByte(com.miscelanea.movil.apps.Ajustes.fondo(p));
            b.writeInt(com.miscelanea.movil.apps.Reloj.alarma(p));
            b.writeBoolean(MovilVoz.disponible());
            b.writeBoolean(MovilConfig.video());
            // como en la agenda nueva: solo quien lleva móvil (o lo llevaba al salir), y conectado solo si se le ve (el vanish)
            List<MovilDatos.Perfil> otros = new ArrayList<>();
            for (MovilDatos.Perfil o : d.perfiles.values())
                if (!o.id.equals(yo.id) && com.miscelanea.movil.chats.Agenda.conMovil(p.server, o.id)) otros.add(o);
            b.writeVarInt(otros.size());
            for (MovilDatos.Perfil o : otros) {
                b.writeUUID(o.id);
                b.writeUtf(o.nombre);
                b.writeUtf(o.numero);
                b.writeBoolean(seVe(p, o.id));
                b.writeByte(com.miscelanea.movil.apps.Ajustes.tonoDe(p, o.id));
            }
            // los chats ya son del móvil nuevo
            b.writeVarInt(0);
            b.writeVarInt(yo.llamadas.size());
            for (MovilDatos.Registro r : yo.llamadas) {
                b.writeUUID(r.otro());
                b.writeUtf(r.otro().equals(Llamadas.OCULTO) ? "" : nombreDe(p.server, r.otro()));
                b.writeLong(r.t());
                b.writeByte(r.tipo());
                b.writeVarInt(r.dur());
                b.writeBoolean(r.video());
            }
            // funciones nuevas (protocolo 2)
            b.writeBoolean(MovilConfig.notasVoz() && MovilVoz.disponible());
            b.writeVarInt(MovilConfig.vozSegundos());
            b.writeVarInt(MovilConfig.vozMaxBytes());
            b.writeBoolean(AppsViejas.activa(AppsViejas.MINEGRAM));
            b.writeVarInt(Minegram.noVistas(p));
            b.writeBoolean(MovilConfig.ubicacion());
            // banco, enviar objetos y linterna: ya son del móvil nuevo
            b.writeBoolean(false);
            b.writeBoolean(false);
            b.writeBoolean(false);
        });
    }

    /** Si ese jugador ve a esa persona como conectada: lo está y no está en vanish (como en la agenda nueva). */
    public static boolean seVe(ServerPlayer para, UUID quien) {
        return com.miscelanea.movil.chats.Agenda.seVeConectado(para, quien) && !com.miscelanea.movil.chats.Agenda.comoDesconectado.test(quien);
    }

    public static String nombreChat(MinecraftServer s, MovilDatos.Chat c, UUID para) {
        if (c.grupo) return c.nombre;
        for (UUID u : c.miembros) if (!u.equals(para)) return nombreDe(s, u);
        return c.nombre;
    }

    public static void escribirMensaje(MinecraftServer s, FriendlyByteBuf b, MovilDatos.Mensaje m) {
        b.writeLong(m.sec());
        b.writeUUID(m.de());
        b.writeUtf(nombreDe(s, m.de()));
        b.writeLong(m.t());
        b.writeUtf(m.texto());
        b.writeVarInt(m.adjunto() + 1);
        b.writeVarInt(m.voz() + 1);
        b.writeVarInt(m.vozMs());
        b.writeByteArray(m.onda());
    }

    /** Borra los archivos (foto/nota de voz) de un mensaje que desaparece. */
    public static void borrarArchivos(MinecraftServer s, MovilDatos.Mensaje m) {
        if (m.adjunto() >= 0) Fotos.borrar(Fotos.adjunto(s, m.adjunto()));
        if (m.adjunto() >= 0 && m.voz() < 0 && m.vozMs() > 0) Fotos.borrar(Fotos.clipAdjunto(s, m.adjunto()));
        if (m.voz() >= 0) Fotos.borrar(Fotos.voz(s, m.voz()));
    }

    public static MovilDatos.Chat chatDeJugador(ServerPlayer p, int id) {
        return chatDe(p, id);
    }

    // ------------------------------------------------------------------ chats
    private static MovilDatos.Chat chatDe(ServerPlayer p, int id) {
        MovilDatos.Chat c = datos(p.server).chats.get(id);
        return c != null && c.miembros.contains(p.getUUID()) ? c : null;
    }

    /** Añade el mensaje (ya con su número) al chat, recorta el historial y se lo manda a los miembros conectados. */
    public static void difundir(ServerPlayer p, MovilDatos.Chat c, MovilDatos.Mensaje m) {
        MovilDatos d = datos(p.server);
        c.msgs.add(m);
        while (c.msgs.size() > 300) borrarArchivos(p.server, c.msgs.remove(0));
        d.perfil(p.getUUID(), nombre(p)).leido.put(c.id, c.sec);
        d.setDirty();
        for (UUID u : c.miembros) {
            ServerPlayer o = p.server.getPlayerList().getPlayer(u);
            if (o == null) continue;
            boolean avisar = o != p && tieneMovil(o);
            boolean silencio = d.perfil(u, null).silencio;
            MovilRed.aJugador(o, MovilRed.S_MENSAJE, b -> {
                b.writeVarInt(c.id);
                b.writeBoolean(c.grupo);
                b.writeUtf(nombreChat(p.server, c, u));
                escribirMensaje(p.server, b, m);
                b.writeBoolean(avisar);
            });
            if (avisar)
                o.level().playSound(null, o.getX(), o.getY(), o.getZ(), MovilRegistro.VIBRAR.get(), SoundSource.PLAYERS, silencio ? 0.25F : 0.45F, 1.0F);
        }
    }

    // ------------------------------------------------------------------ fotos
    private static void subirFoto(ServerPlayer p, byte[] img) {
        long ahora = p.server.getTickCount();
        Long ult = ULT_FOTO.get(p.getUUID());
        if (ult != null && ahora - ult < 10) return;
        ULT_FOTO.put(p.getUUID(), ahora);
        if (!Fotos.valida(img, MovilConfig.maxBytesFoto())) {
            aviso(p, "movil.miscelanea.aviso.foto_grande", "");
            return;
        }
        MovilDatos d = datos(p.server);
        MovilDatos.Perfil yo = d.perfil(p.getUUID(), nombre(p));
        if (yo.fotos.size() >= MovilConfig.maxFotos()) {
            aviso(p, "movil.miscelanea.aviso.galeria_llena", Integer.toString(MovilConfig.maxFotos()));
            return;
        }
        int id = yo.sigFoto++;
        if (!Fotos.escribir(Fotos.propia(p.server, p.getUUID(), id), img)) return;
        yo.fotos.add(new MovilDatos.FotoMeta(id, System.currentTimeMillis()));
        d.setDirty();
        p.level().playSound(p, p.getX(), p.getY(), p.getZ(), MovilRegistro.OBTURADOR.get(), SoundSource.PLAYERS, 0.6F, 1.0F);
        enviarFotos(p);
        com.miscelanea.logros.LogrosMiscelanea.dar(p, "foto");
    }

    public static void enviarFotos(ServerPlayer p) {
        MovilDatos.Perfil yo = datos(p.server).perfil(p.getUUID(), nombre(p));
        MovilRed.aJugador(p, MovilRed.S_FOTOS, b -> {
            b.writeVarInt(MovilConfig.maxFotos());
            b.writeVarInt(MovilConfig.maxBytesFoto());
            b.writeBoolean(MovilConfig.clips());
            b.writeVarInt(MovilConfig.clipSegundos());
            b.writeVarInt(MovilConfig.clipMaxBytes());
            b.writeVarInt(yo.fotos.size());
            for (int i = yo.fotos.size() - 1; i >= 0; i--) {
                b.writeVarInt(yo.fotos.get(i).id());
                b.writeLong(yo.fotos.get(i).t());
                b.writeVarInt(yo.fotos.get(i).ms());
            }
        });
    }

    private static void pedirFoto(ServerPlayer p, int tipo, int id) {
        byte[] img = null;
        if (tipo == MovilRed.FOTO_PROPIA) {
            MovilDatos.Perfil yo = datos(p.server).perfil(p.getUUID(), nombre(p));
            if (yo.fotos.stream().anyMatch(f -> f.id() == id)) img = Fotos.leer(Fotos.propia(p.server, p.getUUID(), id));
        } else if (tipo == MovilRed.FOTO_ADJUNTA) {
            // las copias de los marcos de fotos las ve cualquiera; las demás, solo quien esté en el chat donde se mandaron
            boolean puede = datos(p.server).marcos.contains(id);
            for (MovilDatos.Chat c : datos(p.server).chatsDe(p.getUUID())) {
                if (puede) break;
                for (MovilDatos.Mensaje m : c.msgs)
                    if (m.adjunto() == id) {
                        puede = true;
                        break;
                    }
                if (puede) break;
            }
            if (puede) img = Fotos.leer(Fotos.adjunto(p.server, id));
        } else if (tipo == MovilRed.FOTO_MINEGRAM) {
            if (MinegramDatos.de(p.server).posts.containsKey(id)) img = Fotos.leer(Fotos.minegram(p.server, id));
        }
        byte[] fin = img == null ? new byte[0] : img;
        MovilRed.aJugador(p, MovilRed.S_FOTO, b -> {
            b.writeByte(tipo);
            b.writeVarInt(id);
            b.writeByteArray(fin);
        });
    }

    private static void borrarFoto(ServerPlayer p, int id) {
        MovilDatos d = datos(p.server);
        MovilDatos.Perfil yo = d.perfil(p.getUUID(), nombre(p));
        if (yo.fotos.removeIf(f -> f.id() == id)) {
            Fotos.borrar(Fotos.propia(p.server, p.getUUID(), id));
            Fotos.borrar(Fotos.clipPropio(p.server, p.getUUID(), id));
            d.setDirty();
        }
        enviarFotos(p);
    }

    // ------------------------------------------------------------------ flash de la cámara
    /**
     * El flash de la cámara: la luz la pone la linterna nueva ({@link com.miscelanea.movil.linterna.Linterna#destello})
     * y aquí queda lo de la cámara: el chasquido y, a los que estén delante mirándole, un fogonazo en la pantalla.
     */
    private static void flash(ServerPlayer p) {
        if (!com.miscelanea.movil.linterna.Linterna.destello(p)) return;
        net.minecraft.server.level.ServerLevel l = p.serverLevel();
        net.minecraft.world.phys.Vec3 ojo = p.getEyePosition(), dir = p.getLookAngle();
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), MovilRegistro.OBTURADOR.get(), SoundSource.PLAYERS, 0.25F, 1.8F);
        if (!MovilConfig.flashDeslumbra()) return;
        for (ServerPlayer o : l.players()) {
            if (o == p) continue;
            net.minecraft.world.phys.Vec3 a = o.getEyePosition().subtract(ojo);
            double dist = a.length();
            if (dist > 20 || dist < 0.1) continue;
            net.minecraft.world.phys.Vec3 an = a.normalize();
            double delante = dir.dot(an), mira = o.getLookAngle().dot(an.scale(-1));
            if (delante < 0.55 || mira < 0.3) continue;
            if (l.clip(new net.minecraft.world.level.ClipContext(ojo, o.getEyePosition(), net.minecraft.world.level.ClipContext.Block.VISUAL,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
            float fuerza = (float) Math.min(1, (1.2 - dist / 20) * delante * mira * 1.4);
            if (fuerza > 0.1F) {
                MovilRed.aJugador(o, MovilRed.S_FLASH, b -> b.writeFloat(fuerza));
                com.miscelanea.logros.LogrosMiscelanea.dar(p, "flash");
            }
        }
    }
}
