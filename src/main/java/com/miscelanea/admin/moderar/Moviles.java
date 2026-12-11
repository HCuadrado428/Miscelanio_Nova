package com.miscelanea.admin.moderar;

import com.miscelanea.admin.Panel;
import com.miscelanea.admin.PanelRed;
import com.miscelanea.admin.Rangos;
import com.miscelanea.banco.Banco;
import com.miscelanea.banco.Movimiento;
import com.miscelanea.ConfigServidor;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.fotos.DatosFotos;
import com.miscelanea.movil.fotos.Fotos;
import com.miscelanea.movil.fotos.Videos;
import com.miscelanea.movil.minegram.DatosMinegram;
import com.miscelanea.movil.minegram.Minegram;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.linterna.Linterna;
import com.miscelanea.movil.mapa.Ubicacion;
import com.miscelanea.movil.red.Bajadas;
import com.miscelanea.movil.red.MovilRed;
import com.miscelanea.movil.red.Subidas;
import com.miscelanea.movil.voz.NotasVoz;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * La sección «Móvil» del panel (solo op): de un jugador elegido, sus chats (leerlos por páginas), su banco (ver y
 * ajustar el saldo), sus fotos (verlas y borrarlas), lo que ha publicado y comentado en Minegram (borrarlo) y quitarle
 * el móvil un tiempo. Lo que se lee de otro se apunta siempre en el registro de moderación, también si quien mira es op,
 * y el jugador no se entera.
 *
 * <p>Lo que se puede pedir: {@code pedir_chats}, {@code leer_chat}, {@code pedir_banco}, {@code ajustar},
 * {@code pedir_fotos}, {@code pedir_foto}, {@code ver_video}, {@code borrar_foto}, {@code pedir_publicaciones}, {@code pedir_comentarios},
 * {@code borrar_publicacion}, {@code borrar_comentario}, {@code quitar_movil}, {@code pedir_llamadas} (su historial de
 * llamadas: con quién, cuándo y cuánto duró, nunca lo que se dijo) y {@code pedir_lecturas} (el registro de lecturas
 * de todos los admins).
 */
public final class Moviles {

    private Moviles() {}

    public static final int CHATS_POR_PAGINA = 20, MOVIMIENTOS_POR_PAGINA = 15, PUBLICACIONES_POR_PAGINA = 10,
            COMENTARIOS_POR_PAGINA = 15, LECTURAS_POR_PAGINA = 15, LLAMADAS_POR_PAGINA = 15;
    /** Una misma foto vista por el mismo admin se apunta una vez cada tanto (la galería la pide al volver a dibujarla). */
    public static final long FOTO_CADA_MS = 10 * 60_000L;

    /** Las fotos que cada admin ya tiene apuntadas como vistas, y cuándo: «admin/foto» → hora. */
    private static final Map<String, Long> FOTOS_VISTAS = new HashMap<>();

    static void vaciar() {
        FOTOS_VISTAS.clear();
    }

    private static final String S = Moderacion.MOVILES;

