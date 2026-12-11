package com.miscelanea.pruebas;

import com.miscelanea.Miscelanea;
import com.miscelanea.admin.DatosAdmin;
import com.miscelanea.admin.Panel;
import com.miscelanea.admin.PanelRed;
import com.miscelanea.admin.Rango;
import com.miscelanea.admin.moderar.DatosModeracion;
import com.miscelanea.admin.moderar.Moderacion;
import com.miscelanea.admin.moderar.Moderar;
import com.miscelanea.admin.moderar.Moviles;
import com.miscelanea.base.Canal;
import com.miscelanea.base.CanalPacket;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.llamadas.Llamada;
import com.miscelanea.movil.llamadas.Llamadas;
import com.miscelanea.movil.red.MovilRed;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * Junta 2: lo que conecta las llamadas del móvil ({@code nova-movil-3}) con la moderación ({@code nova-panel-2}), como
 * en Nova 3. Silenciado y móvil retenido: ni llaman, ni cogen, y se les corta al momento; congelado: sigue y coge, pero
 * no empieza ninguna; cada llamada al registro de moderación, en su propia cola; y el historial de llamadas en la
 * sección Móvil, apuntado como lectura.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class Junta2Pruebas {

    private static void comprobar(boolean condicion, String mensaje) {
        if (condicion) return;
        Miscelanea.LOGGER.error("Prueba de la junta 2: {}", mensaje);
        throw new GameTestAssertException(mensaje);
    }

    private static FriendlyByteBuf buf(Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        escribir.accept(b);
        return b;
    }

    /** Un jugador de mentira distinto por prueba, con móvil, «conectado» para el servidor y dentro de la zona de la prueba. */
    private static ServerPlayer jugador(GameTestHelper h, String nombre) {
        ServerPlayer j = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(("junta2_" + nombre).getBytes()), nombre));
        Vec3 c = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 2, 1)));
        j.setPos(c.x, c.y, c.z);
        j.getInventory().clearContent();
        j.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
        j.setGameMode(GameType.SURVIVAL);
        Agenda.revisar(j);
        return j;
    }

    private record Envio(UUID para, String donde, String tipo, FriendlyByteBuf datos) {
        boolean es(ServerPlayer j, String queDonde, String queTipo) {
            return para.equals(j.getUUID()) && donde.equals(queDonde) && tipo.equals(queTipo);
        }

        FriendlyByteBuf leer() {
            return new FriendlyByteBuf(datos.copy());
        }
    }

    /** Lo que se manda durante una prueba, las líneas del registro del servidor y el reloj (el de la moderación y el de las llamadas). */
    private static final class Mundillo {
        final List<Envio> panel = new ArrayList<>();
        final List<Envio> movil = new ArrayList<>();
        final List<String> lineas = new ArrayList<>();
        long reloj = 2_000_000_000L;

        /** Lo último de ese tipo que le ha llegado a ese jugador por ese sitio, o null. */
        FriendlyByteBuf ultimo(List<Envio> l, ServerPlayer j, String donde, String tipo) {
            for (int i = l.size() - 1; i >= 0; i--)
                if (l.get(i).es(j, donde, tipo)) return l.get(i).leer();
            return null;
        }

        /** El motivo del último «fin» de llamada que le ha llegado a ese jugador, o -1. */
        int fin(ServerPlayer j) {
            FriendlyByteBuf b = ultimo(movil, j, Llamadas.APP.id(), "fin");
            return b == null ? -1 : b.readVarInt();
        }
    }

    private static Envio envio(ServerPlayer j, CanalPacket.AlCliente x) {
        FriendlyByteBuf b = PanelDePrueba.comoBuf(x);
        return new Envio(j.getUUID(), b.readUtf(), b.readUtf(), b);
    }

    /** Hace la prueba con esos op y lo deja todo como estaba: quién es op, por dónde sale cada cosa, los relojes, los rangos y los castigos. */
    private static void montar(GameTestHelper h, Set<ServerPlayer> ops, List<ServerPlayer> todos, Consumer<Mundillo> prueba) {
        MinecraftServer s = h.getLevel().getServer();
        Predicate<ServerPlayer> esOp = Panel.esOp;
        BiConsumer<ServerPlayer, CanalPacket.AlCliente> salidaPanel = PanelRed.salida(), salidaMovil = MovilRed.CANAL.salida;
        Consumer<String> registro = Moderacion.registro;
        LongSupplier ahora = Moderacion.ahora, relojLlamadas = Llamadas.reloj;
        BiConsumer<ServerPlayer, Llamada> tono = Llamadas.tono;
        BiPredicate<MinecraftServer, UUID> opFuera = Moderacion.opDesconectado;
        DatosAdmin datos = DatosAdmin.de(s);
        Set<String> habia = new HashSet<>();
        datos.rangos().forEach(r -> habia.add(r.id()));
        Mundillo m = new Mundillo();
        Panel.esOp = ops::contains;
        Moderacion.opDesconectado = (srv, id) -> false;
        PanelRed.salida((j, x) -> m.panel.add(envio(j, x)));
        MovilRed.CANAL.salida = (j, x) -> m.movil.add(envio(j, x));
        Moderacion.registro = m.lineas::add;
        Moderacion.ahora = () -> m.reloj;
        Llamadas.reloj = () -> m.reloj;
        Llamadas.tono = (j, l) -> {};
        Chats.reiniciarTopes();
        Canal.nuevoSegundo();
        try {
            prueba.accept(m);
        } finally {
            for (ServerPlayer j : todos) Llamadas.alDesconectar(s, j.getUUID());
            Panel.esOp = esOp;
            PanelRed.salida(salidaPanel);
            MovilRed.CANAL.salida = salidaMovil;
            Moderacion.registro = registro;
            Moderacion.ahora = ahora;
            Llamadas.reloj = relojLlamadas;
            Llamadas.tono = tono;
            Moderacion.opDesconectado = opFuera;
            DatosModeracion dm = DatosModeracion.de(s);
            for (ServerPlayer j : todos) {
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

    private static Rango rango(GameTestHelper h, String nombre, String... secciones) {
        DatosAdmin d = DatosAdmin.de(h.getLevel().getServer());
        Rango r = d.crear(nombre);
        comprobar(r != null && d.editar(r.id(), nombre, "", 12, List.of(secciones)), "no se puede preparar el rango " + nombre);
        return d.rango(r.id());
    }

    private static boolean panel(ServerPlayer j, String seccion, String accion, Consumer<FriendlyByteBuf> escribir) {
        Canal.nuevoSegundo();
        return PanelRed.despachar(j, seccion, accion, buf(escribir));
    }

    private static List<DatosModeracion.Entrada> apuntadas(GameTestHelper h, ServerPlayer autor, String tipo) {
        return DatosModeracion.de(h.getLevel().getServer()).pagina(e -> autor.getUUID().equals(e.autor()) && e.tipo().equals(tipo), Long.MAX_VALUE, 1000);
    }

    /** a llama a b y b la coge. */
    private static void enLlamada(ServerPlayer a, ServerPlayer b) {
        comprobar(Llamadas.llamar(a, b.getUUID(), false) != null, "no empieza la llamada de " + a.getGameProfile().getName());
        comprobar(Llamadas.coger(b), "no se puede coger");
    }

    // ------------------------------------------------------------------ llamadas y moderación

    /**
     * Silenciado: se le corta la llamada al momento (también la que le está sonando), no puede llamar (y se le dice por
     * qué) y quien le llama recibe «no disponible». Al quitarle el silencio, vuelve a poder.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void silenciadoNiLlamaNiCogeYSeLeCorta(GameTestHelper h) {
        ServerPlayer op = jugador(h, "j2_op_sil"), ana = jugador(h, "j2_ana_sil"), beto = jugador(h, "j2_beto_sil"), carla = jugador(h, "j2_carla_sil");
        montar(h, Set.of(op), List.of(op, ana, beto, carla), m -> {
            enLlamada(ana, beto);
            comprobar(Moderar.silenciar(op, beto.getUUID(), 0), "no se puede silenciar");
            comprobar(!Llamadas.ocupado(beto.getUUID()), "al silenciarle sigue en la llamada");
            comprobar(m.fin(ana) == Llamadas.FIN_CORTADA, "a la otra persona no le llega que se ha cortado");
            // le está sonando una y le silencian: se le corta también
            m.reloj += 600_000L;
            comprobar(Moderar.silenciar(op, beto.getUUID(), -1), "no se puede quitar el silencio");
            comprobar(Llamadas.llamar(ana, beto.getUUID(), true) != null, "sin silencio no se le puede llamar");
            comprobar(Moderar.silenciar(op, beto.getUUID(), 1), "no se puede volver a silenciar");
            comprobar(!Llamadas.ocupado(beto.getUUID()) && !Llamadas.ocupado(ana.getUUID()), "la llamada que le sonaba sigue al silenciarle");

            // ni llama (y se le dice) ni se le puede llamar
            m.reloj += 600_000L;
            m.movil.clear();
            comprobar(Llamadas.llamar(beto, carla.getUUID(), false) == null, "un silenciado puede llamar");
            comprobar(m.fin(beto) == Llamadas.FIN_NO_PUEDES, "al silenciado no se le dice que no puede llamar");
            comprobar(!Llamadas.ocupado(carla.getUUID()), "a quien llama el silenciado le suena");
            comprobar(Llamadas.llamar(carla, beto.getUUID(), false) == null && m.fin(carla) == Llamadas.FIN_NO_DISPONIBLE,
                    "al silenciado se le puede llamar");
            comprobar(!Llamadas.coger(beto), "el silenciado coge una llamada");

            // sin silencio, vuelve a poder
            m.reloj += 600_000L;
            comprobar(Moderar.silenciar(op, beto.getUUID(), -1), "no se puede quitar el silencio");
            comprobar(Llamadas.llamar(beto, carla.getUUID(), false) != null, "sin silencio no puede llamar");
        });
        h.succeed();
    }

    /** Con el móvil retenido: se le corta la llamada al momento, su móvil no atiende «llamar» y no se le puede llamar. */
    @GameTest(template = Pruebas.VACIA)
    public static void movilRetenidoCortaLaLlamada(GameTestHelper h) {
        ServerPlayer op = jugador(h, "j2_op_ret"), ana = jugador(h, "j2_ana_ret"), beto = jugador(h, "j2_beto_ret");
        montar(h, Set.of(op), List.of(op, ana, beto), m -> {
            enLlamada(ana, beto);
            comprobar(Moviles.quitarMovil(op, beto.getUUID(), 3), "no se puede quitar el móvil");
            comprobar(!Llamadas.ocupado(beto.getUUID()) && !Llamadas.ocupado(ana.getUUID()), "con el móvil retenido sigue en la llamada");
            comprobar(m.fin(ana) == Llamadas.FIN_CORTADA, "a la otra persona no le llega que se ha cortado");
            m.reloj += 600_000L;
            Canal.nuevoSegundo();
            MovilRed.despachar(beto, Llamadas.APP.id(), "llamar", buf(b -> {
                b.writeUUID(ana.getUUID());
                b.writeBoolean(false);
            }));
            comprobar(!Llamadas.ocupado(ana.getUUID()), "con el móvil retenido se puede llamar");
            comprobar(Llamadas.llamar(ana, beto.getUUID(), false) == null && m.fin(ana) == Llamadas.FIN_NO_DISPONIBLE,
                    "al que tiene el móvil retenido se le puede llamar");
            comprobar(Moviles.quitarMovil(op, beto.getUUID(), -1), "no se puede devolver el móvil");
            m.reloj += 600_000L;
            comprobar(Llamadas.llamar(ana, beto.getUUID(), false) != null, "con el móvil devuelto no se le puede llamar");
        });
        h.succeed();
    }

    /**
     * Congelado: sigue en la llamada que tenía y coge las que le lleguen (un admin puede llamarle), pero no empieza
     * ninguna, y se le dice.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void congeladoSigueYCogePeroNoEmpieza(GameTestHelper h) {
        ServerPlayer op = jugador(h, "j2_op_con"), ana = jugador(h, "j2_ana_con"), beto = jugador(h, "j2_beto_con");
        montar(h, Set.of(op), List.of(op, ana, beto), m -> {
            enLlamada(ana, beto);
            comprobar(Moderar.congelar(op, beto.getUUID(), true), "no se puede congelar");
            comprobar(!Llamadas.revisar(beto) && Llamadas.ocupado(beto.getUUID()), "al congelado se le corta la llamada");
            Llamadas.colgar(ana);
            m.reloj += 600_000L;
            m.movil.clear();
            comprobar(Llamadas.llamar(beto, ana.getUUID(), false) == null, "el congelado empieza una llamada");
            comprobar(m.fin(beto) == Llamadas.FIN_NO_PUEDES, "al congelado no se le dice que no puede llamar");
            comprobar(!Llamadas.ocupado(ana.getUUID()), "a quien llama el congelado le suena");
            comprobar(Llamadas.llamar(op, beto.getUUID(), false) != null, "no se puede llamar al congelado");
            comprobar(Llamadas.coger(beto), "el congelado no puede coger");
            comprobar(Llamadas.de(beto.getUUID()) != null && Llamadas.de(beto.getUUID()).miembro(beto.getUUID()).estado == Llamada.DENTRO,
                    "el congelado no está en la llamada que ha cogido");
            Llamadas.colgar(op);
        });
        h.succeed();
    }

    /**
     * Cada llamada que acaba va al registro de moderación: la línea {@code [Moderación]} y el archivo, en su propia cola
     * (quién, a quién, si era vídeo y cuánto duró). No echa ninguna acción ni sale en el historial de nadie.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void cadaLlamadaAlRegistroDeModeracion(GameTestHelper h) {
        ServerPlayer ana = jugador(h, "j2_ana_reg"), beto = jugador(h, "j2_beto_reg");
        MinecraftServer s = h.getLevel().getServer();
        montar(h, Set.of(), List.of(ana, beto), m -> {
            DatosModeracion d = DatosModeracion.de(s);
            int antes = d.tamano();
            comprobar(Llamadas.llamar(ana, beto.getUUID(), true) != null, "no empieza la videollamada");
            comprobar(Llamadas.coger(beto), "no se coge");
            m.reloj += 65_000L;
            Llamadas.colgar(beto);
            comprobar(m.lineas.stream().anyMatch(l -> l.startsWith("[Moderación] j2_ana_reg: llamada → j2_beto_reg") && l.contains("videollamada, 1:05")),
                    "la llamada no sale en el registro del servidor: " + m.lineas);
            comprobar(d.tamano() == antes + 1, "la llamada no se guarda en el registro de moderación");
            DatosModeracion.Entrada e = d.llamadas(1).get(0);
            comprobar(e.tipo().equals(Moderacion.LLAMADA) && e.autor() == null && e.autorNombre().equals("j2_ana_reg")
                    && e.objetivoNombre().equals("j2_beto_reg") && e.detalle().equals("videollamada, 1:05"), "lo guardado no es quién, a quién y cuánto: " + e);
            comprobar(d.pagina(x -> x.tipo().equals(Moderacion.LLAMADA), Long.MAX_VALUE, 10).isEmpty(), "las llamadas salen en el historial");
            // y una que nadie coge
            m.reloj += 600_000L;
            comprobar(Llamadas.llamar(ana, beto.getUUID(), false) != null, "no empieza la segunda llamada");
            Llamadas.colgar(ana);
            comprobar(d.llamadas(1).get(0).detalle().equals("sin respuesta"), "la que nadie coge no dice «sin respuesta»");
        });
        h.succeed();
    }

    /**
     * Desde la sección Móvil, el op ve el historial de llamadas de un jugador (el del teléfono nuevo: con quién, cuándo y
     * cuánto duró), por páginas, y cada página queda apuntada como lectura. Quien no puede usar la sección, nada.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void historialDeLlamadasEnElPanel(GameTestHelper h) {
        ServerPlayer op = jugador(h, "j2_op_his"), ana = jugador(h, "j2_ana_his"), beto = jugador(h, "j2_beto_his"), mod = jugador(h, "j2_mod_his");
        montar(h, Set.of(op), List.of(op, ana, beto, mod), m -> {
            int habia = Llamadas.historial(h.getLevel().getServer(), ana.getUUID()).size();
            long cuando = m.reloj;
            enLlamada(ana, beto);
            m.reloj += 42_000L;
            Llamadas.colgar(ana);
            DatosAdmin.de(h.getLevel().getServer()).asignar(mod.getUUID(), rango(h, "ModJunta2", Moderacion.MODERAR).id());

            // sin la sección (solo es de op), nada
            comprobar(!panel(mod, Moderacion.MOVILES, "pedir_llamadas", b -> {
                b.writeUUID(ana.getUUID());
                b.writeVarInt(0);
            }), "sin la sección Móvil se ven las llamadas");
            comprobar(m.ultimo(m.panel, mod, Moderacion.MOVILES, "llamadas") == null && apuntadas(h, mod, "ver_llamadas").isEmpty(),
                    "sin permiso le llega algo o se apunta");
            comprobar(!panel(op, Moderacion.MOVILES, "pedir_llamadas", b -> {
                b.writeUUID(ana.getUUID());
                b.writeVarInt(-1);
            }), "se acepta una página que no vale");

            int lecturasAntes = apuntadas(h, op, "ver_llamadas").size();
            comprobar(panel(op, Moderacion.MOVILES, "pedir_llamadas", b -> {
                b.writeUUID(ana.getUUID());
                b.writeVarInt(0);
            }), "el op no puede pedir las llamadas");
            FriendlyByteBuf b = m.ultimo(m.panel, op, Moderacion.MOVILES, "llamadas");
            comprobar(b != null && b.readUUID().equals(ana.getUUID()) && b.readVarInt() == 0, "no le llega el historial de llamadas");
            int total = b.readVarInt(), n = b.readVarInt();
            comprobar(total == habia + 1 && n == habia + 1, "el historial no tiene la llamada: " + total + "/" + n);
            String nombre = b.readUtf();
            boolean grupo = b.readBoolean();
            int tipo = b.readByte();
            boolean video = b.readBoolean();
            long c = b.readLong(), ms = b.readLong();
            comprobar(nombre.equals("j2_beto_his") && !grupo && tipo == Llamadas.HECHA && tipo == Moviles.LLAMADA_HECHA && !video
                    && c == cuando + 42_000L && ms == 42_000L, "la llamada no dice con quién, cuándo y cuánto duró: " + nombre + " " + tipo + " " + c + " " + ms);
            comprobar(habia > 0 || b.readableBytes() == 0, "del historial se manda algo más que quién, cuándo y cuánto");
            List<DatosModeracion.Entrada> l = apuntadas(h, op, "ver_llamadas");
            comprobar(l.size() == lecturasAntes + 1 && ana.getUUID().equals(l.get(0).objetivo()), "ver las llamadas no queda apuntado a su nombre");
            comprobar(Moderacion.LECTURAS.contains("ver_llamadas"), "ver las llamadas no es una lectura");
        });
        h.succeed();
    }
}
