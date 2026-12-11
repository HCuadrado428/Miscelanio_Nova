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
 * Lo que se trae del móvil de antes (la configuración vieja, con la de las llamadas) y lo que se conserva de él: un solo
 * interruptor de Minegram, las caras de CPM y la marca de pruebas de la configuración. (Las pruebas del canal viejo se
 * fueron con él: las llamadas, lo último que lo usaba, son ya las nuevas, ver {@link LlamadasPruebas}.)
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class MovilAntesPruebas {

    /** Un jugador de mentira, con móvil (en la última casilla) o sin él, que el servidor ya ha visto. */
    private static ServerPlayer jugador(GameTestHelper h, String nombre, boolean conMovil) {
        ServerPlayer j = Pruebas.jugador(h, "viejo_" + nombre);
        j.getInventory().clearContent();
        if (conMovil) j.getInventory().setItem(35, new ItemStack(MovilRegistro.MOVIL.get()));
        Agenda.revisar(j);
        return j;
    }

    private static FriendlyByteBuf buf(Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        escribir.accept(b);
        return b;
    }

    /** Minegram tiene un solo interruptor, el de las apps: el viejo ({@code [movil.minegram] activada}) ya no existe. */
    @GameTest(template = Pruebas.VACIA)
    public static void minegramConUnSoloInterruptor(GameTestHelper h) {
        comprobar(ConfigServidor.claves().contains(Apps.claveActiva("minegram")), "Minegram no tiene su interruptor movil.minegram.activa");
        comprobar(ConfigServidor.SPEC.getSpec().get("movil.minegram.activada") == null, "sigue existiendo el interruptor viejo de Minegram");
        h.succeed();
    }

    // ================================================================== la configuración de antes

    private static final String TOML_VIEJO = """
            [movil]
            max_fotos = 40
            historial_mensajes = 120
            max_chats = 30
            timbre_segundos = 45
            videollamadas = false
            llamadas_sin_limite = true
            distancia_llamadas = 9
            video_fps_v3 = 5
            video_ancho_v3 = 180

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

            [movil.notas_voz]
            max_segundos = 45
            max_bytes = 300000

            [movil.camara]
            flash_deslumbra = false
            video_max_bytes = 900000
            videos_cortos = false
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
        Files.writeString(toml, "[movil.llamadas]\nmax_grupo = 6\n", StandardCharsets.UTF_8);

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
            esperado.put(com.miscelanea.movil.voz.NotasVoz.SEGUNDOS, 45);
            esperado.put(com.miscelanea.movil.voz.NotasVoz.MAX_KB, 293);
            esperado.put(com.miscelanea.movil.fotos.Flash.DESLUMBRA, false);
            // sin vídeos cortos, nadie puede guardar vídeos
            esperado.put(com.miscelanea.movil.fotos.Videos.POR_JUGADOR, 0);
            esperado.put(com.miscelanea.movil.llamadas.Llamadas.SEGUNDOS_TONO, 45);
            esperado.put(com.miscelanea.movil.llamadas.Llamadas.VIDEO, false);
            // una distancia que no llega al mínimo se recorta
            esperado.put(com.miscelanea.movil.llamadas.Llamadas.DISTANCIA, 16);
            comprobar(puesto.equals(esperado), "no se traen los valores que tocan: " + puesto);
            String todo = String.join("\n", lineas);
            for (String no : new String[]{"movil.max_chats", "movil.banco.max_concepto", "movil.linterna.luz_real", "movil.camara.video_max_bytes",
                    "movil.video_fps_v3"})
                comprobar(todo.contains(no + " = ") && lineas.stream().anyMatch(l -> l.contains(no) && l.contains("NO se trae")), "no se dice que " + no + " no se trae");
            for (String igual : new String[]{"movil_max_dia", "movil_max_operacion", "linterna.nivel", "max_fotos", "llamadas_sin_limite", "video_ancho_v3"})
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
            Files.writeString(otra, "[movil.llamadas]\nmax_grupo = 6\n[movil.banco]\nactiva = true\n", StandardCharsets.UTF_8);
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