    static void registrar() {
        PanelRed.alRecibir(S, "pedir_chats", (j, b) -> enviarChats(j, b.readUUID(), b.readVarInt()));
        PanelRed.alRecibir(S, "leer_chat", (j, b) -> leerChat(j, b.readUUID(), b.readVarInt(), b.readLong()));
        PanelRed.alRecibir(S, "pedir_banco", (j, b) -> enviarBanco(j, b.readUUID(), b.readLong(), true));
        PanelRed.alRecibir(S, "ajustar", (j, b) -> ajustar(j, b.readUUID(), b.readLong(), b.readUtf(Moderacion.MAX_MOTIVO * 4)));
        PanelRed.alRecibir(S, "pedir_fotos", (j, b) -> enviarFotos(j, b.readUUID(), b.readLong()));
        PanelRed.alRecibir(S, "pedir_foto", (j, b) -> pedirFoto(j, b.readUtf(Fotos.LARGO_ID), b.readBoolean()));
        PanelRed.alRecibir(S, "ver_video", (j, b) -> verVideo(j, b.readUtf(Fotos.LARGO_ID)));
        PanelRed.alRecibir(S, "borrar_foto", (j, b) -> borrarFoto(j, b.readUtf(Fotos.LARGO_ID), b.readUtf(Moderacion.MAX_MOTIVO * 4)));
        PanelRed.alRecibir(S, "pedir_publicaciones", (j, b) -> enviarPublicaciones(j, b.readUUID(), b.readLong()));
        PanelRed.alRecibir(S, "pedir_comentarios", (j, b) -> enviarComentarios(j, b.readUUID(), b.readVarInt()));
        PanelRed.alRecibir(S, "borrar_publicacion", (j, b) -> borrarPublicacion(j, b.readVarLong(), b.readUtf(Moderacion.MAX_MOTIVO * 4)));
        PanelRed.alRecibir(S, "borrar_comentario", (j, b) -> borrarComentario(j, b.readVarLong(), b.readVarLong(), b.readUtf(Moderacion.MAX_MOTIVO * 4)));
        PanelRed.alRecibir(S, "quitar_movil", (j, b) -> quitarMovil(j, b.readUUID(), b.readVarInt()));
        PanelRed.alRecibir(S, "pedir_lecturas", (j, b) -> enviarLecturas(j, b.readLong()));
        PanelRed.alRecibir(S, "oir_nota", (j, b) -> oirNota(j, b.readUUID(), b.readVarInt(), b.readUtf(NotasVoz.LARGO_ID)));
        PanelRed.alRecibir(S, "pedir_llamadas", (j, b) -> enviarLlamadas(j, b.readUUID(), b.readVarInt()));
    }

    /** El motivo que ha escrito el admin, limpio; null (y se le avisa) si no vale o está vacío. */
    private static String motivo(ServerPlayer j, String texto) {
        String m = Rangos.limpiar(texto, Moderacion.MAX_MOTIVO, false);
        if (m == null) Moderacion.aviso(j, S, "panel.miscelanea.moviles.falta_motivo");
        return m;
    }

    // ------------------------------------------------------------------ chats

    /**
     * La lista de los chats de alguien, del más reciente al más viejo, por páginas. Sin mensajes, pero con quién habla:
     * queda apuntada como lectura ({@code ver_chats}; pasar de página o volver a pedirla en poco rato es la misma
     * lectura, {@link Moderacion#POR_PAGINAS}).
     */
    static void enviarChats(ServerPlayer j, UUID dueno, int desde) {
        Rangos.exigir(desde >= 0 && desde <= 100000, "página fuera de rango");
        MinecraftServer s = j.server;
        Moderacion.apuntar(s, j, "ver_chats", dueno, desde == 0 ? "" : "desde el " + desde);
        List<Chat> suyos = new ArrayList<>(DatosChats.de(s).de(dueno));
        suyos.sort(Comparator.comparingLong((Chat c) -> c.ultimo() == null ? c.creado : c.ultimo().cuando()).reversed());
        List<Chat> trozo = suyos.subList(Math.min(desde, suyos.size()), Math.min(suyos.size(), desde + CHATS_POR_PAGINA));
        PanelRed.enviar(j, S, "chats", b -> {
            b.writeUUID(dueno);
            b.writeVarInt(desde);
            b.writeVarInt(suyos.size());
            b.writeCollection(trozo, (x, c) -> {
                x.writeVarInt(c.id);
                x.writeBoolean(c.grupo);
                x.writeUtf(Chats.resumen(s, c, dueno).nombre());
                x.writeVarInt(c.miembros.size());
                x.writeVarInt(c.mensajes.size());
                x.writeLong(c.ultimo() == null ? c.creado : c.ultimo().cuando());
            });
        });
    }

