package com.miscelanea.admin;

import com.mojang.authlib.GameProfile;
import com.miscelanea.mixin.PaqueteListaAccessor;
import io.netty.buffer.Unpooled;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * El vanish: un admin que está ahí sin que conste. Se le sigue viendo en el mundo (no es invisibilidad), pero:
 * <ul>
 *   <li>no sale en el tabulador de los demás;</li>
 *   <li>no se ve su nombre encima de la cabeza;</li>
 *   <li>no se anuncia cuando entra ni cuando sale;</li>
 *   <li>no cuenta en la lista de servidores, en {@code /list} ni al completar nombres con el tabulador, y sus muertes
 *       y logros no salen en el chat de los demás.</li>
 * </ul>
 * Quien es op o tiene un rango con la sección Vanish sí los ve, marcados. El estado se guarda en el servidor: quien
 * sale en vanish, vuelve en vanish.
 *
 * <p><b>Cómo se quita del tabulador.</b> El cliente necesita la entrada de un jugador en la lista para pintar su
 * piel, así que la entrada no se retira: se le dice que no la enseñe (el aviso «listado: no» que el juego trae desde
 * la 1.19.3). El juego manda «listado: sí» por su cuenta cada vez que alguien entra: eso se corrige en el propio envío
 * ({@link #paraQuien}), de modo que a quien no puede verle nunca le llega como listado. Cuando alguien entra o sale del
 * vanish estando ya conectado, se avisa a cada cliente de lo que cambia ({@link #actualizar}).
 *
 * <p>Esto tapa, no es un secreto total: el cliente de los demás sigue sabiendo que el jugador está (lo dibuja), y un
 * cliente modificado puede enseñarlo.
 */
public final class Vanish {

    private Vanish() {}

    public static final Seccion SECCION = Secciones.registrar(new Seccion(Panel.VANISH, 30, false));

    /** Por dónde se le dice a un cliente si tiene que enseñar a alguien en el tabulador. */
    public interface Listado {
        void enviar(ServerPlayer aQuien, UUID de, boolean visible);
    }

    /** Solo se cambia en las pruebas, para ver qué se manda. */
    public static Listado salidaListado = (aQuien, de, visible) -> aQuien.connection.send(paqueteListado(de, visible));

    /** A quién se le ha dicho ya que no enseñe a quién: de cada jugador, los que tiene ocultos en su tabulador. */
    private static final Map<UUID, Set<UUID>> OCULTOS = new HashMap<>();

    static void registrar() {
        PanelRed.alRecibir(Panel.VANISH, "poner", (j, b) -> Rangos.exigir(poner(j, b.readBoolean()), "no puede entrar en vanish"));
    }

    // ------------------------------------------------------------------ lo que pueden preguntar otros sistemas

    /** Si ese jugador está en vanish (conectado o no). */
    public static boolean esta(UUID jugador) {
        MinecraftServer s = Panel.servidor();
        return s != null && Secciones.activa(Panel.VANISH) && DatosAdmin.de(s).enVanish(jugador);
    }

    /** Si ese jugador está en vanish. */
    public static boolean esta(ServerPlayer jugador) {
        return jugador.server != null && Secciones.activa(Panel.VANISH) && DatosAdmin.de(jugador.server).enVanish(jugador.getUUID());
    }

    /** Si ese jugador ve a los que están en vanish: es op o su rango le da la sección Vanish. */
    public static boolean puedeVer(ServerPlayer quien) {
        return Panel.puede(quien, Panel.VANISH);
    }

    /** Si {@code quien} tiene que ver a {@code aQuien} en el tabulador y con su nombre encima. */
    public static boolean ve(ServerPlayer quien, ServerPlayer aQuien) {
        return quien.getUUID().equals(aQuien.getUUID()) || !esta(aQuien) || puedeVer(quien);
    }

    /** Si quien manda ese comando ve a los que están en vanish (la consola y los bloques de comandos, sí). */
    public static boolean puedeVer(CommandSourceStack fuente) {
        return fuente.getEntity() instanceof ServerPlayer j ? puedeVer(j) : fuente.hasPermission(2);
    }

    /**
     * La regla del vanish en los chats del móvil: a quien está en vanish nadie le puede abrir un chat nuevo (salvo
     * quien puede verle, es decir, otro admin). Él sí puede abrirlos, y los chats que ya existían siguen funcionando
     * (eso lo lleva el propio chat: esta regla solo se consulta al abrir uno nuevo o al meter a alguien en un grupo).
     */
    public static boolean dejaAbrirChat(ServerPlayer quien, UUID aQuien) {
        return !esta(aQuien) || puedeVer(quien);
    }

    // ------------------------------------------------------------------ entrar y salir del vanish

    /** Pone o quita el vanish a ese jugador. Para ponérselo tiene que poder usar la sección. @return si se ha hecho */
    public static boolean poner(ServerPlayer j, boolean vanish) {
        if (vanish && !Panel.puede(j, Panel.VANISH)) return false;
        DatosAdmin.de(j.server).vanish(j.getUUID(), vanish);
        Panel.refrescar(j.server);
        return true;
    }

    /**
     * Si ese jugador, que está entrando, entra sin anunciarse: se fue en vanish y sigue pudiendo usarlo. Si ya no
     * puede (le quitaron el rango mientras estaba fuera), deja de estar en vanish y entra como cualquiera.
     */
    public static boolean entraCallado(ServerPlayer j) {
        DatosAdmin datos = DatosAdmin.de(j.server);
        if (!datos.enVanish(j.getUUID())) return false;
        if (Panel.puede(j, Panel.VANISH)) return true;
        datos.vanish(j.getUUID(), false);
        return false;
    }

    /** Ese jugador acaba de entrar: el juego le ha enseñado a todos y lo ha enseñado a él a todos. */
    public static void alEntrar(ServerPlayer j) {
        alSalir(j);
    }

    public static void alSalir(ServerPlayer j) {
        OCULTOS.remove(j.getUUID());
        for (Set<UUID> ocultos : OCULTOS.values()) ocultos.remove(j.getUUID());
    }

    static void vaciar() {
        OCULTOS.clear();
        nombresOcultos = Set.of();
        dejarDeCallar();
    }

    /**
     * Repasa quién no debe ver a quién en el tabulador y manda a cada cliente solo lo que haya cambiado. De paso, quien
     * está en vanish y ya no puede usarlo (perdió el rango o dejó de ser op) deja de estarlo.
     */
    public static void actualizar(Collection<ServerPlayer> conectados) {
        if (conectados.isEmpty()) return;
        DatosAdmin datos = DatosAdmin.de(conectados.iterator().next().server);
        List<ServerPlayer> enVanish = new ArrayList<>();
        for (ServerPlayer j : conectados) {
            if (!datos.enVanish(j.getUUID())) continue;
            if (!Panel.puede(j, Panel.VANISH)) datos.vanish(j.getUUID(), false);
            else enVanish.add(j);
        }
        Set<String> nombres = new HashSet<>();
        for (ServerPlayer v : enVanish) nombres.add(v.getGameProfile().getName());
        nombresOcultos = Set.copyOf(nombres);
        for (ServerPlayer quien : conectados) {
            Set<UUID> antes = OCULTOS.getOrDefault(quien.getUUID(), Set.of());
            Set<UUID> ahora = new HashSet<>();
            if (!enVanish.isEmpty() && !puedeVer(quien))
                for (ServerPlayer v : enVanish)
                    if (v != quien) ahora.add(v.getUUID());
            for (ServerPlayer otro : conectados) {
                UUID id = otro.getUUID();
                if (ahora.contains(id) == antes.contains(id)) continue;
                salidaListado.enviar(quien, id, !ahora.contains(id));
            }
            OCULTOS.put(quien.getUUID(), ahora);
        }
    }

    /**
     * Lo que le llega de verdad a {@code receptor} cuando el juego le manda entradas de la lista de jugadores. Por aquí
     * pasa todo lo que sale hacia un cliente sobre esa lista (también lo que el juego manda por su cuenta cuando
     * alguien entra), así que es donde de verdad se tapa a quien está en vanish: para quien no puede verle, su entrada
     * va con «listado: no» y con el nombre sin la marca «(vanish)», <b>en el mismo paquete</b>. Así no hay un momento
     * en el que se le vea en el tabulador.
     *
     * @return el mismo paquete si no hay nada que tapar, o una copia arreglada para ese jugador
     */
    public static ClientboundPlayerInfoUpdatePacket paraQuien(ServerPlayer receptor, ClientboundPlayerInfoUpdatePacket paquete) {
        EnumSet<ClientboundPlayerInfoUpdatePacket.Action> acciones = paquete.actions();
        boolean listado = acciones.contains(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED),
                nombre = acciones.contains(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME);
        MinecraftServer s = receptor.server;
        if ((!listado && !nombre) || s == null || !Secciones.activa(Panel.VANISH)) return paquete;
        DatosAdmin datos = DatosAdmin.de(s);
        List<ClientboundPlayerInfoUpdatePacket.Entry> entradas = paquete.entries(), nuevas = null;
        for (int i = 0; i < entradas.size(); i++) {
            ClientboundPlayerInfoUpdatePacket.Entry e = entradas.get(i);
            UUID id = e.profileId();
            if (!datos.enVanish(id) || id.equals(receptor.getUUID())) continue;
            // hay alguien en vanish en el paquete: si este jugador puede verlos, le llega tal cual
            if (nuevas == null) {
                if (puedeVer(receptor)) return paquete;
                nuevas = new ArrayList<>(entradas);
            }
            ServerPlayer quien = s.getPlayerList().getPlayer(id);
            nuevas.set(i, new ClientboundPlayerInfoUpdatePacket.Entry(id, e.profile(), listado ? false : e.listed(), e.latency(), e.gameMode(),
                    nombre ? (quien == null ? null : Etiquetas.nombreTab(quien, false)) : e.displayName(), e.chatSession()));
        }
        if (nuevas == null) return paquete;
        ClientboundPlayerInfoUpdatePacket copia = new ClientboundPlayerInfoUpdatePacket(EnumSet.copyOf(acciones), List.<ServerPlayer>of());
        ((PaqueteListaAccessor) copia).setMiscelaneaEntradas(List.copyOf(nuevas));
        return copia;
    }

    /** El paquete que le dice a un cliente si enseña a ese jugador en el tabulador, sin tocar nada más de su entrada. */
    public static ClientboundPlayerInfoUpdatePacket paqueteListado(UUID de, boolean visible) {
        // el juego no deja construirlo con «listado: no»: se escribe tal como va por la red y se lee
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        b.writeEnumSet(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED), ClientboundPlayerInfoUpdatePacket.Action.class);
        b.writeCollection(List.of(de), (bb, id) -> {
            bb.writeUUID(id);
            bb.writeBoolean(visible);
        });
        return new ClientboundPlayerInfoUpdatePacket(b);
    }

    // ------------------------------------------------------------------ lo que el juego iba a contar a todos

    /**
     * Un mensaje del juego sobre alguien que está en vanish (ha entrado, ha salido): solo les llega, en gris, a quienes
     * pueden verlo.
     */
    public static void avisarAQuienVe(ServerPlayer de, Component mensaje) {
        Component gris = Component.empty().append(mensaje).append(Etiquetas.marcaVanish()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        for (ServerPlayer j : de.server.getPlayerList().getPlayers())
            if (j != de && puedeVer(j)) j.sendSystemMessage(gris);
    }

    /** Un mensaje del juego sobre algo que le ha pasado a alguien en vanish (ha muerto, un logro): a él y a quien lo ve. */
    public static void soloAQuienVe(ServerPlayer de, Component mensaje) {
        for (ServerPlayer j : de.server.getPlayerList().getPlayers())
            if (j == de || puedeVer(j)) j.sendSystemMessage(mensaje);
    }

    /**
     * Quién está detrás del próximo mensaje que el juego va a mandar a todos (entrar, salir, morir, un logro) y si es de
     * entrar o salir. Lo ponen los mixins justo antes de que el juego lo mande, y lo recoge {@link #alContarATodos} (o
     * {@link #alContarAEquipo}) al principio del propio envío. Solo en el hilo del servidor.
     */
    private static ServerPlayer callado;
    private static boolean entradaOSalida;
    /** El próximo mensaje para todos nombra a esos jugadores en vanish (una muerte a manos de un admin): a quien no los ve, sin el nombre. */
    private static Set<UUID> nombrados;

    /** El próximo mensaje para todos es sobre ese jugador, que está en vanish: no tiene que llegarle a todos. */
    public static void callarSiguiente(ServerPlayer de, boolean deEntrarOSalir) {
        callado = de;
        entradaOSalida = deEntrarOSalir;
        nombrados = null;
    }

    /** Ya ha pasado el momento: si el mensaje no ha llegado a salir, no se tapa otro por error. */
    public static void dejarDeCallar() {
        callado = null;
        nombrados = null;
    }

    /** Si hay un mensaje para todos pendiente de tapar (para las pruebas y los mixins). */
    public static boolean callando() {
        return callado != null || nombrados != null;
    }

    /**
     * El juego va a anunciar la muerte de {@code muerto} con ese mensaje (lo llama el mixin de {@code ServerPlayer.die}
     * justo antes de cada forma de anunciarla). Si él está en vanish, solo lo verán él y quien puede verle; si el
     * mensaje nombra a alguien en vanish (le ha matado un admin), a quien no puede verle le llega con «alguien».
     *
     * @return el mismo mensaje (lo que cambia es a quién le llega)
     */
    public static Component alMorir(ServerPlayer muerto, Component mensaje) {
        if (esta(muerto)) callarSiguiente(muerto, false);
        else {
            Set<UUID> ocultos = ocultosEn(mensaje, muerto);
            if (!ocultos.isEmpty()) {
                callado = null;
                nombrados = ocultos;
            }
        }
        return mensaje;
    }

    /** El mensaje de su muerte que ve el propio muerto (en la pantalla de muerte): sin el nombre de quien no puede ver. */
    public static Component paraElMuerto(ServerPlayer muerto, Component mensaje) {
        if (puedeVer(muerto)) return mensaje;
        Set<UUID> ocultos = ocultosEn(mensaje, muerto);
        return ocultos.isEmpty() ? mensaje : sinNombres(mensaje, ocultos);
    }

    /**
     * El juego va a mandar ese mensaje a todos. Si es sobre alguien en vanish ({@link #callarSiguiente}), solo les llega
     * a quienes pueden verle (y, si no es de entrar o salir, a él); si nombra a alguien en vanish ({@link #alMorir}), a
     * quien no puede verle le llega sin el nombre.
     *
     * @return si se ha tapado: entonces el juego no lo manda a todos
     */
    public static boolean alContarATodos(Component mensaje) {
        ServerPlayer de = callado;
        Set<UUID> ocultos = nombrados;
        if (de == null && ocultos == null) return false;
        MinecraftServer s = de != null ? de.server : Panel.servidor();
        if (s == null) {
            dejarDeCallar();
            return false;
        }
        if (de != null && entradaOSalida) {
            dejarDeCallar();
            avisarAQuienVe(de, mensaje);
            return true;
        }
        return repartir(s, s.getPlayerList().getPlayers(), mensaje);
    }

    /**
     * Lo mismo que {@link #alContarATodos} cuando el juego anuncia una muerte solo a un equipo
     * ({@code broadcastSystemToTeam}) o a todos menos a un equipo ({@code broadcastSystemToAllExceptTeam}): se respeta a
     * quién iba y, además, lo del vanish.
     *
     * @param soloSuEquipo true: a los de su equipo (menos él); false: a todos los que no son de su equipo
     * @return si se ha tapado: entonces el juego no lo manda
     */
    public static boolean alContarAEquipo(net.minecraft.world.entity.player.Player de, Component mensaje, boolean soloSuEquipo) {
        if (!callando() || de.getServer() == null) return false;
        MinecraftServer s = de.getServer();
        net.minecraft.world.scores.Team equipo = de.getTeam();
        List<ServerPlayer> a = new ArrayList<>();
        if (soloSuEquipo) {
            if (equipo != null)
                for (String nombre : equipo.getPlayers()) {
                    ServerPlayer j = s.getPlayerList().getPlayerByName(nombre);
                    if (j != null && j != de) a.add(j);
                }
        } else
            for (ServerPlayer j : s.getPlayerList().getPlayers())
                if (equipo == null || j.getTeam() != equipo) a.add(j);
        return repartir(s, a, mensaje);
    }

    /** Reparte el mensaje pendiente de tapar entre esos jugadores, según el vanish. @return true (ya está mandado) */
    private static boolean repartir(MinecraftServer s, List<ServerPlayer> a, Component mensaje) {
        ServerPlayer de = callado;
        Set<UUID> ocultos = nombrados;
        dejarDeCallar();
        Component tapado = ocultos == null ? null : sinNombres(mensaje, ocultos);
        // en el registro del servidor queda como siempre
        s.sendSystemMessage(mensaje);
        for (ServerPlayer j : List.copyOf(a)) {
            if (de != null) {
                if (j == de || puedeVer(j)) j.sendSystemMessage(mensaje);
            } else j.sendSystemMessage(puedeVer(j) || ocultos.contains(j.getUUID()) ? mensaje : tapado);
        }
        return true;
    }

    /** Los jugadores en vanish (menos {@code salvo}) que nombra ese mensaje: por su nombre con la ficha del jugador al pasar el ratón. */
    static Set<UUID> ocultosEn(Component mensaje, ServerPlayer salvo) {
        Set<UUID> l = new HashSet<>();
        recorrer(mensaje, c -> {
            HoverEvent h = c.getStyle().getHoverEvent();
            HoverEvent.EntityTooltipInfo e = h == null ? null : h.getValue(HoverEvent.Action.SHOW_ENTITY);
            if (e != null && e.type == net.minecraft.world.entity.EntityType.PLAYER && (salvo == null || !e.id.equals(salvo.getUUID())) && esta(e.id))
                l.add(e.id);
        }, 0);
        return l;
    }

    private static void recorrer(Component c, java.util.function.Consumer<Component> cada, int fondo) {
        if (fondo > 16) return;
        cada.accept(c);
        if (c.getContents() instanceof TranslatableContents t)
            for (Object o : t.getArgs())
                if (o instanceof Component dentro) recorrer(dentro, cada, fondo + 1);
        for (Component hijo : c.getSiblings()) recorrer(hijo, cada, fondo + 1);
    }

    /** El mismo mensaje con «alguien» en lugar de los nombres de esos jugadores. */
    public static Component sinNombres(Component c, Set<UUID> ocultos) {
        return sinNombres(c, ocultos, 0);
    }

    private static Component sinNombres(Component c, Set<UUID> ocultos, int fondo) {
        HoverEvent h = c.getStyle().getHoverEvent();
        HoverEvent.EntityTooltipInfo e = h == null ? null : h.getValue(HoverEvent.Action.SHOW_ENTITY);
        if (e != null && ocultos.contains(e.id)) return Component.translatable("vanish.miscelanea.alguien");
        if (fondo > 16) return c;
        MutableComponent n;
        if (c.getContents() instanceof TranslatableContents t) {
            Object[] args = t.getArgs().clone();
            for (int i = 0; i < args.length; i++)
                if (args[i] instanceof Component dentro) args[i] = sinNombres(dentro, ocultos, fondo + 1);
            n = Component.translatable(t.getKey(), args);
        } else n = MutableComponent.create(c.getContents());
        n.setStyle(c.getStyle());
        for (Component hijo : c.getSiblings()) n.append(sinNombres(hijo, ocultos, fondo + 1));
        return n;
    }

    /** Si a {@code quien} le puede llegar un mensaje que nombra a esos jugadores: los ve a todos (o es uno de ellos). */
    public static boolean puedeOir(ServerPlayer quien, ServerPlayer... nombrados) {
        for (ServerPlayer n : nombrados)
            if (n != null && n != quien && !quien.getUUID().equals(n.getUUID()) && esta(n) && !puedeVer(quien)) return false;
        return true;
    }

    /** Un anuncio para todos que nombra a esos jugadores: solo a quien puede oírlo ({@link #puedeOir}); en el registro, siempre. */
    public static void aTodosLosQueOyen(MinecraftServer s, Component mensaje, ServerPlayer... nombrados) {
        s.sendSystemMessage(mensaje);
        for (ServerPlayer j : List.copyOf(s.getPlayerList().getPlayers()))
            if (puedeOir(j, nombrados)) j.sendSystemMessage(mensaje);
    }

    // ------------------------------------------------------------------ la consulta del servidor (Query / GS4)

    /** Los nombres de los conectados en vanish, para la consulta (que va en otro hilo): se rehace cada segundo. */
    private static volatile Set<String> nombresOcultos = Set.of();

    /** Los nombres de jugadores que da la consulta del servidor, sin los que están en vanish. */
    public static String[] paraLaConsulta(String[] nombres) {
        Set<String> ocultos = nombresOcultos;
        if (ocultos.isEmpty() || nombres == null) return nombres;
        List<String> l = new ArrayList<>();
        for (String n : nombres)
            if (!ocultos.contains(n)) l.add(n);
        return l.toArray(new String[0]);
    }

    /** La cuenta de conectados que da la consulta del servidor (un número en texto), sin los que están en vanish. */
    public static String cuentaParaLaConsulta(String numero) {
        Set<String> ocultos = nombresOcultos;
        if (ocultos.isEmpty()) return numero;
        try {
            return Integer.toString(Math.max(0, Integer.parseInt(numero.strip()) - ocultos.size()));
        } catch (NumberFormatException e) {
            return numero;
        }
    }

    /** Los jugadores de la lista de servidores, sin los que están en vanish (ni en la cuenta ni en los nombres). */
    public static ServerStatus.Players paraLaListaDeServidores(MinecraftServer s, ServerStatus.Players jugadores) {
        int ocultos = 0;
        for (ServerPlayer j : s.getPlayerList().getPlayers())
            if (esta(j)) ocultos++;
        if (ocultos == 0) return jugadores;
        List<GameProfile> muestra = new ArrayList<>();
        for (GameProfile p : jugadores.sample())
            if (p.getId() == null || !esta(p.getId())) muestra.add(p);
        return new ServerStatus.Players(jugadores.max(), Math.max(0, jugadores.online() - ocultos), muestra);
    }

    /** Esos jugadores, sin los que están en vanish, si quien pregunta no puede verlos. */
    public static List<ServerPlayer> sinVanish(CommandSourceStack fuente, List<ServerPlayer> jugadores) {
        if (puedeVer(fuente)) return jugadores;
        List<ServerPlayer> l = new ArrayList<>();
        for (ServerPlayer j : jugadores)
            if (!esta(j) || j == fuente.getEntity()) l.add(j);
        return l;
    }

    /** Esos nombres de jugadores, sin los de los que están en vanish, si quien pregunta no puede verlos. */
    public static Collection<String> nombresSinVanish(CommandSourceStack fuente, Collection<String> nombres) {
        if (puedeVer(fuente)) return nombres;
        Set<String> ocultos = new HashSet<>();
        for (ServerPlayer j : fuente.getServer().getPlayerList().getPlayers())
            if (esta(j) && j != fuente.getEntity()) ocultos.add(j.getGameProfile().getName());
        if (ocultos.isEmpty()) return nombres;
        List<String> l = new ArrayList<>(nombres);
        l.removeAll(ocultos);
        return l;
    }
}
