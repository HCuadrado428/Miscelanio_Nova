package com.miscelanea.pruebas;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.base.Base;
import com.miscelanea.base.Canal;
import com.miscelanea.base.CanalPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import static com.miscelanea.pruebas.Pruebas.comprobar;

/** El canal de dos sentidos que usarán el móvil y el panel: permisos, topes, fallos y lo que se manda. */
@GameTestHolder(Miscelanea.MOD_ID)
@PrefixGameTestTemplate(false)
public class CanalPruebas {

    /** El canal de las pruebas (uno para todas: un id solo se puede crear una vez). */
    private static final Canal CANAL = Canal.crear("prueba");
    /** Lo que han recibido los manejadores. */
    private static final List<String> RECIBIDO = new ArrayList<>();

    static {
        CANAL.alRecibir("app", "sumar", (j, b) -> RECIBIDO.add("sumar " + b.readVarInt()));
        CANAL.alRecibir("app", "fallar", (j, b) -> {
            throw new IllegalArgumentException("a propósito");
        });
        CANAL.alRecibir("otra", "sumar", (j, b) -> RECIBIDO.add("otra"));
    }

    private static FriendlyByteBuf numero(int n) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        b.writeVarInt(n);
        return b;
    }

    /** Hace la prueba con el canal en ese estado y lo deja como estaba. */
    private static void con(BiPredicate<ServerPlayer, String> puede, Predicate<ServerPlayer> bloqueado, Runnable prueba) {
        BiPredicate<ServerPlayer, String> puedeAntes = CANAL.puede;
        Predicate<ServerPlayer> bloqueadoAntes = CANAL.bloqueado;
        RECIBIDO.clear();
        try {
            CANAL.puede = puede;
            CANAL.bloqueado = bloqueado;
            prueba.run();
        } finally {
            CANAL.puede = puedeAntes;
            CANAL.bloqueado = bloqueadoAntes;
            RECIBIDO.clear();
        }
    }

    @GameTest(template = Pruebas.VACIA)
    public static void sinPermisoNoLlega(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "canal_sin_permiso");
        con((x, g) -> false, x -> false, () -> {
            comprobar(!CANAL.despachar(j, "app", "sumar", numero(3)), "sin permiso se ha despachado");
            comprobar(RECIBIDO.isEmpty(), "sin permiso ha llegado: " + RECIBIDO);
        });
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void conPermisoLlegaYElPermisoEsPorGrupo(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "canal_con_permiso");
        con((x, g) -> g.equals("app"), x -> false, () -> {
            comprobar(CANAL.despachar(j, "app", "sumar", numero(3)), "con permiso no se ha despachado");
            comprobar(!CANAL.despachar(j, "otra", "sumar", numero(1)), "se ha despachado en un grupo sin permiso");
            comprobar(RECIBIDO.equals(List.of("sumar 3")), "ha llegado " + RECIBIDO);
        });
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void bloqueadoNoLlega(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "canal_bloqueado");
        con((x, g) -> true, x -> x == j, () -> {
            comprobar(!CANAL.despachar(j, "app", "sumar", numero(3)), "bloqueado se ha despachado");
            comprobar(RECIBIDO.isEmpty(), "bloqueado ha llegado: " + RECIBIDO);
        });
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void desconocidaODemasiadoGrandeNoLlega(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "canal_grande");
        con((x, g) -> true, x -> false, () -> {
            comprobar(!CANAL.despachar(j, "app", "no_existe", numero(1)), "una acción desconocida se ha despachado");
            FriendlyByteBuf grande = new FriendlyByteBuf(Unpooled.buffer());
            grande.writeBytes(new byte[Canal.MAX_BYTES + 1]);
            comprobar(!CANAL.despachar(j, "app", "sumar", grande), "una acción enorme se ha despachado");
            comprobar(RECIBIDO.isEmpty(), "ha llegado: " + RECIBIDO);
        });
        h.succeed();
    }

    /** Un manejador que falla (datos malos de un cliente trucado) no tira nada: la acción se ignora. */
    @GameTest(template = Pruebas.VACIA)
    public static void unFalloSeIgnora(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "canal_fallo");
        con((x, g) -> true, x -> false, () -> {
            comprobar(!CANAL.despachar(j, "app", "fallar", numero(1)), "una acción que falla cuenta como atendida");
            // y con datos que no se pueden leer (falta el número)
            comprobar(!CANAL.despachar(j, "app", "sumar", new FriendlyByteBuf(Unpooled.buffer())), "unos datos ilegibles cuentan como atendidos");
        });
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void topePorSegundo(GameTestHelper h) {
        UUID id = UUID.nameUUIDFromBytes("canal_tope".getBytes());
        int tope = ConfigServidor.entero(Base.ACCIONES_POR_SEGUNDO);
        comprobar(tope >= 5, "el tope de acciones por segundo es " + tope);
        Canal.nuevoSegundo();
        for (int i = 0; i < tope; i++) comprobar(CANAL.dentroDelTope(id), "la acción " + (i + 1) + " ya pasa del tope de " + tope);
        comprobar(!CANAL.dentroDelTope(id), "la acción " + (tope + 1) + " no pasa del tope");
        Canal.nuevoSegundo();
        comprobar(CANAL.dentroDelTope(id), "tras un segundo nuevo sigue pasado del tope");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void enviarLlevaCanalGrupoTipoYDatos(GameTestHelper h) {
        ServerPlayer j = Pruebas.jugador(h, "canal_enviar");
        List<CanalPacket.AlCliente> enviados = new ArrayList<>();
        BiConsumer<ServerPlayer, CanalPacket.AlCliente> antes = CANAL.salida;
        try {
            CANAL.salida = (x, m) -> enviados.add(m);
            CANAL.enviar(j, "app", "saldo", b -> b.writeVarInt(42));
        } finally {
            CANAL.salida = antes;
        }
        comprobar(enviados.size() == 1, "se han mandado " + enviados.size());
        CanalPacket.AlCliente m = enviados.get(0);
        comprobar(m.canal().equals("prueba") && m.grupo().equals("app") && m.tipo().equals("saldo"), "se ha mandado " + m);
        comprobar(new FriendlyByteBuf(Unpooled.wrappedBuffer(m.datos())).readVarInt() == 42, "los datos no son 42");
        h.succeed();
    }

    /** El paquete de acción va y vuelve igual; uno con nombres de más se queda en no válido (y se tira sin echar a nadie). */
    @GameTest(template = Pruebas.VACIA)
    public static void paqueteDeAccion(GameTestHelper h) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        new CanalPacket.AlServidor("prueba", "app", "sumar", new byte[]{1, 2, 3}).encode(b);
        CanalPacket.AlServidor m = CanalPacket.AlServidor.decode(b);
        comprobar(m.valido() && m.canal().equals("prueba") && m.grupo().equals("app") && m.accion().equals("sumar")
                && m.datos().length == 3, "el paquete no vuelve igual");

        FriendlyByteBuf malo = new FriendlyByteBuf(Unpooled.buffer());
        malo.writeUtf("x".repeat(200));
        comprobar(!CanalPacket.AlServidor.decode(malo).valido(), "un paquete con un nombre enorme se da por válido");
        h.succeed();
    }

    @GameTest(template = Pruebas.VACIA)
    public static void nombresRaros(GameTestHelper h) {
        boolean fallo = false;
        try {
            CANAL.alRecibir("App Mayúsculas", "x", (j, b) -> {});
        } catch (IllegalArgumentException e) {
            fallo = true;
        }
        comprobar(fallo, "un grupo con mayúsculas y espacios se ha aceptado");
        fallo = false;
        try {
            Canal.crear("prueba");
        } catch (IllegalStateException e) {
            fallo = true;
        }
        comprobar(fallo, "se ha podido crear dos veces el mismo canal");
        comprobar(Canal.de("prueba") == CANAL && Canal.de("no_existe") == null, "Canal.de se equivoca");
        h.succeed();
    }
}