    /**
     * Una página de un chat de alguien, sin estar en él: por la puerta de lectura de {@link Chats}, que deja siempre la
     * lectura apuntada (quién, qué chat, cuándo). El jugador no recibe ningún aviso.
     *
     * @return si se ha leído
     */
    public static boolean leerChat(ServerPlayer j, UUID dueno, int chat, long antesDe) {
        MinecraftServer s = j.server;
        Chat c = DatosChats.de(s).chat(chat);
        // solo los chats de quien se está mirando: así la lectura queda apuntada a su nombre
        if (c == null || !c.es(dueno)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moviles.no_hay");
            return false;
        }
        String detalle = "chat " + chat + " «" + Chats.resumen(s, c, dueno).nombre() + "»" + (antesDe == Long.MAX_VALUE ? "" : ", anteriores");
        Chats.Lectura l = Chats.leerSinSerMiembro(s, chat, antesDe, () -> Moderacion.apuntar(s, j, "leer_chat", dueno, detalle));
        PanelRed.enviar(j, S, "mensajes", b -> {
            b.writeUUID(dueno);
            b.writeVarInt(chat);
            b.writeBoolean(antesDe == Long.MAX_VALUE);
            b.writeBoolean(l.hayMas());
            b.writeCollection(l.mensajes(), (x, m) -> m.escribir(x));
        });
        return true;
    }

    /**
     * Un op escucha una nota de voz de un chat de alguien (lo de Miscelánea que Nova 3 no tiene): la nota tiene que estar
     * en un chat de quien se está mirando. Queda apuntada como lectura ({@code oir_nota}; la misma, una vez cada
     * {@link #FOTO_CADA_MS}) y el jugador no se entera. Llega por la misma bajada que en el móvil.
     *
     * @return si está en camino
     */
    public static boolean oirNota(ServerPlayer j, UUID dueno, int chat, String id) {
        Rangos.exigir(NotasVoz.idValido(id), "id de nota que no vale");
        MinecraftServer s = j.server;
        Chat c = DatosChats.de(s).chat(chat);
        if (c == null || !c.es(dueno) || !NotasVoz.enChat(c, id)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moviles.no_hay");
            PanelRed.enviar(j, S, "nota_no", b -> b.writeUtf(id, NotasVoz.LARGO_ID));
            return false;
        }
        String clave = "oir_nota/" + j.getUUID() + "/" + id;
        long ahora = Moderacion.ahora.getAsLong();
        Long antes = FOTOS_VISTAS.get(clave);
        if (antes == null || ahora - antes >= FOTO_CADA_MS) {
            FOTOS_VISTAS.put(clave, ahora);
            Moderacion.apuntar(s, j, "oir_nota", dueno, "chat " + chat + " «" + Chats.resumen(s, c, dueno).nombre() + "», nota " + id);
        }
        NotasVoz.mandarSinMirar(j, id);
        return true;
    }

    // ------------------------------------------------------------------ banco

    /**
     * El saldo de alguien y una página de su historial. Queda apuntado como lectura (con {@code apuntar}: lo que se le
     * vuelve a mandar tras ajustar el saldo, que ya estaba mirando y ya queda en el registro, no; y pasar de página o
     * volver a pedirlo en poco rato es la misma lectura).
     */
    static void enviarBanco(ServerPlayer j, UUID id, long antesDe, boolean apuntar) {
        MinecraftServer s = j.server;
        if (apuntar) Moderacion.apuntar(s, j, "ver_banco", id, antesDe == Long.MAX_VALUE ? "" : "anteriores");
        long saldo = Banco.saldo(s, id);
        List<Movimiento> pagina = Banco.historial(s, id, antesDe, MOVIMIENTOS_POR_PAGINA);
        boolean hayMas = pagina.size() == MOVIMIENTOS_POR_PAGINA && !Banco.historial(s, id, pagina.get(pagina.size() - 1).n(), 1).isEmpty();
        boolean cerrado = Banco.cerrado(s);
        PanelRed.enviar(j, S, "banco", b -> {
            b.writeUUID(id);
            b.writeBoolean(cerrado);
            b.writeLong(saldo);
            b.writeBoolean(antesDe == Long.MAX_VALUE);
            b.writeBoolean(hayMas);
            b.writeCollection(pagina, (x, m) -> m.escribir(x));
        });
    }

