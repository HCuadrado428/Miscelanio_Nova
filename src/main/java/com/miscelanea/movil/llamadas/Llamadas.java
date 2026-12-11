package com.miscelanea.movil.llamadas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.logros.LogrosMiscelanea;
import com.miscelanea.mixin.CanalAccessor;
import com.miscelanea.movil.AppMovil;
import com.miscelanea.movil.Apps;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.apps.Ajustes;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.datos.DatosMovil;
import com.miscelanea.movil.red.MovilRed;
import io.netty.channel.Channel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * La app Teléfono (traída de Nova 3): llamadas y videollamadas, entre dos o de un grupo de chat. Todo lo decide el
 * servidor: quién está en llamada con quién, a quién le suena, a quién le llega la voz ({@link Voz}) y el vídeo. El
 * cliente solo pide.
 *
 * <p>Lo que puede pedir un cliente (app {@code llamadas}): {@code llamar} a alguien, {@code llamar_grupo} a un chat de
 * grupo, {@code coger}, {@code colgar} (o rechazar, si le está sonando), silenciar su {@code micro}, cambiar su
 * {@code camara}, mandar un {@code fotograma} de su cámara de atrás, marcar las perdidas como {@code visto} y pedir
 * otra vez el {@code estado} de su llamada (solo se le manda si ha cambiado desde el último que recibió).
 *
 * <p>Lo que recibe: el {@code estado} de su llamada cada vez que cambia, el {@code fin} con su motivo, unas veces por
 * segundo las {@code caras} de los demás (giro de cabeza, si hablan y el color de su cielo; lo que llevan en la cabeza,
 * solo cuando cambia: con eso su móvil dibuja a cada uno en local, sin vídeo) y los {@code fotograma} de quien tiene la
 * cámara de atrás.
 * El historial va en sus datos guardados del móvil ({@code h}: lista, la más nueva primero; {@code sin_ver}).
 *
 * <p>De Miscelánea se conservan: el tono de cada contacto y el modo silencio de Ajustes, la cobertura (opcional: por
 * defecto, a cualquier distancia), el interruptor de las videollamadas y los logros.
 *
 * <p><b>Para otros sistemas</b> (la moderación): {@link #puedeUsar}, {@link #puedeLlamar}, {@link #permisoLlamar} y
 * {@link #apunte}.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID)
public final class Llamadas {

    private Llamadas() {}

    public static final AppMovil APP = Apps.registrar(new AppMovil("llamadas", 2));

    // la configuración (el interruptor de la app es movil.llamadas.activa, como el de todas)
    public static final String MAX_GRUPO = "movil.llamadas.max_grupo", KBPS_LLAMADA = "movil.llamadas.kbps_video",
            KBPS_TOTAL = "movil.llamadas.kbps_total", SEGUNDOS_TONO = "movil.llamadas.segundos_tono",
            POR_MINUTO = "movil.llamadas.por_minuto", VIDEO = "movil.llamadas.video", SIN_LIMITE = "movil.llamadas.sin_limite",
            DISTANCIA = "movil.llamadas.distancia", ENTRE_DIMENSIONES = "movil.llamadas.entre_dimensiones";

    /** Por qué acaba una llamada (o por qué no empieza), como se le dice a cada uno. */
    public static final int FIN_COLGADA = 0, FIN_RECHAZADA = 1, FIN_SIN_RESPUESTA = 2, FIN_OCUPADO = 3, FIN_NO_DISPONIBLE = 4,
            FIN_CORTADA = 5, FIN_PERDIDA = 6, FIN_ESPERA = 7, FIN_NO_PUEDES = 8, FIN_SIN_COBERTURA = 9;
    /** Los tipos del historial. */
    public static final int PERDIDA = 0, HECHA = 1, RECIBIDA = 2;
    /** Cuántas llamadas guarda el historial de cada uno. */
    public static final int HISTORIAL_MAX = 50;

    /** Un fotograma de la cámara de atrás: lo que puede ocupar y medir, y cuántos por segundo se reenvían de cada uno. */
    public static final int MAX_FOTOGRAMA = 24 * 1024, MIN_FOTOGRAMA = 100, MAX_LADO_VIDEO = 320, MIN_LADO_VIDEO = 16, MAX_FPS = 10;
    /** Cada cuántos tics se mandan las caras y suena el tono. */
    public static final int TICS_CARAS = 5, TICS_TONO = 50;
    /**
     * Contra el spam: lo que espera quien llama para volver a llamar a la misma persona (o grupo) después de una llamada
     * (se dobla con cada una seguida que no se coge, hasta {@link #ESPERA_MAX_MS}), lo que tiene que pasar entre dos
     * «Llamada perdida» en el mismo chat y lo que tiene que pasar entre dos envíos del historial a un jugador.
     */
    public static final long ESPERA_MS = 5_000L, ESPERA_MAX_MS = 120_000L, PERDIDA_EN_CHAT_MS = 60_000L, HISTORIAL_CADA_MS = 1_000L;
    /** Si una pareja lleva este tiempo sin llamarse, las seguidas vuelven a cero. */
    private static final long SEGUIDAS_OLVIDO_MS = 600_000L;
    /** El color de cielo que se manda de un admin en vanish: no dice ni la dimensión ni el bioma. */
    public static final int CIELO_NEUTRO = 0xFF7BA4D8;

    // ------------------------------------------------------------------ los enganches para otros sistemas

    /**
     * Quién puede usar el teléfono (llamar, recibir llamadas y seguir en una). Por defecto, todos. La moderación lo
     * usará para quien está silenciado o tiene el móvil retenido: no llama, a quien le llama le sale «no disponible»
     * y, si ya estaba en una llamada, se le corta en el siguiente repaso (cada segundo). Quien lo cambie debe encadenar
     * con el que hubiera: {@code Llamadas.puedeUsar = Llamadas.puedeUsar.and(...)}.
     */
    public static Predicate<ServerPlayer> puedeUsar = j -> true;

    /**
     * Una regla más para llamar a alguien (además de las de los chats: el vanish). Por defecto, sí. Quien lo cambie
     * debe encadenar con el que hubiera.
     */
    public static BiPredicate<ServerPlayer, UUID> permisoLlamar = (quien, aQuien) -> true;

    /**
     * Quién puede EMPEZAR una llamada ahora (además de {@link #puedeUsar}). Por defecto, todos. La moderación lo usará
     * para el congelado, que sigue en la suya y puede coger las que le lleguen (así un admin puede llamarle), pero no
     * empieza ninguna; y para decirle al silenciado por qué no puede. Se mira antes que {@link #puedeUsar}, así que
     * puede avisar al jugador. Si dice que no, a quien llama le llega {@link #FIN_NO_PUEDES}. Quien lo cambie debe
     * encadenar con el que hubiera.
     */
    public static Predicate<ServerPlayer> puedeLlamar = j -> true;

    /** Lo que se apunta de cada llamada al acabar: quién llamó a quién y cuánto duró. Nunca lo que se dijo o se vio. */
    public interface Apunte {
        /** @param ms lo que duró desde que la cogió el primero, o -1 si nadie la cogió */
        void apuntar(MinecraftServer servidor, String quien, List<String> aQuien, boolean video, long ms);
    }

    /** Por defecto, al registro del servidor con el prefijo de la moderación. La moderación puede cambiarlo por el suyo. */
    public static Apunte apunte = (s, quien, aQuien, video, ms) -> Miscelanea.LOGGER.info("[Moderación] {} de {} a {}: {}",
            video ? "Videollamada" : "Llamada", quien, String.join(", ", aQuien), ms < 0 ? "sin respuesta" : duracion(ms));

    /** La hora (ms). Solo se cambia en las pruebas. */
    public static LongSupplier reloj = System::currentTimeMillis;

    /**
     * El tono: solo a quien recibe la llamada (no al mundo, que delataría dónde está), con el que tenga puesto para
     * quien llama (Ajustes) y, en modo silencio, solo la vibración. Solo se cambia en las pruebas.
     */
    public static BiConsumer<ServerPlayer, Llamada> tono = (j, l) -> {
        int cual = tonoPara(j, l);
        if (cual < 0) j.playNotifySound(MovilRegistro.VIBRAR.get(), SoundSource.PLAYERS, 0.5F, 1.0F);
        else j.playNotifySound(MovilRegistro.TONO[cual].get(), SoundSource.PLAYERS, 0.9F, 1.0F);
    };

    /**
     * El tono que le suena a ese jugador con esa llamada: el que tenga puesto para quien llama (en una de grupo, el
     * general) o, en modo silencio, -1 (solo vibra).
     */
    public static int tonoPara(ServerPlayer j, Llamada l) {
        if (Ajustes.silencio(j)) return -1;
        int propio = l.esGrupo() ? Ajustes.TONO_GENERAL : Ajustes.tonoDe(j, l.quien);
        return Math.floorMod(propio >= 0 ? propio : Ajustes.tono(j), MovilRegistro.TONOS);
    }

    /**
     * Si a ese jugador se le puede mandar vídeo ahora: su canal de red no va atascado. Si va lleno, el fotograma se tira
     * (y sigue viendo el anterior) en vez de acumularse. Solo se cambia en las pruebas.
     */
    public static Predicate<ServerPlayer> canalLibre = j -> {
        if (j.connection == null) return false;
        // (en Forge, connection es público: lo abre su access transformer y lo usa su propio NetworkHooks)
        Connection c = j.connection.connection;
        Channel canal = c == null ? null : ((CanalAccessor) c).miscelanea$canal();
        // sin canal (un jugador de mentira) no hay nada que se pueda atascar
        return canal == null || canal.isWritable();
    };

    // ------------------------------------------------------------------ el estado

    private static final Map<Integer, Llamada> LLAMADAS = new LinkedHashMap<>();
    /** La llamada de cada uno (como mucho una: a quien está en otra se le da «ocupado»). */
    private static final Map<UUID, Llamada> DE = new HashMap<>();
    private static int siguiente = 1;
    private static final TopeBytes TOPE = new TopeBytes();
    private static final Object TOTAL = "total";
    /** De cada pareja «quien llama → a quién» (una persona o un grupo): {hasta cuándo espera, seguidas sin coger, cuándo acabó}. */
    private static final Map<String, long[]> ESPERAS = new HashMap<>();
    /** Cuándo ha intentado llamar cada uno en el último minuto. */
    private static final Map<UUID, ArrayDeque<Long>> INTENTOS = new HashMap<>();
    /** Cuándo se escribió la última «Llamada perdida» en cada chat. */
    private static final Map<Integer, Long> PERDIDA_EN_CHAT = new HashMap<>();
    /** Cuándo se le mandó el historial a cada uno, y a quién hay que mandárselo en cuanto se pueda. */
    private static final Map<UUID, Long> HISTORIAL_ENVIADO = new HashMap<>();
    private static final Set<UUID> HISTORIAL_PENDIENTE = new HashSet<>();

    /** Las claves de la configuración (lo llama {@code Movil.definirClaves}). */
    public static void definir(ForgeConfigSpec.Builder b) {
        ConfigServidor.definirEntero(b, MAX_GRUPO, 6, 2, 8, "Llamadas: cuánta gente cabe en una llamada de grupo, contando a quien llama.");
        ConfigServidor.definirEntero(b, KBPS_LLAMADA, 640, 64, 8192, "Llamadas: kilobits por segundo de vídeo (cámara de atrás) que se reenvían en cada llamada, sumando todo lo que sale hacia todos.");
        ConfigServidor.definirEntero(b, KBPS_TOTAL, 8192, 256, 262144, "Llamadas: kilobits por segundo de vídeo que reenvía el servidor entre todas las llamadas.");
        ConfigServidor.definirEntero(b, SEGUNDOS_TONO, 30, 5, 120, "Llamadas: segundos que suena una llamada antes de darla por perdida.");
        ConfigServidor.definirEntero(b, POR_MINUTO, 6, 1, 60, "Llamadas: cuántas llamadas puede intentar cada jugador por minuto (contra el spam).");
        ConfigServidor.definirBool(b, VIDEO, true, "Llamadas: se pueden hacer videollamadas (cámara de delante dibujada en el móvil de los demás y cámara de atrás con vídeo de verdad).");
        ConfigServidor.definirBool(b, SIN_LIMITE, true, "Llamadas: a cualquier distancia y dimensión. Si es false, solo con quien está a menos de movil.llamadas.distancia bloques.");
        ConfigServidor.definirEntero(b, DISTANCIA, 512, 16, 1000000, "Llamadas: distancia máxima (bloques) cuando movil.llamadas.sin_limite es false.");
        ConfigServidor.definirBool(b, ENTRE_DIMENSIONES, false, "Llamadas: con movil.llamadas.sin_limite en false, si se puede llamar a alguien de otra dimensión (Nether, End...).");
    }

    public static void registrar() {
        String app = APP.id();
        MovilRed.alRecibir(app, "llamar", (j, b) -> llamar(j, b.readUUID(), b.readBoolean()));
        MovilRed.alRecibir(app, "llamar_grupo", (j, b) -> llamarGrupo(j, b.readVarInt(), b.readBoolean()));
        MovilRed.alRecibir(app, "coger", (j, b) -> coger(j));
        MovilRed.alRecibir(app, "colgar", (j, b) -> colgar(j));
        MovilRed.alRecibir(app, "micro", (j, b) -> silenciar(j, b.readBoolean()));
        MovilRed.alRecibir(app, "camara", (j, b) -> camara(j, b.readVarInt()));
        MovilRed.alRecibir(app, "fotograma", (j, b) -> fotograma(j, b.readByteArray(MAX_FOTOGRAMA)));
        MovilRed.alRecibir(app, "visto", (j, b) -> visto(j));
        // pedir otra vez el estado: solo se manda si ha cambiado desde el último que se le mandó
        MovilRed.alRecibir(app, "estado", (j, b) -> {
            Llamada l = DE.get(j.getUUID());
            if (l != null) enviarEstado(j.server, l, j.getUUID(), true);
        });
        // al entrar: su historial y si hay videollamadas en este servidor
        Movil.alEntrar(app, j -> {
            Movil.enviarDatos(j, app);
            enviarConfig(j);
        });

        // quien sale de un grupo (o le quitan, o se borra) sale al momento de la llamada de ese grupo
        Chats.alSalirDeGrupo = Chats.alSalirDeGrupo.andThen(Llamadas::revisarGrupo);
    }

    /** Lo de la configuración que el móvil necesita saber antes de llamar: si hay videollamadas. */
    public static void enviarConfig(ServerPlayer j) {
        MovilRed.enviar(j, APP.id(), "config", b -> b.writeBoolean(videoActivo()));
    }

    /** Si este servidor deja hacer videollamadas. */
    public static boolean videoActivo() {
        return ConfigServidor.bool(VIDEO);
    }

    @SubscribeEvent
    public static void tic(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.getServer() != null) tic(e.getServer());
    }

    @SubscribeEvent
    public static void sale(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer j)) return;
        MinecraftServer s = j.server;
        UUID id = j.getUUID();
        // después de que se vaya del todo (los demás reciben el fin; a él ya no se le manda nada)
        s.execute(() -> alDesconectar(s, id));
    }

    @SubscribeEvent
    public static void parado(ServerStoppedEvent e) {
        LLAMADAS.clear();
        DE.clear();
        TOPE.vaciar();
        ESPERAS.clear();
        INTENTOS.clear();
        PERDIDA_EN_CHAT.clear();
        HISTORIAL_ENVIADO.clear();
        HISTORIAL_PENDIENTE.clear();
        Voz.fijar(Map.of());
    }

    /** Ese jugador ha salido del servidor: se le saca de su llamada y se olvida todo lo suyo que hay en memoria. */
    public static void alDesconectar(MinecraftServer s, UUID id) {
        salir(s, id, FIN_CORTADA);
        TOPE.olvidar(claveFps(id));
        Voz.olvidar(id);
        INTENTOS.remove(id);
        HISTORIAL_ENVIADO.remove(id);
        HISTORIAL_PENDIENTE.remove(id);
    }

    private static String claveFps(UUID id) {
        return "fps:" + id;
    }

    /** Si lleva cuenta de lo que manda por segundo (para las pruebas: al salir del servidor se olvida). */
    public static boolean conCuentaDeVideo(UUID id) {
        return TOPE.tiene(claveFps(id));
    }

    /** «1:05» o «1:02:03». */
    public static String duracion(long ms) {
        long s = Math.max(0, ms / 1000L);
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
    }

    /** La llamada de ese jugador (le esté sonando o esté dentro), o null. */
    public static Llamada de(UUID quien) {
        return DE.get(quien);
    }

    /** Si ese jugador está en una llamada (o le está sonando una). */
    public static boolean ocupado(UUID quien) {
        return DE.containsKey(quien);
    }

    // ------------------------------------------------------------------ las reglas

    /**
     * Si {@code a} puede llamar a {@code b} por las reglas de los chats: las mismas que {@link Chats#permisoAbrir}, o
     * que ya haya un chat entre los dos. Que haya chat no basta para que le suene a un admin en vanish: eso lo mira
     * {@link #alcanzable}.
     */
    public static boolean permitido(ServerPlayer a, UUID b) {
        if (!permisoLlamar.test(a, b)) return false;
        return Chats.permisoAbrir.test(a, b) || DatosChats.de(a.server).privado(a.getUUID(), b) != null;
    }

    /**
     * Si ese jugador puede estar en una llamada ahora: la app Teléfono está activa en el servidor (si se apaga a mitad
     * de una, ya no se atiende ni colgar: el repaso saca a todos), lleva el móvil, no lo tiene quitado ni retenido por un
     * admin y nada más se lo impide ({@link #puedeUsar}).
     */
    public static boolean puedeEstar(ServerPlayer j) {
        return j != null && !j.hasDisconnected() && Apps.activa(APP.id()) && Movil.tieneMovil(j) && !MovilRed.CANAL.bloqueado.test(j)
                && !MovilRed.retenido.test(j) && puedeUsar.test(j);
    }

    /**
     * Ese jugador si se le puede llamar ahora desde {@code a}: {@code a} le ve conectado, lleva móvil, nada se lo impide
     * y {@link #permitido}. Si no, null: desde fuera no se distingue por qué. A un admin en vanish no le suena aunque
     * ya tuvieran chat (si sonara, quien llama sabría que está conectado): la misma regla que en la llamada de grupo.
     */
    public static ServerPlayer alcanzable(ServerPlayer a, UUID b) {
        if (b == null || b.equals(a.getUUID()) || !permitido(a, b) || !Agenda.seVeConectado(a, b)) return null;
        ServerPlayer jb = Agenda.conectado(b);
        return puedeEstar(jb) ? jb : null;
    }

    /** Si esos dos se pueden oír por el móvil donde están (la cobertura de Miscelánea; por defecto, siempre). */
    public static boolean cobertura(ServerPlayer a, ServerPlayer b) {
        if (ConfigServidor.bool(SIN_LIMITE)) return true;
        if (a.level() != b.level()) return ConfigServidor.bool(ENTRE_DIMENSIONES);
        double d = ConfigServidor.entero(DISTANCIA);
        return a.distanceToSqr(b) <= d * d;
    }

    /** Si alguien más de su llamada (dentro o sonando) está a su alcance. */
    private static boolean conCobertura(ServerPlayer j, Llamada l) {
        if (ConfigServidor.bool(SIN_LIMITE)) return true;
        for (Llamada.Miembro m : l.miembros.values()) {
            if (m.id.equals(j.getUUID())) continue;
            ServerPlayer o = Agenda.conectado(m.id);
            if (o != null && cobertura(j, o)) return true;
        }
        return false;
    }

    /** Si ese jugador sigue en el grupo de esa llamada (en una entre dos, siempre). */
    static boolean sigueEnGrupo(MinecraftServer s, Llamada l, UUID quien) {
        if (!l.esGrupo()) return true;
        Chat c = DatosChats.de(s).chat(l.chat);
        return c != null && c.grupo && c.es(quien);
    }

    /**
     * Si ese jugador sigue teniendo permiso para estar en esa llamada ({@link #permisoLlamar}, que puede cambiar en
     * mitad de una): quien recibe, si quien llamó aún podría llamarle; quien llamó, en una entre dos, si aún podría
     * llamar al otro.
     */
    private static boolean sigueConPermiso(ServerPlayer j, Llamada l) {
        if (j.getUUID().equals(l.quien)) {
            if (l.esGrupo() || l.llamadosIds.isEmpty()) return true;
            return permisoLlamar.test(j, l.llamadosIds.get(0));
        }
        ServerPlayer q = Agenda.conectado(l.quien);
        return q == null || permisoLlamar.test(q, j.getUUID());
    }

    // ------------------------------------------------------------------ contra el spam

    private static String pareja(UUID quien, UUID aQuien) {
        return quien + ">" + aQuien;
    }

    private static String pareja(UUID quien, int grupo) {
        return quien + ">g" + grupo;
    }

    /**
     * Si {@code quien} puede intentar ahora esa llamada: no está esperando tras la última a esa misma pareja y no ha
     * pasado de {@link #POR_MINUTO} intentos en el último minuto. Si puede, se le cuenta el intento.
     */
    private static boolean dejaIntentar(UUID quien, String pareja, long ahora) {
        long[] e = ESPERAS.get(pareja);
        if (e != null && ahora < e[0]) return false;
        ArrayDeque<Long> q = INTENTOS.computeIfAbsent(quien, u -> new ArrayDeque<>());
        while (!q.isEmpty() && ahora - q.peekFirst() >= 60_000L) q.pollFirst();
        if (q.size() >= ConfigServidor.entero(POR_MINUTO)) return false;
        q.addLast(ahora);
        return true;
    }

    /** Acaba una llamada de esa pareja: espera 5 s (o el doble con cada una seguida que no se ha cogido). */
    private static void esperaTras(String pareja, boolean cogida, long ahora) {
        long[] e = ESPERAS.computeIfAbsent(pareja, k -> new long[3]);
        if (cogida || ahora - e[2] > SEGUIDAS_OLVIDO_MS) e[1] = 0;
        if (!cogida) e[1]++;
        long ms = ESPERA_MS << Math.min(10, Math.max(0, e[1] - 1));
        e[0] = ahora + Math.min(ESPERA_MAX_MS, ms);
        e[2] = ahora;
    }

    /** Hasta cuándo (ms) espera {@code quien} para volver a llamar a {@code aQuien}, o 0 si no espera. */
    public static long esperaHasta(UUID quien, UUID aQuien) {
        long[] e = ESPERAS.get(pareja(quien, aQuien));
        return e == null ? 0 : e[0];
    }

    // ------------------------------------------------------------------ llamar

    /**
     * {@code a} llama a {@code b}. Si no se puede, a {@code a} le llega el {@code fin} con el motivo (ocupado, no
     * disponible, fuera de cobertura...) y se apunta en su historial. Una petición que no tiene sentido (a sí mismo)
     * también contesta con un fin, para que su móvil no se quede en «Llamando…».
     *
     * @return la llamada, o null si no ha empezado a sonar
     */
    public static Llamada llamar(ServerPlayer a, UUID b, boolean video) {
        if (!Apps.activa(APP.id()) || yaEnUna(a)) return null;
        MinecraftServer s = a.server;
        if (b == null || b.equals(a.getUUID())) {
            fin(s, a.getUUID(), FIN_NO_PUEDES, "");
            return null;
        }
        video = video && videoActivo();
        String nombreB = DatosChats.de(s).nombre(b);
        if (!puedeEmpezar(a, nombreB)) return null;
        long ahora = reloj.getAsLong();
        if (!dejaIntentar(a.getUUID(), pareja(a.getUUID(), b), ahora)) {
            fin(s, a.getUUID(), FIN_ESPERA, nombreB);
            return null;
        }
        ServerPlayer jb = alcanzable(a, b);
        if (jb == null) {
            apuntar(s, a.getUUID(), b, -1, nombreB, HECHA, video, 0, ahora, false);
            fin(s, a.getUUID(), FIN_NO_DISPONIBLE, nombreB);
            LogrosMiscelanea.dar(a, "sin_cobertura");
            return null;
        }
        Llamada suya = DE.get(b);
        if (suya != null) {
            apuntar(s, a.getUUID(), b, -1, nombreB, HECHA, video, 0, ahora, false);
            // mientras siga en esa llamada, solo la primera vez que le llama cada uno le queda como perdida
            if (suya.ocupadoAvisado.add(a.getUUID()))
                apuntar(s, b, a.getUUID(), -1, DatosChats.de(s).nombre(a.getUUID()), PERDIDA, video, 0, ahora, true);
            fin(s, a.getUUID(), FIN_OCUPADO, nombreB);
            return null;
        }
        if (!cobertura(a, jb)) {
            apuntar(s, a.getUUID(), b, -1, nombreB, HECHA, video, 0, ahora, false);
            fin(s, a.getUUID(), FIN_SIN_COBERTURA, nombreB);
            LogrosMiscelanea.dar(a, "sin_cobertura");
            return null;
        }
        Llamada l = nueva(a, -1, "", video, ahora);
        meter(l, jb, Llamada.SONANDO);
        empezar(s, l);
        return l;
    }

    /**
     * {@code a} llama a un chat de grupo suyo: suena a los del grupo que estén conectados, con móvil y libres (y a su
     * alcance), hasta {@link #MAX_GRUPO} contándole a él.
     *
     * @return la llamada, o null si no ha empezado a sonar
     */
    public static Llamada llamarGrupo(ServerPlayer a, int chat, boolean video) {
        if (!Apps.activa(APP.id()) || yaEnUna(a)) return null;
        MinecraftServer s = a.server;
        video = video && videoActivo();
        Chat c = DatosChats.de(s).chat(chat);
        if (c == null || !c.grupo || !c.es(a.getUUID())) {
            // no existe o no es suyo (no se distingue): que su móvil no se quede en «Llamando…»
            fin(s, a.getUUID(), FIN_NO_PUEDES, "");
            return null;
        }
        if (!puedeEmpezar(a, c.nombre)) return null;
        long ahora = reloj.getAsLong();
        if (!dejaIntentar(a.getUUID(), pareja(a.getUUID(), c.id), ahora)) {
            fin(s, a.getUUID(), FIN_ESPERA, c.nombre);
            return null;
        }
        int max = ConfigServidor.entero(MAX_GRUPO);
        List<ServerPlayer> invitados = new ArrayList<>();
        for (UUID m : c.miembros.keySet()) {
            if (invitados.size() >= max - 1) break;
            // a un admin en vanish no le suena (para quien no puede verle, no está conectado)
            if (m.equals(a.getUUID()) || DE.containsKey(m) || !permisoLlamar.test(a, m) || !Agenda.seVeConectado(a, m)) continue;
            ServerPlayer jm = Agenda.conectado(m);
            if (puedeEstar(jm) && cobertura(a, jm)) invitados.add(jm);
        }
        if (invitados.isEmpty()) {
            apuntar(s, a.getUUID(), null, c.id, c.nombre, HECHA, video, 0, ahora, false);
            fin(s, a.getUUID(), FIN_NO_DISPONIBLE, c.nombre);
            return null;
        }
        Llamada l = nueva(a, c.id, c.nombre, video, ahora);
        for (ServerPlayer j : invitados) meter(l, j, Llamada.SONANDO);
        empezar(s, l);
        return l;
    }

    /**
     * Si {@code a} ya está en una llamada (o le está sonando una). Si pide otra es que su móvil no lo sabía: se le
     * vuelve a decir cuál es la suya (un fin le cerraría la pantalla de la que tiene).
     */
    private static boolean yaEnUna(ServerPlayer a) {
        Llamada l = DE.get(a.getUUID());
        if (l == null) return false;
        enviarEstado(a.server, l, a.getUUID());
        return true;
    }

    /**
     * Si {@code a} puede empezar una llamada ahora ({@link #puedeLlamar} y {@link #puedeEstar}). Si no, y lleva el
     * móvil, le llega {@link #FIN_NO_PUEDES} (sin móvil no hay pantalla de llamada que cerrar).
     */
    private static boolean puedeEmpezar(ServerPlayer a, String nombre) {
        if (puedeLlamar.test(a) && puedeEstar(a)) return true;
        if (!a.hasDisconnected() && Movil.tieneMovil(a)) fin(a.server, a.getUUID(), FIN_NO_PUEDES, nombre);
        return false;
    }

    private static Llamada nueva(ServerPlayer a, int chat, String grupo, boolean video, long ahora) {
        Llamada l = new Llamada(siguiente++, a.getUUID(), chat, grupo, video, ahora);
        Llamada.Miembro yo = meter(l, a, Llamada.DENTRO);
        yo.entro = ahora;
        yo.camara = video ? Llamada.CAM_DELANTERA : Llamada.CAM_NO;
        l.podiaEscribir = Chats.puedeEscribir.test(a);
        LLAMADAS.put(l.id, l);
        return l;
    }

    private static Llamada.Miembro meter(Llamada l, ServerPlayer j, int estado) {
        Llamada.Miembro m = new Llamada.Miembro(j.getUUID(), Agenda.nombre(j), estado);
        l.miembros.put(j.getUUID(), m);
        if (!j.getUUID().equals(l.quien)) {
            l.llamados.add(m.nombre);
            l.llamadosIds.add(m.id);
        }
        DE.put(j.getUUID(), l);
        return m;
    }

    private static void empezar(MinecraftServer s, Llamada l) {
        enviarATodos(s, l);
        // el primer timbrazo, ya
        for (Llamada.Miembro m : l.miembros.values())
            if (m.estado == Llamada.SONANDO) sonar(Agenda.conectado(m.id), l);
    }

    // ------------------------------------------------------------------ coger, colgar, salir

    /** A ese jugador le está sonando una llamada y la coge. @return si la ha cogido */
    public static boolean coger(ServerPlayer j) {
        Llamada l = DE.get(j.getUUID());
        if (l == null || !puedeEstar(j)) return false;
        Llamada.Miembro m = l.miembro(j.getUUID());
        if (m == null || m.estado != Llamada.SONANDO) return false;
        if (!sigueEnGrupo(j.server, l, j.getUUID())) {
            // ya no está en el grupo: ni la coge ni le sigue sonando
            salir(j.server, j.getUUID(), FIN_CORTADA);
            return false;
        }
        long ahora = reloj.getAsLong();
        m.estado = Llamada.DENTRO;
        m.entro = ahora;
        if (l.inicio < 0) l.inicio = ahora;
        if (l.video) m.camara = Llamada.CAM_DELANTERA;
        cambiada(j.server, l);
        // los logros de siempre: ya hablan (el que coge y los que ya estaban dentro)
        for (Llamada.Miembro d : l.dentro()) {
            LogrosMiscelanea.dar(j.server, d.id, "llamada");
            if (l.video) LogrosMiscelanea.dar(j.server, d.id, "videollamada");
        }
        return true;
    }

    /**
     * Ese jugador cuelga. Si le estaba sonando, la rechaza; si es quien llama y nadie la ha cogido aún, se cancela para
     * todos (y a ellos les queda como perdida). @return si estaba en una llamada
     */
    public static boolean colgar(ServerPlayer j) {
        Llamada l = DE.get(j.getUUID());
        if (l == null) return false;
        MinecraftServer s = j.server;
        Llamada.Miembro m = l.miembro(j.getUUID());
        long ahora = reloj.getAsLong();
        if (m.estado == Llamada.SONANDO) {
            quitar(s, l, m, ahora, false, FIN_COLGADA);
            comprobar(s, l, FIN_RECHAZADA);
        } else if (l.inicio < 0) {
            terminar(s, l, FIN_COLGADA, FIN_PERDIDA);
        } else {
            quitar(s, l, m, ahora, false, FIN_COLGADA);
            comprobar(s, l, FIN_COLGADA);
        }
        return true;
    }

    /** Ese jugador se va de su llamada sin colgar (ha salido del servidor, ha perdido el móvil...). */
    public static void salir(MinecraftServer s, UUID quien, int motivo) {
        Llamada l = DE.get(quien);
        if (l == null) return;
        Llamada.Miembro m = l.miembro(quien);
        long ahora = reloj.getAsLong();
        if (m.estado == Llamada.DENTRO && l.inicio < 0) {
            // quien llamaba se ha ido antes de que nadie la cogiera: a los demás les queda como perdida
            terminar(s, l, motivo, FIN_PERDIDA);
            return;
        }
        quitar(s, l, m, ahora, m.estado == Llamada.SONANDO, motivo);
        comprobar(s, l, motivo);
    }

    /**
     * Mira si ese jugador puede seguir en su llamada (la app sigue activa, lleva el móvil, nada se lo impide, sigue
     * teniendo permiso, está a tiro de alguien y, si es de grupo, sigue en el grupo); si no, le saca (se le dice que se
     * ha cortado). Y si se han apagado las videollamadas en mitad de una, le apaga la cámara: la llamada sigue con voz.
     * Se hace cada segundo con todos los que están en una llamada.
     * @return si se le ha sacado
     */
    public static boolean revisar(ServerPlayer j) {
        Llamada l = DE.get(j.getUUID());
        if (l == null) return false;
        if (!puedeEstar(j) || !sigueEnGrupo(j.server, l, j.getUUID()) || !sigueConPermiso(j, l) || !conCobertura(j, l)) {
            salir(j.server, j.getUUID(), FIN_CORTADA);
            return true;
        }
        Llamada.Miembro m = l.miembro(j.getUUID());
        if (m.camara != Llamada.CAM_NO && !videoActivo()) {
            m.camara = Llamada.CAM_NO;
            m.ultimoFotograma = null;
            cambiada(j.server, l);
        }
        return false;
    }

    /** Alguien ha dejado de estar en ese grupo de chat: se saca de su llamada a quien ya no está en él. */
    public static void revisarGrupo(MinecraftServer s, int chat) {
        for (Llamada l : new ArrayList<>(LLAMADAS.values())) {
            if (l.chat != chat) continue;
            for (Llamada.Miembro m : l.miembros())
                if (LLAMADAS.containsKey(l.id) && DE.get(m.id) == l && !sigueEnGrupo(s, l, m.id)) salir(s, m.id, FIN_CORTADA);
        }
    }

    /**
     * A los que les está sonando esa llamada desde hace más de {@link #SEGUNDOS_TONO} se les apunta como perdida; si ya
     * no queda nadie a quien le suene ni con quien hablar, se acaba.
     */
    public static void caducar(MinecraftServer s, Llamada l, long ahora) {
        if (!LLAMADAS.containsKey(l.id) || ahora - l.creada < ConfigServidor.entero(SEGUNDOS_TONO) * 1000L) return;
        boolean alguno = false;
        for (Llamada.Miembro m : l.miembros()) {
            if (m.estado != Llamada.SONANDO) continue;
            quitar(s, l, m, ahora, true, FIN_PERDIDA);
            alguno = true;
        }
        if (alguno) comprobar(s, l, FIN_SIN_RESPUESTA);
    }

    /**
     * Saca a uno de la llamada: se apunta en su historial y se le dice que ha acabado para él.
     *
     * @param perdida si le estaba sonando y no la ha cogido (no la ha rechazado él): cuenta como perdida sin ver y, si es
     *                entre dos, se escribe en el chat
     */
    private static void quitar(MinecraftServer s, Llamada l, Llamada.Miembro m, long ahora, boolean perdida, int motivo) {
        l.miembros.remove(m.id);
        DE.remove(m.id);
        Voz.olvidar(m.id);
        historialDe(s, l, m, ahora, perdida);
        fin(s, m.id, motivo, nombrePara(s, l, m.id));
    }

    /** Si ya no queda llamada (nadie dentro, o menos de dos entre dentro y sonando), se acaba; si no, todos al día. */
    private static void comprobar(MinecraftServer s, Llamada l, int motivo) {
        int dentro = l.cuantos(Llamada.DENTRO), sonando = l.cuantos(Llamada.SONANDO);
        if (dentro == 0 || dentro + sonando < 2) terminar(s, l, motivo, FIN_PERDIDA);
        else cambiada(s, l);
    }

    /**
     * Acaba la llamada para todos los que quedan. {@code motivo} es lo que se les dice a los que estaban dentro y
     * {@code motivoSonando} a los que les estaba sonando (a ellos les queda como perdida).
     */
    private static void terminar(MinecraftServer s, Llamada l, int motivo, int motivoSonando) {
        long ahora = reloj.getAsLong();
        for (Llamada.Miembro m : l.miembros()) {
            boolean sonando = m.estado == Llamada.SONANDO;
            quitar(s, l, m, ahora, sonando, sonando ? motivoSonando : motivo);
        }
        LLAMADAS.remove(l.id);
        TOPE.olvidar(l);
        recalcularVoz(l);
        if (l.esGrupo()) esperaTras(pareja(l.quien, l.chat), l.inicio >= 0, ahora);
        else if (!l.llamadosIds.isEmpty()) esperaTras(pareja(l.quien, l.llamadosIds.get(0)), l.inicio >= 0, ahora);
        String quien = DatosChats.de(s).nombre(l.quien);
        apunte.apuntar(s, quien, List.copyOf(l.llamados), l.video, l.inicio < 0 ? -1 : ahora - l.inicio);
    }

    /** Ha cambiado algo de la llamada: la voz se recalcula y todos reciben el estado nuevo. */
    private static void cambiada(MinecraftServer s, Llamada l) {
        recalcularVoz(l);
        enviarATodos(s, l);
    }

    // ------------------------------------------------------------------ micro y cámara

    /**
     * Silencia (o no) el micro de ese jugador en su llamada. Solo quien ya está dentro (a quien aún le suena no tiene
     * micro que tocar). Si ya lo tenía así, no se avisa a nadie.
     *
     * @return si está dentro de una llamada y su micro queda así
     */
    public static boolean silenciar(ServerPlayer j, boolean silenciado) {
        Llamada l = DE.get(j.getUUID());
        if (l == null || !puedeEstar(j)) return false;
        Llamada.Miembro m = l.miembro(j.getUUID());
        if (m.estado != Llamada.DENTRO) return false;
        if (m.silenciado == silenciado) return true;
        m.silenciado = silenciado;
        cambiada(j.server, l);
        return true;
    }

    /**
     * Cambia la cámara de ese jugador ({@link Llamada#CAM_NO}, delantera o trasera). Si ya tenía esa, no se avisa a nadie.
     *
     * @return si su cámara queda así
     */
    public static boolean camara(ServerPlayer j, int camara) {
        Llamada l = DE.get(j.getUUID());
        if (l == null || !puedeEstar(j) || camara < Llamada.CAM_NO || camara > Llamada.CAM_TRASERA) return false;
        // sin videollamadas en este servidor, solo se puede apagar
        if (camara != Llamada.CAM_NO && !videoActivo()) return false;
        Llamada.Miembro m = l.miembro(j.getUUID());
        if (m.estado != Llamada.DENTRO) return false;
        if (m.camara == camara) return true;
        m.camara = camara;
        if (camara != Llamada.CAM_TRASERA) m.ultimoFotograma = null;
        if (camara != Llamada.CAM_NO && !l.video) {
            l.video = true;
            for (Llamada.Miembro d : l.dentro()) LogrosMiscelanea.dar(j.server, d.id, "videollamada");
        }
        cambiada(j.server, l);
        return true;
    }

    /** Lo que le toca por segundo (bytes) a cada uno que manda vídeo en esa llamada, para que su móvil elija calidad. */
    public static int presupuesto(Llamada l) {
        int emisores = 0, dentro = 0;
        for (Llamada.Miembro m : l.miembros.values()) {
            if (m.estado != Llamada.DENTRO) continue;
            dentro++;
            if (m.camara == Llamada.CAM_TRASERA) emisores++;
        }
        long limite = ConfigServidor.entero(KBPS_LLAMADA) * 125L;
        return (int) (limite / Math.max(1, emisores) / Math.max(1, dentro - 1));
    }

    /**
     * Un fotograma de la cámara de atrás de ese jugador: se reenvía a los demás que están dentro de su llamada, y a nadie
     * más. Se tira (y el otro sigue viendo el anterior) si no es un JPEG de un tamaño que vale, si manda más de
     * {@link #MAX_FPS} por segundo o si no cabe en lo que se puede reenviar por segundo en su llamada
     * ({@link #KBPS_LLAMADA}) o en todo el servidor ({@link #KBPS_TOTAL}).
     *
     * @return si se ha reenviado
     */
    public static boolean fotograma(ServerPlayer j, byte[] jpeg) {
        Llamada l = DE.get(j.getUUID());
        if (l == null || !puedeEstar(j) || jpeg == null || jpeg.length < MIN_FOTOGRAMA || jpeg.length > MAX_FOTOGRAMA) return false;
        Llamada.Miembro m = l.miembro(j.getUUID());
        if (m.estado != Llamada.DENTRO || m.camara != Llamada.CAM_TRASERA) return false;
        int[] medida = Jpeg.medida(jpeg);
        if (medida == null || medida[0] < MIN_LADO_VIDEO || medida[1] < MIN_LADO_VIDEO || medida[0] > MAX_LADO_VIDEO || medida[1] > MAX_LADO_VIDEO)
            return false;
        long ahora = reloj.getAsLong();
        // a quien tiene el canal atascado no se le manda: se le tira (y sigue viendo el anterior)
        List<ServerPlayer> otros = new ArrayList<>();
        for (Llamada.Miembro o : l.miembros.values()) {
            if (o.estado != Llamada.DENTRO || o == m) continue;
            ServerPlayer jo = Agenda.conectado(o.id);
            if (jo != null && canalLibre.test(jo)) otros.add(jo);
        }
        if (otros.isEmpty()) return false;
        if (!TOPE.gastar(claveFps(j.getUUID()), 1, MAX_FPS, ahora)) return false;
        long coste = (long) jpeg.length * otros.size();
        if (TOPE.usado(l, ahora) + coste > ConfigServidor.entero(KBPS_LLAMADA) * 125L
                || TOPE.usado(TOTAL, ahora) + coste > ConfigServidor.entero(KBPS_TOTAL) * 125L) return false;
        TOPE.sumar(l, coste, ahora);
        TOPE.sumar(TOTAL, coste, ahora);
        m.ultimoFotograma = jpeg;
        for (ServerPlayer jo : otros) {
            MovilRed.enviar(jo, APP.id(), "fotograma", b -> {
                b.writeUUID(m.id);
                b.writeByteArray(jpeg);
            });
        }
        return true;
    }

    /** El último fotograma de la cámara de atrás que se ha reenviado de ese jugador, o null. */
    public static byte[] ultimoFotograma(UUID quien) {
        Llamada l = DE.get(quien);
        Llamada.Miembro m = l == null ? null : l.miembro(quien);
        return m == null ? null : m.ultimoFotograma;
    }

    // ------------------------------------------------------------------ la voz

    /**
     * Rehace la parte de esa llamada en la regla de quién oye a quién (las demás llamadas no se tocan): cada uno de los
     * que están dentro, a los demás de dentro (si no está silenciado). Si la llamada ya ha acabado, se quita su parte.
     */
    private static void recalcularVoz(Llamada l) {
        Map<UUID, Set<UUID>> socios = new HashMap<>();
        if (LLAMADAS.containsKey(l.id)) {
            List<Llamada.Miembro> dentro = l.dentro();
            for (Llamada.Miembro m : dentro) {
                if (m.silenciado) continue;
                Set<UUID> oyen = new HashSet<>();
                for (Llamada.Miembro o : dentro)
                    if (o != m) oyen.add(o.id);
                if (!oyen.isEmpty()) socios.put(m.id, oyen);
            }
        }
        Voz.cambiar(l.vozPuesta, socios);
        l.vozPuesta = new HashSet<>(socios.keySet());
    }

    // ------------------------------------------------------------------ cada tic

    private static void tic(MinecraftServer s) {
        long ahora = reloj.getAsLong();
        if (!HISTORIAL_PENDIENTE.isEmpty()) enviarHistoriales(s, ahora);
        if (s.getTickCount() % 1200 == 0) olvidarViejo(ahora);
        if (LLAMADAS.isEmpty()) return;
        for (Llamada l : new ArrayList<>(LLAMADAS.values())) caducar(s, l, ahora);
        int t = s.getTickCount();
        if (t % 20 == 0) {
            for (UUID u : new ArrayList<>(DE.keySet())) {
                ServerPlayer j = Agenda.conectado(u);
                if (j == null) salir(s, u, FIN_CORTADA);
                else revisar(j);
            }
        }
        if (t % TICS_TONO == 0)
            for (Llamada l : LLAMADAS.values())
                for (Llamada.Miembro m : l.miembros.values())
                    if (m.estado == Llamada.SONANDO) sonar(Agenda.conectado(m.id), l);
        if (t % TICS_CARAS == 0) for (Llamada l : LLAMADAS.values()) enviarCaras(s, l, ahora);
    }

    /** El tono, solo para quien recibe la llamada (si se oyera alrededor, delataría dónde está, por ejemplo en vanish). */
    private static void sonar(ServerPlayer j, Llamada l) {
        if (j != null) tono.accept(j, l);
    }

    /** Lo del spam que ya no hace falta recordar (cada minuto). */
    private static void olvidarViejo(long ahora) {
        ESPERAS.values().removeIf(e -> ahora >= e[0] && ahora - e[2] > SEGUIDAS_OLVIDO_MS);
        INTENTOS.values().removeIf(q -> q.isEmpty() || ahora - q.peekLast() >= 60_000L);
        PERDIDA_EN_CHAT.values().removeIf(t -> ahora - t >= PERDIDA_EN_CHAT_MS);
    }

    // ------------------------------------------------------------------ lo que se manda

    /** A qué nombre ve la llamada ese jugador: el del grupo o el de la otra persona. */
    private static String nombrePara(MinecraftServer s, Llamada l, UUID para) {
        if (l.esGrupo()) return l.grupo;
        if (!para.equals(l.quien)) return DatosChats.de(s).nombre(l.quien);
        for (Llamada.Miembro m : l.miembros.values())
            if (!m.id.equals(para)) return m.nombre;
        return l.llamados.isEmpty() ? "" : l.llamados.get(0);
    }

    private static void enviarATodos(MinecraftServer s, Llamada l) {
        for (UUID u : new ArrayList<>(l.miembros.keySet())) enviarEstado(s, l, u);
    }

    /**
     * Si en esa llamada {@code para} sabe de {@code quien}: en una de grupo, de un admin en vanish no se sabe nada (ni
     * que está, ni su cara), salvo que sea quien llama.
     */
    private static boolean sabeDe(Llamada l, ServerPlayer para, UUID quien) {
        return !l.esGrupo() || quien.equals(para.getUUID()) || quien.equals(l.quien) || Agenda.seVeConectado(para, quien);
    }

    /** El estado de su llamada, como lo ve ese jugador. */
    static void enviarEstado(MinecraftServer s, Llamada l, UUID para) {
        enviarEstado(s, l, para, false);
    }

    /** @param soloSiCambia si no se manda cuando dice lo mismo que el último que se le mandó (salvo los relojes) */
    static void enviarEstado(MinecraftServer s, Llamada l, UUID para, boolean soloSiCambia) {
        ServerPlayer j = Agenda.conectado(para);
        Llamada.Miembro yo = l.miembro(para);
        if (j == null || yo == null) return;
        long ahora = reloj.getAsLong();
        int tono = ConfigServidor.entero(SEGUNDOS_TONO);
        int queda = (int) Math.max(0, tono - (ahora - l.creada) / 1000L);
        String nombre = nombrePara(s, l, para);
        int presupuesto = presupuesto(l);
        List<EstadoLlamada.Persona> gente = new ArrayList<>();
        for (Llamada.Miembro m : l.miembros.values()) {
            // en una de grupo, de un admin en vanish no se sabe nada (salvo que llame él)
            if (!sabeDe(l, j, m.id)) continue;
            gente.add(new EstadoLlamada.Persona(m.id, m.nombre, m.estado, m.camara, m.silenciado, Voz.conectado(m.id)));
        }
        EstadoLlamada e = new EstadoLlamada(l.id, l.video, l.chat, nombre, l.quien,
                l.inicio < 0 ? -1 : (int) Math.min(Integer.MAX_VALUE, ahora - l.inicio), queda, Voz.disponible(), presupuesto, gente);
        EstadoLlamada fijo = e.sinReloj();
        if (soloSiCambia && fijo.equals(yo.enviado)) return;
        yo.enviado = fijo;
        MovilRed.enviar(j, APP.id(), "estado", e::escribir);
    }

    /** Se acabó (o no empezó) para ese jugador: por qué, y con quién era. */
    private static void fin(MinecraftServer s, UUID para, int motivo, String nombre) {
        ServerPlayer j = Agenda.conectado(para);
        if (j == null) return;
        MovilRed.enviar(j, APP.id(), "fin", b -> {
            b.writeVarInt(motivo);
            b.writeUtf(nombre);
        });
    }

    /**
     * Lo que cada uno de los de dentro necesita para dibujar a los demás sin vídeo: si hablan y, de los que tienen la
     * cámara de delante, el giro de la cabeza, lo que llevan puesto en ella y el color de su cielo. Cada
     * {@link #TICS_CARAS} tics (y en las pruebas, a mano).
     *
     * <p>Lo que llevan en la cabeza (una cabeza de jugador pesa lo suyo) no va cada vez: solo cuando cambia, y a quien
     * aún no lo tiene (el que entra después). Y, como en el estado, en una de grupo no va la cara de un admin en vanish.
     */
    public static void enviarCaras(MinecraftServer s, Llamada l, long ahora) {
        List<Llamada.Miembro> dentro = l.dentro();
        if (dentro.size() < 2) return;
        Map<Llamada.Miembro, Cara> caras = new LinkedHashMap<>();
        for (Llamada.Miembro m : dentro) {
            ServerPlayer p = Agenda.conectado(m.id);
            if (p == null) continue;
            boolean delante = m.camara == Llamada.CAM_DELANTERA;
            ItemStack casco = delante ? casco(p) : ItemStack.EMPTY;
            if (!ItemStack.matches(casco, m.casco)) {
                m.casco = casco;
                m.cascoVisto.clear();
            }
            caras.put(m, new Cara(m.id, delante ? Mth.wrapDegrees(p.getYHeadRot() - p.yBodyRot) : 0F, delante ? p.getXRot() : 0F,
                    Voz.habla(m.id, ahora) && !m.silenciado, null, delante ? cielo(p) : 0));
        }
        for (Llamada.Miembro para : dentro) {
            ServerPlayer j = Agenda.conectado(para.id);
            if (j == null) continue;
            List<Cara> suyas = new ArrayList<>();
            caras.forEach((m, c) -> {
                if (!sabeDe(l, j, m.id)) return;
                // el casco, solo la primera vez que le llega el que lleva ahora
                suyas.add(m.cascoVisto.add(para.id) ? c.conCasco(m.casco) : c);
            });
            if (!suyas.isEmpty()) MovilRed.enviar(j, APP.id(), "caras", b -> b.writeCollection(suyas, (x, c) -> c.escribir(x)));
        }
    }

    /** Lo que lleva en la cabeza, sin sus datos (que pueden ser enormes): de una cabeza de jugador, solo de quién es. */
    private static ItemStack casco(ServerPlayer p) {
        ItemStack puesto = p.getItemBySlot(EquipmentSlot.HEAD);
        if (puesto.isEmpty()) return ItemStack.EMPTY;
        ItemStack c = new ItemStack(puesto.getItem());
        CompoundTag tag = puesto.getTag();
        if (puesto.is(Items.PLAYER_HEAD) && tag != null && tag.contains("SkullOwner"))
            c.getOrCreateTag().put("SkullOwner", tag.get("SkullOwner").copy());
        return c;
    }

    /**
     * El color aproximado del cielo que tiene encima ese jugador: el de su bioma, según la hora y si llueve. De un admin
     * en vanish, uno neutro: no se sabe ni en qué dimensión ni en qué bioma está.
     */
    public static int cielo(ServerPlayer p) {
        if (Agenda.comoDesconectado.test(p.getUUID())) return CIELO_NEUTRO;
        Level l = p.level();
        if (l.dimension() == Level.NETHER) return 0xFF3A1410;
        if (l.dimension() == Level.END) return 0xFF181024;
        int base = l.getBiome(p.blockPosition()).value().getSkyColor();
        float luz = Mth.clamp(Mth.cos(l.getTimeOfDay(1.0F) * Mth.TWO_PI) * 2.0F + 0.5F, 0.0F, 1.0F);
        if (l.isRaining()) luz *= 0.6F;
        int noche = 0x0B1020;
        int r = Math.round(((base >> 16) & 0xFF) * luz + ((noche >> 16) & 0xFF) * (1 - luz));
        int g = Math.round(((base >> 8) & 0xFF) * luz + ((noche >> 8) & 0xFF) * (1 - luz));
        int bl = Math.round((base & 0xFF) * luz + (noche & 0xFF) * (1 - luz));
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    // ------------------------------------------------------------------ el historial

    /** Lo que se apunta en el historial de uno al salir de una llamada. */
    private static void historialDe(MinecraftServer s, Llamada l, Llamada.Miembro m, long ahora, boolean perdida) {
        // con quién: en una entre dos, el otro (aunque ya haya colgado); en una de grupo, nadie (se apunta el grupo)
        UUID otro = l.esGrupo() ? null : m.id.equals(l.quien) ? (l.llamadosIds.isEmpty() ? null : l.llamadosIds.get(0)) : l.quien;
        String nombre = nombrePara(s, l, m.id);
        if (m.estado == Llamada.SONANDO) {
            apuntar(s, m.id, l.esGrupo() ? null : l.quien, l.chat, nombre, PERDIDA, l.video, 0, ahora, perdida);
            if (perdida && !l.esGrupo()) escribirPerdida(s, l, m.id, ahora);
            return;
        }
        long desde = Math.max(m.entro, l.inicio);
        long ms = l.inicio < 0 || desde < 0 ? 0 : ahora - desde;
        apuntar(s, m.id, otro, l.chat, nombre, m.id.equals(l.quien) ? HECHA : RECIBIDA, l.video, ms, ahora, false);
    }

    /**
     * En el chat entre los dos queda la llamada perdida, de parte de quien llamó (y a él le llega como un mensaje). Solo
     * si ese chat ya existía (si se abriera uno, quedaría abierta una vía para llamar a un admin en vanish), si quien
     * llamó puede escribir en los chats ({@link Chats#puedeEscribir}: un silenciado no deja nada en ellos) y si no hay
     * otra de hace menos de {@link #PERDIDA_EN_CHAT_MS} (contra el spam).
     *
     * <p>El mensaje va sin texto: solo con su adjunto ({@code tipo=llamada}, {@code video}). Cada móvil lo dice en su
     * idioma («Llamada perdida» o «Videollamada perdida»).
     */
    private static void escribirPerdida(MinecraftServer s, Llamada l, UUID quien, long ahora) {
        if (!Apps.activa(Chats.APP.id())) return;
        // si quien llamó ya no está (se ha ido mientras sonaba), vale lo que podía al empezar a llamar
        ServerPlayer autor = Agenda.conectado(l.quien);
        if (autor != null ? !Chats.puedeEscribir.test(autor) : !l.podiaEscribir) return;
        DatosChats d = DatosChats.de(s);
        Chat c = d.privado(l.quien, quien);
        if (c == null) return;
        Long antes = PERDIDA_EN_CHAT.get(c.id);
        if (antes != null && ahora - antes < PERDIDA_EN_CHAT_MS) return;
        PERDIDA_EN_CHAT.put(c.id, ahora);
        CompoundTag adjunto = new CompoundTag();
        adjunto.putString("tipo", "llamada");
        adjunto.putBoolean("video", l.video);
        Chats.escribir(s, c, l.quien, d.nombre(l.quien), "", adjunto);
    }

    /**
     * Apunta una llamada en el historial de un jugador (la más nueva primero, como mucho {@link #HISTORIAL_MAX}).
     *
     * @param otro  con quién (en una de grupo, null)
     * @param chat  el chat de grupo, o -1
     * @param nueva si cuenta como perdida sin ver (el número sobre el icono)
     */
    static void apuntar(MinecraftServer s, UUID para, UUID otro, int chat, String nombre, int tipo, boolean video, long ms,
                        long cuando, boolean nueva) {
        DatosMovil d = DatosMovil.de(s);
        CompoundTag suyo = d.app(para, APP.id());
        ListTag h = suyo.getList("h", Tag.TAG_COMPOUND);
        CompoundTag e = new CompoundTag();
        if (otro != null) e.putUUID("o", otro);
        e.putInt("g", chat);
        e.putString("n", nombre);
        e.putByte("t", (byte) tipo);
        e.putBoolean("v", video);
        e.putLong("c", cuando);
        e.putLong("d", Math.max(0, ms));
        h.add(0, e);
        while (h.size() > HISTORIAL_MAX) h.remove(h.size() - 1);
        suyo.put("h", h);
        if (nueva) suyo.putInt("sin_ver", Math.min(99, suyo.getInt("sin_ver") + 1));
        d.cambiado();
        enviarHistorial(s, para, reloj.getAsLong());
    }

    /**
     * Le manda a ese jugador su historial, pero como mucho una vez cada {@link #HISTORIAL_CADA_MS}: si ya se le mandó
     * hace menos, queda pendiente y se le manda en cuanto toque ({@link #enviarHistoriales}).
     */
    private static void enviarHistorial(MinecraftServer s, UUID para, long ahora) {
        Long antes = HISTORIAL_ENVIADO.get(para);
        if (antes != null && ahora - antes < HISTORIAL_CADA_MS && ahora >= antes) {
            HISTORIAL_PENDIENTE.add(para);
            return;
        }
        HISTORIAL_PENDIENTE.remove(para);
        ServerPlayer j = Agenda.conectado(para);
        if (j == null) return;
        HISTORIAL_ENVIADO.put(para, ahora);
        Movil.enviarDatos(j, APP.id());
    }

    /** Manda los historiales pendientes a los que ya les toca. Cada tic (y en las pruebas, a mano). */
    public static void enviarHistoriales(MinecraftServer s, long ahora) {
        for (UUID u : new ArrayList<>(HISTORIAL_PENDIENTE)) {
            Long antes = HISTORIAL_ENVIADO.get(u);
            if (antes == null || ahora - antes >= HISTORIAL_CADA_MS || ahora < antes) enviarHistorial(s, u, ahora);
        }
    }

    /** El historial de ese jugador (para las pruebas): la más nueva primero. */
    public static ListTag historial(MinecraftServer s, UUID quien) {
        return DatosMovil.de(s).app(quien, APP.id()).getList("h", Tag.TAG_COMPOUND);
    }

    /** Cuántas perdidas tiene sin ver. */
    public static int sinVer(MinecraftServer s, UUID quien) {
        return DatosMovil.de(s).app(quien, APP.id()).getInt("sin_ver");
    }

    /** Ha mirado el historial: las perdidas ya no cuentan como sin ver. */
    public static void visto(ServerPlayer j) {
        DatosMovil d = DatosMovil.de(j.server);
        CompoundTag suyo = d.app(j.getUUID(), APP.id());
        if (suyo.getInt("sin_ver") == 0) return;
        suyo.putInt("sin_ver", 0);
        d.cambiado();
        Movil.enviarDatos(j, APP.id());
    }
}
