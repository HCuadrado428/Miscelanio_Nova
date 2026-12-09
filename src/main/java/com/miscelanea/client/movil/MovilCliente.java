package com.miscelanea.client.movil;

import com.miscelanea.Miscelanea;
import com.miscelanea.client.base.CanalCliente;
import com.miscelanea.movil.Movil;
import com.miscelanea.movil.MovilItem;
import com.miscelanea.movil.MovilRegistro;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * El móvil en el cliente (traído de Nova 3): lo que el servidor le ha contado (apps activas y datos guardados), la tecla
 * para abrirlo y la mensajería con el servidor por el canal {@code movil} ({@link CanalCliente}). Lo que se ve está en
 * {@link MovilScreen} y en las vistas de cada app.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class MovilCliente {

    private MovilCliente() {}

    /** El canal del móvil. */
    public static final String CANAL = "movil";

    /** La tecla del móvil (B), la misma de siempre: quien la tenía cambiada la conserva. La registra {@link MovilClienteMod}. */
    public static final KeyMapping TECLA = new KeyMapping("key.miscelanea.movil", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B, com.miscelanea.client.combate.LlaveCliente.CATEGORIA);

    /** Las apps que el servidor tiene activas. */
    public static final Set<String> APPS_ACTIVAS = new HashSet<>();
    /** Los datos guardados de este jugador, por app, tal como los tiene el servidor. */
    private static final Map<String, CompoundTag> DATOS = new HashMap<>();

    /**
     * Hasta cuándo (hora de este cliente, {@link net.minecraft.Util#getMillis}) tiene el móvil quitado por un admin: 0 si
     * no lo tiene, {@link Long#MAX_VALUE} si es hasta que se lo devuelvan. Mientras, el móvil solo enseña un aviso.
     */
    public static long castigoHasta;
    /** Lo que se hace al quitarle el móvil un admin (antes de cerrarlo): lo apuntan las apps que tienen algo en marcha. */
    private static final List<Runnable> AL_QUITAR = new ArrayList<>();

    /**
     * Otras pantallas que pueden ocupar el sitio del móvil al abrirlo (la llamada en curso del móvil de antes): con el
     * color de la carcasa dan la pantalla que abrir, o null si no hay nada que enseñar antes que el inicio.
     */
    private static final List<IntFunction<Screen>> DESVIOS = new ArrayList<>();
    /** Lo que se hace cada tic mientras se mira el móvil, y al guardarlo (la pose de mirar el móvil, por ejemplo). */
    private static final List<Runnable> MIENTRAS_ABIERTO = new ArrayList<>(), AL_CERRAR = new ArrayList<>(), AL_SALIR = new ArrayList<>();

    /** Una app quiere enterarse de cuándo un admin le quita el móvil a este jugador (para cortar lo que tenga en marcha). */
    public static void alQuitarMovil(Runnable que) {
        AL_QUITAR.add(que);
    }

    /** Una pantalla que se abre en vez del inicio si toca (ver {@link #DESVIOS}). */
    public static void desvio(IntFunction<Screen> que) {
        DESVIOS.add(que);
    }

    /** Algo que se hace cada tic con la pantalla del móvil abierta. */
    public static void mientrasAbierto(Runnable que) {
        MIENTRAS_ABIERTO.add(que);
    }

    /** Algo que se hace al guardar el móvil. */
    public static void alCerrar(Runnable que) {
        AL_CERRAR.add(que);
    }

    /** Lo que se hace al final de cada tic del cliente (lo usan las apps que llevan cosas en marcha). */
    private static final List<java.util.function.Consumer<Minecraft>> CADA_TIC = new ArrayList<>();

    /** Algo que se hace al final de cada tic del cliente, con o sin el móvil abierto. */
    public static void cadaTic(java.util.function.Consumer<Minecraft> que) {
        CADA_TIC.add(que);
    }

    /** Algo que se hace al salir del servidor (vaciar lo que se sabía). */
    public static void alSalir(Runnable que) {
        AL_SALIR.add(que);
    }

    static void abierto() {
        MIENTRAS_ABIERTO.forEach(Runnable::run);
    }

    static void cerrado() {
        AL_CERRAR.forEach(Runnable::run);
    }

    /** Si un admin le ha quitado el móvil y todavía no se lo ha devuelto. */
    public static boolean castigado() {
        return castigoHasta != 0 && (castigoHasta == Long.MAX_VALUE || net.minecraft.Util.getMillis() < castigoHasta);
    }

    /** Los datos guardados de esa app (vacíos si el servidor aún no ha mandado nada). Son de solo lectura. */
    public static CompoundTag datos(String app) {
        return DATOS.computeIfAbsent(app, a -> new CompoundTag());
    }

    /** Pide al servidor una acción de una app. */
    public static void accion(String app, String accion, Consumer<FriendlyByteBuf> escribir) {
        CanalCliente.accion(CANAL, app, accion, escribir);
    }

    /** Lo que hace el cliente cuando el servidor le manda eso de esa app. Se ejecuta en el hilo del juego. */
    public static void alRecibir(String app, String tipo, Consumer<FriendlyByteBuf> manejador) {
        CanalCliente.alRecibir(CANAL, app, tipo, manejador);
    }

    /** Abre la pantalla del móvil con ese color de carcasa (o lo que deba ocupar su sitio). */
    public static void abrir(int color) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MovilScreen) return;
        if (!castigado())
            for (IntFunction<Screen> d : DESVIOS) {
                Screen s = d.apply(color);
                if (s != null) {
                    mc.setScreen(s);
                    return;
                }
            }
        mc.setScreen(new MovilScreen(color));
    }

    /** El móvil que lleva encima (primero el de la mano), o vacío. */
    public static ItemStack elMovil(Player j) {
        if (MovilRegistro.esMovil(j.getMainHandItem())) return j.getMainHandItem();
        if (MovilRegistro.esMovil(j.getOffhandItem())) return j.getOffhandItem();
        for (ItemStack s : j.getInventory().items)
            if (MovilRegistro.esMovil(s)) return s;
        return ItemStack.EMPTY;
    }

    /** El color de la carcasa del móvil que lleva encima (o el de fábrica). */
    public static int colorDelMovil() {
        Player j = Minecraft.getInstance().player;
        ItemStack s = j == null ? ItemStack.EMPTY : elMovil(j);
        return s.isEmpty() ? MovilItem.COLOR_BASE : MovilItem.color(s);
    }

    private static boolean registrado;

    /** Lo que el cliente atiende del móvil (lo llama {@link MovilClienteMod} al arrancar). */
    static void registrar() {
        if (registrado) return;
        registrado = true;
        alRecibir(Movil.BASE, "castigo", b -> {
            long queda = b.readLong();
            boolean antes = castigado();
            castigoHasta = queda < 0 ? Long.MAX_VALUE : queda == 0 ? 0 : net.minecraft.Util.getMillis() + queda;
            // se lo acaban de quitar: lo que tuviera en marcha se corta antes de cerrar
            if (!antes && castigado()) for (Runnable r : AL_QUITAR) r.run();
            Minecraft mc = Minecraft.getInstance();
            if (antes != castigado() && mc.screen instanceof MovilScreen) mc.setScreen(null);
        });
        alRecibir(Movil.BASE, "apps", b -> {
            APPS_ACTIVAS.clear();
            APPS_ACTIVAS.addAll(b.readList(FriendlyByteBuf::readUtf));
        });
        alRecibir(Movil.BASE, "datos", b -> {
            String app = b.readUtf();
            CompoundTag tag = b.readNbt();
            DATOS.put(app, tag == null ? new CompoundTag() : tag);
        });
    }

    @SubscribeEvent
    public static void tic(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        for (java.util.function.Consumer<Minecraft> que : CADA_TIC) que.accept(mc);
        while (TECLA.consumeClick()) {
            if (mc.player == null || mc.screen != null) continue;
            ItemStack movil = elMovil(mc.player);
            if (movil.isEmpty()) mc.player.displayClientMessage(Component.translatable("msg.miscelanea.movil_no"), true);
            else abrir(MovilItem.color(movil));
        }
    }

    @SubscribeEvent
    public static void salir(ClientPlayerNetworkEvent.LoggingOut e) {
        APPS_ACTIVAS.clear();
        DATOS.clear();
        castigoHasta = 0;
        AL_SALIR.forEach(Runnable::run);
    }
}