    /**
     * Suma (o resta, con {@code cambio} negativo) dinero a la cuenta de alguien, con un motivo obligatorio y sin pasar de
     * {@link Moderacion#AJUSTE_MAX} de una vez. Queda en el historial de la cuenta, en {@code [Banco]} y en el registro
     * de moderación con quién lo hizo.
     *
     * @return si se ha hecho
     */
    public static boolean ajustar(ServerPlayer j, UUID id, long cambio, String texto) {
        MinecraftServer s = j.server;
        // ni el suyo propio (como con los castigos) ni el de alguien que no existe
        if (id.equals(j.getUUID()) || !Moderacion.conocido(s, id) || !Moderacion.puedeQuitar(j, id)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moderar.no_puedes");
            return false;
        }
        if (cambio == 0 || cambio == Long.MIN_VALUE || Math.abs(cambio) > ConfigServidor.entero(Moderacion.AJUSTE_MAX)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moviles.tope");
            return false;
        }
        String motivo = motivo(j, texto);
        if (motivo == null) return false;
        if (!Banco.mover(s, id, cambio, motivo, j.getGameProfile().getName())) {
            Moderacion.aviso(j, S, "panel.miscelanea.moviles.no_ajustado");
            return false;
        }
        Moderacion.apuntar(s, j, "ajustar_saldo", id, (cambio > 0 ? "+" : "") + cambio + ": " + motivo);
        Moderacion.aviso(j, S, "panel.miscelanea.moviles.ajustado");
        // lo que ya estaba mirando, al día (no es otra lectura)
        enviarBanco(j, id, Long.MAX_VALUE, false);
        return true;
    }

    // ------------------------------------------------------------------ fotos

    /** Una página de la galería de alguien (solo los datos: las imágenes se piden aparte). Apuntada (una vez cada rato). */
    static void enviarFotos(ServerPlayer j, UUID id, long antesDe) {
        MinecraftServer s = j.server;
        Moderacion.apuntar(s, j, "ver_galeria", id, antesDe == Long.MAX_VALUE ? "" : "anteriores");
        DatosFotos d = DatosFotos.de(s);
        List<DatosFotos.Foto> pagina = d.pagina(id, antesDe, Fotos.POR_PAGINA);
        boolean hayMas = !pagina.isEmpty() && d.hayAntes(id, pagina.get(pagina.size() - 1).n);
        int total = d.cuantas(id);
        PanelRed.enviar(j, S, "fotos", b -> {
            b.writeUUID(id);
            b.writeBoolean(antesDe == Long.MAX_VALUE);
            b.writeBoolean(hayMas);
            b.writeVarInt(total);
            b.writeCollection(pagina, (x, f) -> f.info().escribir(x));
        });
    }

    /** Pide una foto (miniatura o entera) como la pediría el móvil: llega por el mismo sitio, a la caché de fotos. */
    static void pedirFoto(ServerPlayer j, String id, boolean entera) {
        Rangos.exigir(Fotos.idValido(id), "id de foto que no vale");
        Fotos.pedir(j, id, entera);
    }

    /**
     * Reproduce en el panel un vídeo de quien sea (de su galería o de un chat): sale entero, leído del disco a trozos,
     * por la misma bajada que el del móvil ({@code v:<id>}, a la caché de fotos del cliente), y se corta si mientras
     * sale deja de poder usar la sección o se borra. Queda apuntado como lectura ({@code ver_video}; el mismo vídeo, una
     * vez cada {@link #FOTO_CADA_MS}) salvo que pudiera verlo sin ser admin (suyo, de un chat suyo o publicado).
     *
     * @return si está en camino
     */
    public static boolean verVideo(ServerPlayer j, String id) {
        Rangos.exigir(Fotos.idValido(id), "id de vídeo que no vale");
        MinecraftServer s = j.server;
        DatosFotos.Foto f = DatosFotos.de(s).foto(id);
        if (f == null || !f.video()) {
            Moderacion.aviso(j, S, "panel.miscelanea.moviles.no_hay");
            return false;
        }
        if (!Fotos.puedeVerSinAdmin(j, f)) apuntarUnaVez(j, "ver_video", f);
        return Videos.mandar(j, f, () -> Panel.puede(j, S) && DatosFotos.de(s).foto(id) == f);
    }

