package com.miscelanea.admin.moderar;

import com.mojang.authlib.GameProfile;
import com.miscelanea.Miscelanea;
import com.miscelanea.admin.DatosAdmin;
import com.miscelanea.admin.Panel;
import com.miscelanea.admin.PanelRed;
import com.miscelanea.admin.Rango;
import com.miscelanea.admin.Seccion;
import com.miscelanea.admin.Secciones;
import com.miscelanea.ConfigServidor;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.fotos.Fotos;
import com.miscelanea.movil.minegram.Minegram;
import com.miscelanea.movil.red.MovilRed;
import com.miscelanea.base.FiltroRed;
import net.minecraft.commands.CommandSourceStack;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * La moderación desde el panel: las secciones «Moderar» (congelar, silenciar, ver el inventario, ir y traer, el
 * historial; un rango puede darla) y «Móvil» (leer chats, el banco, las fotos, Minegram y quitar el móvil; solo op), los
 * castigos que se guardan y caducan, y el registro de todo lo que hacen los admins.
 *
 * <p><b>Los castigos</b> los hace cumplir el servidor, con un cliente trucado o sin él:
 * <ul>
 *   <li><b>Congelado</b> ({@link #congelado}): no se mueve (si su cliente dice que se ha movido, se le devuelve a su
 *       sitio), no rompe ni pone bloques, no usa objetos ni entidades, no abre contenedores, no suelta ni mueve objetos
 *       y solo puede usar los comandos de {@link #COMANDOS_CONGELADO}. Lo lleva {@code CongelarMixin}.</li>
 *   <li><b>Silenciado</b> ({@link #silenciado}): no escribe en el chat del juego ni con {@link #COMANDOS_SILENCIO}, ni en
 *       los chats del móvil ({@link Chats#puedeEscribir}), ni comenta en Minegram ({@link Minegram#puedeComentar}).</li>
 *   <li><b>Sin móvil</b> ({@link #sinMovil}): la red del móvil no le atiende nada ({@link MovilRed#bloqueado}).</li>
 * </ul>
 *
 * <p><b>Quién puede con quién.</b> Nadie castiga a un op ni se castiga (ni se perdona) a sí mismo, quien no es op no
 * castiga a otro que tenga panel, y nadie toca a quien está {@link #protegido} de él ({@link #puedeCastigar});
 * quien no es op no quita un castigo que puso un op ({@link #puedePerdonar}), ni ve el inventario de un op, ni va a él ni
 * lo trae ({@link #puedeTocar}). Solo se castiga a gente que exista ({@link #conocido}). Un admin congelado no puede
 * hacer nada desde el panel salvo mirar ({@link PanelRed#bloqueado}).
 *
 * <p><b>El registro.</b> Cada acción queda en el registro del servidor ({@code [Moderación] ...}) y en
 * {@link DatosModeracion}, donde nadie puede llenarlo para borrar el rastro de otro: lo repetido se agrupa, cada autor
 * tiene su tope y lo sensible ({@link #SENSIBLES}) y lo de los op va aparte. Las lecturas (chats, fotos privadas, galerías) se apuntan siempre, también las de los op, y
 * nunca se avisa al jugador.
 */
public final class Moderacion {

    private Moderacion() {}

    public static final String MODERAR = "moderar", MOVILES = "moviles";
    public static final Seccion SECCION_MODERAR = Secciones.registrar(new Seccion(MODERAR, 60, false));
    public static final Seccion SECCION_MOVILES = Secciones.registrar(new Seccion(MOVILES, 70, true));

    /** Las duraciones que se pueden elegir para silenciar o quitar el móvil: 5 min, 30 min, 1 h, 1 día y «hasta quitarlo». */
    public static final long[] DURACIONES = {5 * 60_000L, 30 * 60_000L, 60 * 60_000L, 24 * 60 * 60_000L, Long.MAX_VALUE};
    /** Lo más largo que puede ser un motivo (lo que cabe en el historial del banco). */
    public static final int MAX_MOTIVO = 40;
    /** Lo más largo que puede ser lo que se escribe para buscar a alguien. */
    public static final int MAX_BUSCAR = 16;

    /** Los comandos que un congelado sí puede usar (ninguno mueve; {@code ayuda} es para pedir ayuda a los admins). Los demás, no: así tampoco valen los de otros mods. */
    public static final Set<String> COMANDOS_CONGELADO = Set.of("msg", "tell", "w", "me", "teammsg", "tm", "list", "help", "ayuda");
    /** Los comandos que un silenciado no puede usar: los que escriben a otros. */
    public static final Set<String> COMANDOS_SILENCIO = Set.of("msg", "tell", "w", "me", "teammsg", "tm", "say");

    /** Los tipos de línea del registro que son lecturas de algo privado. */
    public static final Set<String> LECTURAS = Set.of("ver_chats", "leer_chat", "ver_foto", "ver_video", "ver_galeria", "ver_banco",
            "ver_llamadas", "oir_nota");
    /** Las lecturas de una lista que va por páginas: mirar otra página de lo mismo es la misma lectura. */
    public static final Set<String> POR_PAGINAS = Set.of("ver_chats", "ver_banco", "ver_galeria", "ver_llamadas");
    /**
     * Lo sensible: castigos puestos y quitados, cosas quitadas o borradas, saldos ajustados y reportes cerrados o
     * reabiertos. Va en su propia cola del registro, junto con todo lo que hace un op, con su propio tope
     * ({@link #SENSIBLES_MAX}): lo de poca monta (mirar un inventario, ir, atender un reporte) nunca lo echa.
     */
    public static final Set<String> SENSIBLES = Set.of("congelar", "descongelar", "silenciar", "quitar_silencio", "fin_silencio",
            "quitar_movil", "devolver_movil", "fin_sin_movil", "quitar_objeto", "ajustar_saldo", "borrar_foto", "borrar_publicacion",
            "borrar_comentario", "reporte_cerrar", "reporte_reabrir");
    /** Lo que se apunta siempre en su propia línea, por seguido que se repita: cada vez es un objeto o un dinero distinto. */
    public static final Set<String> SIN_AGRUPAR = Set.of("quitar_objeto", "ajustar_saldo");
    /**
     * Las llamadas entre jugadores (las apunta {@code nova-movil-3}): las hacen los jugadores, no los admins, así que
     * van en su propia cola y con su propio tope ({@link #LLAMADAS_MAX}): por muchas que haya, nunca echan del registro
     * una acción de moderación ni una lectura. No salen en el historial de nadie: lo que ve un op es el historial de
     * llamadas del jugador (Móvil → Llamadas).
     */
    public static final String LLAMADA = "llamada";

    /**
     * Los tipos de línea que salen de la sección Moderar: lo único del historial de un jugador que ve quien no es op (lo
     * de la sección Móvil, que es solo de op, no: comentarios borrados, saldos ajustados y sus motivos, fotos...).
     */
    public static final Set<String> TIPOS_MODERAR = Set.of("congelar", "descongelar", "silenciar", "quitar_silencio", "fin_silencio",
            "ver_inventario", "ver_ender", "quitar_objeto", "ir", "traer");

    // las opciones de la configuración
    public static final String REGISTRO_MAX = "moderacion.registro_maximo", LECTURAS_MAX = "moderacion.lecturas_maximo",
            AJUSTE_MAX = "moderacion.ajuste_maximo", LLAMADAS_MAX = "moderacion.llamadas_maximo",
            SENSIBLES_MAX = "moderacion.sensibles_maximo", POR_AUTOR_MAX = "moderacion.por_autor_maximo",
            AGRUPAR_SEGUNDOS = "moderacion.agrupar_segundos";

    /** Por dónde sale cada línea del registro del servidor. Solo se cambia en las pruebas. */
    public static Consumer<String> registro = linea -> Miscelanea.LOGGER.info(linea);
    /** La hora de verdad (ms). Solo se cambia en las pruebas. */
    public static LongSupplier ahora = System::currentTimeMillis;
    /** Si alguien que no está conectado es op. Solo se cambia en las pruebas. */
    public static BiPredicate<MinecraftServer, UUID> opDesconectado =
            // la lista de op va por id: no hace falta el nombre (ni que su perfil siga en la caché de perfiles)
            (s, id) -> id != null && s.getPlayerList().isOp(new GameProfile(id, ""));
    /**
     * A quién no puede tocar un admin aunque por lo demás pudiera ({@code quien}, {@code objetivo}): ni castigarle ni
     * borrarle o quitarle nada. Cada sistema añade lo suyo con {@code or} (los reportes: quien tiene un reporte abierto
     * contra ese admin).
     */
    public static BiPredicate<ServerPlayer, UUID> protegido = (quien, objetivo) -> false;

    /** A quién se le ha avisado hace poco de que está silenciado (para no llenarle el chat): hasta cuándo no se repite. */
    private static final Map<UUID, Long> AVISADO = new HashMap<>();

    private static boolean registrado;

    /** Lo llama {@code Panel.registrar} al preparar el mod. Las claves de configuración están en {@code PanelConfig}. */
    public static void registrar() {
        if (registrado) return;
        registrado = true;
        Moderar.registrar();
        Moviles.registrar();

        // los enganches en los demás sistemas: un solo punto en cada uno
        MovilRed.bloquear(Moderacion::rechazarMovil);
        MovilRed.retenido = MovilRed.retenido.or(Moderacion::sinMovil);
        PanelRed.bloquear(Moderacion::congelado);
        // lo propio de Miscelánea (armas, ganchos, la ocarina, los poderes, los aparatos...): un congelado no hace nada
        FiltroRed.bloqueado = FiltroRed.bloqueado.or(Moderacion::congelado);
        Chats.puedeEscribir = Chats.puedeEscribir.and(j -> !silenciadoConAviso(j));
        Minegram.puedeComentar = Minegram.puedeComentar.and(j -> !silenciadoConAviso(j));
        Fotos.verComoAdmin = Fotos.verComoAdmin.or(Moviles::verFotoComoAdmin);
        // el teléfono (aún el viejo): el silenciado y el que tiene el móvil retenido no llaman; el congelado tampoco
        // empieza ninguna (sigue en la suya y coge las que le lleguen)
        com.miscelanea.movil.viejo.MovilServidor.puedeLlamar = com.miscelanea.movil.viejo.MovilServidor.puedeLlamar
                .and(j -> !congeladoConAviso(j) && !silenciadoConAviso(j));
        com.miscelanea.movil.viejo.MovilServidor.puedeContestar = com.miscelanea.movil.viejo.MovilServidor.puedeContestar
                .and(j -> !silenciadoConAviso(j));
    }

    /** Lo que la moderación tiene que oír del juego (bus de Forge). */
    @Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class AlJuego {

        private AlJuego() {}

        @SubscribeEvent
        public static void arrancado(ServerStartedEvent e) {
            DatosModeracion.de(e.getServer());
        }

        @SubscribeEvent
        public static void parado(ServerStoppedEvent e) {
            AVISADO.clear();
            Moviles.vaciar();
        }

        @SubscribeEvent
        public static void entra(PlayerEvent.PlayerLoggedInEvent e) {
            if (!(e.getEntity() instanceof ServerPlayer j)) return;
            enviarCastigoMovil(j);
            if (congelado(j)) j.sendSystemMessage(Component.translatable("moderar.miscelanea.congelado.entrar").withStyle(ChatFormatting.AQUA));
        }

        @SubscribeEvent
        public static void sale(PlayerEvent.PlayerLoggedOutEvent e) {
            AVISADO.remove(e.getEntity().getUUID());
        }

        /** El chat del juego: un silenciado no escribe (se le dice cuánto le queda). */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void chat(ServerChatEvent e) {
            if (silenciadoConAviso(e.getPlayer())) e.setCanceled(true);
        }

        /**
         * Los comandos que escribe un jugador congelado o silenciado pasan por {@link #permitirComando}. Solo lo que
         * escribe él (no la consola ni un bloque de comandos que lo nombre).
         */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void comando(CommandEvent e) {
            CommandSourceStack fuente = e.getParseResults().getContext().getSource();
            if (fuente.getEntity() instanceof ServerPlayer j && fuente.getServer().isSameThread()
                    && !permitirComando(j, e.getParseResults().getReader().getString()))
                e.setCanceled(true);
        }

        /** Un congelado no cambia de dimensión por un portal (ni del Nether, ni del End, ni de otro mod). */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void portal(EntityTravelToDimensionEvent e) {
            if (e.getEntity() instanceof ServerPlayer j && congelado(j) && !moviendoPorAdmin()) e.setCanceled(true);
        }

        /**
         * Un congelado no se sube a nada (atracciones de la feria, tirolinas, coches de choque, monturas...): así nada le
         * lleva de un lado a otro. Bajarse sí (lo baja la propia moderación al congelarle).
         */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void montar(EntityMountEvent e) {
            if (e.isMounting() && e.getEntityMounting() instanceof ServerPlayer j && congelado(j)) e.setCanceled(true);
        }

        @SubscribeEvent
        public static void tic(TickEvent.ServerTickEvent e) {
            if (e.phase != TickEvent.Phase.END || e.getServer() == null) return;
            MinecraftServer s = e.getServer();
            if (s.getTickCount() % 20 != 0) return;
            // a los congelados, el aviso encima de la barra (dura unos segundos: se repite cada segundo)
            for (ServerPlayer j : s.getPlayerList().getPlayers())
                if (congelado(j)) j.displayClientMessage(Component.translatable("moderar.miscelanea.congelado.barra").withStyle(ChatFormatting.AQUA), true);
            if (s.getTickCount() % 1200 == 0) caducar(s);
        }
    }

    // ------------------------------------------------------------------ moverse

    /** Si ahora mismo es la moderación (ir, traer) la que mueve a alguien: entonces a un congelado sí se le mueve. */
    private static int moviendo;

    /**
     * Hace eso dejando mover a un congelado (ir o traer desde el panel). Fuera de aquí, al congelado no le mueve nada
     * del servidor ({@code CongelarMovimientoMixin}): ni la pista de baile, ni el laberinto, ni una perla que ya volaba.
     */
    public static void moverComoAdmin(Runnable que) {
        moviendo++;
        try {
            que.run();
        } finally {
            moviendo--;
        }
    }

    public static boolean moviendoPorAdmin() {
        return moviendo > 0;
    }

    /**
     * Al congelar a alguien que va subido en algo: se le baja y, si se ha quedado en el aire (bajarse de una atracción
     * en lo alto), se le deja en el suelo de debajo, para que al descongelarle no se caiga desde allí.
     */
    static void bajarAlSuelo(ServerPlayer j) {
        if (!j.isPassenger()) return;
        // al bajarse, el juego le pone junto a lo que montaba (el sitio de bajada de cada atracción): eso sí se deja
        moverComoAdmin(j::stopRiding);
        // hay cosas de las que no se baja nadie (la jaula, el cepo): ahí se queda
        if (j.onGround() || j.isPassenger()) return;
        net.minecraft.server.level.ServerLevel nivel = j.serverLevel();
        net.minecraft.core.BlockPos.MutableBlockPos p = j.blockPosition().mutable();
        for (int i = 0; i < 64 && p.getY() > nivel.getMinBuildHeight(); i++) {
            p.move(net.minecraft.core.Direction.DOWN);
            if (!nivel.getBlockState(p).getCollisionShape(nivel, p).isEmpty()) {
                double y = p.getY() + nivel.getBlockState(p).getCollisionShape(nivel, p).max(net.minecraft.core.Direction.Axis.Y);
                moverComoAdmin(() -> com.miscelanea.admin.eventos.carrera.Competicion.sinContar(j, () -> j.teleportTo(j.getX(), y, j.getZ())));
                break;
            }
        }
        j.fallDistance = 0;
    }

    // ------------------------------------------------------------------ los castigos

    private static DatosModeracion.Castigo castigo(MinecraftServer s, UUID id) {
        return s == null ? null : DatosModeracion.de(s).castigo(id);
    }

    /** Si ese jugador está congelado. */
    public static boolean congelado(ServerPlayer j) {
        if (j.server == null || !Secciones.activa(MODERAR)) return false;
        DatosModeracion.Castigo c = castigo(j.server, j.getUUID());
        return c != null && c.congelado;
    }

    /** Si ese jugador está silenciado ahora mismo. */
    public static boolean silenciado(ServerPlayer j) {
        return j.server != null && restanteSilencio(j.server, j.getUUID()) != 0;
    }

    /** Lo que le queda de silencio (ms; 0 si no está silenciado; {@link Long#MAX_VALUE} si es hasta que se quite). */
    public static long restanteSilencio(MinecraftServer s, UUID id) {
        if (!Secciones.activa(MODERAR)) return 0;
        DatosModeracion.Castigo c = castigo(s, id);
        return c == null ? 0 : restante(c.silencioHasta);
    }

    /** Si ese jugador tiene el móvil quitado ahora mismo. */
    public static boolean sinMovil(ServerPlayer j) {
        return j.server != null && restanteSinMovil(j.server, j.getUUID()) != 0;
    }

    /** Lo que le queda sin móvil (como {@link #restanteSilencio}). */
    public static long restanteSinMovil(MinecraftServer s, UUID id) {
        if (!Secciones.activa(MOVILES)) return 0;
        DatosModeracion.Castigo c = castigo(s, id);
        return c == null ? 0 : restante(c.sinMovilHasta);
    }

    private static long restante(long hasta) {
        if (hasta == Long.MAX_VALUE) return Long.MAX_VALUE;
        return Math.max(0, hasta - ahora.getAsLong());
    }

    /** Hasta cuándo dura un castigo puesto ahora con la duración número {@code i}. */
    static long hasta(int i) {
        long d = DURACIONES[i];
        return d == Long.MAX_VALUE ? Long.MAX_VALUE : ahora.getAsLong() + d;
    }

    /** Si ese jugador está congelado; si lo está, se le dice que así no puede empezar una llamada. */
    static boolean congeladoConAviso(ServerPlayer j) {
        if (!congelado(j)) return false;
        j.sendSystemMessage(Component.translatable("moderar.miscelanea.congelado.llamar").withStyle(ChatFormatting.RED));
        return true;
    }

    /** Si ese jugador está silenciado; si lo está, se le dice (como mucho una vez cada 3 segundos). */
    public static boolean silenciadoConAviso(ServerPlayer j) {
        long queda = j.server == null ? 0 : restanteSilencio(j.server, j.getUUID());
        if (queda == 0) return false;
        long t = ahora.getAsLong();
        Long hasta = AVISADO.get(j.getUUID());
        if (hasta == null || t >= hasta) {
            AVISADO.put(j.getUUID(), t + 3000L);
            j.sendSystemMessage(Component.translatable("moderar.miscelanea.silenciado", tiempo(queda)).withStyle(ChatFormatting.RED));
        }
        return true;
    }

    /** Lo que se le dice a {@link MovilRed} cuando ese jugador pide algo: si no tiene el móvil, se le recuerda a su cliente. */
    private static boolean rechazarMovil(ServerPlayer j) {
        if (!sinMovil(j)) return false;
        enviarCastigoMovil(j);
        return true;
    }

    /** Le cuenta a su móvil cuánto le queda sin poder usarlo (0: nada; -1: hasta que se lo devuelvan). */
    public static void enviarCastigoMovil(ServerPlayer j) {
        long queda = restanteSinMovil(j.server, j.getUUID());
        MovilRed.enviar(j, Movil.BASE, "castigo", b -> b.writeLong(queda == Long.MAX_VALUE ? -1L : queda));
    }

    /**
     * Si un comando escrito por ese jugador se puede ejecutar: un congelado solo puede los de {@link #COMANDOS_CONGELADO}
     * y un silenciado ninguno de {@link #COMANDOS_SILENCIO}. Si no, se le dice por qué.
     */
    public static boolean permitirComando(ServerPlayer j, String comando) {
        String nombre = comando.strip();
        if (nombre.startsWith("/")) nombre = nombre.substring(1);
        int espacio = nombre.indexOf(' ');
        if (espacio >= 0) nombre = nombre.substring(0, espacio);
        int dosPuntos = nombre.indexOf(':');
        if (dosPuntos >= 0) nombre = nombre.substring(dosPuntos + 1);
        nombre = nombre.toLowerCase(Locale.ROOT);
        if (congelado(j) && !COMANDOS_CONGELADO.contains(nombre)) {
            j.sendSystemMessage(Component.translatable("moderar.miscelanea.congelado.comando").withStyle(ChatFormatting.RED));
            return false;
        }
        return !(COMANDOS_SILENCIO.contains(nombre) && silenciadoConAviso(j));
    }

    /** Limpia los castigos caducados (ya no son «de op») y apunta cuándo se ha acabado cada uno. */
    public static void caducar(MinecraftServer s) {
        DatosModeracion d = DatosModeracion.de(s);
        long t = ahora.getAsLong();
        for (DatosModeracion.Castigo c : d.castigos()) {
            if (c.silencioHasta != 0 && c.silencioHasta <= t) {
                c.silencioHasta = 0;
                c.silencioPorOp = false;
                apuntar(s, null, "fin_silencio", c.id, "");
            }
            if (c.sinMovilHasta != 0 && c.sinMovilHasta <= t) {
                c.sinMovilHasta = 0;
                c.sinMovilPorOp = false;
                apuntar(s, null, "fin_sin_movil", c.id, "");
                ServerPlayer j = Agenda.conectado(c.id);
                if (j != null) {
                    enviarCastigoMovil(j);
                    // lo que se ha perdido mientras tanto
                    Movil.sincronizar(j);
                }
            }
        }
        d.limpiar(t);
        d.cambiado();
    }

    // ------------------------------------------------------------------ quién puede con quién

    /** Si esa persona es op (conectada o no). */
    public static boolean esOp(MinecraftServer s, UUID id) {
        ServerPlayer j = Agenda.conectado(id);
        if (j != null) return Panel.esOp.test(j);
        return opDesconectado.test(s, id);
    }

    /** Si esa persona es admin: op, o tiene un rango que le da alguna sección del panel. */
    public static boolean esAdmin(MinecraftServer s, UUID id) {
        if (esOp(s, id)) return true;
        Rango r = DatosAdmin.de(s).rangoDe(id);
        return r != null && !r.secciones().isEmpty();
    }

    /**
     * Si {@code quien} puede castigar a esa persona (congelar, silenciar, quitar el móvil): no a sí mismo, ni a un op, ni a
     * alguien que el servidor no conoce. Quien no es op tampoco a nadie con un rango que dé alguna sección del panel (un
     * moderador de rango dejaría sin panel a otro: eso es cosa de un op). Y nadie, tampoco un op, a quien esté
     * {@link #protegido} de él.
     */
    public static boolean puedeCastigar(ServerPlayer quien, UUID objetivo) {
        MinecraftServer s = quien.server;
        if (quien.getUUID().equals(objetivo) || esOp(s, objetivo) || !conocido(s, objetivo)) return false;
        if (!Panel.esOp.test(quien) && esAdmin(s, objetivo)) return false;
        return !protegido.test(quien, objetivo);
    }

    /**
     * Si {@code quien} puede borrar o quitar algo de esa persona (una foto, una publicación, un comentario, un objeto,
     * dinero) o traerla: no si está {@link #protegido} de él.
     */
    public static boolean puedeQuitar(ServerPlayer quien, UUID objetivo) {
        return objetivo == null || !protegido.test(quien, objetivo);
    }

    /**
     * Si {@code quien} puede quitar ese castigo a esa persona ({@link #puedePerdonar}), que además tiene que existir: o
     * el servidor la conoce, o ya tiene castigos apuntados.
     */
    static boolean puedePerdonarYExiste(ServerPlayer quien, UUID objetivo, boolean porOp) {
        return puedePerdonar(quien, objetivo, porOp)
                && (conocido(quien.server, objetivo) || DatosModeracion.de(quien.server).castigo(objetivo) != null);
    }

    /**
     * Si {@code quien} puede quitar un castigo a esa persona: a cualquiera menos a sí mismo, y quien no es op no puede
     * quitar uno que puso un op ({@code porOp}).
     */
    public static boolean puedePerdonar(ServerPlayer quien, UUID objetivo, boolean porOp) {
        return !quien.getUUID().equals(objetivo) && (!porOp || Panel.esOp.test(quien));
    }

    /**
     * Si esa persona existe para el servidor: está conectada, ha entrado alguna vez (la agenda del móvil apunta a todo el
     * que entra) o está en la caché de perfiles. No se castiga ni se ajusta el saldo de un id inventado.
     */
    public static boolean conocido(MinecraftServer s, UUID id) {
        if (id == null) return false;
        if (Agenda.conectado(id) != null || DatosChats.de(s).persona(id) != null) return true;
        return s.getProfileCache() != null && s.getProfileCache().get(id).isPresent();
    }

    /** Si {@code quien} puede ver el inventario de esa persona, ir a ella o traerla: quien no es op, no con un op. */
    public static boolean puedeTocar(ServerPlayer quien, UUID objetivo) {
        return Panel.esOp.test(quien) || !esOp(quien.server, objetivo);
    }

    // ------------------------------------------------------------------ el registro

    /** Cómo se llama esa persona (conectada o no); si no se sabe, el principio de su id. */
    public static String nombre(MinecraftServer s, UUID id) {
        if (id == null) return "";
        ServerPlayer j = Agenda.conectado(id);
        if (j != null) return j.getGameProfile().getName();
        DatosChats.Persona p = DatosChats.de(s).persona(id);
        if (p != null && !p.nombre.isEmpty()) return p.nombre;
        if (s.getProfileCache() != null) {
            String n = s.getProfileCache().get(id).map(GameProfile::getName).orElse(null);
            if (n != null && !n.isEmpty()) return n;
        }
        return id.toString().substring(0, 8);
    }

    /**
     * Apunta una acción de moderación: en el registro del servidor ({@code [Moderación] ...}) y en el archivo.
     *
     * @param autor quien la hace (null: el servidor)
     */
    public static DatosModeracion.Entrada apuntar(MinecraftServer s, ServerPlayer autor, String tipo, UUID objetivo, String detalle) {
        return apuntar(s, autor, tipo, objetivo, detalle, null);
    }

    /**
     * Apunta una acción de moderación: en el registro del servidor ({@code [Moderación] ...}) y en el archivo. Lo mismo
     * repetido por el mismo admin en poco rato ({@link #AGRUPAR_SEGUNDOS}) queda en una sola línea que cuenta las veces
     * (en el registro del servidor salen las tres primeras y luego la 4.ª, la 8.ª, la 16.ª...), y una lectura repetida
     * no se vuelve a apuntar: así nadie llena el registro para echar lo de otro ({@link DatosModeracion#apuntar}).
     *
     * @param autor  quien la hace (null: el servidor)
     * @param oculto quién no puede ver nunca esa línea (el reportado, en lo de un reporte contra él), o null
     * @return la línea en la que ha quedado
     */
    public static DatosModeracion.Entrada apuntar(MinecraftServer s, ServerPlayer autor, String tipo, UUID objetivo, String detalle, UUID oculto) {
        String autorNombre = autor == null ? "Servidor" : autor.getGameProfile().getName(), objetivoNombre = nombre(s, objetivo);
        DatosModeracion.Topes topes = new DatosModeracion.Topes(ConfigServidor.entero(REGISTRO_MAX), ConfigServidor.entero(SENSIBLES_MAX),
                ConfigServidor.entero(LECTURAS_MAX), ConfigServidor.entero(POR_AUTOR_MAX), ConfigServidor.entero(AGRUPAR_SEGUNDOS) * 1000L);
        DatosModeracion.Apunte a = DatosModeracion.de(s).apuntar(ahora.getAsLong(), autor == null ? null : autor.getUUID(), autorNombre,
                autor != null && Panel.esOp.test(autor), tipo, objetivo, objetivoNombre, detalle, oculto, topes);
        int veces = a.veces();
        if (veces > 0 && (veces <= 3 || Integer.bitCount(veces) == 1))
            registro.accept("[Moderación] " + autorNombre + ": " + tipo + (objetivo == null ? "" : " → " + objetivoNombre)
                    + (detalle.isEmpty() ? "" : " (" + detalle + ")") + (veces > 1 ? " ×" + veces : ""));
        return a.entrada();
    }

    /** Si ese admin puede ver esa línea del registro: no, si es de algo que no puede saber (un reporte contra él). */
    public static boolean puedeVerLinea(ServerPlayer j, DatosModeracion.Entrada e) {
        return !j.getUUID().equals(e.oculto());
    }

    /**
     * Apunta una llamada que ha acabado ({@code nova-movil-3}): en el registro del servidor ({@code [Moderación] ...})
     * y en el archivo, en su propia cola ({@link #LLAMADA}). Quién llamó a quién, si era videollamada y cuánto duró;
     * nunca lo que se dijo o se vio.
     *
     * @param ms lo que duró desde que la cogió el primero, o -1 si nadie la cogió
     */
    public static void apuntarLlamada(MinecraftServer s, String quien, List<String> aQuien, boolean video, long ms) {
        String a = String.join(", ", aQuien), detalle = (video ? "videollamada, " : "") + (ms < 0 ? "sin respuesta" : duracion(ms));
        registro.accept("[Moderación] " + quien + ": " + LLAMADA + " → " + a + " (" + detalle + ")");
        DatosModeracion.de(s).apuntarLlamada(ahora.getAsLong(), quien, a, detalle, ConfigServidor.entero(LLAMADAS_MAX));
    }

    /** Lo que ha durado una llamada: «1:05» o «1:02:03». */
    public static String duracion(long ms) {
        long s = Math.max(0, ms / 1000L);
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
    }

    /** Escribe una línea del registro para mandarla al cliente (si es de varias veces seguidas, con su «×N»). */
    static void escribir(FriendlyByteBuf b, DatosModeracion.Entrada e) {
        b.writeLong(e.n());
        b.writeLong(e.cuando());
        b.writeUtf(e.autorNombre());
        b.writeUtf(e.tipo());
        b.writeUtf(e.objetivoNombre());
        b.writeUtf(e.veces() > 1 ? (e.detalle().isEmpty() ? "" : e.detalle() + " ") + "×" + e.veces() : e.detalle());
    }

    /** Un tiempo que queda, para un mensaje: «3 min», «2 h», «1 día» o «hasta que te lo quiten». */
    public static Component tiempo(long ms) {
        if (ms == Long.MAX_VALUE) return Component.translatable("moderar.miscelanea.tiempo.siempre");
        long min = Math.max(1, (ms + 59_999L) / 60_000L);
        if (min < 60) return Component.translatable("moderar.miscelanea.tiempo.min", min);
        long horas = (min + 59) / 60;
        if (horas < 24) return Component.translatable("moderar.miscelanea.tiempo.h", horas);
        return Component.translatable("moderar.miscelanea.tiempo.dias", (horas + 23) / 24);
    }

    /** Manda un aviso corto a la vista de quien ha pedido algo (una clave de idioma). */
    static void aviso(ServerPlayer j, String seccion, String clave) {
        PanelRed.enviar(j, seccion, "aviso", b -> b.writeUtf(clave));
    }
}
