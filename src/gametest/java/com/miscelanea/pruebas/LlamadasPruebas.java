package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.movil.Apps;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.MovilRegistro;
import com.miscelanea.movil.PoseMovil;
import com.miscelanea.movil.apps.Ajustes;
import com.miscelanea.movil.chats.Agenda;
import com.miscelanea.movil.chats.Chat;
import com.miscelanea.movil.chats.Chats;
import com.miscelanea.movil.chats.DatosChats;
import com.miscelanea.movil.chats.Mensaje;
import com.miscelanea.movil.datos.DatosMovil;
import com.miscelanea.movil.fotos.Imagenes;
import com.miscelanea.movil.llamadas.Cara;
import com.miscelanea.movil.llamadas.EstadoLlamada;
import com.miscelanea.movil.llamadas.ImportarHistorial;
import com.miscelanea.movil.llamadas.Jpeg;
import com.miscelanea.movil.llamadas.Llamada;
import com.miscelanea.movil.llamadas.Llamadas;
import com.miscelanea.movil.llamadas.TopeBytes;
import com.miscelanea.movil.llamadas.Voz;
import com.miscelanea.movil.red.MovilRed;
import com.miscelanea.pruebas.MovilDePrueba.Envio;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * Las llamadas del móvil (traídas de Nova 3), en el servidor: llamar, coger, colgar, ocupado, perdida, las reglas (sin
 * móvil, vanish, moderación), a quién se reenvía la voz y el vídeo (solo a los de la llamada), el tope de bytes y lo que
 * se arregló en la revisión de Nova 3 (grupos, vanish, spam, canal atascado). Y lo que se conserva de Miscelánea: el tono
 * de cada contacto y el silencio, la cobertura, el interruptor de las videollamadas, el historial de antes y la pose de
 * mirar el móvil.
 */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class LlamadasPruebas {

    private static void comprobar(boolean condicion, String mensaje) {
        if (!condicion) throw new GameTestAssertException(mensaje);
    }

    private static UUID id(String nombre) {
        return UUID.nameUUIDFromBytes(nombre.getBytes());
    }

    private static ServerPlayer jugador(GameTestHelper h, String nombre, boolean conMovil) {
        ServerPlayer j = FakePlayerFactory.get(h.getLevel(), new GameProfile(id(nombre), nombre));
        j.getInventory().clearContent();
        if (conMovil) j.getInventory().setItem(0, new ItemStack(MovilRegistro.MOVIL.get()));
        Agenda.revisar(j);
        return j;
    }

    private static ServerPlayer jugador(GameTestHelper h, String nombre) {
        return jugador(h, nombre, true);
    }

    private static FriendlyByteBuf buf(Consumer<FriendlyByteBuf> escribir) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        escribir.accept(b);
        return b;
    }

    private static boolean es(Envio e, ServerPlayer j, String tipo) {
        return e.es(j, "llamadas", tipo);
    }

    private static List<Envio> capturar(Runnable que) {
        return MovilDePrueba.capturar(MovilRed.CANAL, que);
    }

    private static FriendlyByteBuf ultimo(List<Envio> enviado, ServerPlayer j, String tipo) {
        for (int i = enviado.size() - 1; i >= 0; i--)
            if (es(enviado.get(i), j, tipo)) return new FriendlyByteBuf(enviado.get(i).datos().copy());
        return null;
    }

    private static long cuantos(List<Envio> enviado, ServerPlayer j, String tipo) {
        return enviado.stream().filter(e -> es(e, j, tipo)).count();
    }

    /** El motivo del último «fin» que le ha llegado a ese jugador, o -1. */
    private static int fin(List<Envio> enviado, ServerPlayer j) {
        FriendlyByteBuf b = ultimo(enviado, j, "fin");
        return b == null ? -1 : b.readVarInt();
    }

    private static EstadoLlamada estado(List<Envio> enviado, ServerPlayer j) {
        FriendlyByteBuf b = ultimo(enviado, j, "estado");
        return b == null ? null : EstadoLlamada.leer(b);
    }

    private static boolean pedir(ServerPlayer j, String accion, Consumer<FriendlyByteBuf> escribir) {
        return MovilRed.despachar(j, "llamadas", accion, buf(escribir));
    }

    private static boolean pedirLlamar(ServerPlayer a, ServerPlayer b, boolean video) {
        return pedir(a, "llamar", x -> {
            x.writeUUID(b.getUUID());
            x.writeBoolean(video);
        });
    }

    /** a llama a b y b la coge. */
    private static Llamada enLlamada(ServerPlayer a, ServerPlayer b) {
        Llamada l = Llamadas.llamar(a, b.getUUID(), false);
        comprobar(l != null, "no empieza la llamada de " + a.getGameProfile().getName());
        comprobar(Llamadas.coger(b), "no se puede coger");
        return l;
    }

    /** Un JPEG de verdad: cuadros de 8×8 de colores al azar (ocupa algo, pero no tanto como el ruido puro). */
    private static byte[] jpeg(int w, int h, long semilla) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Random r = new Random(semilla);
        int[] colores = new int[((w + 7) / 8) * ((h + 7) / 8)];
        for (int i = 0; i < colores.length; i++) colores[i] = r.nextInt(0xFFFFFF);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) img.setRGB(x, y, colores[(y / 8) * ((w + 7) / 8) + x / 8]);
        return Imagenes.jpeg(img, 0.7F);
    }

    private static void conOpcion(String clave, int valor, Runnable que) {
        MovilDePrueba.conOpcion(clave, valor, que);
    }

    private static CompoundTag ultimaDelHistorial(GameTestHelper h, ServerPlayer j) {
        ListTag l = Llamadas.historial(h.getLevel().getServer(), j.getUUID());
        return l.isEmpty() ? null : l.getCompound(0);
    }

    // ------------------------------------------------------------------ llamar, coger, colgar

    @GameTest(template = Pruebas.VACIA)
    public static void llamarCogerYColgar(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tll_ana"), b = jugador(h, "tll_beto");
        List<Envio> alLlamar = capturar(() -> comprobar(pedirLlamar(a, b, false), "llamar no se atiende"));
        EstadoLlamada eb = estado(alLlamar, b), ea = estado(alLlamar, a);
        comprobar(eb != null && ea != null, "al llamar no les llega el estado a los dos");
        comprobar(eb.persona(b.getUUID()).estado() == Llamada.SONANDO && eb.nombre().equals("tll_ana") && eb.msEnCurso() < 0,
                "a quien recibe no le sale sonando la llamada de ll_ana");
        comprobar(ea.nombre().equals("tll_beto"), "quien llama no ve a quién llama");
        comprobar(Voz.destinos(a.getUUID()).isEmpty(), "la voz pasa antes de cogerla");

        List<Envio> alCoger = capturar(() -> comprobar(pedir(b, "coger", x -> {}), "coger no se atiende"));
        EstadoLlamada en = estado(alCoger, a);
        comprobar(en != null && en.persona(b.getUUID()).estado() == Llamada.DENTRO && en.msEnCurso() >= 0, "al cogerla no está en curso");
        comprobar(Voz.destinos(a.getUUID()).equals(Set.of(b.getUUID())) && Voz.destinos(b.getUUID()).equals(Set.of(a.getUUID())),
                "la voz no va del uno al otro");
        comprobar(Voz.quitarCopia(a.getUUID(), b.getUUID()), "si están al lado lo oiría dos veces");

        List<Envio> alColgar = capturar(() -> comprobar(pedir(a, "colgar", x -> {}), "colgar no se atiende"));
        comprobar(fin(alColgar, a) == Llamadas.FIN_COLGADA && fin(alColgar, b) == Llamadas.FIN_COLGADA, "al colgar no les llega el fin");
        comprobar(!Llamadas.ocupado(a.getUUID()) && !Llamadas.ocupado(b.getUUID()), "siguen en llamada después de colgar");
        comprobar(Voz.destinos(a.getUUID()).isEmpty() && Voz.destinos(b.getUUID()).isEmpty(), "la voz sigue pasando después de colgar");
        CompoundTag ha = ultimaDelHistorial(h, a), hb = ultimaDelHistorial(h, b);
        comprobar(ha != null && ha.getByte("t") == Llamadas.HECHA && ha.getUUID("o").equals(b.getUUID()), "en el historial de quien llama no está la hecha");
        comprobar(hb != null && hb.getByte("t") == Llamadas.RECIBIDA && hb.getUUID("o").equals(a.getUUID()), "en el historial de quien recibe no está la recibida");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void rechazar(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tre_ana"), b = jugador(h, "tre_beto");
        Llamadas.llamar(a, b.getUUID(), true);
        List<Envio> e = capturar(() -> Llamadas.colgar(b));
        comprobar(fin(e, a) == Llamadas.FIN_RECHAZADA, "a quien llama no le dice que la han rechazado");
        comprobar(!Llamadas.ocupado(a.getUUID()) && !Llamadas.ocupado(b.getUUID()), "la llamada rechazada sigue");
        CompoundTag hb = ultimaDelHistorial(h, b);
        comprobar(hb != null && hb.getByte("t") == Llamadas.PERDIDA && hb.getBoolean("v"), "la rechazada no queda en el historial");
        comprobar(Llamadas.sinVer(h.getLevel().getServer(), b.getUUID()) == 0, "la que he rechazado yo cuenta como perdida sin ver");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void ocupado(GameTestHelper h) {
        ServerPlayer a = jugador(h, "toc_ana"), b = jugador(h, "toc_beto"), c = jugador(h, "toc_carla");
        enLlamada(b, c);
        List<Envio> e = capturar(() -> comprobar(Llamadas.llamar(a, b.getUUID(), false) == null, "se puede llamar a quien ya está hablando"));
        comprobar(fin(e, a) == Llamadas.FIN_OCUPADO, "no da ocupado");
        comprobar(cuantos(e, b, "estado") == 0 && cuantos(e, c, "estado") == 0, "la llamada en curso se entera");
        comprobar(Llamadas.de(b.getUUID()) == Llamadas.de(c.getUUID()), "la llamada en curso se ha roto");
        CompoundTag hb = ultimaDelHistorial(h, b);
        comprobar(hb != null && hb.getByte("t") == Llamadas.PERDIDA && Llamadas.sinVer(h.getLevel().getServer(), b.getUUID()) >= 1,
                "a quien estaba ocupado no le queda como perdida");
        // y quien ya está en una no puede hacer otra
        comprobar(Llamadas.llamar(b, a.getUUID(), false) == null, "desde una llamada se puede empezar otra");
        Llamadas.colgar(b);
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void perdidaALos30Segundos(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tpe_ana"), b = jugador(h, "tpe_beto");
        // la perdida solo se escribe en un chat que ya existe
        comprobar(Chats.abrirPrivado(a, b.getUUID()) != null, "no se abre el chat");
        Llamada l = Llamadas.llamar(a, b.getUUID(), false);
        comprobar(l != null, "no suena");
        // a los 29 s sigue sonando
        Llamadas.caducar(h.getLevel().getServer(), l, l.creada + 29_000L);
        comprobar(Llamadas.ocupado(b.getUUID()), "se corta antes de tiempo");
        List<Envio> e = capturar(() -> Llamadas.caducar(h.getLevel().getServer(), l, l.creada + 30_000L));
        comprobar(fin(e, a) == Llamadas.FIN_SIN_RESPUESTA && fin(e, b) == Llamadas.FIN_PERDIDA, "a los 30 s no se da por perdida");
        comprobar(!Llamadas.ocupado(a.getUUID()) && !Llamadas.ocupado(b.getUUID()), "sigue sonando");
        comprobar(Llamadas.sinVer(h.getLevel().getServer(), b.getUUID()) == 1, "no cuenta como perdida sin ver");
        Chat c = DatosChats.de(h.getLevel().getServer()).privado(a.getUUID(), b.getUUID());
        Mensaje m = c == null ? null : c.ultimo();
        comprobar(m != null && m.autor().equals(a.getUUID()) && m.tipoAdjunto().equals("llamada") && !m.adjunto().getBoolean("video"),
                "en el chat no queda la llamada perdida");
        // al mirarla deja de contar
        comprobar(pedir(b, "visto", x -> {}), "visto no se atiende");
        comprobar(Llamadas.sinVer(h.getLevel().getServer(), b.getUUID()) == 0, "después de mirarla sigue sin ver");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void quienLlamaCuelgaAntes(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tqc_ana"), b = jugador(h, "tqc_beto");
        Llamadas.llamar(a, b.getUUID(), false);
        List<Envio> e = capturar(() -> Llamadas.colgar(a));
        comprobar(fin(e, a) == Llamadas.FIN_COLGADA && fin(e, b) == Llamadas.FIN_PERDIDA, "al cancelar no se avisa bien");
        comprobar(ultimaDelHistorial(h, b).getByte("t") == Llamadas.PERDIDA, "a quien le sonaba no le queda como perdida");
        h.succeed();
    }

    // ------------------------------------------------------------------ las reglas

    @GameTest(template = Pruebas.VACIA)
    public static void sinMovil(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tsm_ana"), b = jugador(h, "tsm_beto", false), c = jugador(h, "tsm_carla");
        // sin móvil no se recibe
        List<Envio> e = capturar(() -> comprobar(Llamadas.llamar(a, b.getUUID(), false) == null, "se puede llamar a quien no lleva móvil"));
        comprobar(fin(e, a) == Llamadas.FIN_NO_DISPONIBLE, "no da no disponible");
        // sin móvil no se llama (ni por la red)
        comprobar(!pedirLlamar(b, a, false) && Llamadas.llamar(b, a.getUUID(), false) == null, "se puede llamar sin móvil");
        // perder el móvil en mitad de una llamada la corta
        enLlamada(a, c);
        c.getInventory().clearContent();
        List<Envio> corte = capturar(() -> comprobar(Llamadas.revisar(c), "sin móvil sigue en la llamada"));
        comprobar(fin(corte, a) == Llamadas.FIN_CORTADA && !Llamadas.ocupado(a.getUUID()), "a la otra persona no se le corta");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void vanishComoLosChats(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tva_ana"), admin = jugador(h, "tva_admin"), b = jugador(h, "tva_beto"), c = jugador(h, "tva_carla");
        BiPredicate<ServerPlayer, UUID> antes = Chats.permisoAbrir;
        // como el vanish: nadie le abre chat al admin, él sí puede
        Chats.permisoAbrir = antes.and((quien, aQuien) -> !aQuien.equals(admin.getUUID()));
        try {
            List<Envio> e = capturar(() -> comprobar(Llamadas.llamar(a, admin.getUUID(), false) == null, "se puede llamar a un admin en vanish"));
            comprobar(fin(e, a) == Llamadas.FIN_NO_DISPONIBLE, "no da lo mismo que a un desconectado");
            comprobar(cuantos(e, admin, "estado") == 0, "al admin le llega la llamada");
            // él sí puede llamar
            comprobar(Llamadas.llamar(admin, b.getUUID(), false) != null, "el admin en vanish no puede llamar");
            Llamadas.colgar(admin);
            // con un chat suyo con alguien, ese alguien sí le puede llamar
            comprobar(Chats.abrirPrivado(admin, a.getUUID()) != null, "el admin no puede abrir chat");
            comprobar(Llamadas.llamar(a, admin.getUUID(), false) != null, "con chat con el admin no se le puede llamar");
            Llamadas.colgar(a);
            // (a b le ha llamado él: le queda la perdida en un chat con él; a c, no)
            comprobar(Llamadas.llamar(c, admin.getUUID(), false) == null, "sin chat con el admin se le puede llamar");
        } finally {
            Chats.permisoAbrir = antes;
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void moderacionSilencioYRetenido(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tmo_ana"), b = jugador(h, "tmo_beto"), c = jugador(h, "tmo_carla");
        Predicate<ServerPlayer> antes = Llamadas.puedeUsar;
        UUID[] castigado = {b.getUUID()};
        Llamadas.puedeUsar = antes.and(j -> !j.getUUID().equals(castigado[0]));
        try {
            List<Envio> e = capturar(() -> comprobar(Llamadas.llamar(a, b.getUUID(), false) == null, "se puede llamar a un castigado"));
            comprobar(fin(e, a) == Llamadas.FIN_NO_DISPONIBLE, "no da no disponible");
            comprobar(Llamadas.llamar(b, a.getUUID(), false) == null, "un castigado puede llamar");
            // castigado en mitad de una llamada: se le corta
            castigado[0] = null;
            enLlamada(a, b);
            castigado[0] = b.getUUID();
            List<Envio> corte = capturar(() -> comprobar(Llamadas.revisar(b), "el castigado sigue en la llamada"));
            comprobar(fin(corte, a) == Llamadas.FIN_CORTADA, "a la otra persona no se le corta");
            comprobar(Llamadas.llamar(a, c.getUUID(), false) != null, "los demás no pueden llamar");
            Llamadas.colgar(a);
        } finally {
            Llamadas.puedeUsar = antes;
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void apunteDeModeracion(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tap_ana"), b = jugador(h, "tap_beto");
        Llamadas.Apunte antes = Llamadas.apunte;
        List<String> apuntado = new ArrayList<>();
        long[] t = {1_000_000L};
        LongSupplier relojAntes = Llamadas.reloj;
        Llamadas.apunte = (s, quien, aQuien, video, ms) -> apuntado.add(quien + ">" + String.join(",", aQuien) + ":" + video + ":" + ms);
        Llamadas.reloj = () -> t[0];
        try {
            enLlamada(a, b);
            t[0] += 65_000L;
            Llamadas.colgar(b);
        } finally {
            Llamadas.apunte = antes;
            Llamadas.reloj = relojAntes;
        }
        comprobar(apuntado.equals(List.of("tap_ana>tap_beto:false:65000")), "no se apunta quién llamó a quién y cuánto duró: " + apuntado);
        comprobar(ultimaDelHistorial(h, a).getLong("d") == 65_000L, "el historial no tiene lo que duró");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void grupo(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tgr_ana"), b = jugador(h, "tgr_beto"), c = jugador(h, "tgr_carla"), d = jugador(h, "tgr_dani"),
                fuera = jugador(h, "tgr_fuera");
        Chat g = Chats.crearGrupo(a, "Cuadrilla", List.of(b.getUUID(), c.getUUID(), d.getUUID()));
        comprobar(g != null, "no se crea el grupo");
        // quien no está en el grupo no lo puede llamar
        comprobar(Llamadas.llamarGrupo(fuera, g.id, false) == null, "se puede llamar a un grupo ajeno");
        conOpcion(Llamadas.MAX_GRUPO, 3, () -> {
            Llamada l = Llamadas.llamarGrupo(a, g.id, true);
            comprobar(l != null && l.miembros().size() == 3, "no respeta el máximo de gente: " + (l == null ? 0 : l.miembros().size()));
        });
        Llamada l = Llamadas.de(a.getUUID());
        comprobar(Llamadas.coger(b) && Llamadas.coger(c), "no se coge la de grupo");
        comprobar(!Llamadas.ocupado(d.getUUID()), "le suena a uno que no cabe");
        comprobar(Voz.destinos(a.getUUID()).equals(Set.of(b.getUUID(), c.getUUID())), "la voz no va a todos los del grupo");
        comprobar(!Voz.destinos(a.getUUID()).contains(d.getUUID()) && !Voz.destinos(a.getUUID()).contains(fuera.getUUID()), "la voz va a quien no está");
        // silenciado: lo suyo no va a nadie y, si están al lado, se le oye como siempre
        Llamadas.silenciar(a, true);
        comprobar(Voz.destinos(a.getUUID()).isEmpty() && !Voz.quitarCopia(a.getUUID(), b.getUUID()), "silenciado sigue pasando la voz");
        comprobar(Voz.destinos(b.getUUID()).contains(a.getUUID()), "silenciado deja de oír");
        // uno cuelga y los otros dos siguen
        Llamadas.colgar(a);
        comprobar(Llamadas.de(b.getUUID()) == l && Llamadas.de(c.getUUID()) == l, "al irse uno se corta para todos");
        Llamadas.colgar(b);
        comprobar(!Llamadas.ocupado(c.getUUID()), "se queda uno solo en la llamada");
        CompoundTag hc = ultimaDelHistorial(h, c);
        comprobar(hc.getInt("g") == g.id && hc.getString("n").equals("Cuadrilla") && !hc.contains("o"), "en el historial no sale el grupo");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void desconectarseCorta(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tde_ana"), b = jugador(h, "tde_beto");
        enLlamada(a, b);
        List<Envio> e = capturar(() -> Llamadas.salir(h.getLevel().getServer(), b.getUUID(), Llamadas.FIN_CORTADA));
        comprobar(fin(e, a) == Llamadas.FIN_CORTADA && !Llamadas.ocupado(a.getUUID()), "al irse uno no se le corta al otro");
        h.succeed();
    }

    // ------------------------------------------------------------------ el vídeo

    @GameTest(template = Pruebas.VACIA)
    public static void fotogramasSoloALaLlamada(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tfo_ana"), b = jugador(h, "tfo_beto"), c = jugador(h, "tfo_carla"), d = jugador(h, "tfo_dani"),
                e = jugador(h, "tfo_eva");
        enLlamada(a, b);
        enLlamada(c, d);
        byte[] foto = jpeg(160, 213, 1);
        // con la cámara apagada no se manda nada
        comprobar(!Llamadas.fotograma(a, foto), "se reenvía sin la cámara de atrás puesta");
        comprobar(pedir(a, "camara", x -> x.writeVarInt(Llamada.CAM_TRASERA)), "cambiar la cámara no se atiende");
        comprobar(!Llamadas.camara(a, 7), "vale una cámara que no existe");
        List<Envio> env = capturar(() -> comprobar(pedir(a, "fotograma", x -> x.writeByteArray(foto)), "el fotograma no se atiende"));
        FriendlyByteBuf fb = ultimo(env, b, "fotograma");
        comprobar(fb != null && fb.readUUID().equals(a.getUUID()) && fb.readByteArray().length == foto.length, "a la otra persona no le llega");
        for (ServerPlayer otro : List.of(a, c, d, e))
            comprobar(cuantos(env, otro, "fotograma") == 0, "le llega el vídeo a " + otro.getGameProfile().getName() + ", que no está en esa llamada");
        // lo que no es un JPEG que valga, se tira
        byte[] basura = new byte[2000];
        new Random(3).nextBytes(basura);
        comprobar(!Llamadas.fotograma(a, basura), "se reenvía algo que no es un JPEG");
        comprobar(!Llamadas.fotograma(a, jpeg(400, 300, 2)), "se reenvía un fotograma demasiado grande de lado");
        comprobar(!Llamadas.fotograma(a, new byte[Llamadas.MAX_FOTOGRAMA + 1]), "se reenvía uno que ocupa demasiado");
        comprobar(!Llamadas.fotograma(c, foto), "se reenvía de quien no tiene la cámara de atrás");
        // a quien le está sonando no le llega nada (la llama d: a c le toca esperar para volver a llamar a d)
        Llamadas.colgar(c);
        Llamada l = Llamadas.llamar(d, c.getUUID(), true);
        comprobar(l != null, "no suena la segunda");
        comprobar(!Llamadas.camara(c, Llamada.CAM_TRASERA), "quien aún no la ha cogido puede poner la cámara");
        Llamadas.colgar(d);
        Llamadas.colgar(a);
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void topeDeBytesYFotogramas(GameTestHelper h) {
        ServerPlayer a = jugador(h, "ttb_ana"), b = jugador(h, "ttb_beto");
        enLlamada(a, b);
        Llamadas.camara(a, Llamada.CAM_TRASERA);
        byte[] foto = jpeg(64, 64, 5);
        comprobar(foto.length > Llamadas.MIN_FOTOGRAMA && foto.length < 8000, "el JPEG de prueba mide " + foto.length);
        long[] t = {7_000_000L};
        LongSupplier antes = Llamadas.reloj;
        Llamadas.reloj = () -> t[0];
        try {
            // 64 kbps = 8000 bytes por segundo en la llamada: caben los que quepan y el resto se tira
            conOpcion(Llamadas.KBPS_LLAMADA, 64, () -> {
                int pasan = 0;
                for (int i = 0; i < 10; i++) if (Llamadas.fotograma(a, foto)) pasan++;
                comprobar(pasan == Math.min(Llamadas.MAX_FPS, 8000 / foto.length), "pasan " + pasan + " fotogramas de " + foto.length + " bytes con 8000 por segundo");
                // al segundo siguiente, otra vez
                t[0] += 1000L;
                comprobar(Llamadas.fotograma(a, foto), "al segundo siguiente sigue cortado");
            });
            // más de 10 por segundo de una persona, no
            t[0] += 1000L;
            int pasan = 0;
            for (int i = 0; i < 15; i++) if (Llamadas.fotograma(a, foto)) pasan++;
            comprobar(pasan == Llamadas.MAX_FPS, "pasan " + pasan + " fotogramas en un segundo");
            // y el tope de todo el servidor
            t[0] += 1000L;
            conOpcion(Llamadas.KBPS_TOTAL, 256, () -> {
                int n = 0;
                for (int i = 0; i < 10; i++) if (Llamadas.fotograma(a, foto)) n++;
                comprobar(n == Math.min(Llamadas.MAX_FPS, 32000 / foto.length), "el tope del servidor no corta bien: " + n);
            });
        } finally {
            Llamadas.reloj = antes;
            Llamadas.colgar(a);
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void presupuestoPorEmisor(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tpr_ana"), b = jugador(h, "tpr_beto");
        Llamada l = enLlamada(a, b);
        Llamadas.camara(a, Llamada.CAM_TRASERA);
        int uno = Llamadas.presupuesto(l);
        Llamadas.camara(b, Llamada.CAM_TRASERA);
        comprobar(Llamadas.presupuesto(l) == uno / 2, "con dos mandando vídeo no se reparte");
        comprobar(uno == ConfigServidor.entero(Llamadas.KBPS_LLAMADA) * 125, "el presupuesto no sale de la configuración");
        Llamadas.colgar(a);
        h.succeed();
    }

    // ------------------------------------------------------------------ lo puro

    @GameTest(template = Pruebas.VACIA)
    public static void reenvioDeVozPuro(GameTestHelper h) {
        UUID x = id("tvz_x"), y = id("tvz_y"), z = id("tvz_z");
        // Voz es global: se guarda la regla que hay (la de otras pruebas) y se vuelve a poner tal cual
        Map<UUID, Set<UUID>> antes = Voz.regla();
        Voz.fijar(Map.of(x, Set.of(y, z), y, Set.of(x)));
        try {
            comprobar(Voz.destinos(x).equals(Set.of(y, z)) && Voz.destinos(z).isEmpty(), "los destinos no son los de la regla");
            comprobar(Voz.quitarCopia(x, y) && !Voz.quitarCopia(z, x), "la copia de cercanía se quita a quien no toca");
            Voz.marcarHabla(x, 1000L);
            comprobar(Voz.habla(x, 1200L) && !Voz.habla(x, 2000L) && !Voz.habla(y, 1000L), "quién habla no sale bien");
            // quien no está en una llamada (o la tiene silenciada) no se apunta
            Voz.marcarHabla(z, 1000L);
            comprobar(!Voz.habla(z, 1100L), "se apunta que habla quien no está en una llamada");
        } finally {
            Voz.olvidar(x);
            Voz.fijar(antes);
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void jpegYTopePuros(GameTestHelper h) {
        int[] m = Jpeg.medida(jpeg(40, 30, 9));
        comprobar(m != null && m[0] == 40 && m[1] == 30, "no lee lo que mide un JPEG");
        comprobar(Jpeg.medida(new byte[]{(byte) 0xFF, (byte) 0xD8, 1, 2, 3, (byte) 0xFF, (byte) 0xD9}) == null, "acepta una cabecera rota");
        comprobar(Jpeg.medida(new byte[10]) == null && Jpeg.medida(null) == null, "acepta cualquier cosa");
        TopeBytes t = new TopeBytes();
        comprobar(t.gastar("k", 600, 1000, 5_500L) && !t.gastar("k", 600, 1000, 5_900L) && t.gastar("k", 600, 1000, 6_000L), "el tope por segundo no va");
        h.succeed();
    }

    // ------------------------------------------------------------------ los grupos: quien sale, sale de la llamada

    @GameTest(template = Pruebas.VACIA)
    public static void salirDelGrupoSacaDeLaLlamada(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tsg_ana"), b = jugador(h, "tsg_beto"), c = jugador(h, "tsg_carla"), d = jugador(h, "tsg_dani");
        Chat g = Chats.crearGrupo(a, "Salida", List.of(b.getUUID(), c.getUUID(), d.getUUID()));
        comprobar(g != null, "no se crea el grupo");
        Llamada l = Llamadas.llamarGrupo(a, g.id, false);
        comprobar(l != null && Llamadas.coger(b) && Llamadas.coger(c), "no empieza la de grupo");
        // a b le echan del grupo en mitad de la llamada: fuera al momento, sin esperar al repaso
        List<Envio> e = capturar(() -> comprobar(Chats.quitar(a, g.id, b.getUUID()), "no se puede quitar a b"));
        comprobar(fin(e, b) == Llamadas.FIN_CORTADA && Llamadas.de(b.getUUID()) == null, "al echarle del grupo sigue en la llamada");
        comprobar(Voz.destinos(a.getUUID()).equals(Set.of(c.getUUID())) && Voz.destinos(b.getUUID()).isEmpty(), "le sigue llegando la voz");
        // d sale del grupo mientras le suena: deja de sonarle y ya no la puede coger
        comprobar(Chats.salir(d, g.id), "d no puede salir");
        comprobar(!Llamadas.ocupado(d.getUUID()) && !Llamadas.coger(d), "a quien ha salido le sigue sonando");
        comprobar(Llamadas.de(a.getUUID()) == l && Llamadas.de(c.getUUID()) == l, "la llamada de los que quedan se ha roto");
        // sale c: a se queda solo y se acaba
        comprobar(Chats.salir(c, g.id), "c no puede salir");
        comprobar(!Llamadas.ocupado(a.getUUID()) && !Llamadas.ocupado(c.getUUID()), "la llamada sigue con uno solo");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void fueraDelGrupoNoCogeNiSigue(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tfg_ana"), b = jugador(h, "tfg_beto"), c = jugador(h, "tfg_carla");
        Chat g = Chats.crearGrupo(a, "Fuera", List.of(b.getUUID(), c.getUUID()));
        comprobar(g != null, "no se crea el grupo");
        Llamadas.llamarGrupo(a, g.id, true);
        comprobar(Llamadas.coger(b), "b no la coge");
        // aunque no llegue el aviso de los chats (lo saca otro sistema), el repaso y el coger lo miran
        DatosChats d = DatosChats.de(h.getLevel().getServer());
        d.sacar(g, b.getUUID());
        comprobar(Llamadas.revisar(b) && !Llamadas.ocupado(b.getUUID()), "el repaso no saca a quien ya no está en el grupo");
        d.sacar(g, c.getUUID());
        comprobar(!Llamadas.coger(c) && !Llamadas.ocupado(c.getUUID()), "quien ya no está en el grupo la coge");
        comprobar(!Llamadas.ocupado(a.getUUID()), "la llamada sigue sin nadie");
        // el grupo borrado (se queda vacío): fuera todos
        Chat g2 = Chats.crearGrupo(a, "Borrado", List.of(b.getUUID()));
        comprobar(g2 != null, "no se crea el segundo grupo");
        comprobar(Llamadas.llamarGrupo(a, g2.id, false) != null && Llamadas.coger(b), "no empieza la del segundo grupo");
        d.sacar(g2, b.getUUID());
        d.sacar(g2, a.getUUID());
        comprobar(d.chat(g2.id) == null, "el grupo vacío no se borra");
        comprobar(Llamadas.revisar(a) && !Llamadas.ocupado(a.getUUID()) && !Llamadas.ocupado(b.getUUID()), "la llamada de un grupo borrado sigue");
        h.succeed();
    }

    // ------------------------------------------------------------------ el vanish no se descubre

    @GameTest(template = Pruebas.VACIA)
    public static void tonoSoloAQuienRecibe(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tto_ana"), b = jugador(h, "tto_beto"), c = jugador(h, "tto_carla");
        List<UUID> suena = new ArrayList<>();
        BiConsumer<ServerPlayer, Llamada> antes = Llamadas.tono;
        Llamadas.tono = (j, l) -> suena.add(j.getUUID());
        try {
            Llamadas.llamar(a, b.getUUID(), false);
            comprobar(suena.equals(List.of(b.getUUID())), "el tono no le suena solo a quien recibe: " + suena);
            Llamadas.colgar(a);
            Chat g = Chats.crearGrupo(a, "Tono", List.of(b.getUUID(), c.getUUID()));
            suena.clear();
            Llamadas.llamarGrupo(a, g.id, false);
            comprobar(suena.size() == 2 && suena.containsAll(List.of(b.getUUID(), c.getUUID())), "en grupo el tono no va a cada uno: " + suena);
            Llamadas.colgar(a);
        } finally {
            Llamadas.tono = antes;
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void vanishEnGrupoYCielo(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tvg_ana"), b = jugador(h, "tvg_beto"), admin = jugador(h, "tvg_admin");
        Chat g = Chats.crearGrupo(a, "Con admin", List.of(b.getUUID(), admin.getUUID()));
        comprobar(g != null, "no se crea el grupo");
        BiPredicate<ServerPlayer, UUID> verAntes = Agenda.verConectado;
        Predicate<UUID> desconAntes = Agenda.comoDesconectado;
        // como el vanish: nadie le ve conectado menos él
        Agenda.verConectado = verAntes.and((para, quien) -> !quien.equals(admin.getUUID()) || para.getUUID().equals(admin.getUUID()));
        Agenda.comoDesconectado = desconAntes.or(u -> u.equals(admin.getUUID()));
        try {
            List<Envio> e = capturar(() -> comprobar(Llamadas.llamarGrupo(a, g.id, false) != null, "no se puede llamar al grupo"));
            comprobar(!Llamadas.ocupado(admin.getUUID()) && cuantos(e, admin, "estado") == 0, "al admin en vanish le suena la de grupo");
            EstadoLlamada eb = estado(e, b);
            comprobar(eb != null && eb.persona(admin.getUUID()) == null, "el admin en vanish sale en la gente de la llamada");
            Llamadas.colgar(a);
            // si llama él, sí se sabe
            List<Envio> e2 = capturar(() -> comprobar(Llamadas.llamarGrupo(admin, g.id, false) != null, "el admin no puede llamar al grupo"));
            EstadoLlamada ea = estado(e2, a);
            comprobar(ea != null && ea.persona(admin.getUUID()) != null, "cuando llama él no sale quién llama");
            Llamadas.colgar(admin);
            // su cielo no dice dónde está
            comprobar(Llamadas.cielo(admin) == Llamadas.CIELO_NEUTRO, "el cielo del admin en vanish dice dónde está");
            comprobar(Llamadas.cielo(a) != Llamadas.CIELO_NEUTRO, "el cielo de los demás es el neutro");
        } finally {
            Agenda.verConectado = verAntes;
            Agenda.comoDesconectado = desconAntes;
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void perdidaSinChatNoLoAbre(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tpc_ana"), b = jugador(h, "tpc_beto");
        Llamada l = Llamadas.llamar(a, b.getUUID(), false);
        comprobar(l != null, "no suena");
        Llamadas.caducar(h.getLevel().getServer(), l, l.creada + 30_000L);
        comprobar(Llamadas.sinVer(h.getLevel().getServer(), b.getUUID()) == 1, "no queda la perdida en el historial");
        comprobar(DatosChats.de(h.getLevel().getServer()).privado(a.getUUID(), b.getUUID()) == null, "la perdida abre un chat que no había");
        h.succeed();
    }

    // ------------------------------------------------------------------ contra el spam

    @GameTest(template = Pruebas.VACIA)
    public static void esperaPorPareja(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tep_ana"), b = jugador(h, "tep_beto");
        long[] t = {50_000_000L};
        LongSupplier antes = Llamadas.reloj;
        Llamadas.reloj = () -> t[0];
        try {
            comprobar(Llamadas.llamar(a, b.getUUID(), false) != null, "no suena la primera");
            Llamadas.colgar(b);
            // justo después de que la rechace, a no puede volver a llamarle
            List<Envio> e = capturar(() -> comprobar(Llamadas.llamar(a, b.getUUID(), false) == null, "se puede volver a llamar al momento"));
            comprobar(fin(e, a) == Llamadas.FIN_ESPERA && cuantos(e, b, "estado") == 0, "no se dice que espere, o a b le suena");
            // b a a, sí (la espera es de quien llama)
            comprobar(Llamadas.llamar(b, a.getUUID(), false) != null, "b no puede devolver la llamada");
            Llamadas.colgar(b);
            // a los 5 s, sí; si la vuelve a rechazar, el doble
            t[0] += Llamadas.ESPERA_MS;
            comprobar(Llamadas.llamar(a, b.getUUID(), false) != null, "a los 5 s no se puede llamar");
            Llamadas.colgar(b);
            t[0] += Llamadas.ESPERA_MS;
            comprobar(Llamadas.llamar(a, b.getUUID(), false) == null, "tras dos seguidas la espera no crece");
            t[0] += Llamadas.ESPERA_MS;
            comprobar(Llamadas.llamar(a, b.getUUID(), false) != null, "tras 10 s no se puede llamar");
            // si la coge, vuelve a ser de 5 s
            comprobar(Llamadas.coger(b), "b no la coge");
            Llamadas.colgar(a);
            comprobar(Llamadas.esperaHasta(a.getUUID(), b.getUUID()) == t[0] + Llamadas.ESPERA_MS, "después de una cogida la espera no vuelve a 5 s");
        } finally {
            Llamadas.reloj = antes;
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void topeDeLlamadasPorMinuto(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tpm_ana");
        List<ServerPlayer> otros = new ArrayList<>();
        for (String n : List.of("tpm_b", "tpm_c", "tpm_d", "tpm_e")) otros.add(jugador(h, n));
        long[] t = {60_000_000L};
        LongSupplier antes = Llamadas.reloj;
        Llamadas.reloj = () -> t[0];
        try {
            conOpcion(Llamadas.POR_MINUTO, 3, () -> {
                for (int i = 0; i < 3; i++) {
                    comprobar(Llamadas.llamar(a, otros.get(i).getUUID(), false) != null, "no deja la llamada " + (i + 1));
                    Llamadas.colgar(a);
                    t[0] += 1000L;
                }
                List<Envio> e = capturar(() -> comprobar(Llamadas.llamar(a, otros.get(3).getUUID(), false) == null, "deja pasar del tope por minuto"));
                comprobar(fin(e, a) == Llamadas.FIN_ESPERA, "no se dice que espere");
                t[0] += 60_000L;
                comprobar(Llamadas.llamar(a, otros.get(3).getUUID(), false) != null, "pasado el minuto sigue sin dejar");
                Llamadas.colgar(a);
            });
        } finally {
            Llamadas.reloj = antes;
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void unaPerdidaEnElChatPorMinuto(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tpu_ana"), b = jugador(h, "tpu_beto");
        Chat c = Chats.abrirPrivado(a, b.getUUID());
        comprobar(c != null, "no se abre el chat");
        long[] t = {70_000_000L};
        LongSupplier antes = Llamadas.reloj;
        Llamadas.reloj = () -> t[0];
        try {
            int[] escritas = {0};
            Runnable perdida = () -> {
                Llamada l = Llamadas.llamar(a, b.getUUID(), false);
                comprobar(l != null, "no suena");
                Mensaje antesDe = c.ultimo();
                t[0] = l.creada + 30_000L;
                Llamadas.caducar(h.getLevel().getServer(), l, t[0]);
                if (c.ultimo() != antesDe) escritas[0]++;
            };
            perdida.run();
            comprobar(escritas[0] == 1, "la primera perdida no se escribe");
            t[0] += Llamadas.ESPERA_MS;
            perdida.run();
            comprobar(escritas[0] == 1, "se escribe otra perdida a los 35 s");
            t[0] += 30_000L;
            perdida.run();
            comprobar(escritas[0] == 2, "pasado el minuto no se escribe la perdida");
        } finally {
            Llamadas.reloj = antes;
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void ocupadoRepetidoUnaPerdida(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tor_ana"), b = jugador(h, "tor_beto"), c = jugador(h, "tor_carla");
        enLlamada(b, c);
        for (int i = 0; i < 3; i++) comprobar(Llamadas.llamar(a, b.getUUID(), false) == null, "se puede llamar a quien está ocupado");
        int deAna = 0;
        ListTag hb = Llamadas.historial(h.getLevel().getServer(), b.getUUID());
        for (int i = 0; i < hb.size(); i++) {
            CompoundTag x = hb.getCompound(i);
            if (x.getByte("t") == Llamadas.PERDIDA && x.hasUUID("o") && x.getUUID("o").equals(a.getUUID())) deAna++;
        }
        comprobar(deAna == 1 && Llamadas.sinVer(h.getLevel().getServer(), b.getUUID()) == 1, "cada «ocupado» repetido cuenta como perdida: " + deAna);
        Llamadas.colgar(b);
        h.succeed();
    }

    /** Cuántas veces se le ha mandado a ese jugador su historial (los datos guardados de la app). */
    private static long historiales(List<Envio> enviado, ServerPlayer j) {
        return enviado.stream().filter(e -> e.para().equals(j.getUUID()) && e.app().equals(Movil.BASE) && e.tipo().equals("datos")
                && new FriendlyByteBuf(e.datos().copy()).readUtf().equals("llamadas")).count();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void historialConLimite(GameTestHelper h) {
        ServerPlayer x = jugador(h, "thl_x"), y = jugador(h, "thl_y"), z = jugador(h, "thl_z");
        long[] t = {80_000_000L};
        LongSupplier antes = Llamadas.reloj;
        Llamadas.reloj = () -> t[0];
        try {
            List<Envio> uno = capturar(() -> {
                Llamadas.llamar(x, y.getUUID(), false);
                Llamadas.colgar(y);
            });
            comprobar(historiales(uno, x) == 1 && historiales(uno, y) == 1, "la primera vez no se manda el historial al momento");
            // en el mismo segundo, otra: a x no se le manda aún
            List<Envio> dos = capturar(() -> {
                Llamadas.llamar(z, x.getUUID(), false);
                Llamadas.colgar(x);
                Llamadas.enviarHistoriales(h.getLevel().getServer(), t[0] + 500L);
            });
            comprobar(historiales(dos, x) == 0, "el historial se manda a cada llamada");
            List<Envio> tres = capturar(() -> Llamadas.enviarHistoriales(h.getLevel().getServer(), t[0] + Llamadas.HISTORIAL_CADA_MS));
            comprobar(historiales(tres, x) == 1, "el historial pendiente no se manda luego");
        } finally {
            Llamadas.reloj = antes;
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ lo barato

    @GameTest(template = Pruebas.VACIA)
    public static void canalAtascadoNoRecibeVideo(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tca_ana"), b = jugador(h, "tca_beto"), c = jugador(h, "tca_carla");
        Chat g = Chats.crearGrupo(a, "Canal", List.of(b.getUUID(), c.getUUID()));
        Llamadas.llamarGrupo(a, g.id, true);
        comprobar(Llamadas.coger(b) && Llamadas.coger(c) && Llamadas.camara(a, Llamada.CAM_TRASERA), "no empieza la videollamada");
        Predicate<ServerPlayer> antes = Llamadas.canalLibre;
        Llamadas.canalLibre = j -> !j.getUUID().equals(b.getUUID());
        try {
            byte[] foto = jpeg(64, 64, 11);
            List<Envio> e = capturar(() -> comprobar(Llamadas.fotograma(a, foto), "no se reenvía"));
            comprobar(cuantos(e, b, "fotograma") == 0 && cuantos(e, c, "fotograma") == 1, "se le manda vídeo a quien tiene el canal lleno");
        } finally {
            Llamadas.canalLibre = antes;
            Llamadas.colgar(a);
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void desconectarseLimpia(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tdl_ana"), b = jugador(h, "tdl_beto");
        enLlamada(a, b);
        Llamadas.camara(a, Llamada.CAM_TRASERA);
        comprobar(Llamadas.fotograma(a, jpeg(64, 64, 12)), "no se reenvía");
        long ahora = System.currentTimeMillis();
        Voz.marcarHabla(a.getUUID(), ahora);
        comprobar(Llamadas.conCuentaDeVideo(a.getUUID()) && Voz.habla(a.getUUID(), ahora), "no se apunta lo de la llamada");
        Llamadas.alDesconectar(h.getLevel().getServer(), a.getUUID());
        comprobar(!Llamadas.ocupado(b.getUUID()), "al salir del servidor no se corta");
        comprobar(!Llamadas.conCuentaDeVideo(a.getUUID()) && !Voz.habla(a.getUUID(), ahora), "al salir del servidor queda lo suyo en memoria");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void moderacionEnElRepasoYEnCadaAccion(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tmr_ana"), b = jugador(h, "tmr_beto"), c = jugador(h, "tmr_carla");
        BiPredicate<ServerPlayer, UUID> permisoAntes = Llamadas.permisoLlamar;
        Predicate<ServerPlayer> usarAntes = Llamadas.puedeUsar;
        boolean[] bloqueado = {false};
        UUID[] castigado = {null};
        Llamadas.permisoLlamar = permisoAntes.and((quien, aQuien) -> !bloqueado[0] || !aQuien.equals(b.getUUID()));
        Llamadas.puedeUsar = usarAntes.and(j -> !j.getUUID().equals(castigado[0]));
        try {
            // la moderación le quita el permiso a mitad de llamada: el repaso le saca
            enLlamada(a, b);
            bloqueado[0] = true;
            List<Envio> e = capturar(() -> comprobar(Llamadas.revisar(b), "el repaso no mira el permiso de llamar"));
            comprobar(fin(e, a) == Llamadas.FIN_CORTADA && !Llamadas.ocupado(a.getUUID()), "a la otra persona no se le corta");
            // castigado: hasta el repaso, no puede tocar nada
            enLlamada(a, c);
            castigado[0] = c.getUUID();
            comprobar(!Llamadas.silenciar(c, true) && !Llamadas.camara(c, Llamada.CAM_TRASERA), "el castigado puede tocar el micro o la cámara");
            castigado[0] = null;
            Llamadas.camara(c, Llamada.CAM_TRASERA);
            castigado[0] = c.getUUID();
            comprobar(!Llamadas.fotograma(c, jpeg(64, 64, 13)), "el castigado puede mandar vídeo");
            Llamadas.colgar(a);
        } finally {
            Llamadas.permisoLlamar = permisoAntes;
            Llamadas.puedeUsar = usarAntes;
        }
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void vozSoloDeLaLlamadaQueCambia(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tvl_ana"), b = jugador(h, "tvl_beto");
        UUID fantasma = id("tvl_fantasma"), otro = id("tvl_otro");
        // una regla que no es de esta llamada (como la de otra llamada en curso)
        Voz.cambiar(Set.of(), Map.of(fantasma, Set.of(otro)));
        try {
            enLlamada(a, b);
            Llamadas.silenciar(a, true);
            Llamadas.colgar(a);
            comprobar(Voz.destinos(fantasma).equals(Set.of(otro)), "al cambiar una llamada se rehace la voz de todas");
            comprobar(Voz.destinos(a.getUUID()).isEmpty() && Voz.destinos(b.getUUID()).isEmpty(), "la voz de la llamada acabada sigue");
        } finally {
            Voz.cambiar(Set.of(fantasma), Map.of());
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ lo que se conserva de Miscelánea

    /** Suena el tono que quien recibe ha puesto a quien llama (o el general); en una de grupo, el general; en silencio, vibra. */
    @GameTest(template = Pruebas.VACIA)
    public static void tonoDeCadaContactoYSilencio(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tct_ana"), b = jugador(h, "tct_beto"), c = jugador(h, "tct_carla");
        comprobar(Ajustes.ponerTono(b, 2) && Ajustes.ponerTonoContacto(b, a.getUUID(), 4), "no se ponen los tonos");
        Llamada l = Llamadas.llamar(a, b.getUUID(), false);
        comprobar(l != null, "no suena");
        comprobar(Llamadas.tonoPara(b, l) == 4, "no suena el tono que tiene puesto para quien llama: " + Llamadas.tonoPara(b, l));
        Llamadas.colgar(a);
        Llamada l2 = Llamadas.llamar(c, b.getUUID(), false);
        comprobar(l2 != null && Llamadas.tonoPara(b, l2) == 2, "con quien no tiene tono propio no suena el general");
        comprobar(Ajustes.ponerSilencio(b, true), "no se pone el silencio");
        comprobar(Llamadas.tonoPara(b, l2) == -1, "en silencio no vibra");
        Llamadas.colgar(c);
        Chat g = Chats.crearGrupo(a, "Tonos", List.of(b.getUUID()));
        Ajustes.ponerSilencio(b, false);
        Llamada lg = Llamadas.llamarGrupo(a, g.id, false);
        comprobar(lg != null && Llamadas.tonoPara(b, lg) == 2, "en una de grupo no suena el general");
        Llamadas.colgar(a);
        h.succeed();
    }

    /** Con la cobertura de Miscelánea puesta, lejos o en otra dimensión no se llama, y alejarse corta la llamada. */
    @GameTest(template = Pruebas.VACIA)
    public static void coberturaDeMiscelanea(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tcb_ana"), b = jugador(h, "tcb_beto");
        a.setPos(0, 100, 0);
        b.setPos(10, 100, 0);
        MovilDePrueba.conOpcion(Llamadas.SIN_LIMITE, false, () -> conOpcion(Llamadas.DISTANCIA, 16, () -> {
            enLlamada(a, b);
            comprobar(!Llamadas.revisar(a), "a 10 bloques se corta");
            b.setPos(100, 100, 0);
            List<Envio> e = capturar(() -> comprobar(Llamadas.revisar(a), "lejos no se corta"));
            comprobar(fin(e, b) == Llamadas.FIN_CORTADA && !Llamadas.ocupado(b.getUUID()), "al otro no se le corta");
            List<Envio> e2 = capturar(() -> comprobar(Llamadas.llamar(b, a.getUUID(), false) == null, "se puede llamar lejos"));
            comprobar(fin(e2, b) == Llamadas.FIN_SIN_COBERTURA && cuantos(e2, a, "estado") == 0, "no se dice que está fuera de cobertura");
        }));
        // sin límite (lo de fábrica), a cualquier distancia
        b.setPos(100000, 100, 0);
        comprobar(Llamadas.cobertura(a, b), "sin límite no llega lejos");
        h.succeed();
    }

    /** Con las videollamadas apagadas, una videollamada es una llamada y la cámara no se enciende. */
    @GameTest(template = Pruebas.VACIA)
    public static void sinVideollamadas(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tsv_ana"), b = jugador(h, "tsv_beto");
        MovilDePrueba.conOpcion(Llamadas.VIDEO, false, () -> {
            Llamada l = Llamadas.llamar(a, b.getUUID(), true);
            comprobar(l != null && !l.video, "sin videollamadas la llamada sale con vídeo");
            comprobar(Llamadas.coger(b), "no se coge");
            comprobar(!Llamadas.camara(a, Llamada.CAM_DELANTERA) && !Llamadas.camara(b, Llamada.CAM_TRASERA), "se enciende la cámara");
            comprobar(Llamadas.camara(a, Llamada.CAM_NO), "no se puede apagar");
            Llamadas.colgar(a);
        });
        h.succeed();
    }

    private static CompoundTag registroViejo(UUID otro, long cuando, int tipo, int segundos, boolean video) {
        CompoundTag x = new CompoundTag();
        x.putUUID("o", otro);
        x.putLong("t", cuando);
        x.putByte("k", (byte) tipo);
        x.putInt("d", segundos);
        x.putBoolean("v", video);
        return x;
    }

    /**
     * El registro de llamadas del móvil de antes se trae una sola vez al historial nuevo: con los nombres, los tipos y lo
     * que duraron; a quien ya tiene historial nuevo no se le toca; el archivo viejo no se toca.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void historialDeAntesSeTraeUnaVez(GameTestHelper h) throws IOException {
        UUID ana = UUID.randomUUID(), beto = UUID.randomUUID(), carla = UUID.randomUUID();
        ListTag perfiles = new ListTag();
        CompoundTag pa = new CompoundTag();
        pa.putUUID("id", ana);
        pa.putString("n", "Ana");
        ListTag la = new ListTag();
        la.add(registroViejo(beto, 3000L, 2, 0, true));
        la.add(registroViejo(beto, 2000L, 0, 65, false));
        la.add(registroViejo(new UUID(0, 0), 1000L, 1, 5, false));
        la.add(registroViejo(beto, 500L, 9, 5, false));
        pa.put("llamadas", la);
        perfiles.add(pa);
        CompoundTag pb = new CompoundTag();
        pb.putUUID("id", beto);
        pb.putString("n", "Beto");
        ListTag lb = new ListTag();
        lb.add(registroViejo(ana, 2000L, 1, 65, false));
        pb.put("llamadas", lb);
        perfiles.add(pb);
        CompoundTag pc = new CompoundTag();
        pc.putUUID("id", carla);
        pc.putString("n", "Carla");
        perfiles.add(pc);
        CompoundTag datos = new CompoundTag();
        datos.put("perfiles", perfiles);
        CompoundTag raiz = new CompoundTag();
        raiz.put("data", datos);
        Path archivo = Files.createTempDirectory("miscelanea-llamadas-viejas").resolve("miscelanea_movil.dat");
        NbtIo.writeCompressed(raiz, archivo.toFile());
        byte[] antes = Files.readAllBytes(archivo);

        DatosMovil d = DatosMovil.desde(new CompoundTag());
        // Beto ya tiene historial en el móvil nuevo: no se le toca
        ListTag suyo = new ListTag();
        suyo.add(new CompoundTag());
        d.app(beto, Llamadas.APP.id()).put("h", suyo);
        comprobar(ImportarHistorial.importar(archivo, d) == 1, "no se trae solo el de Ana");
        ListTag ha = d.app(ana, Llamadas.APP.id()).getList("h", 10);
        comprobar(ha.size() == 3, "no se traen las tres que valen: " + ha);
        CompoundTag p = ha.getCompound(0), s = ha.getCompound(1), o = ha.getCompound(2);
        comprobar(p.getByte("t") == Llamadas.PERDIDA && p.getBoolean("v") && p.getUUID("o").equals(beto) && p.getString("n").equals("Beto")
                && p.getInt("g") == -1 && p.getLong("c") == 3000L, "la perdida no se trae bien: " + p);
        comprobar(s.getByte("t") == Llamadas.HECHA && s.getLong("d") == 65_000L, "la saliente no se trae bien: " + s);
        comprobar(o.getByte("t") == Llamadas.RECIBIDA && !o.contains("o") && o.getString("n").equals("?"), "la de número oculto no se trae bien: " + o);
        comprobar(d.app(ana, Llamadas.APP.id()).getInt("sin_ver") == 0, "las de antes cuentan como perdidas sin ver");
        comprobar(d.app(beto, Llamadas.APP.id()).getList("h", 10).size() == 1, "se pisa el historial nuevo de Beto");
        comprobar(!d.tiene(carla, Llamadas.APP.id()), "a quien no tenía llamadas se le crea algo");
        comprobar(ImportarHistorial.hecha(d) && ImportarHistorial.importar(archivo, d) == -1, "se trae dos veces");
        DatosMovil e = DatosMovil.desde(d.save(new CompoundTag()));
        comprobar(ImportarHistorial.hecha(e), "la marca no se guarda");
        comprobar(java.util.Arrays.equals(antes, Files.readAllBytes(archivo)), "se ha tocado el archivo viejo");
        h.succeed();
    }

    // ------------------------------------------------------------------ lo de la revisión del PR de las llamadas

    /** La cara de {@code de} en las últimas «caras» que le han llegado a {@code para}, o null si no viene. */
    private static Cara cara(List<Envio> enviado, ServerPlayer para, ServerPlayer de) {
        FriendlyByteBuf b = ultimo(enviado, para, "caras");
        if (b == null) return null;
        for (Cara c : b.readList(Cara::leer))
            if (c.id().equals(de.getUUID())) return c;
        return null;
    }

    /**
     * Un admin en vanish con el que ya había chat: llamarle da lo mismo que a un desconectado y a él no le suena (si
     * sonara, quien llama sabría que está conectado). La misma regla que en la llamada de grupo.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void vanishConChatDeAntesNoSeDelata(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tvd_ana"), admin = jugador(h, "tvd_admin");
        comprobar(Chats.abrirPrivado(admin, a.getUUID()) != null, "no se abre el chat de antes del vanish");
        BiPredicate<ServerPlayer, UUID> verAntes = Agenda.verConectado;
        Predicate<UUID> desconAntes = Agenda.comoDesconectado;
        Agenda.verConectado = verAntes.and((para, quien) -> !quien.equals(admin.getUUID()) || para.getUUID().equals(admin.getUUID()));
        Agenda.comoDesconectado = desconAntes.or(u -> u.equals(admin.getUUID()));
        try {
            Llamada[] l = {null};
            List<Envio> e = capturar(() -> l[0] = Llamadas.llamar(a, admin.getUUID(), false));
            if (l[0] != null) Llamadas.colgar(a);
            comprobar(l[0] == null, "con un chat de antes, la llamada delata que el admin en vanish está conectado");
            comprobar(fin(e, a) == Llamadas.FIN_NO_DISPONIBLE, "no da lo mismo que a un desconectado");
            comprobar(cuantos(e, admin, "estado") == 0 && !Llamadas.ocupado(admin.getUUID()), "al admin en vanish le suena");
            // él sí puede llamar (y entonces sí se sabe)
            comprobar(Llamadas.llamar(admin, a.getUUID(), false) != null, "el admin en vanish no puede llamar");
            Llamadas.colgar(admin);
        } finally {
            Agenda.verConectado = verAntes;
            Agenda.comoDesconectado = desconAntes;
        }
        h.succeed();
    }

    /** Con la app Teléfono apagada a mitad de una llamada, colgar ya no se atiende: el repaso saca a todos. */
    @GameTest(template = Pruebas.VACIA)
    public static void appApagadaCortaLasLlamadas(GameTestHelper h) {
        ServerPlayer a = jugador(h, "taa_ana"), b = jugador(h, "taa_beto"), c = jugador(h, "taa_carla"), d = jugador(h, "taa_dani");
        enLlamada(a, b);
        comprobar(Llamadas.llamar(c, d.getUUID(), false) != null, "no suena la segunda");
        try {
            MovilDePrueba.conOpcion(Apps.claveActiva(Llamadas.APP.id()), false, () -> {
                comprobar(!pedir(a, "colgar", x -> {}), "con la app apagada se atiende colgar");
                comprobar(!Llamadas.puedeEstar(a), "con la app apagada se puede estar en una llamada");
                List<Envio> e = capturar(() -> comprobar(Llamadas.revisar(a), "con la app apagada el repaso no le saca de la llamada"));
                comprobar(fin(e, a) == Llamadas.FIN_CORTADA && fin(e, b) == Llamadas.FIN_CORTADA, "no se les dice que se ha cortado");
                comprobar(!Llamadas.ocupado(a.getUUID()) && !Llamadas.ocupado(b.getUUID()), "siguen atrapados en la llamada");
                // y a quien le estaba sonando deja de sonarle
                comprobar(Llamadas.revisar(d) && !Llamadas.ocupado(c.getUUID()) && !Llamadas.ocupado(d.getUUID()), "la que estaba sonando sigue");
            });
        } finally {
            Llamadas.colgar(a);
            Llamadas.colgar(c);
        }
        h.succeed();
    }

    /** Si se apagan las videollamadas a mitad de una, el repaso apaga las cámaras (y la llamada sigue, solo con voz). */
    @GameTest(template = Pruebas.VACIA)
    public static void sinVideollamadasSeApaganLasCamaras(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tsc_ana"), b = jugador(h, "tsc_beto");
        Llamada l = Llamadas.llamar(a, b.getUUID(), true);
        comprobar(l != null && Llamadas.coger(b) && Llamadas.camara(b, Llamada.CAM_TRASERA), "no empieza la videollamada");
        comprobar(Llamadas.fotograma(b, jpeg(64, 64, 21)) && Llamadas.ultimoFotograma(b.getUUID()) != null, "no se reenvía el vídeo");
        try {
            MovilDePrueba.conOpcion(Llamadas.VIDEO, false, () -> {
                List<Envio> e = capturar(() -> comprobar(!Llamadas.revisar(a), "sin videollamadas se corta la llamada"));
                comprobar(l.miembro(a.getUUID()).camara == Llamada.CAM_NO, "sin videollamadas sigue con la cámara encendida");
                EstadoLlamada eb = estado(e, b);
                comprobar(eb != null && eb.persona(a.getUUID()).camara() == Llamada.CAM_NO, "a la otra persona no se le dice que se ha apagado");
                comprobar(!Llamadas.revisar(b) && l.miembro(b.getUUID()).camara == Llamada.CAM_NO && Llamadas.ultimoFotograma(b.getUUID()) == null,
                        "la cámara de atrás sigue encendida");
                comprobar(Llamadas.de(a.getUUID()) == l && Llamadas.de(b.getUUID()) == l, "la llamada no sigue con voz");
                // ya apagadas, el repaso no vuelve a avisar
                List<Envio> e2 = capturar(() -> Llamadas.revisar(a));
                comprobar(cuantos(e2, a, "estado") == 0 && cuantos(e2, b, "estado") == 0, "el repaso avisa cada vez aunque no cambie nada");
            });
        } finally {
            Llamadas.colgar(a);
        }
        h.succeed();
    }

    /**
     * La «llamada perdida» del chat no lleva el texto puesto por el servidor (iría siempre en español): va sin texto, con
     * su adjunto ({@code tipo=llamada}, {@code video}), y cada móvil lo dice en su idioma. En la lista de chats, lo mismo.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void perdidaDelChatSinTextoFijo(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tpt_ana"), b = jugador(h, "tpt_beto");
        Chat c = Chats.abrirPrivado(a, b.getUUID());
        comprobar(c != null, "no se abre el chat");
        Llamada l = Llamadas.llamar(a, b.getUUID(), true);
        comprobar(l != null, "no suena");
        Llamadas.caducar(h.getLevel().getServer(), l, l.creada + 30_000L);
        Mensaje m = c.ultimo();
        comprobar(m != null && m.tipoAdjunto().equals("llamada") && m.adjunto().getBoolean("video"), "en el chat no queda la videollamada perdida");
        comprobar(m.texto().isEmpty(), "el texto de la llamada perdida va fijo en un idioma: " + m.texto());
        comprobar(Chats.resumen(h.getLevel().getServer(), c, b.getUUID()).ultimoTipo().equals("videollamada"),
                "en la lista de chats no se distingue la videollamada perdida");
        h.succeed();
    }

    /** Quien no puede escribir en los chats (un silenciado) tampoco deja en ellos «llamada perdida»; en el historial, sí. */
    @GameTest(template = Pruebas.VACIA)
    public static void perdidaDeQuienNoPuedeEscribir(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tpn_ana"), b = jugador(h, "tpn_beto");
        Chat c = Chats.abrirPrivado(a, b.getUUID());
        comprobar(c != null, "no se abre el chat");
        Predicate<ServerPlayer> antes = Chats.puedeEscribir;
        Chats.puedeEscribir = antes.and(j -> !j.getUUID().equals(a.getUUID()));
        try {
            Llamada l = Llamadas.llamar(a, b.getUUID(), false);
            comprobar(l != null, "no suena");
            Llamadas.caducar(h.getLevel().getServer(), l, l.creada + 30_000L);
            comprobar(Llamadas.sinVer(h.getLevel().getServer(), b.getUUID()) == 1, "la perdida no queda en el historial");
            comprobar(c.ultimo() == null, "quien no puede escribir deja una llamada perdida en el chat");
        } finally {
            Chats.puedeEscribir = antes;
        }
        h.succeed();
    }

    /**
     * Lo que alguien lleva en la cabeza (una cabeza de jugador pesa lo suyo) solo se manda cuando cambia, y a quien entra
     * después; lo demás de las caras sigue yendo unas veces por segundo.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void cascoDeLasCarasSoloSiCambia(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tcc_ana"), b = jugador(h, "tcc_beto"), c = jugador(h, "tcc_carla");
        MinecraftServer s = h.getLevel().getServer();
        ItemStack cabeza = new ItemStack(Items.PLAYER_HEAD);
        CompoundTag dueno = new CompoundTag();
        dueno.putString("Name", "tcc_ana");
        cabeza.getOrCreateTag().put("SkullOwner", dueno);
        a.setItemSlot(EquipmentSlot.HEAD, cabeza);
        Chat g = Chats.crearGrupo(a, "Cascos", List.of(b.getUUID(), c.getUUID()));
        comprobar(g != null, "no se crea el grupo");
        Llamada l = Llamadas.llamarGrupo(a, g.id, true);
        comprobar(l != null && Llamadas.coger(b), "no empieza la videollamada");
        try {
            long ahora = System.currentTimeMillis();
            Cara uno = cara(capturar(() -> Llamadas.enviarCaras(s, l, ahora)), b, a);
            comprobar(uno != null && uno.casco() != null && uno.casco().is(Items.PLAYER_HEAD) && uno.casco().getTag() != null
                    && uno.casco().getTag().contains("SkullOwner"), "la primera vez no llega lo que lleva en la cabeza");
            Cara dos = cara(capturar(() -> Llamadas.enviarCaras(s, l, ahora)), b, a);
            comprobar(dos != null, "las caras dejan de llegar");
            comprobar(dos.casco() == null, "lo que lleva en la cabeza se manda otra vez sin haber cambiado");
            // entra Carla: a ella sí le llega entero, y a Beto no se le repite
            comprobar(Llamadas.coger(c), "Carla no la coge");
            List<Envio> e = capturar(() -> Llamadas.enviarCaras(s, l, ahora));
            Cara paraCarla = cara(e, c, a), paraBeto = cara(e, b, a);
            comprobar(paraCarla != null && paraCarla.casco() != null && paraCarla.casco().is(Items.PLAYER_HEAD), "a quien entra después no le llega");
            comprobar(paraBeto != null && paraBeto.casco() == null, "al entrar otro se le repite a quien ya lo tenía");
            // se lo cambia: llega el nuevo, una vez
            a.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
            Cara tres = cara(capturar(() -> Llamadas.enviarCaras(s, l, ahora)), b, a);
            comprobar(tres != null && tres.casco() != null && tres.casco().is(Items.GOLDEN_HELMET), "al cambiarse el casco no llega el nuevo");
            Cara cuatro = cara(capturar(() -> Llamadas.enviarCaras(s, l, ahora)), b, a);
            comprobar(cuatro != null && cuatro.casco() == null, "el casco nuevo se repite");
        } finally {
            a.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            Llamadas.colgar(a);
            Llamadas.colgar(b);
        }
        h.succeed();
    }

    /** Las caras de una llamada de grupo no llevan la de un admin en vanish (como el estado): ni que está, ni qué lleva. */
    @GameTest(template = Pruebas.VACIA)
    public static void carasSinElAdminEnVanish(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tcv_ana"), b = jugador(h, "tcv_beto"), admin = jugador(h, "tcv_admin");
        MinecraftServer s = h.getLevel().getServer();
        Chat g = Chats.crearGrupo(a, "Caras", List.of(b.getUUID(), admin.getUUID()));
        comprobar(g != null, "no se crea el grupo");
        Llamada l = Llamadas.llamarGrupo(a, g.id, true);
        comprobar(l != null && Llamadas.coger(b) && Llamadas.coger(admin), "no empieza la videollamada");
        BiPredicate<ServerPlayer, UUID> verAntes = Agenda.verConectado;
        Predicate<UUID> desconAntes = Agenda.comoDesconectado;
        // el admin se pone en vanish en mitad de la llamada
        Agenda.verConectado = verAntes.and((para, quien) -> !quien.equals(admin.getUUID()) || para.getUUID().equals(admin.getUUID()));
        Agenda.comoDesconectado = desconAntes.or(u -> u.equals(admin.getUUID()));
        try {
            List<Envio> e = capturar(() -> Llamadas.enviarCaras(s, l, System.currentTimeMillis()));
            comprobar(cara(e, b, a) != null && cara(e, a, b) != null, "las caras de los demás no llegan");
            comprobar(cara(e, b, admin) == null && cara(e, a, admin) == null, "la cara del admin en vanish les llega a los demás");
            comprobar(cara(e, admin, a) != null && cara(e, admin, b) != null && cara(e, admin, admin) != null, "al admin no le llegan las caras");
        } finally {
            Agenda.verConectado = verAntes;
            Agenda.comoDesconectado = desconAntes;
            Llamadas.colgar(a);
            Llamadas.colgar(b);
        }
        h.succeed();
    }

    /** El micro y la cámara solo avisan a los demás si cambian, y pedir el estado sin que haya cambiado nada no lo repite. */
    @GameTest(template = Pruebas.VACIA)
    public static void microYCamaraSoloAvisanSiCambian(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tmc_ana"), b = jugador(h, "tmc_beto");
        enLlamada(a, b);
        try {
            List<Envio> e1 = capturar(() -> comprobar(Llamadas.silenciar(a, true), "no se silencia"));
            comprobar(cuantos(e1, a, "estado") == 1 && cuantos(e1, b, "estado") == 1, "al silenciarse no se avisa");
            List<Envio> e2 = capturar(() -> Llamadas.silenciar(a, true));
            comprobar(cuantos(e2, a, "estado") == 0 && cuantos(e2, b, "estado") == 0, "silenciar lo que ya está silenciado avisa a todos");
            List<Envio> e3 = capturar(() -> comprobar(Llamadas.camara(a, Llamada.CAM_DELANTERA), "no se enciende la cámara"));
            comprobar(cuantos(e3, b, "estado") == 1, "al encender la cámara no se avisa");
            List<Envio> e4 = capturar(() -> Llamadas.camara(a, Llamada.CAM_DELANTERA));
            comprobar(cuantos(e4, a, "estado") == 0 && cuantos(e4, b, "estado") == 0, "poner la cámara que ya tiene avisa a todos");
            List<Envio> e5 = capturar(() -> comprobar(pedir(a, "estado", x -> {}), "pedir el estado no se atiende"));
            comprobar(cuantos(e5, a, "estado") == 0, "pedir el estado sin que haya cambiado nada lo vuelve a mandar");
        } finally {
            Llamadas.colgar(a);
        }
        h.succeed();
    }

    /** A quien le está sonando una llamada no puede tocar el micro (aún no está dentro). */
    @GameTest(template = Pruebas.VACIA)
    public static void sonandoNoTocaElMicro(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tsn_ana"), b = jugador(h, "tsn_beto");
        Llamada l = Llamadas.llamar(a, b.getUUID(), false);
        comprobar(l != null, "no suena");
        try {
            boolean[] hecho = {false};
            List<Envio> e = capturar(() -> hecho[0] = Llamadas.silenciar(b, true));
            comprobar(!hecho[0] && !l.miembro(b.getUUID()).silenciado, "a quien le está sonando puede tocar el micro");
            comprobar(cuantos(e, a, "estado") == 0, "y se avisa a quien llama");
        } finally {
            Llamadas.colgar(a);
        }
        h.succeed();
    }

    /**
     * Un «llamar» que el servidor no va a atender (a uno mismo, a un grupo que no es suyo) contesta con un fin, para que
     * el móvil no se quede en «Llamando…». Si ya estaba en una llamada, no: se le vuelve a decir cuál es.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void llamarIgnoradoContestaConUnFin(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tli_ana"), b = jugador(h, "tli_beto"), c = jugador(h, "tli_carla");
        List<Envio> e = capturar(() -> pedirLlamar(a, a, false));
        comprobar(fin(e, a) == Llamadas.FIN_NO_PUEDES, "llamarse a uno mismo se ignora sin decir nada");
        List<Envio> e2 = capturar(() -> pedir(a, "llamar_grupo", x -> {
            x.writeVarInt(987_654);
            x.writeBoolean(false);
        }));
        comprobar(fin(e2, a) == Llamadas.FIN_NO_PUEDES, "llamar a un grupo que no existe se ignora sin decir nada");
        Llamada l = enLlamada(a, b);
        try {
            List<Envio> e3 = capturar(() -> pedirLlamar(a, c, false));
            comprobar(!Llamadas.ocupado(c.getUUID()) && Llamadas.de(a.getUUID()) == l, "desde una llamada se puede empezar otra");
            comprobar(cuantos(e3, a, "fin") == 0, "llamar estando en una llamada le cierra la suya");
            EstadoLlamada ea = estado(e3, a);
            comprobar(ea != null && ea.id() == l.id, "llamar estando en una llamada no le vuelve a decir cuál es la suya");
        } finally {
            Llamadas.colgar(a);
        }
        h.succeed();
    }

    private static Path archivoViejo(String carpeta, CompoundTag... perfiles) throws IOException {
        ListTag lista = new ListTag();
        for (CompoundTag p : perfiles) lista.add(p);
        CompoundTag datos = new CompoundTag();
        datos.put("perfiles", lista);
        CompoundTag raiz = new CompoundTag();
        raiz.put("data", datos);
        Path archivo = Files.createTempDirectory(carpeta).resolve("miscelanea_movil.dat");
        NbtIo.writeCompressed(raiz, archivo.toFile());
        return archivo;
    }

    private static CompoundTag perfilViejo(UUID id, String nombre, CompoundTag... llamadas) {
        CompoundTag p = new CompoundTag();
        p.putUUID("id", id);
        p.putString("n", nombre);
        ListTag l = new ListTag();
        for (CompoundTag x : llamadas) l.add(x);
        p.put("llamadas", l);
        return p;
    }

    /**
     * Si el archivo del móvil de antes no se puede leer, el registro de llamadas no queda como «ya traído»: se vuelve a
     * intentar más tarde y, cuando se lee entero, se trae.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void historialDeAntesIlegibleSeReintenta(GameTestHelper h) throws IOException {
        UUID ana = UUID.randomUUID(), beto = UUID.randomUUID();
        Path bueno = archivoViejo("miscelanea-llamadas-bueno", perfilViejo(ana, "Ana", registroViejo(beto, 2000L, 0, 65, false)),
                perfilViejo(beto, "Beto"));
        Path archivo = Files.createTempDirectory("miscelanea-llamadas-reintento").resolve("miscelanea_movil.dat");
        Files.write(archivo, new byte[]{1, 2, 3});
        DatosMovil d = DatosMovil.desde(new CompoundTag());
        long[] t = {90_000_000L};
        LongSupplier antes = Llamadas.reloj;
        Llamadas.reloj = () -> t[0];
        try {
            comprobar(ImportarHistorial.importar(archivo, d) == ImportarHistorial.PENDIENTE, "un archivo ilegible no queda pendiente de reintentar");
            comprobar(!ImportarHistorial.hecha(d), "un archivo que no se ha podido leer queda como ya traído");
            comprobar(!d.tiene(ana, Llamadas.APP.id()), "de un archivo ilegible se trae algo");
            // el archivo ya se puede leer, pero no se vuelve a mirar hasta que pase la espera (se pregunta a cada momento)
            Files.copy(bueno, archivo, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            t[0] += ImportarHistorial.ESPERA_MS - 1;
            comprobar(ImportarHistorial.importar(archivo, d) == ImportarHistorial.PENDIENTE && !d.tiene(ana, Llamadas.APP.id()),
                    "se vuelve a leer el archivo antes de que pase la espera");
            // lo pendiente se guarda (tras un reinicio se sigue por donde iba) y, pasada la espera, se trae
            DatosMovil e = DatosMovil.desde(d.save(new CompoundTag()));
            t[0] += 1;
            comprobar(ImportarHistorial.importar(archivo, e) == 1 && ImportarHistorial.hecha(e), "pasada la espera no se vuelve a intentar");
            comprobar(e.app(ana, Llamadas.APP.id()).getList("h", 10).size() == 1, "al reintentar no se trae el registro de Ana");
            CompoundTag marca = e.general(Llamadas.APP.id()).getCompound("importado");
            comprobar(marca.getInt("perfiles") == 1 && !marca.getBoolean("roto") && !e.general(Llamadas.APP.id()).contains("importando"),
                    "la marca no queda bien después del reintento: " + e.general(Llamadas.APP.id()));
            comprobar(ImportarHistorial.importar(archivo, e) == ImportarHistorial.YA_HECHA, "se trae dos veces");
        } finally {
            Llamadas.reloj = antes;
        }
        h.succeed();
    }

    /** Un archivo que no se deja leer nunca: se intenta unas pocas veces y se deja, con la marca de roto. */
    @GameTest(template = Pruebas.VACIA)
    public static void historialDeAntesRotoSeDeja(GameTestHelper h) throws IOException {
        Path roto = Files.createTempDirectory("miscelanea-llamadas-roto").resolve("miscelanea_movil.dat");
        Files.write(roto, new byte[]{1, 2, 3});
        DatosMovil d = DatosMovil.desde(new CompoundTag());
        long[] t = {95_000_000L};
        LongSupplier antes = Llamadas.reloj;
        Llamadas.reloj = () -> t[0];
        try {
            for (int i = 1; i < ImportarHistorial.INTENTOS; i++) {
                comprobar(ImportarHistorial.importar(roto, d) == ImportarHistorial.PENDIENTE && !ImportarHistorial.hecha(d),
                        "el intento " + i + " no queda pendiente");
                t[0] += ImportarHistorial.ESPERA_MS;
            }
            comprobar(ImportarHistorial.importar(roto, d) == 0 && ImportarHistorial.hecha(d), "al último intento no se deja");
            comprobar(d.general(Llamadas.APP.id()).getCompound("importado").getBoolean("roto"), "un archivo roto no deja la marca de roto");
            t[0] += ImportarHistorial.ESPERA_MS;
            comprobar(ImportarHistorial.importar(roto, d) == ImportarHistorial.YA_HECHA, "después de dejarlo se sigue intentando");
        } finally {
            Llamadas.reloj = antes;
        }
        h.succeed();
    }

    /**
     * Si el registro de un jugador falla a medias, a él no le queda nada (ni medio historial), los demás se traen y no
     * queda como hecho: al reintentar se trae el suyo y a los demás no se les toca.
     */
    @GameTest(template = Pruebas.VACIA)
    public static void historialDeAntesUnoFallaYSeReintenta(GameTestHelper h) throws IOException {
        UUID ana = UUID.randomUUID(), beto = UUID.randomUUID();
        Path archivo = archivoViejo("miscelanea-llamadas-uno-falla",
                perfilViejo(ana, "Ana", registroViejo(beto, 2000L, 0, 65, false)),
                perfilViejo(beto, "Beto", registroViejo(ana, 2000L, 1, 65, false), registroViejo(ana, 1000L, 2, 0, false)));
        DatosMovil d = DatosMovil.desde(new CompoundTag());
        long[] t = {97_000_000L};
        LongSupplier antes = Llamadas.reloj;
        BiFunction<CompoundTag, Map<UUID, String>, ListTag> conversorAntes = ImportarHistorial.conversor;
        Llamadas.reloj = () -> t[0];
        ImportarHistorial.conversor = (p, nombres) -> {
            if (p.getUUID("id").equals(beto)) throw new IllegalStateException("el registro de Beto falla (a propósito, en la prueba)");
            return conversorAntes.apply(p, nombres);
        };
        try {
            comprobar(ImportarHistorial.importar(archivo, d) == ImportarHistorial.PENDIENTE && !ImportarHistorial.hecha(d),
                    "con el registro de uno fallado queda como hecho");
            comprobar(d.app(ana, Llamadas.APP.id()).getList("h", 10).size() == 1, "por el fallo de uno no se trae el de los demás");
            comprobar(!d.tiene(beto, Llamadas.APP.id()), "a quien le falla le queda algo a medias");
            // ya no falla: pasada la espera se trae el suyo, y el de Ana (que ya lo tiene) no se toca
            ImportarHistorial.conversor = conversorAntes;
            d.app(ana, Llamadas.APP.id()).getList("h", 10).getCompound(0).putString("n", "tocado después");
            t[0] += ImportarHistorial.ESPERA_MS;
            comprobar(ImportarHistorial.importar(archivo, d) == 1 && ImportarHistorial.hecha(d), "al reintentar no se trae el que faltaba");
            comprobar(d.app(beto, Llamadas.APP.id()).getList("h", 10).size() == 2, "el registro de Beto no llega entero");
            ListTag ha = d.app(ana, Llamadas.APP.id()).getList("h", 10);
            comprobar(ha.size() == 1 && ha.getCompound(0).getString("n").equals("tocado después"), "al reintentar se pisa el de quien ya lo tenía");
            comprobar(d.general(Llamadas.APP.id()).getCompound("importado").getInt("perfiles") == 2, "la marca no cuenta a los dos");
        } finally {
            Llamadas.reloj = antes;
            ImportarHistorial.conversor = conversorAntes;
        }
        h.succeed();
    }

    /** La pose de mirar el móvil: solo con móvil, solo si cambia, y se quita al soltarlo. */
    @GameTest(template = Pruebas.VACIA)
    public static void poseDeMirarElMovil(GameTestHelper h) {
        ServerPlayer a = jugador(h, "tpo_ana"), b = jugador(h, "tpo_beto", false);
        comprobar(pedir(a, "x", x -> {}) == false, "se atiende una acción que no existe");
        comprobar(MovilRed.despachar(a, PoseMovil.GRUPO, "poner", buf(x -> x.writeByte(PoseMovil.MIRAR))) && PoseMovil.de(a.getUUID()) == PoseMovil.MIRAR,
                "no se pone la pose");
        comprobar(!PoseMovil.poner(a, PoseMovil.MIRAR), "se vuelve a contar la misma pose");
        comprobar(!PoseMovil.poner(a, 7) && PoseMovil.de(a.getUUID()) == PoseMovil.MIRAR, "vale una pose que no existe");
        comprobar(!MovilRed.despachar(b, PoseMovil.GRUPO, "poner", buf(x -> x.writeByte(PoseMovil.MIRAR))) && PoseMovil.de(b.getUUID()) == PoseMovil.NADA,
                "sin móvil se pone la pose");
        comprobar(PoseMovil.poner(a, PoseMovil.NADA) && PoseMovil.de(a.getUUID()) == PoseMovil.NADA, "no se quita la pose");
        h.succeed();
    }
}