    /** Apunta esa lectura de esa foto o vídeo, pero la misma de ese admin solo una vez cada {@link #FOTO_CADA_MS}. */
    private static void apuntarUnaVez(ServerPlayer j, String tipo, DatosFotos.Foto f) {
        String clave = tipo + "/" + j.getUUID() + "/" + f.id;
        long ahora = Moderacion.ahora.getAsLong();
        Long antes = FOTOS_VISTAS.get(clave);
        if (antes != null && ahora - antes < FOTO_CADA_MS) return;
        FOTOS_VISTAS.put(clave, ahora);
        if (FOTOS_VISTAS.size() > 5000) FOTOS_VISTAS.values().removeIf(t -> ahora - t >= FOTO_CADA_MS);
        Moderacion.apuntar(j.server, j, tipo, f.dueno, f.id);
    }

    /**
     * La puerta de los admins en {@link Fotos#puedeVer} ({@link Fotos#verComoAdmin}): quien puede usar la sección Móvil
     * ve cualquier foto (y la miniatura de un vídeo), y cada una que no podría ver de otra manera queda apuntada (la
     * misma, una vez cada {@link #FOTO_CADA_MS}). Los vídeos no pasan por aquí: {@link #verVideo}.
     */
    static boolean verFotoComoAdmin(ServerPlayer j, DatosFotos.Foto f) {
        if (j.server == null || !Panel.puede(j, S)) return false;
        apuntarUnaVez(j, "ver_foto", f);
        return true;
    }

    /**
     * Borra una foto (o un vídeo) de quien sea, con motivo: se van sus archivos ({@code .jpg} o {@code .vid} y la
     * miniatura; si es la prueba de un reporte sin cerrar, se conservan hasta cerrarlo), su publicación de Minegram y
     * los mensajes de los chats que la llevaban. No la de quien está protegido de ese admin
     * ({@link Moderacion#puedeQuitar}). @return si se ha borrado */
    public static boolean borrarFoto(ServerPlayer j, String id, String texto) {
        Rangos.exigir(Fotos.idValido(id), "id de foto que no vale");
        String motivo = motivo(j, texto);
        if (motivo == null) return false;
        DatosFotos.Foto suya = DatosFotos.de(j.server).foto(id);
        if (suya != null && !Moderacion.puedeQuitar(j, suya.dueno)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moderar.no_puedes");
            return false;
        }
        DatosFotos.Foto f = Fotos.borrarPorModeracion(j.server, id);
        if (f == null) {
            Moderacion.aviso(j, S, "panel.miscelanea.moviles.no_hay");
            return false;
        }
        Moderacion.apuntar(j.server, j, "borrar_foto", f.dueno, id + ": " + motivo);
        Moderacion.aviso(j, S, "panel.miscelanea.moviles.borrada");
        PanelRed.enviar(j, S, "foto_borrada", b -> b.writeUtf(id, Fotos.LARGO_ID));
        return true;
    }

    // ------------------------------------------------------------------ Minegram

    static void enviarPublicaciones(ServerPlayer j, UUID id, long antesDe) {
        DatosMinegram d = DatosMinegram.de(j.server);
        DatosFotos fotos = DatosFotos.de(j.server);
        List<DatosMinegram.Publicacion> pagina = d.paginaDe(id, antesDe, PUBLICACIONES_POR_PAGINA);
        boolean hayMas = pagina.size() == PUBLICACIONES_POR_PAGINA && !d.paginaDe(id, pagina.get(pagina.size() - 1).n, 1).isEmpty();
        PanelRed.enviar(j, S, "publicaciones", b -> {
            b.writeUUID(id);
            b.writeBoolean(antesDe == Long.MAX_VALUE);
            b.writeBoolean(hayMas);
            b.writeCollection(pagina, (x, p) -> {
                x.writeVarLong(p.n);
                x.writeUtf(p.foto, Fotos.LARGO_ID);
                // si es un vídeo, lo que dura (ms; 0 si es una foto)
                DatosFotos.Foto f = fotos.foto(p.foto);
                x.writeVarInt(f == null ? 0 : f.duracion);
                x.writeUtf(p.pie);
                x.writeLong(p.cuando);
                x.writeVarInt(p.megusta.size());
                x.writeVarInt(p.comentarios.size());
            });
        });
    }

