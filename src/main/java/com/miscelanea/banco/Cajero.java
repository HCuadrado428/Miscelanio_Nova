package com.miscelanea.banco;

import com.miscelanea.ConfigServidor;
import com.miscelanea.Miscelanea;
import com.miscelanea.base.Canal;
import com.miscelanea.mixin.ListaJugadoresInvoker;
import com.miscelanea.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * El cajero automático (traído de Nova 3): el único sitio donde el dinero pasa de chips o esmeraldas ({@link Dinero}) a
 * saldo y al revés. También vende <b>fichas de recreativa</b>, como el cajero de antes de Miscelánea ({@code fichas}). No depende del móvil:
 * funciona aunque no se lleve uno.
 *
 * <p>El cliente solo pide («quiero ingresar N en el cajero de ahí»). El servidor comprueba <b>en cada acción</b>, no
 * al abrir la pantalla, que el jugador sigue delante de un cajero que sigue ahí ({@link #delante}), mira su inventario
 * de verdad en ese momento y hace el movimiento entero o no lo hace.
 *
 * <p><b>En creativo no hay cajero</b> (ni ingresar ni retirar): ahí las esmeraldas salen de la nada. Y si el archivo del
 * banco no se pudo leer al arrancar, tampoco, hasta que se reinicie. En los dos casos la pantalla se abre diciéndolo.
 *
 * <p>Quien mueve efectivo queda guardado en disco al acabar ese tic, a la vez que el archivo del banco
 * ({@link Banco#alFinalDelTic}): si el servidor se cae justo después, inventario y saldo cuentan lo mismo.
 *
 * <p>Tiene su propio {@link Canal} ({@code cajero}), aparte del móvil, y su propio tope: {@link #MAX_POR_SEGUNDO} acciones
 * por segundo y jugador; a la primera que pasa se le contesta «más despacio» y las demás se tiran. Del cliente llegan
 * {@code ingresar}, {@code ingresar_todo}, {@code retirar}, {@code retirar_todo} y {@code fichas}, todas con la posición
 * del cajero; al cliente se le manda {@code abrir} (la pantalla) y el {@code resultado} de cada operación con el saldo
 * que queda.
 */
public final class Cajero {

    private Cajero() {}

    /** El canal del cajero: un solo grupo, {@link #GRUPO}. Las pruebas cambian su {@code salida} para ver qué se manda. */
    public static final Canal CANAL = Canal.crear("cajero");
    public static final String GRUPO = "cajero";

    /** A cuántos bloques del cajero (de los ojos al centro del bloque) se puede usar. */
    public static final double ALCANCE = 5.0D;
    /** Lo máximo que puede ocupar lo que manda un cliente en una acción. */
    private static final int MAX_BYTES = 64;
    public static final String ACTIVO = "banco.cajero.activo", PRECIO_FICHA = "banco.cajero.precio_ficha";
    private static final Set<String> ACCIONES_QUE_HAY = Set.of("ingresar", "ingresar_todo", "retirar", "retirar_todo", "fichas");
    /** Cuántas fichas se pueden comprar de una vez. */
    public static final int MAX_FICHAS = 64;

    /** Cuántas acciones por segundo se le atienden a un jugador en el cajero. */
    public static final int MAX_POR_SEGUNDO = 5;

    /** Cómo se guarda en disco a un jugador que acaba de mover efectivo. Solo se cambia en las pruebas. */
    public static Consumer<ServerPlayer> guardarJugador = j -> ((ListaJugadoresInvoker) j.server.getPlayerList()).miscelanea$guardar(j);

    /** Por jugador: en qué segundo del servidor hizo su última acción y cuántas lleva en él. */
    private static final Map<UUID, long[]> ACCIONES = new HashMap<>();
    /** Quién ha movido efectivo en este tic: se le guarda al acabar. */
    private static final Map<UUID, ServerPlayer> POR_GUARDAR = new LinkedHashMap<>();

    /** Pone a cero el tope de acciones por segundo (para las pruebas, que hacen muchas seguidas). */
    public static void reiniciarTopes() {
        ACCIONES.clear();
    }

    /** Cuenta una acción más de ese jugador en este segundo. @return cuántas lleva */
    private static int contar(ServerPlayer j) {
        long segundo = j.server.getTickCount() / 20;
        long[] suyo = ACCIONES.computeIfAbsent(j.getUUID(), u -> new long[2]);
        if (suyo[0] != segundo) {
            suyo[0] = segundo;
            suyo[1] = 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, ++suyo[1]);
    }

    /** Guarda en disco a quienes han movido efectivo desde la última vez. Lo llama el banco al acabar cada tic. */
    static void guardarPendientes() {
        if (POR_GUARDAR.isEmpty()) return;
        List<ServerPlayer> quienes = new ArrayList<>(POR_GUARDAR.values());
        POR_GUARDAR.clear();
        for (ServerPlayer j : quienes) {
            // a quien ya ha salido lo ha guardado el juego al salir, con el inventario como quedó
            if (j.hasDisconnected()) continue;
            try {
                guardarJugador.accept(j);
            } catch (RuntimeException e) {
                Miscelanea.LOGGER.error("[Banco] No se ha podido guardar a {} después de usar el cajero", j.getGameProfile().getName(), e);
            }
        }
    }

    /**
     * Ese jugador queda guardado en el disco al acabar este tic, a la vez que el archivo del banco. Lo usa todo lo que
     * cambia a la vez un inventario y el banco (el cajero, enviar un objeto).
     */
    public static void guardarAlAcabarElTic(ServerPlayer j) {
        POR_GUARDAR.put(j.getUUID(), j);
    }

    static void olvidar(UUID jugador) {
        ACCIONES.remove(jugador);
    }

    static void vaciar() {
        ACCIONES.clear();
        POR_GUARDAR.clear();
    }

    /**
     * Cómo ha acabado una operación del cajero.
     *
     * @param pedido lo que se pidió mover
     * @param hecho  lo que se ha movido de verdad (0 si no se ha hecho nada)
     */
    public record Operacion(Resultado resultado, long pedido, long hecho) {}

    public static void definir(ForgeConfigSpec.Builder b) {
        ConfigServidor.definirBool(b, ACTIVO, true, "Banco: los cajeros automáticos funcionan.");
        ConfigServidor.definirEntero(b, PRECIO_FICHA, 9, 0, 100000,
                "Banco: precio de cada ficha de recreativa en el cajero (en chips de OmegaChips o en esmeraldas). 0 = gratis.");
    }

    static void registrar() {
        // cualquiera puede usar un cajero (no hace falta móvil): lo que se mira es que esté delante de uno, en cada acción
        CANAL.puede = (j, grupo) -> GRUPO.equals(grupo);
        for (String accion : ACCIONES_QUE_HAY) CANAL.alRecibir(GRUPO, accion, (j, datos) -> despachar(j, accion, datos));
    }

    /** Si los cajeros están encendidos en la configuración. */
    public static boolean activo() {
        return ConfigServidor.bool(ACTIVO);
    }

    // ------------------------------------------------------------------ la red

    /**
     * Atiende una acción como llega de un cliente. Lo que no se entiende (acción que no existe, datos cortos) se
     * ignora sin tocar nada.
     *
     * @return si era una acción del cajero bien formada (aunque el banco haya dicho que no)
     */
    public static boolean despachar(ServerPlayer jugador, String accion, FriendlyByteBuf datos) {
        if (datos.readableBytes() > MAX_BYTES || jugador.hasDisconnected()) return false;
        if (!ACCIONES_QUE_HAY.contains(accion)) return false;
        // el tope: a la primera que pasa se le dice «más despacio»; a las siguientes ya ni eso
        int van = contar(jugador);
        if (van > MAX_POR_SEGUNDO) {
            if (van == MAX_POR_SEGUNDO + 1) responder(jugador, Resultado.DEPRISA, 0, 0);
            return false;
        }
        try {
            switch (accion) {
                case "ingresar" -> ingresar(jugador, datos.readBlockPos(), datos.readVarLong());
                case "ingresar_todo" -> ingresarTodo(jugador, datos.readBlockPos());
                case "retirar" -> retirar(jugador, datos.readBlockPos(), datos.readVarLong());
                case "retirar_todo" -> retirarTodo(jugador, datos.readBlockPos());
                case "fichas" -> fichas(jugador, datos.readBlockPos(), datos.readVarInt());
                default -> {
                    return false;
                }
            }
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void enviar(ServerPlayer j, String tipo, Consumer<FriendlyByteBuf> escribir) {
        CANAL.enviar(j, GRUPO, tipo, escribir);
    }

    /** Dice al cliente cómo ha acabado la operación y cuánto saldo queda; si ha cambiado, se entera también su móvil. */
    private static Operacion responder(ServerPlayer j, Resultado r, long pedido, long hecho) {
        long saldo = Banco.saldo(j.server, j.getUUID());
        enviar(j, "resultado", b -> {
            b.writeVarInt(r.ordinal());
            b.writeVarLong(Math.max(0, pedido));
            b.writeVarLong(hecho);
            b.writeVarLong(saldo);
        });
        if (hecho > 0) {
            Banco.enviarEstado(j);
            // ha cambiado lo que lleva encima: se le guarda al acabar el tic, a la vez que el banco
            guardarAlAcabarElTic(j);
        }
        return new Operacion(r, pedido, hecho);
    }

    // ------------------------------------------------------------------ las reglas

    /**
     * Si ese jugador puede usar ahora mismo el cajero de esa posición: los cajeros están encendidos, él está vivo y
     * no es espectador, en ese sitio de su mundo hay un cajero (y el trozo está cargado) y lo tiene a su alcance.
     */
    public static boolean delante(ServerPlayer j, BlockPos pos) {
        if (pos == null || !activo() || !j.isAlive() || j.isSpectator() || j.hasDisconnected()) return false;
        if (!j.level().isLoaded(pos) || !(j.level().getBlockState(pos).getBlock() instanceof CajeroBlock)) return false;
        return j.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= ALCANCE * ALCANCE;
    }

    /**
     * Por qué ese jugador no puede mover efectivo ahora mismo aunque esté delante de un cajero, o null si puede: el
     * banco está cerrado (su archivo no se pudo leer al arrancar) o él está en creativo.
     */
    public static Resultado impedimento(ServerPlayer j) {
        if (Banco.cerrado(j.server)) return Resultado.CERRADO;
        if (j.isCreative()) return Resultado.CREATIVO;
        return null;
    }

    /** El jugador ha usado el bloque: se le abre la pantalla con su saldo y, si no va a poder usarlo, el motivo. */
    public static void abrir(ServerPlayer j, BlockPos pos) {
        if (!delante(j, pos)) return;
        long saldo = Banco.saldo(j.server, j.getUUID());
        Resultado no = impedimento(j);
        enviar(j, "abrir", b -> {
            b.writeBlockPos(pos);
            b.writeVarLong(saldo);
            // 0: todo en orden; si no, el motivo (su número de orden más uno)
            b.writeVarInt(no == null ? 0 : no.ordinal() + 1);
            // el precio de cada ficha, para enseñarlo antes de comprar
            b.writeVarInt(ConfigServidor.entero(PRECIO_FICHA));
        });
    }

    /** Ingresa {@code n} de lo que lleva en el inventario: se le quita exactamente eso y se suma a su saldo, o nada. */
    public static Operacion ingresar(ServerPlayer j, BlockPos pos, long n) {
        if (!delante(j, pos)) return responder(j, Resultado.LEJOS, n, 0);
        Resultado no = impedimento(j);
        if (no != null) return responder(j, no, n, 0);
        if (n <= 0) return responder(j, Resultado.IMPORTE, n, 0);
        if (n > Dinero.enInventario(j)) return responder(j, Resultado.SIN_EFECTIVO, n, 0);
        DatosBanco d = DatosBanco.de(j.server);
        DatosBanco.Cuenta c = d.cuenta(j.getUUID());
        if (n > Banco.SALDO_MAXIMO - c.saldo) return responder(j, Resultado.LLENO, n, 0);
        if (!Dinero.cobrar(j, n)) return responder(j, Resultado.SIN_HUECO, n, 0);
        c.saldo += n;
        d.anotar(c, Movimiento.INGRESO, null, "", n, "", Banco.tope());
        d.cambiado();
        Banco.apuntar(j.getGameProfile().getName() + " ingresa " + n + " en el cajero de " + lugar(j, pos) + " (saldo " + c.saldo + ")");
        return responder(j, Resultado.HECHO, n, n);
    }

    /** Ingresa todo el dinero que lleva encima (o lo que quepa en la cuenta). */
    public static Operacion ingresarTodo(ServerPlayer j, BlockPos pos) {
        if (!delante(j, pos)) return responder(j, Resultado.LEJOS, 0, 0);
        Resultado no = impedimento(j);
        if (no != null) return responder(j, no, 0, 0);
        long hay = Dinero.enInventario(j);
        if (hay <= 0) return responder(j, Resultado.SIN_EFECTIVO, 0, 0);
        long cabe = Banco.SALDO_MAXIMO - Banco.saldo(j.server, j.getUUID());
        if (cabe <= 0) return responder(j, Resultado.LLENO, hay, 0);
        return ingresar(j, pos, Math.min(hay, cabe));
    }

    /**
     * Retira {@code n} del saldo en bloques y esmeraldas, con los menos objetos posibles. Si no cabe todo en el
     * inventario, se da lo que cabe y el resto se queda en el saldo: nada va al suelo.
     */
    public static Operacion retirar(ServerPlayer j, BlockPos pos, long n) {
        if (!delante(j, pos)) return responder(j, Resultado.LEJOS, n, 0);
        Resultado no = impedimento(j);
        if (no != null) return responder(j, no, n, 0);
        if (n <= 0) return responder(j, Resultado.IMPORTE, n, 0);
        DatosBanco d = DatosBanco.de(j.server);
        DatosBanco.Cuenta c = d.cuenta(j.getUUID());
        if (n > c.saldo) return responder(j, Resultado.SIN_SALDO, n, 0);
        long dado = Dinero.dar(j, n);
        if (dado <= 0) return responder(j, Resultado.SIN_HUECO, n, 0);
        c.saldo -= dado;
        d.anotar(c, Movimiento.RETIRADA, null, "", -dado, "", Banco.tope());
        d.cambiado();
        Banco.apuntar(j.getGameProfile().getName() + " retira " + dado + (dado < n ? " de " + n + " pedidos" : "") + " en el cajero de "
                + lugar(j, pos) + " (saldo " + c.saldo + ")");
        return responder(j, dado == n ? Resultado.HECHO : Resultado.PARCIAL, n, dado);
    }

    /** Retira todo el saldo (o lo que quepa en el inventario). */
    public static Operacion retirarTodo(ServerPlayer j, BlockPos pos) {
        if (!delante(j, pos)) return responder(j, Resultado.LEJOS, 0, 0);
        Resultado no = impedimento(j);
        if (no != null) return responder(j, no, 0, 0);
        long saldo = Banco.saldo(j.server, j.getUUID());
        if (saldo <= 0) return responder(j, Resultado.SIN_SALDO, 0, 0);
        return retirar(j, pos, saldo);
    }

    /**
     * Compra {@code n} fichas de recreativa (de 1 a {@link #MAX_FICHAS}) al precio de la configuración, que se resta del
     * saldo. Solo las que quepan en el inventario: se cobran esas y ninguna va al suelo.
     */
    public static Operacion fichas(ServerPlayer j, BlockPos pos, int n) {
        if (!delante(j, pos)) return responder(j, Resultado.LEJOS, n, 0);
        Resultado no = impedimento(j);
        if (no != null) return responder(j, no, n, 0);
        if (n <= 0 || n > MAX_FICHAS) return responder(j, Resultado.IMPORTE, n, 0);
        long precio = ConfigServidor.entero(PRECIO_FICHA);
        int caben = Banco.cabe(j.getInventory(), new ItemStack(ModItems.FICHA.get(), n));
        int dar = Math.min(n, caben);
        if (dar <= 0) return responder(j, Resultado.SIN_HUECO, n, 0);
        DatosBanco d = DatosBanco.de(j.server);
        DatosBanco.Cuenta c = d.cuenta(j.getUUID());
        if (precio * dar > c.saldo) return responder(j, Resultado.SIN_SALDO, n, 0);
        j.getInventory().add(new ItemStack(ModItems.FICHA.get(), dar));
        j.getInventory().setChanged();
        long cobrado = precio * dar;
        c.saldo -= cobrado;
        d.anotar(c, Movimiento.FICHAS, null, "", -cobrado, String.valueOf(dar), Banco.tope());
        d.cambiado();
        Banco.apuntar(j.getGameProfile().getName() + " compra " + dar + " fichas por " + cobrado + " en el cajero de " + lugar(j, pos)
                + " (saldo " + c.saldo + ")");
        // lo que ha cambiado de verdad son las fichas: «hecho» es cuántas
        Operacion r = responder(j, dar == n ? Resultado.HECHO : Resultado.PARCIAL, n, dar);
        if (cobrado == 0) guardarAlAcabarElTic(j);
        return r;
    }

    private static String lugar(ServerPlayer j, BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ() + " (" + j.level().dimension().location() + ")";
    }
}
