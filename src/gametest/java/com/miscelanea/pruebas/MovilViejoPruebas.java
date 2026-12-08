package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.banco.Banco;
import com.miscelanea.banco.Cajero;
import com.miscelanea.movil.Apps;
import com.miscelanea.movil.Caras;
import com.miscelanea.movil.ConfigViejaMovil;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.linterna.Linterna;
import com.miscelanea.movil.viejo.Llamadas;
import com.miscelanea.movil.viejo.MovilRed;
import com.miscelanea.movil.viejo.MovilServidor;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/**
 * Lo que queda del móvil de antes (su canal, la lista de perfiles, las llamadas) con las reglas del nuevo: interruptores
 * de cada app, móvil bloqueado o retenido, vanish. Y lo que se trae de antes: la configuración vieja del móvil. También
 * las caras de CPM y la marca de pruebas de la configuración.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class MovilViejoPruebas {

    /** Un jugador de mentira, con móvil (en la última casilla) o sin él, que el servidor ya ha visto. */
    private static ServerPlayer jugador(GameTestHelper h, String nombre, boolean conMovil) {
        ServerPlayer j = Pruebas.jugador(h, "viejo_" + nombre);
        j.getInventory().clearContent();
        if (conMovil) j.getInventory().setItem(35, new ItemStack(MovilRegistro.MOVIL.get()));
        Agenda.revisar(j);
        MovilServidor.datos(j.server).perfil(j.getUUID(), j.getGameProfile().getName());
        return j;
    }

    private static FriendlyByteBuf buf(Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        escribir.accept(b);
        return b;
    }

    /** Lo que el canal viejo le manda a ese jugador mientras se hace algo: los tipos de paquete y sus datos. */
    private static List<MovilRed.Paquete> capturar(ServerPlayer para, Runnable que) {
        List<MovilRed.Paquete> l = new ArrayList<>();
        BiConsumer<ServerPlayer, MovilRed.Paquete> antes = MovilRed.salida;
        MovilRed.salida = (quien, p) -> {
            if (quien == para) l.add(p);
        };
        try {
            que.run();
        } finally {
            MovilRed.salida = antes;
        }
        return l;
    }

    private static boolean llega(List<MovilRed.Paquete> l, int tipo) {
        return l.stream().anyMatch(p -> p.tipo == tipo);
    }

    private static List<MovilRed.Paquete> pedir(ServerPlayer j, int tipo, Consumer<FriendlyByteBuf> datos) {
        return capturar(j, () -> MovilServidor.recibir(j, tipo, buf(datos)));
    }

    // ================================================================== el canal viejo

    /**
     * El canal viejo atiende con las reglas del nuevo: sin móvil, con el móvil bloqueado o retenido, o con su app
     * apagada, no se atiende nada; colgar, dejar de compartir, dejar la pose y la foto de un marco, siempre.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void canalViejoConLasReglasDelNuevo(GameTestHelper h) {
        ServerPlayer j = jugador(h, "canal_ana", true), sin = jugador(h, "canal_beto", false);
        comprobar(llega(pedir(j, MovilRed.C_SYNC, b -> {}), MovilRed.S_SYNC), "con móvil no se atiende el canal viejo");
        comprobar(pedir(sin, MovilRed.C_SYNC, b -> {}).isEmpty(), "sin móvil se atiende el canal viejo");
        comprobar(llega(pedir(j, MovilRed.C_FOTOS, b -> {}), MovilRed.S_FOTOS), "con la app Fotos encendida no se atiende la galería");
        MovilDePrueba.conOpcion(Apps.claveActiva("fotos"), false,
                () -> comprobar(pedir(j, MovilRed.C_FOTOS, b -> {}).isEmpty(), "con la app Fotos apagada se atiende la galería"));

        // bloqueado o retenido por un admin: nada
        Predicate<ServerPlayer> bloqueadoAntes = com.miscelanea.movil.red.MovilRed.CANAL.bloqueado, retenidoAntes = com.miscelanea.movil.red.MovilRed.retenido;
        try {
            com.miscelanea.movil.red.MovilRed.bloquear(x -> x == j);
            comprobar(pedir(j, MovilRed.C_SYNC, b -> {}).isEmpty() && pedir(j, MovilRed.C_FOTOS, b -> {}).isEmpty(), "con el móvil bloqueado se atiende el canal viejo");
            com.miscelanea.movil.red.MovilRed.CANAL.bloqueado = bloqueadoAntes;
            com.miscelanea.movil.red.MovilRed.retenido = retenidoAntes.or(x -> x == j);
            comprobar(pedir(j, MovilRed.C_SYNC, b -> {}).isEmpty() && pedir(j, MovilRed.C_FOTOS, b -> {}).isEmpty(), "con el móvil retenido se atiende el canal viejo");
            // lo que solo para algo se atiende igual
            comprobar(MovilServidor.seAtiende(j, MovilRed.C_COLGAR, buf(b -> {})) && MovilServidor.seAtiende(j, MovilRed.C_UBI_PARAR, buf(b -> {})),
                    "con el móvil retenido no se puede colgar");
        } finally {
            com.miscelanea.movil.red.MovilRed.CANAL.bloqueado = bloqueadoAntes;
            com.miscelanea.movil.red.MovilRed.retenido = retenidoAntes;
        }

        // sin móvil: colgar, dejar la pose y la foto de un marco sí; lo demás no
        comprobar(MovilServidor.seAtiende(sin, MovilRed.C_COLGAR, buf(b -> {})), "sin móvil no se puede colgar");
        comprobar(MovilServidor.seAtiende(sin, MovilRed.C_POSE, buf(b -> b.writeByte(MovilRed.POSE_NADA))), "sin móvil no se puede dejar la pose");
        comprobar(!MovilServidor.seAtiende(sin, MovilRed.C_POSE, buf(b -> b.writeByte(MovilRed.POSE_MIRAR))), "sin móvil se puede poner la pose de mirarlo");
        comprobar(MovilServidor.seAtiende(sin, MovilRed.C_FOTO_PEDIR, buf(b -> {
            b.writeByte(MovilRed.FOTO_ADJUNTA);
            b.writeVarInt(1);
        })), "sin móvil no se ve la foto de un marco");
        comprobar(!MovilServidor.seAtiende(sin, MovilRed.C_FOTO_PEDIR, buf(b -> {
            b.writeByte(MovilRed.FOTO_PROPIA);
            b.writeVarInt(1);
        })), "sin móvil se ve la galería");
        for (int tipo : new int[]{MovilRed.C_LLAMAR, MovilRed.C_CONTESTAR, MovilRed.C_FOTO_SUBIR, MovilRed.C_MG_FEED, MovilRed.C_UBI_COMPARTIR, MovilRed.C_FLASH})
            comprobar(!MovilServidor.seAtiende(sin, tipo, buf(b -> b.writeByte(0))), "sin móvil se atiende el paquete " + tipo);

        // cada paquete, con su app
        Object[][] deApp = {{MovilRed.C_LLAMAR, "llamadas"}, {MovilRed.C_CONTESTAR, "llamadas"}, {MovilRed.C_VIDEO, "llamadas"},
                {MovilRed.C_FOTO_SUBIR, "camara"}, {MovilRed.C_FLASH, "camara"}, {MovilRed.C_CLIP_TROZO, "camara"},
                {MovilRed.C_FOTOS, "fotos"}, {MovilRed.C_FOTO_BORRAR, "fotos"}, {MovilRed.C_MG_FEED, "minegram"},
                {MovilRed.C_MG_PUBLICAR, "minegram"}, {MovilRed.C_UBI_COMPARTIR, "mapa"}};
        for (Object[] par : deApp) {
            int tipo = (Integer) par[0];
            comprobar(MovilServidor.seAtiende(j, tipo, buf(b -> b.writeByte(0))), "con su app encendida no se atiende el paquete " + tipo);
            MovilDePrueba.conOpcion(Apps.claveActiva((String) par[1]), false,
                    () -> comprobar(!MovilServidor.seAtiende(j, tipo, buf(b -> b.writeByte(0))), "con la app " + par[1] + " apagada se atiende el paquete " + tipo));
        }
        MovilDePrueba.conOpcion(Apps.claveActiva("minegram"), false, () -> comprobar(!MovilServidor.seAtiende(j, MovilRed.C_FOTO_PEDIR, buf(b -> {
            b.writeByte(MovilRed.FOTO_MINEGRAM);
            b.writeVarInt(1);
        })), "con Minegram apagado se ven sus fotos"));
        comprobar(!MovilServidor.seAtiende(j, 99, buf(b -> {})) && !MovilServidor.seAtiende(j, MovilRed.C_BANCO, buf(b -> {})),
                "se atiende un paquete que ya no existe");
        h.succeed();
    }

    /** Minegram tiene un solo interruptor, el de las apps: el viejo ({@code [movil.minegram] activada}) ya no existe. */
    @GameTest(template = Pruebas.VACIA)
    public static void minegramConUnSoloInterruptor(GameTestHelper h) {
        ServerPlayer j = jugador(h, "mg_ana", true);
        comprobar(ConfigServidor.claves().contains(Apps.claveActiva("minegram")), "Minegram no tiene su interruptor movil.minegram.activa");
        comprobar(ConfigServidor.SPEC.getSpec().get("movil.minegram.activada") == null, "sigue existiendo el interruptor viejo de Minegram");
        // el móvil viejo se entera por el interruptor nuevo (lo manda en su sync)
        MovilDePrueba.conOpcion(Apps.claveActiva("minegram"), false, () -> {
            List<MovilRed.Paquete> l = pedir(j, MovilRed.C_SYNC, b -> {});
            comprobar(!sync(l).minegram, "con Minegram apagado el móvil viejo lo enseña");
        });
        comprobar(sync(pedir(j, MovilRed.C_SYNC, b -> {})).minegram, "con Minegram encendido el móvil viejo no lo enseña");
        h.succeed();
    }

    // ================================================================== el vanish por el móvil viejo

    private static final class Sync {
        final Map<UUID, Boolean> conectados = new LinkedHashMap<>();
        boolean minegram;
    }

    /** Lee el {@code S_SYNC} del móvil viejo: la lista de perfiles (con si se le ve conectado) y si Minegram está. */
    private static Sync sync(List<MovilRed.Paquete> l) {
        MovilRed.Paquete p = null;
        for (MovilRed.Paquete x : l) if (x.tipo == MovilRed.S_SYNC) p = x;
        comprobar(p != null, "no llega el sync del móvil viejo");
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.wrappedBuffer(p.datos));
        Sync s = new Sync();
        b.readUtf();
        b.readBoolean();
        b.readByte();
        b.readByte();
        b.readInt();
        b.readBoolean();
        b.readBoolean();
        int n = b.readVarInt();
        for (int i = 0; i < n; i++) {
            UUID id = b.readUUID();
            b.readUtf();
            b.readUtf();
            s.conectados.put(id, b.readBoolean());
            b.readByte();
        }
        int chats = b.readVarInt();
        comprobar(chats == 0, "el móvil viejo manda chats");
        int llamadas = b.readVarInt();
        for (int i = 0; i < llamadas; i++) {
            b.readUUID();
            b.readUtf();
            b.readLong();
            b.readByte();
            b.readVarInt();
            b.readBoolean();
        }
        b.readBoolean();
        b.readVarInt();
        b.readVarInt();
        s.minegram = b.readBoolean();
        return s;
    }

    /**
     * La lista de perfiles del móvil viejo solo enseña a quien lleva móvil, y a quien está en vanish como desconectado.
     * Llamar a alguien en vanish, a quien no lleva móvil o lo tiene retenido acaba igual que llamar a un desconectado.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void vanishPorElMovilViejo(GameTestHelper h) {
        ServerPlayer yo = jugador(h, "van_yo", true), vecino = jugador(h, "van_vecino", true), admin = jugador(h, "van_admin", true),
                sin = jugador(h, "van_sin", false);
        Predicate<UUID> comoAntes = Agenda.comoDesconectado;
        BiPredicate<ServerPlayer, UUID> verAntes = Agenda.verConectado;
        Predicate<ServerPlayer> retenidoAntes = com.miscelanea.movil.red.MovilRed.retenido, bloqueadoAntes = com.miscelanea.movil.red.MovilRed.CANAL.bloqueado;
        // el gancho del vanish, puesto a mano (como lo pondrá el panel de admins)
        Agenda.comoDesconectado = comoAntes.or(u -> u.equals(admin.getUUID()));
        try {
            Sync s = sync(pedir(yo, MovilRed.C_SYNC, b -> {}));
            comprobar(Boolean.TRUE.equals(s.conectados.get(vecino.getUUID())), "el vecino no sale conectado");
            comprobar(Boolean.FALSE.equals(s.conectados.get(admin.getUUID())), "el admin en vanish no sale como desconectado: " + s.conectados.get(admin.getUUID()));
            comprobar(!s.conectados.containsKey(sin.getUUID()), "sale quien no lleva móvil");
            comprobar(!s.conectados.containsKey(yo.getUUID()), "sale uno mismo");

            comprobar(Llamadas.alcanzable(yo, vecino.getUUID()) == vecino, "no se puede llamar al vecino");
            comprobar(Llamadas.alcanzable(yo, admin.getUUID()) == null, "se puede llamar a un admin en vanish");
            comprobar(Llamadas.alcanzable(yo, sin.getUUID()) == null, "se puede llamar a quien no lleva móvil");
            comprobar(Llamadas.alcanzable(yo, UUID.nameUUIDFromBytes("viejo_nadie".getBytes())) == null, "se puede llamar a quien no está");
            comprobar(Llamadas.alcanzable(yo, yo.getUUID()) == null, "uno se puede llamar a sí mismo");

            // el otro gancho del vanish (quién ve a quién), también
            Agenda.comoDesconectado = comoAntes;
            Agenda.verConectado = verAntes.and((para, quien) -> !quien.equals(vecino.getUUID()));
            comprobar(Boolean.FALSE.equals(sync(pedir(yo, MovilRed.C_SYNC, b -> {})).conectados.get(vecino.getUUID())), "con verConectado el vecino sale conectado");
            comprobar(Llamadas.alcanzable(yo, vecino.getUUID()) == null, "se puede llamar a quien no se ve conectado");
            Agenda.verConectado = verAntes;

            // retenido o bloqueado: no le entra la llamada
            com.miscelanea.movil.red.MovilRed.retenido = retenidoAntes.or(x -> x == vecino);
            comprobar(Llamadas.alcanzable(yo, vecino.getUUID()) == null, "a quien tiene el móvil retenido le entra la llamada");
            com.miscelanea.movil.red.MovilRed.retenido = retenidoAntes;
            com.miscelanea.movil.red.MovilRed.bloquear(x -> x == vecino);
            comprobar(Llamadas.alcanzable(yo, vecino.getUUID()) == null, "a quien tiene el móvil bloqueado le entra la llamada");
        } finally {
            Agenda.comoDesconectado = comoAntes;
            Agenda.verConectado = verAntes;
            com.miscelanea.movil.red.MovilRed.retenido = retenidoAntes;
            com.miscelanea.movil.red.MovilRed.CANAL.bloqueado = bloqueadoAntes;
        }
        h.succeed();
    }

    // ================================================================== la configuración de antes

    private static final String TOML_VIEJO = """
            [movil]
            max_fotos = 40
            historial_mensajes = 120
            max_chats = 30

            [movil.minegram]
            activada = false
            max_pie = 150

            [movil.banco]
            activado = false
            enviar_objetos = false
            movil_max_operacion = 81
            movil_max_dia = 729
            precio_ficha = 15
            max_transferencia = 2000000000
            max_concepto = 30

            [movil.linterna]
            luz_real = false
            nivel = 12
            alcance = 24
            """;

    /**
     * La configuración del móvil de antes se copia antes de que Forge la corrija, y luego sus valores (los que el admin
     * había cambiado) pasan a las claves nuevas, una sola vez; lo que ya no existe se dice en el registro.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void configuracionViejaSeTrae(GameTestHelper h) throws Exception {
        Path toml = Files.createTempDirectory("miscelanea-config-vieja").resolve("miscelanea-server.toml");
        Files.writeString(toml, TOML_VIEJO, StandardCharsets.UTF_8);
        comprobar(ConfigViejaMovil.copiarSiHaceFalta(toml) && Files.readString(ConfigViejaMovil.copia(toml)).equals(TOML_VIEJO),
                "no se copia la configuración vieja tal cual");
        comprobar(!ConfigViejaMovil.copiarSiHaceFalta(toml), "se copia dos veces");
        // Forge la corrige al cargarla: las claves viejas desaparecen del archivo
        Files.writeString(toml, "[movil]\nmax_fotos = 40\n", StandardCharsets.UTF_8);

        Map<String, Object> puesto = new LinkedHashMap<>();
        List<String> lineas = new ArrayList<>();
        Consumer<String> antes = ConfigViejaMovil.registro;
        ConfigViejaMovil.registro = lineas::add;
        try {
            List<String> dicho = ConfigViejaMovil.traer(toml, (clave, valor) -> ConfigServidor.vale(clave, valor) && puesto.put(clave, valor) == null);
            comprobar(dicho.equals(lineas), "no se apunta en el registro lo que se trae");
            Map<String, Object> esperado = new LinkedHashMap<>();
            esperado.put(Chats.HISTORIAL, 120);
            esperado.put(Apps.claveActiva("minegram"), false);
            esperado.put(Apps.claveActiva("banco"), false);
            esperado.put(Banco.OBJETOS, false);
            esperado.put(Cajero.PRECIO_FICHA, 15);
            esperado.put(Banco.MAX_BIZUM, 1000000000);
            esperado.put(Linterna.ALCANCE, 24);
            comprobar(puesto.equals(esperado), "no se traen los valores que tocan: " + puesto);
            String todo = String.join("\n", lineas);
            for (String no : new String[]{"movil.max_chats", "movil.banco.max_concepto", "movil.linterna.luz_real"})
                comprobar(todo.contains(no + " = ") && lineas.stream().anyMatch(l -> l.contains(no) && l.contains("NO se trae")), "no se dice que " + no + " no se trae");
            for (String igual : new String[]{"movil_max_dia", "movil_max_operacion", "linterna.nivel", "max_fotos"})
                comprobar(!todo.contains(igual), "se habla de " + igual + ", que estaba como venía de fábrica");
            comprobar(Files.isRegularFile(ConfigViejaMovil.marca(toml)), "no queda la marca");

            // una sola vez: ni se vuelve a traer ni se vuelve a copiar
            lineas.clear();
            puesto.clear();
            comprobar(ConfigViejaMovil.traer(toml, (c, v) -> puesto.put(c, v) == null).isEmpty() && puesto.isEmpty() && lineas.isEmpty(), "se trae dos veces");
            Files.writeString(toml, TOML_VIEJO, StandardCharsets.UTF_8);
            comprobar(!ConfigViejaMovil.copiarSiHaceFalta(toml), "con la marca se vuelve a copiar");

            // una configuración sin nada del móvil de antes no se copia
            Path otra = Files.createTempDirectory("miscelanea-config-nueva").resolve("miscelanea-server.toml");
            Files.writeString(otra, "[movil]\nmax_fotos = 40\n[movil.banco]\nactiva = true\n", StandardCharsets.UTF_8);
            comprobar(!ConfigViejaMovil.copiarSiHaceFalta(otra) && !Files.exists(ConfigViejaMovil.copia(otra)), "se copia una configuración sin nada viejo");
            comprobar(ConfigViejaMovil.traer(otra, (c, v) -> true).isEmpty(), "sin copia se trae algo");
        } finally {
            ConfigViejaMovil.registro = antes;
        }
        // lo que no vale en la clave nueva no se pone
        comprobar(!ConfigServidor.vale(Linterna.ALCANCE, 99) && !ConfigServidor.vale(Banco.OBJETOS, 3) && ConfigServidor.vale(Banco.OBJETOS, true),
                "la configuración admite valores que no valen");
        h.succeed();
    }

    /** {@code ConfigServidor.fijar} solo funciona con la marca de pruebas: en un servidor de verdad no cambia nada. */
    @GameTest(template = Pruebas.VACIA)
    public static void fijarSoloEnPruebas(GameTestHelper h) {
        comprobar(ConfigServidor.enPruebas(), "el servidor de las pruebas no tiene la marca de pruebas");
        String antes = System.getProperty("forge.enabledGameTestNamespaces");
        try {
            System.setProperty("forge.enabledGameTestNamespaces", "otro_mod");
            comprobar(!ConfigServidor.enPruebas() && !ConfigServidor.fijar(Banco.OBJETOS, false), "sin la marca de pruebas se puede fijar una opción");
            comprobar(ConfigServidor.bool(Banco.OBJETOS), "sin la marca de pruebas ha cambiado la opción");
        } finally {
            if (antes == null) System.clearProperty("forge.enabledGameTestNamespaces");
            else System.setProperty("forge.enabledGameTestNamespaces", antes);
        }
        MovilDePrueba.conOpcion(Banco.OBJETOS, false, () -> comprobar(!ConfigServidor.bool(Banco.OBJETOS), "con la marca de pruebas no se fija"));
        h.succeed();
    }

    // ================================================================== caras

    /** Un PNG de 64×64 (solo la cabecera y lo justo: el servidor no mira más). */
    private static byte[] png(int relleno) {
        byte[] b = new byte[48];
        byte[] cabecera = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13, 'I', 'H', 'D', 'R', 0, 0, 0, 64, 0, 0, 0, 64};
        System.arraycopy(cabecera, 0, b, 0, cabecera.length);
        b[40] = (byte) relleno;
        return b;
    }

    private static byte[] caraQueLlega(ServerPlayer j, UUID de) {
        List<MovilDePrueba.Envio> enviado = MovilDePrueba.capturar(com.miscelanea.movil.red.MovilRed.CANAL,
                () -> com.miscelanea.movil.red.MovilRed.despachar(j, Caras.GRUPO, "pedir", buf(b -> {
                    b.writeVarInt(1);
                    b.writeUUID(de);
                })));
        for (MovilDePrueba.Envio e : enviado)
            if (e.es(j, Caras.GRUPO, "cara")) {
                comprobar(e.datos().readUUID().equals(de), "llega la cara de otro");
                return e.datos().readByteArray();
            }
        throw new net.minecraft.gametest.framework.GameTestAssertException("al pedir una cara no llega nada");
    }

    /**
     * Las caras solo se dan de gente de tu agenda o de tus chats (de los demás, la respuesta de «no tiene»), respetando
     * el vanish; y subirlas tiene tope de frecuencia aunque lo que se suba no valga.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void carasSoloDeTuGente(GameTestHelper h) {
        ServerPlayer yo = jugador(h, "cara_yo", true), amigo = jugador(h, "cara_amigo", true), excontacto = jugador(h, "cara_ex", true),
                extrano = jugador(h, "cara_extrano", false);
        MinecraftServer s = yo.server;
        for (ServerPlayer j : new ServerPlayer[]{amigo, excontacto, extrano}) comprobar(Caras.subir(j, png(j.getId() & 0x7F)), "no se sube la cara de " + j.getGameProfile().getName());
        // un chat con quien luego suelta el móvil
        Chat c = Chats.abrirPrivado(yo, excontacto.getUUID());
        comprobar(c != null, "no se abre el chat");
        Chats.enviar(yo, c.id, "hola");
        excontacto.getInventory().clearContent();
        Agenda.revisar(excontacto);
        comprobar(!Agenda.conMovil(s, excontacto.getUUID()), "quien ha soltado el móvil sigue en la agenda");

        caraQueLlega(yo, yo.getUUID());
        comprobar(caraQueLlega(yo, amigo.getUUID()).length > 0, "no llega la cara de alguien de la agenda");
        comprobar(caraQueLlega(yo, excontacto.getUUID()).length > 0, "no llega la cara de alguien de un chat");
        comprobar(caraQueLlega(yo, extrano.getUUID()).length == 0, "llega la cara de alguien que no está en la agenda ni en los chats");

        // vanish: quien entra en vanish sin móvil apuntado y luego lo coge no sale en la agenda: su cara tampoco
        Predicate<UUID> comoAntes = Agenda.comoDesconectado;
        Agenda.comoDesconectado = comoAntes.or(u -> u.equals(extrano.getUUID()));
        try {
            extrano.getInventory().setItem(35, new ItemStack(MovilRegistro.MOVIL.get()));
            Agenda.revisar(extrano);
            comprobar(caraQueLlega(yo, extrano.getUUID()).length == 0, "en vanish, coger el móvil enseña su cara a todos");
        } finally {
            Agenda.comoDesconectado = comoAntes;
        }

        // el tope de subir cuenta cada intento, valga o no
        ServerPlayer nuevo = jugador(h, "cara_nuevo", true);
        comprobar(!Caras.subir(nuevo, new byte[]{1, 2, 3}), "se acepta una cara que no es un PNG");
        comprobar(!Caras.subir(nuevo, png(5)), "justo después de un intento que no vale se acepta otro");
        h.succeed();
    }
}