    /** Un comentario de alguien, con la publicación en la que está. */
    private record SuComentario(long publicacion, DatosMinegram.Comentario comentario) {}

    static void enviarComentarios(ServerPlayer j, UUID id, int desde) {
        Rangos.exigir(desde >= 0 && desde <= 100000, "página fuera de rango");
        List<SuComentario> suyos = new ArrayList<>();
        for (DatosMinegram.Publicacion p : DatosMinegram.de(j.server).todas())
            for (DatosMinegram.Comentario c : p.comentarios.values())
                if (c.autor.equals(id)) suyos.add(new SuComentario(p.n, c));
        suyos.sort(Comparator.comparingLong((SuComentario c) -> c.comentario().cuando).reversed());
        List<SuComentario> trozo = suyos.subList(Math.min(desde, suyos.size()), Math.min(suyos.size(), desde + COMENTARIOS_POR_PAGINA));
        PanelRed.enviar(j, S, "comentarios", b -> {
            b.writeUUID(id);
            b.writeVarInt(desde);
            b.writeVarInt(suyos.size());
            b.writeCollection(trozo, (x, c) -> {
                x.writeVarLong(c.publicacion());
                x.writeVarLong(c.comentario().n);
                x.writeUtf(c.comentario().texto);
                x.writeLong(c.comentario().cuando);
            });
        });
    }

    public static boolean borrarPublicacion(ServerPlayer j, long n, String texto) {
        String motivo = motivo(j, texto);
        if (motivo == null) return false;
        DatosMinegram.Publicacion p = DatosMinegram.de(j.server).publicacion(n);
        if (p != null && !Moderacion.puedeQuitar(j, p.autor)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moderar.no_puedes");
            return false;
        }
        if (p == null || !Minegram.borrarPublicacion(j.server, n)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moviles.no_hay");
            return false;
        }
        Moderacion.apuntar(j.server, j, "borrar_publicacion", p.autor, "publicación " + n + ": " + motivo);
        Moderacion.aviso(j, S, "panel.miscelanea.moviles.borrada");
        PanelRed.enviar(j, S, "publicacion_borrada", b -> b.writeVarLong(n));
        return true;
    }

    public static boolean borrarComentario(ServerPlayer j, long n, long cn, String texto) {
        String motivo = motivo(j, texto);
        if (motivo == null) return false;
        DatosMinegram.Publicacion p = DatosMinegram.de(j.server).publicacion(n);
        DatosMinegram.Comentario c = p == null ? null : p.comentarios.get(cn);
        if (c != null && !Moderacion.puedeQuitar(j, c.autor)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moderar.no_puedes");
            return false;
        }
        if (c == null || !Minegram.moderarComentario(j.server, n, cn)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moviles.no_hay");
            return false;
        }
        Moderacion.apuntar(j.server, j, "borrar_comentario", c.autor, "«" + c.texto + "» en la publicación " + n + ": " + motivo);
        Moderacion.aviso(j, S, "panel.miscelanea.moviles.borrado");
        PanelRed.enviar(j, S, "comentario_borrado", b -> {
            b.writeVarLong(n);
            b.writeVarLong(cn);
        });
        return true;
    }

    // ------------------------------------------------------------------ quitar el móvil

