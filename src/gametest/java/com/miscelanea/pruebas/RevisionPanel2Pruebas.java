package com.miscelanea.pruebas;

import com.mojang.authlib.GameProfile;
import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.admin.DatosAdmin;
import com.miscelanea.admin.Panel;
import com.miscelanea.admin.PanelRed;
import com.miscelanea.admin.Rango;
import com.miscelanea.admin.moderar.DatosModeracion;
import com.miscelanea.admin.moderar.Moderacion;
import com.miscelanea.admin.moderar.Moderar;
import com.miscelanea.admin.moderar.Moviles;
import com.miscelanea.admin.reportes.DatosReportes;
import com.miscelanea.admin.reportes.Reporte;
import com.miscelanea.admin.reportes.Reportes;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.fotos.DatosFotos;
import com.miscelanea.movil.fotos.Fotos;
import com.miscelanea.movil.red.MovilRed;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlaceRecipePacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpList;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * Lo que encontró la revisión del panel 2 (moderación, sección Móvil y reportes): el registro de moderación no se puede
 * inundar para borrar el rastro de otros, el reportado no se venga de quien le ha reportado ni ve nada de ese reporte,
 * un moderador de rango no castiga a otro, quién es op aunque no esté su perfil en la caché, lo que no puede hacer un
 * congelado en creativo y los flecos (nombres largos, rechazos en el registro, el reporte propio, castigos caducados,
 * reabrir con el tope lleno).
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class RevisionPanel2Pruebas {

    private static final String M = Moderacion.MODERAR, V = Moderacion.MOVILES;

    private static void comprobar(boolean condicion, String mensaje) {
        if (condicion) return;
        Miscelanea.LOGGER.error("Prueba de la revisión del panel 2: {}", mensaje);
        throw new GameTestAssertException(mensaje);
    }

    private static FriendlyByteBuf buf(Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        escribir.accept(b);
        return b;
    }

    private static UUID id(String nombre) {
        return UUID.nameUUIDFromBytes(("revision2_" + nombre).getBytes());
    }

    private static void colocar(GameTestHelper h, ServerPlayer j) {
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 2, 1)));
        j.setPos(c.x, c.y, c.z);
        j.getInventory().clearContent();
        j.getEnderChestInventory().clearContent();
        j.setGameMode(GameType.SURVIVAL);
        Agenda.revisar(j);
    }

    /** Un jugador de mentira distinto para cada prueba, con móvil y «conectado». */
    private static ServerPlayer jugador(GameTestHelper h, String nombre) {
        ServerPlayer j = FakePlayerFactory.get(h.getLevel(), new GameProfile(id(nombre), nombre));
        colocar(h, j);
        j.getInventory().setItem(0, new ItemStack(com.miscelanea.movil.MovilRegistro.MOVIL.get()));
        return j;
    }

    /** Un jugador de verdad con una conexión que no manda nada: el de mentira de Forge no atiende los paquetes. */
    private static ServerPlayer real(GameTestHelper h, String nombre) {
        ServerPlayer j = new PocionesComun.Mortal(h.getLevel(), new GameProfile(id(nombre), nombre));
        colocar(h, j);
        return j;
    }

    private record Envio(ServerPlayer aQuien, String donde, String tipo, FriendlyByteBuf datos) {
        /** Lo que llevaba, para leerlo desde el principio las veces que haga falta. */
        FriendlyByteBuf leer() {
            return new FriendlyByteBuf(datos.copy());
        }
    }

    /** Una línea del registro de moderación tal como le llega a un admin. */
    private record Linea(String tipo, String detalle) {}

    private static final class Mundillo {
        final List<Envio> panel = new ArrayList<>();
        final List<Envio> movil = new ArrayList<>();
        final List<String> lineas = new ArrayList<>();
        long reloj = 3_000_000_000L;

        Envio ultimo(List<Envio> l, ServerPlayer aQuien, String donde, String tipo) {
            for (int i = l.size() - 1; i >= 0; i--) {
                Envio e = l.get(i);
                if (e.aQuien() == aQuien && e.donde().equals(donde) && e.tipo().equals(tipo)) return e;
            }
            return null;
        }

        String aviso(ServerPlayer aQuien, String seccion) {
            Envio e = ultimo(panel, aQuien, seccion, "aviso");
            return e == null ? null : e.leer().readUtf();
        }

        /** El error con que ha contestado el servidor al último «crear» de ese jugador ("" si fue bien). */
        String resultado(ServerPlayer j) {
            Envio e = ultimo(movil, j, Reportes.APP.id(), "resultado");
            return e == null ? null : e.leer().readUtf();
        }

        /** Las líneas de la última página del historial de alguien que le ha llegado a ese admin. */
        List<Linea> historial(ServerPlayer j) {
            Envio e = ultimo(panel, j, M, "historial");
            comprobar(e != null, "no llega el historial");
            FriendlyByteBuf b = e.leer();
            b.readUUID();
            b.readBoolean();
            b.readBoolean();
            return lineas(b);
        }

        /** Las líneas de la última página del registro de lecturas que le ha llegado a ese admin. */
        List<Linea> lecturas(ServerPlayer j) {
            Envio e = ultimo(panel, j, V, "lecturas");
            comprobar(e != null, "no llegan las lecturas");
            FriendlyByteBuf b = e.leer();
            b.readBoolean();
            b.readBoolean();
            return lineas(b);
        }

        private static List<Linea> lineas(FriendlyByteBuf b) {
            List<Linea> l = new ArrayList<>();
            int n = b.readVarInt();
            for (int i = 0; i < n; i++) {
                b.readLong();
                b.readLong();
                b.readUtf();
                String tipo = b.readUtf();
                b.readUtf();
                l.add(new Linea(tipo, b.readUtf()));
            }
            return l;
        }

        int lineasCon(String trozo) {
            int n = 0;
            for (String l : lineas)
                if (l.contains(trozo)) n++;
            return n;
        }
    }

    /** Hace la prueba con esos op y lo deja todo como estaba (salidas, hora, rangos, reportes y castigos de la prueba). */
    private static void montar(GameTestHelper h, Set<ServerPlayer> ops, List<ServerPlayer> todos, Consumer<Mundillo> prueba) {
        MinecraftServer s = h.getLevel().getServer();
        Predicate<ServerPlayer> esOp = Panel.esOp;
        BiConsumer<ServerPlayer, com.miscelanea.base.CanalPacket.AlCliente> salidaPanel = PanelRed.salida(), salidaMovil = MovilRed.CANAL.salida;
        BiConsumer<ServerPlayer, Component> avisoSalida = Reportes.avisoSalida, mensajeSalida = Reportes.mensajeSalida;
        Function<MinecraftServer, Collection<ServerPlayer>> conectados = Reportes.conectados;
        Consumer<String> registro = Moderacion.registro, registroReportes = Reportes.registro;
        LongSupplier ahora = Moderacion.ahora;
        BiPredicate<MinecraftServer, UUID> opFuera = Moderacion.opDesconectado;
        DatosAdmin datos = DatosAdmin.de(s);
        Set<String> habia = new HashSet<>();
        datos.rangos().forEach(r -> habia.add(r.id()));
        Mundillo m = new Mundillo();
        Panel.esOp = ops::contains;
        Moderacion.opDesconectado = (srv, id) -> false;
        PanelRed.salida((j, x) -> { FriendlyByteBuf b = PanelDePrueba.comoBuf(x); m.panel.add(new Envio(j, b.readUtf(), b.readUtf(), b)); });
        MovilRed.CANAL.salida = (j, x) -> { FriendlyByteBuf b = PanelDePrueba.comoBuf(x); m.movil.add(new Envio(j, b.readUtf(), b.readUtf(), b)); };
        Reportes.avisoSalida = (j, c) -> { };
        Reportes.mensajeSalida = (j, c) -> { };
        Reportes.conectados = srv -> todos;
        Moderacion.registro = m.lineas::add;
        Reportes.registro = m.lineas::add;
        Moderacion.ahora = () -> m.reloj;
        Reportes.reiniciarAvisos();
        com.miscelanea.base.Canal.nuevoSegundo();
        try {
            prueba.accept(m);
        } finally {
            Panel.esOp = esOp;
            PanelRed.salida(salidaPanel);
            MovilRed.CANAL.salida = salidaMovil;
            Reportes.avisoSalida = avisoSalida;
            Reportes.mensajeSalida = mensajeSalida;
            Reportes.conectados = conectados;
            Moderacion.registro = registro;
            Reportes.registro = registroReportes;
            Reportes.reiniciarAvisos();
            Moderacion.ahora = ahora;
            Moderacion.opDesconectado = opFuera;
            DatosReportes dr = DatosReportes.de(s);
            DatosModeracion dm = DatosModeracion.de(s);
            for (ServerPlayer j : todos) {
                dr.borrarDe(j.getUUID());
                DatosModeracion.Castigo c = dm.castigo(j.getUUID());
                if (c != null) {
                    c.congelado = false;
                    c.silencioHasta = 0;
                    c.sinMovilHasta = 0;
                }
                datos.asignar(j.getUUID(), "");
                j.getInventory().clearContent();
            }
            for (Rango r : new ArrayList<>(datos.rangos()))
                if (!habia.contains(r.id())) datos.borrar(r.id());
        }
    }

    /** Cambia unas opciones de la configuración mientras dura algo, y las deja como estaban. */
    private static void conOpciones(String[] claves, String[] valores, Runnable que) {
        String[] antes = new String[claves.length];
        for (int i = 0; i < claves.length; i++) antes[i] = String.valueOf(ConfigServidor.entero(claves[i]));
        try {
            for (int i = 0; i < claves.length; i++)
                comprobar(ConfigDePrueba.fijar(claves[i], valores[i]) != null, "la opción " + claves[i] + " no admite " + valores[i]);
            que.run();
        } finally {
            for (int i = 0; i < claves.length; i++) ConfigDePrueba.fijar(claves[i], antes[i]);
        }
    }

    private static Rango rango(GameTestHelper h, String nombre, String... secciones) {
        DatosAdmin d = DatosAdmin.de(h.getLevel().getServer());
        Rango r = d.crear(nombre);
        comprobar(r != null && d.editar(r.id(), nombre, "", 12, List.of(secciones)), "no se puede preparar el rango " + nombre);
        return d.rango(r.id());
    }

    /** Lo que haría el panel al pulsar algo de las secciones Moderar o Móvil. */
    private static boolean pedir(ServerPlayer j, String seccion, String accion, Consumer<FriendlyByteBuf> escribir) {
        com.miscelanea.base.Canal.nuevoSegundo();
        return PanelRed.despachar(j, seccion, accion, buf(escribir));
    }

    /** Lo que haría el panel al pulsar algo de la sección Reportes. */
    private static boolean panel(ServerPlayer j, String accion, Consumer<FriendlyByteBuf> escribir) {
        return pedir(j, Reportes.REPORTES, accion, escribir);
    }

    /** Lo que haría la app Ayuda al pulsar «Enviar». */
    private static void crear(ServerPlayer j, int tipo, String quien, String texto, String foto) {
        com.miscelanea.base.Canal.nuevoSegundo();
        MovilRed.despachar(j, Reportes.APP.id(), "crear", buf(b -> {
            b.writeVarInt(tipo);
            b.writeUtf(quien);
            b.writeUtf(texto);
            b.writeUtf(foto);
        }));
    }

    /** El último reporte de ese autor. */
    private static Reporte ultimoDe(GameTestHelper h, ServerPlayer autor) {
        List<Reporte> l = DatosReportes.de(h.getLevel().getServer()).pagina(r -> r.autor.equals(autor.getUUID()), Long.MAX_VALUE, 1);
        comprobar(!l.isEmpty(), "no se ha creado el reporte de " + autor.getGameProfile().getName());
        return l.get(0);
    }

    /** Las líneas del registro de moderación que ha dejado ese autor con ese tipo. */
    private static List<DatosModeracion.Entrada> apuntadas(GameTestHelper h, ServerPlayer autor, String tipo) {
        return DatosModeracion.de(h.getLevel().getServer()).pagina(e -> autor.getUUID().equals(e.autor()) && e.tipo().equals(tipo), Long.MAX_VALUE, 1000);
    }

    /** Si la línea con ese número sigue en el registro de moderación. */
    private static boolean sigue(GameTestHelper h, long n) {
        return !DatosModeracion.de(h.getLevel().getServer()).pagina(e -> e.n() == n, Long.MAX_VALUE, 1).isEmpty();
    }

    // ------------------------------------------------------------------ 1. el registro no se inunda

    /**
     * Un moderador de rango repite cientos de veces lo mismo (mirar un inventario, ir, congelar y descongelar, atender):
     * lo repetido en poco rato cuenta una vez, y lo que hicieron los op sigue en el registro.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void repetirNoBorraElRastroDeLosOp(GameTestHelper h) {
        ServerPlayer op = jugador(h, "r2_op_rep"), mod = jugador(h, "r2_mod_rep"), ana = jugador(h, "r2_ana_rep"), beto = jugador(h, "r2_beto_rep");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(op), List.of(op, mod, ana, beto), m -> conOpciones(new String[]{Moderacion.REGISTRO_MAX}, new String[]{"100"}, () -> {
            Rango r = rango(h, "R2Repite", M, Reportes.REPORTES);
            DatosAdmin.de(s).asignar(mod.getUUID(), r.id());
            // lo que hace el op: un castigo y algo de poca monta
            comprobar(Moderar.silenciar(op, ana.getUUID(), 2), "el op no silencia");
            comprobar(Moderar.ir(op, ana.getUUID(), false), "el op no va");
            long silencio = apuntadas(h, op, "silenciar").get(0).n(), ida = apuntadas(h, op, "ir").get(0).n();
            crear(beto, Reporte.BUG, "", "no va el cajero", "");
            long n = ultimoDe(h, beto).n;

            for (int i = 0; i < 150; i++) {
                boolean poner = i % 2 == 0;
                pedir(mod, M, "ver", b -> { b.writeUUID(ana.getUUID()); b.writeBoolean(false); });
                pedir(mod, M, "ir", b -> b.writeUUID(ana.getUUID()));
                pedir(mod, M, "congelar", b -> { b.writeUUID(beto.getUUID()); b.writeBoolean(poner); });
                panel(mod, "atender", b -> { b.writeVarLong(n); b.writeBoolean(false); });
            }
            comprobar(sigue(h, silencio), "repitiendo lo mismo, un moderador de rango echa del registro el silencio que puso un op");
            comprobar(sigue(h, ida), "repitiendo lo mismo, un moderador de rango echa del registro lo que hizo un op");
            for (String tipo : new String[]{"ver_inventario", "ir", "congelar", "descongelar", "reporte_atender"})
                comprobar(apuntadas(h, mod, tipo).size() == 1, "lo mismo repetido en poco rato se apunta cada vez: " + apuntadas(h, mod, tipo).size() + " de " + tipo);
        }));
        h.succeed();
    }

    /**
     * Aunque no repita (un reporte distinto cada vez), lo de poca monta de un moderador de rango no echa del registro ni
     * los castigos ni nada de lo que hizo un op: eso va en su propia cola.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void loTrivialNoEchaLoSensible(GameTestHelper h) {
        ServerPlayer op = jugador(h, "r2_op_cola"), mod = jugador(h, "r2_mod_cola"), ana = jugador(h, "r2_ana_cola");
        List<ServerPlayer> pesados = new ArrayList<>();
        for (int i = 0; i < 3; i++) pesados.add(jugador(h, "r2_cola" + i));
        List<ServerPlayer> todos = new ArrayList<>(pesados);
        todos.addAll(List.of(op, mod, ana));
        MinecraftServer s = h.getLevel().getServer();
        String[] claves = {Moderacion.REGISTRO_MAX, Reportes.ABIERTOS_MAX, Reportes.POR_DIA, Reportes.SEGUNDOS_ENTRE};
        montar(h, Set.of(op), todos, m -> conOpciones(claves, new String[]{"100", "50", "1000", "0"}, () -> {
            Rango r = rango(h, "R2Cola", M, Reportes.REPORTES);
            DatosAdmin.de(s).asignar(mod.getUUID(), r.id());
            comprobar(Moderar.silenciar(op, ana.getUUID(), 2), "el op no silencia");
            comprobar(Moderar.ir(op, ana.getUUID(), false), "el op no va");
            long silencio = apuntadas(h, op, "silenciar").get(0).n(), ida = apuntadas(h, op, "ir").get(0).n();
            for (ServerPlayer p : pesados)
                for (int i = 0; i < 40; i++) {
                    m.reloj += 1_000L;
                    crear(p, Reporte.BUG, "", "fallo número " + i, "");
                    comprobar("".equals(m.resultado(p)), "no entra el reporte " + i + ": " + m.resultado(p));
                    long n = ultimoDe(h, p).n;
                    comprobar(panel(mod, "atender", b -> { b.writeVarLong(n); b.writeBoolean(false); }), "el moderador no atiende el reporte " + n);
                }
            comprobar(apuntadas(h, mod, "reporte_atender").size() >= 100, "atender reportes distintos no queda apuntado cada vez");
            comprobar(sigue(h, silencio), "120 acciones de poca monta de un moderador de rango echan del registro el silencio que puso un op");
            comprobar(sigue(h, ida), "120 acciones de poca monta de un moderador de rango echan del registro lo que hizo un op");
        }));
        h.succeed();
    }

    /**
     * Pedir una y otra vez las listas de alguien (chats, banco, galería, llamadas), cada vez con otra página, deja una
     * lectura apuntada por lista, no una por petición: así no se echa del registro de lecturas lo que leyó otro admin.
     * Pasado un rato, sí se vuelve a apuntar.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void lasListasNoSeApuntanEnCadaPeticion(GameTestHelper h) {
        ServerPlayer uno = jugador(h, "r2_op_lee1"), dos = jugador(h, "r2_op_lee2"), ana = jugador(h, "r2_ana_lee");
        montar(h, Set.of(uno, dos), List.of(uno, dos, ana), m -> conOpciones(new String[]{Moderacion.LECTURAS_MAX}, new String[]{"100"}, () -> {
            UUID id = ana.getUUID();
            comprobar(pedir(uno, V, "pedir_banco", b -> { b.writeUUID(id); b.writeLong(Long.MAX_VALUE); }), "no deja ver el banco");
            long lectura = apuntadas(h, uno, "ver_banco").get(0).n();
            for (int i = 0; i < 150; i++) {
                int pagina = i;
                pedir(dos, V, "pedir_chats", b -> { b.writeUUID(id); b.writeVarInt(pagina * 20); });
                pedir(dos, V, "pedir_banco", b -> { b.writeUUID(id); b.writeLong(1000L + pagina); });
                pedir(dos, V, "pedir_fotos", b -> { b.writeUUID(id); b.writeLong(1000L + pagina); });
                pedir(dos, V, "pedir_llamadas", b -> { b.writeUUID(id); b.writeVarInt(pagina % 50); });
            }
            comprobar(sigue(h, lectura), "pidiendo listas sin parar, un op echa del registro la lectura de otro");
            for (String tipo : new String[]{"ver_chats", "ver_banco", "ver_galeria", "ver_llamadas"})
                comprobar(apuntadas(h, dos, tipo).size() == 1, "cada petición de una lista deja una lectura: " + apuntadas(h, dos, tipo).size() + " de " + tipo);
            m.reloj += Moviles.FOTO_CADA_MS;
            pedir(dos, V, "pedir_chats", b -> { b.writeUUID(id); b.writeVarInt(0); });
            comprobar(apuntadas(h, dos, "ver_chats").size() == 2, "pasado un rato, volver a mirar los chats de alguien no se apunta");
        }));
        h.succeed();
    }

    /**
     * Cada admin tiene su tope en el registro: quien lo llena con cosas distintas pierde sus líneas más viejas, no las
     * de los demás. Y lo repetido queda en una línea con sus veces, que se guarda y le llega al panel como «×N».
     */
    @GameTest(template = Pruebas.VACIA)
    public static void cadaAutorTieneSuTope(GameTestHelper h) {
        ServerPlayer op = jugador(h, "r2_op_tope"), otro = jugador(h, "r2_op_tope2"), ana = jugador(h, "r2_ana_tope");
        List<ServerPlayer> muchos = new ArrayList<>();
        for (int i = 0; i < 30; i++) muchos.add(jugador(h, "r2_tope" + i));
        List<ServerPlayer> todos = new ArrayList<>(muchos);
        todos.addAll(List.of(op, otro, ana));
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(op, otro), todos, m -> conOpciones(new String[]{Moderacion.POR_AUTOR_MAX}, new String[]{"10"}, () -> {
            comprobar(Moderar.congelar(otro, ana.getUUID(), true), "el otro op no congela");
            long suyo = apuntadas(h, otro, "congelar").get(0).n();
            // 30 castigos distintos (a 30 personas): no se agrupan, pero solo caben sus 10 últimos
            for (ServerPlayer p : muchos) comprobar(Moderar.congelar(op, p.getUUID(), true), "no se congela a " + p.getGameProfile().getName());
            List<DatosModeracion.Entrada> suyas = apuntadas(h, op, "congelar");
            comprobar(suyas.size() == 10, "el tope por autor no se respeta: " + suyas.size());
            comprobar(muchos.get(29).getUUID().equals(suyas.get(0).objetivo()), "no se quedan sus líneas más nuevas");
            comprobar(sigue(h, suyo), "al pasar de su tope, un admin echa del registro lo de otro");
            for (ServerPlayer p : muchos) Moderar.congelar(op, p.getUUID(), false);

            // lo repetido: una línea, con sus veces, que sobrevive a guardar y leer y le llega al panel
            for (int i = 0; i < 5; i++) comprobar(Moderar.ir(op, ana.getUUID(), false), "el op no va");
            List<DatosModeracion.Entrada> idas = apuntadas(h, op, "ir");
            comprobar(idas.size() == 1 && idas.get(0).veces() == 5 && idas.get(0).porOp(), "ir 5 veces no queda en una línea de 5: " + idas);
            comprobar(m.lineasCon("r2_op_tope: ir") == 4 && m.lineasCon("×4") == 1, "en el registro del servidor no salen la 1.ª, 2.ª, 3.ª y 4.ª vez: " + m.lineas);
            long n = idas.get(0).n();
            DatosModeracion leido = DatosModeracion.cargar(DatosModeracion.de(s).save(new net.minecraft.nbt.CompoundTag()));
            List<DatosModeracion.Entrada> leidas = leido.pagina(e -> e.n() == n, Long.MAX_VALUE, 1);
            comprobar(leidas.size() == 1 && leidas.get(0).veces() == 5 && leidas.get(0).porOp() && leidas.get(0).desde() == idas.get(0).desde(),
                    "las veces no se guardan en el archivo");
            pedir(op, M, "pedir_historial", b -> { b.writeUUID(ana.getUUID()); b.writeLong(Long.MAX_VALUE); });
            comprobar(m.historial(op).stream().anyMatch(l -> l.tipo().equals("ir") && l.detalle().equals("×5")), "al panel no le llega el «×5»: " + m.historial(op));
            // pasado el rato, es otra línea
            m.reloj += Moviles.FOTO_CADA_MS;
            Moderar.ir(op, ana.getUUID(), false);
            comprobar(apuntadas(h, op, "ir").size() == 2, "pasado el rato, lo mismo no se apunta en otra línea");
        }));
        h.succeed();
    }

    // ------------------------------------------------------------------ 2. el reportado no se venga

    /**
     * Mientras el reporte contra él siga abierto, el reportado (aunque sea op) no castiga a quien le ha reportado ni le
     * borra la foto que adjuntó. Otro op sí puede, y cerrado el reporte, él también.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void elReportadoNoSeVengaDelDenunciante(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "r2_ana_veng"), malo = jugador(h, "r2_op_malo"), bueno = jugador(h, "r2_op_bueno");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(malo, bueno), List.of(ana, malo, bueno), m -> {
            DatosFotos d = DatosFotos.de(s);
            DatosFotos.Foto prueba = d.nueva("d0d0d0d0e1e2e3e4", ana.getUUID(), 5L, 100, 10, 10);
            try {
                crear(ana, Reporte.JUGADOR, "r2_op_malo", "me ha matado con el creativo, mira la foto", prueba.id);
                comprobar("".equals(m.resultado(ana)), "no entra el reporte: " + m.resultado(ana));
                Reporte r = ultimoDe(h, ana);
                UUID id = ana.getUUID();

                pedir(malo, M, "congelar", b -> { b.writeUUID(id); b.writeBoolean(true); });
                comprobar(!Moderacion.congelado(ana), "el reportado congela a quien le ha reportado");
                comprobar("panel.miscelanea.moderar.no_puedes".equals(m.aviso(malo, M)), "no se le dice que no puede");
                pedir(malo, M, "silenciar", b -> { b.writeUUID(id); b.writeVarInt(2); });
                comprobar(!Moderacion.silenciado(ana), "el reportado silencia a quien le ha reportado");
                pedir(malo, V, "quitar_movil", b -> { b.writeUUID(id); b.writeVarInt(2); });
                comprobar(!Moderacion.sinMovil(ana), "el reportado le quita el móvil a quien le ha reportado");
                pedir(malo, V, "borrar_foto", b -> { b.writeUtf(prueba.id); b.writeUtf("no me gusta"); });
                comprobar(d.foto(prueba.id) != null, "el reportado borra la foto que es la prueba contra él");

                // otro op sí puede con ella
                comprobar(pedir(bueno, M, "congelar", b -> { b.writeUUID(id); b.writeBoolean(true); }) && Moderacion.congelado(ana), "otro op no puede congelarla");
                Moderar.congelar(bueno, id, false);
                // y con el reporte cerrado, el reportado también
                comprobar(Reportes.cerrar(bueno, r.n, "Hablado con él"), "no se cierra el reporte");
                pedir(malo, M, "silenciar", b -> { b.writeUUID(id); b.writeVarInt(2); });
                comprobar(Moderacion.silenciado(ana), "con el reporte ya cerrado, sigue sin poder moderarla");
            } finally {
                DatosFotos.Foto f = d.foto(prueba.id);
                if (f != null) d.quitar(f);
            }
        });
        h.succeed();
    }

    /**
     * La foto adjunta a un reporte sin cerrar es una prueba: si la borra un admin desde la sección Móvil, o la limpieza
     * de quien no entra, sale de la galería pero el archivo se conserva hasta cerrar el reporte.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void laPruebaDeUnReporteSeConserva(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "r2_ana_prueba"), op = jugador(h, "r2_op_prueba");
        MinecraftServer s = h.getLevel().getServer();
        Executor discoAntes = Fotos.disco;
        String[] ids = {"d2d2d2d2e1e2e3e4", "d3d3d3d3e1e2e3e4"};
        montar(h, Set.of(op), List.of(ana, op), m -> {
            Fotos.disco = Runnable::run;
            DatosFotos d = DatosFotos.de(s);
            Path carpeta = DatosFotos.carpeta(s);
            try {
                Files.createDirectories(carpeta);
                for (String id : ids) {
                    Files.write(carpeta.resolve(id + ".jpg"), new byte[]{1, 2, 3});
                    Files.write(carpeta.resolve(id + ".min.jpg"), new byte[]{1, 2});
                    d.nueva(id, ana.getUUID(), 5L, 3, 10, 10);
                }
                crear(ana, Reporte.BUG, "", "mira la primera foto", ids[0]);
                Reporte uno = ultimoDe(h, ana);
                m.reloj += 61_000L;
                crear(ana, Reporte.BUG, "", "mira la segunda foto", ids[1]);
                Reporte dos = ultimoDe(h, ana);
                comprobar(uno.n != dos.n && ids[1].equals(dos.foto), "no entran los dos reportes: " + m.resultado(ana));

                // un admin la borra desde la sección Móvil: fuera de la galería, pero el archivo se queda
                comprobar(pedir(op, V, "borrar_foto", b -> { b.writeUtf(ids[0]); b.writeUtf("contenido no permitido"); }), "el admin no puede borrarla");
                comprobar(d.foto(ids[0]) == null, "la foto borrada sigue en la galería");
                comprobar(Files.exists(carpeta.resolve(ids[0] + ".jpg")), "al borrarla un admin se pierde la prueba de un reporte sin cerrar");
                comprobar(uno.fotoBorrada, "el reporte no sabe que su foto ya no está en la galería");
                comprobar(panel(op, "pedir_foto", b -> { b.writeUtf(ids[0]); b.writeBoolean(true); }), "ya no se puede pedir la foto del reporte");
                comprobar(Reportes.cerrar(op, uno.n, "Visto"), "no se cierra");
                comprobar(!Files.exists(carpeta.resolve(ids[0] + ".jpg")) && !Files.exists(carpeta.resolve(ids[0] + ".min.jpg")), "al cerrar no se borra del todo");

                // la limpieza de todas sus fotos (quien lleva mucho sin entrar): lo mismo
                comprobar(Fotos.borrarTodasDe(s, ana.getUUID()) >= 1 && d.foto(ids[1]) == null, "no se borran sus fotos");
                comprobar(Files.exists(carpeta.resolve(ids[1] + ".jpg")), "la limpieza de fotos se lleva la prueba de un reporte sin cerrar");
                comprobar(dos.fotoBorrada, "el reporte no sabe que la limpieza se ha llevado su foto de la galería");
                comprobar(Reportes.cerrar(op, dos.n, "Visto"), "no se cierra el segundo");
                comprobar(!Files.exists(carpeta.resolve(ids[1] + ".jpg")), "al cerrar el segundo no se borra del todo");
            } catch (IOException e) {
                throw new GameTestAssertException("no se pueden preparar las fotos: " + e);
            } finally {
                Fotos.disco = discoAntes;
                for (String id : ids) {
                    DatosFotos.Foto f = d.foto(id);
                    if (f != null) d.quitar(f);
                    try {
                        Files.deleteIfExists(carpeta.resolve(id + ".jpg"));
                        Files.deleteIfExists(carpeta.resolve(id + ".min.jpg"));
                    } catch (IOException ignorada) {
                    }
                }
            }
        });
        h.succeed();
    }

    /**
     * El reportado tampoco le quita dinero, objetos ni publicaciones a quien le ha reportado, ni se lo trae. Y si en la
     * configuración se quita esa protección, vuelve a poder.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void elReportadoNoLeQuitaNada(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "r2_ana_quita"), malo = jugador(h, "r2_op_quita");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(malo), List.of(ana, malo), m -> {
            crear(ana, Reporte.JUGADOR, "r2_op_quita", "me quita cosas con el panel", "");
            comprobar("".equals(m.resultado(ana)), "no entra el reporte: " + m.resultado(ana));
            UUID id = ana.getUUID();
            ana.getInventory().setItem(5, new ItemStack(Items.DIAMOND, 3));
            long saldo = com.miscelanea.banco.Banco.saldo(s, id);
            comprobar(Moderacion.protegido.test(malo, id) && !Moderacion.protegido.test(ana, malo.getUUID()), "la protección no es solo de quien reporta");

            pedir(malo, V, "ajustar", b -> { b.writeUUID(id); b.writeLong(-1L); b.writeUtf("multa"); });
            comprobar(com.miscelanea.banco.Banco.saldo(s, id) == saldo && apuntadas(h, malo, "ajustar_saldo").isEmpty(), "el reportado le toca el saldo a quien le ha reportado");
            pedir(malo, M, "quitar", b -> { b.writeUUID(id); b.writeVarInt(Moderar.INVENTARIO); b.writeVarInt(5); b.writeUtf("minecraft:diamond"); b.writeVarInt(3); });
            comprobar(ana.getInventory().getItem(5).is(Items.DIAMOND), "el reportado le quita objetos a quien le ha reportado");
            Vec3 antes = ana.position();
            malo.setPos(antes.x + 3, antes.y, antes.z);
            pedir(malo, M, "traer", b -> b.writeUUID(id));
            comprobar(ana.position().distanceToSqr(antes) < 0.01 && apuntadas(h, malo, "traer").isEmpty(), "el reportado se trae a quien le ha reportado");

            // sin la protección (un servidor con un solo op, por ejemplo), puede
            String protegia = ConfigDePrueba.fijar(Reportes.PROTEGER, "false");
            try {
                comprobar(protegia != null && !Moderacion.protegido.test(malo, id), "la protección no se puede quitar en la configuración");
                comprobar(pedir(malo, M, "congelar", b -> { b.writeUUID(id); b.writeBoolean(true); }) && Moderacion.congelado(ana), "sin la protección sigue sin poder");
                Moderar.congelar(malo, id, false);
            } finally {
                ConfigDePrueba.fijar(Reportes.PROTEGER, "true");
            }
        });
        h.succeed();
    }

    // ------------------------------------------------------------------ 3. el reportado no ve nada del reporte

    /**
     * Lo que otro admin hace con un reporte (atenderlo, ver su foto, cerrarlo) queda en el registro de moderación; el
     * reportado, aunque sea op, no lo ve ni en el historial de quien le reportó ni en el registro de lecturas.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void elReportadoNoVeElRastroDelReporte(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "r2_ana_fuga"), malo = jugador(h, "r2_op_fuga"), bueno = jugador(h, "r2_op_ve");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(malo, bueno), List.of(ana, malo, bueno), m -> {
            DatosFotos d = DatosFotos.de(s);
            DatosFotos.Foto foto = d.nueva("d1d1d1d1e1e2e3e4", ana.getUUID(), 5L, 100, 10, 10);
            try {
                crear(ana, Reporte.JUGADOR, "r2_op_fuga", "me quita cosas del cofre", foto.id);
                comprobar("".equals(m.resultado(ana)), "no entra el reporte: " + m.resultado(ana));
                long n = ultimoDe(h, ana).n;
                comprobar(panel(bueno, "atender", b -> { b.writeVarLong(n); b.writeBoolean(false); }), "no se atiende");
                comprobar(Fotos.puedeVer(bueno, foto.id), "el otro op no ve la foto del reporte");
                comprobar(panel(bueno, "cerrar", b -> { b.writeVarLong(n); b.writeUtf("Hablaré con él"); }), "no se cierra");
                Consumer<FriendlyByteBuf> suHistorial = b -> { b.writeUUID(ana.getUUID()); b.writeLong(Long.MAX_VALUE); };
                Predicate<Linea> delReporte = l -> l.tipo().startsWith("reporte_") || l.detalle().contains("reporte #" + n);

                // el control: el otro op sí lo ve todo
                pedir(bueno, M, "pedir_historial", suHistorial);
                comprobar(m.historial(bueno).stream().anyMatch(l -> l.tipo().equals("reporte_cerrar")), "el historial no tiene lo del reporte: la prueba no sirve");
                pedir(bueno, V, "pedir_lecturas", b -> b.writeLong(Long.MAX_VALUE));
                comprobar(m.lecturas(bueno).stream().anyMatch(delReporte), "las lecturas no tienen la foto del reporte: la prueba no sirve");

                // el reportado, nada
                comprobar(pedir(malo, M, "pedir_historial", suHistorial), "el reportado no puede ver el historial de nadie");
                comprobar(m.historial(malo).stream().noneMatch(delReporte), "el reportado ve en el historial lo que se ha hecho con el reporte contra él: " + m.historial(malo));
                comprobar(pedir(malo, V, "pedir_lecturas", b -> b.writeLong(Long.MAX_VALUE)), "el reportado no puede ver las lecturas");
                comprobar(m.lecturas(malo).stream().noneMatch(delReporte), "el reportado ve en las lecturas la foto del reporte contra él: " + m.lecturas(malo));
            } finally {
                d.quitar(foto);
            }
        });
        h.succeed();
    }

    // ------------------------------------------------------------------ 4. un moderador no castiga a otro

    /** Quien no es op no castiga a nadie que tenga un rango con secciones del panel (le dejaría sin panel); un op, sí. */
    @GameTest(template = Pruebas.VACIA)
    public static void unModeradorNoCastigaAOtro(GameTestHelper h) {
        ServerPlayer uno = jugador(h, "r2_mod_uno"), dos = jugador(h, "r2_mod_dos"), ayudante = jugador(h, "r2_ayudante"),
                normal = jugador(h, "r2_normal"), op = jugador(h, "r2_op_mods");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(op), List.of(uno, dos, ayudante, normal, op), m -> {
            Rango moderadores = rango(h, "R2Moderan", M), ayudantes = rango(h, "R2Ayudan", Reportes.REPORTES);
            DatosAdmin.de(s).asignar(uno.getUUID(), moderadores.id());
            DatosAdmin.de(s).asignar(dos.getUUID(), moderadores.id());
            DatosAdmin.de(s).asignar(ayudante.getUUID(), ayudantes.id());

            pedir(uno, M, "congelar", b -> { b.writeUUID(dos.getUUID()); b.writeBoolean(true); });
            comprobar(!Moderacion.congelado(dos), "un moderador de rango congela a otro (y le deja sin panel)");
            comprobar("panel.miscelanea.moderar.no_puedes".equals(m.aviso(uno, M)), "no se le dice que no puede");
            pedir(uno, M, "silenciar", b -> { b.writeUUID(dos.getUUID()); b.writeVarInt(2); });
            comprobar(!Moderacion.silenciado(dos), "un moderador de rango silencia a otro");
            pedir(uno, M, "congelar", b -> { b.writeUUID(ayudante.getUUID()); b.writeBoolean(true); });
            comprobar(!Moderacion.congelado(ayudante), "un moderador de rango congela a quien tiene otra sección del panel");
            // a un jugador normal sí, y un op sí puede con un moderador de rango
            pedir(uno, M, "congelar", b -> { b.writeUUID(normal.getUUID()); b.writeBoolean(true); });
            comprobar(Moderacion.congelado(normal), "un moderador de rango ya no congela a un jugador normal");
            pedir(op, M, "congelar", b -> { b.writeUUID(dos.getUUID()); b.writeBoolean(true); });
            comprobar(Moderacion.congelado(dos), "un op no puede congelar a un moderador de rango");
        });
        h.succeed();
    }

    // ------------------------------------------------------------------ 5. op aunque no esté en la caché de perfiles

    /** Un op desconectado sigue siendo op aunque su perfil no esté en la caché de perfiles del servidor. */
    @GameTest(template = Pruebas.VACIA)
    public static void opDesconectadoSinPerfilEnLaCache(GameTestHelper h) {
        MinecraftServer s = h.getLevel().getServer();
        BiPredicate<MinecraftServer, UUID> deVerdad = Moderacion.opDesconectado;
        UUID opFuera = id("r2_op_fuera"), nadie = id("r2_nadie_fuera");
        GameProfile perfil = new GameProfile(opFuera, "r2_op_fuera");
        ServerOpList ops = s.getPlayerList().getOps();
        comprobar(!deVerdad.test(s, nadie), "alguien que no es op cuenta como op");
        ops.add(new ServerOpListEntry(perfil, 4, false));
        try {
            comprobar(s.getProfileCache() == null || s.getProfileCache().get(opFuera).isEmpty(), "su perfil está en la caché: la prueba no sirve");
            comprobar(deVerdad.test(s, opFuera), "un op desconectado cuyo perfil no está en la caché no cuenta como op");
        } finally {
            ops.remove(perfil);
        }
        comprobar(!deVerdad.test(s, opFuera), "sigue contando como op después de quitárselo");
        h.succeed();
    }

    // ------------------------------------------------------------------ 6. congelado en creativo

    /** Un congelado en creativo no se crea objetos ni los tira; descongelado, sí (el control). */
    @GameTest(template = Pruebas.VACIA)
    public static void congeladoEnCreativoNoCreaNiTira(GameTestHelper h) {
        ServerPlayer op = jugador(h, "r2_op_crea"), hielo = real(h, "r2_hielo_crea");
        montar(h, Set.of(op), List.of(op, hielo), m -> {
            hielo.setGameMode(GameType.CREATIVE);
            AABB cerca = new AABB(hielo.blockPosition()).inflate(6.0D);
            Predicate<ItemEntity> estrella = e -> e.getItem().is(Items.NETHER_STAR);
            comprobar(Moderar.congelar(op, hielo.getUUID(), true), "no se congela");
            hielo.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(36, new ItemStack(Items.DIAMOND_BLOCK, 64)));
            comprobar(hielo.getInventory().getItem(0).isEmpty(), "un congelado en creativo se crea objetos");
            hielo.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(-1, new ItemStack(Items.NETHER_STAR, 1)));
            comprobar(h.getLevel().getEntitiesOfClass(ItemEntity.class, cerca, estrella).isEmpty(), "un congelado en creativo tira objetos al suelo");

            comprobar(Moderar.congelar(op, hielo.getUUID(), false), "no se descongela");
            hielo.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(36, new ItemStack(Items.DIAMOND_BLOCK, 64)));
            comprobar(hielo.getInventory().getItem(0).is(Items.DIAMOND_BLOCK), "descongelado no se crea objetos: la prueba no sirve");
            hielo.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(-1, new ItemStack(Items.NETHER_STAR, 1)));
            List<ItemEntity> tiradas = h.getLevel().getEntitiesOfClass(ItemEntity.class, cerca, estrella);
            comprobar(!tiradas.isEmpty(), "descongelado no tira objetos: la prueba no sirve");
            tiradas.forEach(ItemEntity::discard);
            hielo.setGameMode(GameType.SURVIVAL);
        });
        h.succeed();
    }

    /** Un congelado no mueve objetos a la mesa con el libro de recetas; descongelado, sí (el control). */
    @GameTest(template = Pruebas.VACIA)
    public static void congeladoNoUsaElLibroDeRecetas(GameTestHelper h) {
        ServerPlayer op = jugador(h, "r2_op_receta"), hielo = real(h, "r2_hielo_rec");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(op), List.of(op, hielo), m -> {
            Recipe<?> tablones = s.getRecipeManager().byKey(new ResourceLocation("minecraft", "oak_planks")).orElse(null);
            comprobar(tablones != null, "no está la receta de los tablones: la prueba no sirve");
            hielo.getRecipeBook().add(tablones);
            hielo.getInventory().setItem(9, new ItemStack(Items.OAK_LOG, 1));
            try {
                comprobar(Moderar.congelar(op, hielo.getUUID(), true), "no se congela");
                hielo.connection.handlePlaceRecipe(new ServerboundPlaceRecipePacket(hielo.inventoryMenu.containerId, tablones, false));
                comprobar(hielo.getInventory().getItem(9).is(Items.OAK_LOG) && hielo.inventoryMenu.getCraftSlots().isEmpty(),
                        "un congelado mueve objetos con el libro de recetas");
                comprobar(Moderar.congelar(op, hielo.getUUID(), false), "no se descongela");
                hielo.connection.handlePlaceRecipe(new ServerboundPlaceRecipePacket(hielo.inventoryMenu.containerId, tablones, false));
                comprobar(!hielo.inventoryMenu.getCraftSlots().isEmpty(), "descongelado no puede usar el libro de recetas: la prueba no sirve");
            } finally {
                hielo.inventoryMenu.getCraftSlots().clearContent();
            }
        });
        h.succeed();
    }

    // ------------------------------------------------------------------ 7. los flecos

    /** El nombre de un objeto del inventario le llega al panel recortado, por largo que se lo hayan puesto. */
    @GameTest(template = Pruebas.VACIA)
    public static void elNombreDelObjetoLlegaRecortado(GameTestHelper h) {
        ServerPlayer op = jugador(h, "r2_op_nombre"), ana = jugador(h, "r2_ana_nombre");
        montar(h, Set.of(op), List.of(op, ana), m -> {
            ana.getInventory().setItem(4, new ItemStack(Items.PAPER).setHoverName(Component.literal("x".repeat(300))));
            comprobar(pedir(op, M, "pedir_inventario", b -> b.writeUUID(ana.getUUID())), "no deja pedir el inventario");
            Envio e = m.ultimo(m.panel, op, M, "inventario");
            comprobar(e != null, "no llega el inventario");
            FriendlyByteBuf b = e.leer();
            comprobar(b.readUUID().equals(ana.getUUID()) && b.readBoolean(), "el inventario que llega no es el suyo");
            int n = b.readVarInt();
            boolean papel = false;
            for (int i = 0; i < n; i++) {
                b.readVarInt();
                b.readVarInt();
                String objeto = b.readUtf();
                b.readVarInt();
                String nombre = b.readUtf();
                comprobar(nombre.length() <= 64, "el nombre de un objeto llega con " + nombre.length() + " letras");
                papel |= objeto.equals("minecraft:paper") && nombre.startsWith("xxxx");
            }
            comprobar(papel, "no llega el papel con su nombre");
        });
        h.succeed();
    }

    /** Con el tope de abiertos lleno, cada reporte rechazado no escribe una línea en el registro del servidor: una por minuto. */
    @GameTest(template = Pruebas.VACIA)
    public static void losRechazosNoInundanElRegistro(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "r2_ana_llena"), beto = jugador(h, "r2_beto_llena");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(), List.of(ana, beto), m -> {
            crear(beto, Reporte.BUG, "", "el primero", "");
            comprobar("".equals(m.resultado(beto)), "no entra el primero: " + m.resultado(beto));
            String lleno = String.valueOf(DatosReportes.de(s).cuantos(r -> !r.cerrado()));
            conOpciones(new String[]{Reportes.ABIERTOS_TOTAL}, new String[]{lleno}, () -> {
                for (int i = 0; i < 40; i++) crear(ana, Reporte.BUG, "", "uno de más " + i, "");
                comprobar("movil.miscelanea.ayuda.error.lleno".equals(m.resultado(ana)), "no dice que está lleno: " + m.resultado(ana));
                comprobar(m.lineasCon("Rechazado") == 1, "40 reportes rechazados escriben " + m.lineasCon("Rechazado") + " líneas en el registro del servidor");
                m.reloj += 61_000L;
                crear(ana, Reporte.BUG, "", "otro más", "");
                comprobar(m.lineasCon("Rechazado") == 2, "un minuto después, otro rechazo no sale en el registro");
            });
        });
        h.succeed();
    }

    /** Un admin no atiende ni cierra su propio reporte: eso es cosa de otro admin. */
    @GameTest(template = Pruebas.VACIA)
    public static void unAdminNoAtiendeSuPropioReporte(GameTestHelper h) {
        ServerPlayer mod = jugador(h, "r2_mod_propio"), op = jugador(h, "r2_op_propio");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(op), List.of(mod, op), m -> {
            Rango r = rango(h, "R2Propio", Reportes.REPORTES);
            DatosAdmin.de(s).asignar(mod.getUUID(), r.id());
            crear(mod, Reporte.BUG, "", "se me ha roto el panel", "");
            Reporte suyo = ultimoDe(h, mod);
            panel(mod, "atender", b -> { b.writeVarLong(suyo.n); b.writeBoolean(false); });
            comprobar(suyo.atiende == null && suyo.estado == Reporte.ABIERTO, "un admin atiende su propio reporte");
            panel(mod, "cerrar", b -> { b.writeVarLong(suyo.n); b.writeUtf("me respondo yo"); });
            comprobar(!suyo.cerrado(), "un admin cierra su propio reporte");
            // otro admin, sí
            comprobar(panel(op, "atender", b -> { b.writeVarLong(suyo.n); b.writeBoolean(false); }) && op.getUUID().equals(suyo.atiende), "otro admin no puede atenderlo");
            comprobar(panel(op, "cerrar", b -> { b.writeVarLong(suyo.n); b.writeUtf("Arreglado"); }) && suyo.cerrado(), "otro admin no puede cerrarlo");
        });
        h.succeed();
    }

    /** Un silencio o un «sin móvil» que puso un op y ya ha caducado no sigue contando como «de op». */
    @GameTest(template = Pruebas.VACIA)
    public static void castigoCaducadoYaNoEsDeOp(GameTestHelper h) {
        ServerPlayer op = jugador(h, "r2_op_caduca"), mod = jugador(h, "r2_mod_caduca"), ana = jugador(h, "r2_ana_caduca");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(op), List.of(op, mod, ana), m -> {
            Rango r = rango(h, "R2Caduca", M);
            DatosAdmin.de(s).asignar(mod.getUUID(), r.id());
            // 5 minutos de silencio y sin móvil, puestos por un op; y congelada, para que sus castigos no se limpien
            comprobar(Moderar.silenciar(op, ana.getUUID(), 0) && Moviles.quitarMovil(op, ana.getUUID(), 0) && Moderar.congelar(op, ana.getUUID(), true),
                    "no se le ponen los castigos");
            m.reloj += 6 * 60_000L;
            comprobar(!Moderacion.silenciado(ana) && !Moderacion.sinMovil(ana), "los castigos no caducan: la prueba no sirve");
            comprobar(pedir(mod, M, "pedir_estado", b -> b.writeUUID(ana.getUUID())), "no deja pedir el estado");
            FriendlyByteBuf b = m.ultimo(m.panel, mod, M, "estado").leer();
            b.readUUID();
            b.readUtf();
            b.readBoolean();
            b.readBoolean();
            comprobar(b.readBoolean() && b.readLong() == 0 && b.readLong() == 0, "el estado que llega no cuadra");
            comprobar(b.readBoolean(), "no dice que el congelado lo puso un op");
            comprobar(!b.readBoolean(), "un silencio caducado sigue saliendo como puesto por un op");
            comprobar(!b.readBoolean(), "un «sin móvil» caducado sigue saliendo como puesto por un op");
            // y un moderador de rango puede silenciarla de nuevo
            pedir(mod, M, "silenciar", x -> { x.writeUUID(ana.getUUID()); x.writeVarInt(0); });
            comprobar(Moderacion.silenciado(ana), "con el silencio del op caducado, un moderador de rango no puede silenciar");
        });
        h.succeed();
    }

    /** Al limpiar los castigos caducados, los que puso un op dejan de estar marcados como «de op» en el archivo. */
    @GameTest(template = Pruebas.VACIA)
    public static void alCaducarSeLimpiaQuienLoPuso(GameTestHelper h) {
        ServerPlayer op = jugador(h, "r2_op_limpia"), ana = jugador(h, "r2_ana_limpia");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(op), List.of(op, ana), m -> {
            comprobar(Moderar.silenciar(op, ana.getUUID(), 0) && Moviles.quitarMovil(op, ana.getUUID(), 0) && Moderar.congelar(op, ana.getUUID(), true),
                    "no se le ponen los castigos");
            DatosModeracion.Castigo c = DatosModeracion.de(s).castigo(ana.getUUID());
            comprobar(c.silencioPorOp && c.sinMovilPorOp && c.congeladoPorOp, "no queda apuntado que los puso un op");
            m.reloj += 6 * 60_000L;
            Moderacion.caducar(s);
            c = DatosModeracion.de(s).castigo(ana.getUUID());
            comprobar(c != null && c.congelado && c.congeladoPorOp, "al caducar lo demás se pierde el congelado");
            comprobar(c.silencioHasta == 0 && !c.silencioPorOp, "el silencio caducado sigue marcado como de op");
            comprobar(c.sinMovilHasta == 0 && !c.sinMovilPorOp, "el «sin móvil» caducado sigue marcado como de op");
        });
        h.succeed();
    }

    /** Reabrir un reporte cerrado respeta el máximo de reportes sin cerrar. */
    @GameTest(template = Pruebas.VACIA)
    public static void reabrirRespetaElMaximoDeAbiertos(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "r2_ana_reabre"), beto = jugador(h, "r2_beto_reabre"), op = jugador(h, "r2_op_reabre");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(op), List.of(ana, beto, op), m -> {
            crear(ana, Reporte.BUG, "", "el que se cierra", "");
            Reporte cerrado = ultimoDe(h, ana);
            comprobar(Reportes.cerrar(op, cerrado.n, "Hecho"), "no se cierra");
            crear(beto, Reporte.BUG, "", "el que sigue abierto", "");
            comprobar("".equals(m.resultado(beto)), "no entra el segundo: " + m.resultado(beto));
            int abiertos = DatosReportes.de(s).cuantos(r -> !r.cerrado());
            conOpciones(new String[]{Reportes.ABIERTOS_TOTAL}, new String[]{String.valueOf(abiertos)}, () -> {
                panel(op, "reabrir", b -> b.writeVarLong(cerrado.n));
                comprobar(cerrado.cerrado(), "con el máximo de abiertos lleno, se reabre un reporte");
            });
            conOpciones(new String[]{Reportes.ABIERTOS_TOTAL}, new String[]{String.valueOf(abiertos + 1)}, () -> {
                comprobar(panel(op, "reabrir", b -> b.writeVarLong(cerrado.n)) && !cerrado.cerrado(), "con sitio, no se reabre");
            });
        });
        h.succeed();
    }
}