    /**
     * Le quita el móvil a alguien durante la duración número {@code duracion} de {@link Moderacion#DURACIONES}, o se lo
     * devuelve (con -1). Mientras dure, la red del móvil no le atiende nada, su móvil enseña un aviso y se apaga lo que
     * estuviera encendido ({@link #apagarSuMovil}); al devolvérselo le llega todo lo que se ha perdido.
     *
     * @return si se ha hecho
     */
    public static boolean quitarMovil(ServerPlayer j, UUID id, int duracion) {
        Rangos.exigir(duracion >= -1 && duracion < Moderacion.DURACIONES.length, "duración fuera de rango");
        boolean poner = duracion >= 0;
        MinecraftServer s = j.server;
        DatosModeracion d = DatosModeracion.de(s);
        DatosModeracion.Castigo antes = d.castigo(id);
        if (poner ? !Moderacion.puedeCastigar(j, id)
                : !Moderacion.puedePerdonarYExiste(j, id, antes != null && antes.sinMovilPorOp && Moderacion.restanteSinMovil(s, id) != 0)) {
            Moderacion.aviso(j, S, "panel.miscelanea.moderar.no_puedes");
            return false;
        }
        DatosModeracion.Castigo c = d.castigoDe(id);
        c.sinMovilHasta = poner ? Moderacion.hasta(duracion) : 0;
        c.sinMovilPorOp = poner && Panel.esOp.test(j);
        c.nombre = Moderacion.nombre(s, id);
        d.cambiado();
        if (poner) apagarSuMovil(s, id);
        ServerPlayer otro = Agenda.conectado(id);
        if (otro != null) {
            Moderacion.enviarCastigoMovil(otro);
            // lo que se ha perdido mientras tanto (los chats con sus mensajes sin leer, los avisos...)
            if (!poner) Movil.sincronizar(otro);
            otro.sendSystemMessage(poner
                    ? Component.translatable("moderar.miscelanea.movil.quitado", Moderacion.tiempo(Moderacion.DURACIONES[duracion])).withStyle(ChatFormatting.RED)
                    : Component.translatable("moderar.miscelanea.movil.devuelto").withStyle(ChatFormatting.GREEN));
        }
        Moderacion.apuntar(s, j, poner ? "quitar_movil" : "devolver_movil", id, poner ? Moderar.duracionTexto(duracion) : "");
        Moderar.enviarEstado(j, S, id);
        return true;
    }

    /**
     * Lo que se apaga al quitarle el móvil a alguien: la linterna, las ubicaciones que comparte, el selfie (lo apaga
     * solo en el siguiente tic, porque ya no puede) y las subidas y bajadas de fotos y vídeos a medias. Mientras dure no
     * vuelve a encenderse nada ({@link MovilRed#retenido}). El cajero no es del móvil: sigue igual.
     */
    static void apagarSuMovil(MinecraftServer s, UUID id) {
        ServerPlayer otro = Agenda.conectado(id);
        if (otro != null && Linterna.encendida(id)) Linterna.cambiar(otro, false);
        // la llamada en la que estuviera (o la que le sonaba), cortada ya
        if (otro != null) com.miscelanea.movil.viejo.Llamadas.colgar(otro);
        Ubicacion.pararTodas(s, id);
        Subidas.olvidar(id);
        Bajadas.olvidar(id);
        // los vídeos que esperan turno para validarse, fuera (el que se está validando ya no se guardará, aunque se lo
        // devuelvan antes de que acabe)
        Videos.cortar(id);
    }

    // ------------------------------------------------------------------ llamadas

    /** Los tipos de llamada del historial: perdida, hecha por él o recibida. */
    public static final int LLAMADA_PERDIDA = 0, LLAMADA_HECHA = 1, LLAMADA_RECIBIDA = 2;
    /** Lo más que se mira del historial de llamadas de alguien. */
    public static final int HISTORIAL_LLAMADAS_MAX = 50;

    /**
     * El historial de llamadas de un jugador, lo más nuevo primero: cada una con {@code n} (con quién), {@code g} (el chat
     * de grupo, o -1), {@code t} (uno de los tipos de arriba), {@code v} (videollamada), {@code c} (cuándo, ms) y
     * {@code d} (lo que duró, ms). Por ahora lo saca del teléfono de antes ({@link #historialViejo});
     * {@code nova-movil-3} lo cambia por el de las llamadas nuevas con una línea.
     */
    public static java.util.function.BiFunction<MinecraftServer, UUID, net.minecraft.nbt.ListTag> historialLlamadas = Moviles::historialViejo;

    /** El registro de llamadas del teléfono de antes ({@code movil.viejo}), con la forma de {@link #historialLlamadas}. */
    public static net.minecraft.nbt.ListTag historialViejo(MinecraftServer s, UUID id) {
        net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
        com.miscelanea.movil.viejo.MovilDatos.Perfil p = com.miscelanea.movil.viejo.MovilServidor.datos(s).perfiles.get(id);
        if (p == null) return l;
        for (com.miscelanea.movil.viejo.MovilDatos.Registro r : p.llamadas) {
            if (l.size() >= HISTORIAL_LLAMADAS_MAX) break;
            net.minecraft.nbt.CompoundTag e = new net.minecraft.nbt.CompoundTag();
            e.putInt("g", -1);
            e.putString("n", r.otro() == null || r.otro().equals(com.miscelanea.movil.viejo.Llamadas.OCULTO) ? "?"
                    : com.miscelanea.movil.viejo.MovilServidor.nombreDe(s, r.otro()));
            e.putByte("t", (byte) (r.tipo() == com.miscelanea.movil.viejo.MovilDatos.R_PERDIDA ? LLAMADA_PERDIDA
                    : r.tipo() == com.miscelanea.movil.viejo.MovilDatos.R_ENTRANTE ? LLAMADA_RECIBIDA : LLAMADA_HECHA));
            e.putBoolean("v", r.video());
            e.putLong("c", r.t());
            e.putLong("d", Math.max(0, r.dur()) * 1000L);
            l.add(e);
        }
        return l;
    }

    /**
     * Una página del historial de llamadas de alguien (el que ve él en su app Teléfono, lo más nuevo primero): con quién
     * (o qué grupo), si la hizo, la recibió o la perdió, si era videollamada, cuándo y cuánto duró. Nada de lo que se dijo
     * o se vio, que no se guarda. Queda apuntado como lectura ({@code ver_llamadas}; pasar de página en poco rato es
     * la misma lectura).
     */
    static void enviarLlamadas(ServerPlayer j, UUID id, int desde) {
        Rangos.exigir(desde >= 0 && desde <= HISTORIAL_LLAMADAS_MAX, "página fuera de rango");
        MinecraftServer s = j.server;
        Moderacion.apuntar(s, j, "ver_llamadas", id, desde == 0 ? "" : "desde la " + desde);
        net.minecraft.nbt.ListTag h = historialLlamadas.apply(s, id);
        int total = h.size(), hasta = Math.min(total, desde + LLAMADAS_POR_PAGINA);
        PanelRed.enviar(j, S, "llamadas", b -> {
            b.writeUUID(id);
            b.writeVarInt(desde);
            b.writeVarInt(total);
            b.writeVarInt(Math.max(0, hasta - desde));
            for (int i = desde; i < hasta; i++) {
                net.minecraft.nbt.CompoundTag e = h.getCompound(i);
                String nombre = e.getString("n");
                b.writeUtf(nombre.length() > 64 ? nombre.substring(0, 64) : nombre);

                b.writeBoolean(e.getInt("g") >= 0);
                b.writeByte(e.getByte("t"));
                b.writeBoolean(e.getBoolean("v"));
                b.writeLong(e.getLong("c"));
                b.writeLong(e.getLong("d"));
            }
        });
    }

    // ------------------------------------------------------------------ lecturas


    /**
     * Una página del registro de lecturas de todos los admins (chats, fotos, galerías y bancos de otros), menos las que
     * quien lo pide no puede saber ({@link Moderacion#puedeVerLinea}: la foto de un reporte contra él).
     */
    static void enviarLecturas(ServerPlayer j, long antesDe) {
        Predicate<DatosModeracion.Entrada> lecturas = e -> Moderacion.LECTURAS.contains(e.tipo()) && Moderacion.puedeVerLinea(j, e);
        DatosModeracion d = DatosModeracion.de(j.server);
        List<DatosModeracion.Entrada> pagina = d.pagina(lecturas, antesDe, LECTURAS_POR_PAGINA);
        boolean hayMas = !pagina.isEmpty() && d.hayAntes(lecturas, pagina.get(pagina.size() - 1).n());
        PanelRed.enviar(j, S, "lecturas", b -> {
            b.writeBoolean(antesDe == Long.MAX_VALUE);
            b.writeBoolean(hayMas);
            b.writeCollection(pagina, Moderacion::escribir);
        });
    }
}
