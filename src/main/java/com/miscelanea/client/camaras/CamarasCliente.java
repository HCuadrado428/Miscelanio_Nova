package com.miscelanea.client.camaras;

import com.miscelanea.Miscelanea;
import com.miscelanea.camaras.CamarasRed;
import com.miscelanea.mixin.GameRendererAccessor;
import com.miscelanea.mixin.LevelRendererAccessor;
import com.miscelanea.mixin.MinecraftAccessor;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * Las cámaras de vigilancia en este cliente, al estilo de los marcos de SecurityCraft: el servidor me manda el mundo de
 * alrededor de las cámaras que miro (ver {@link MundoCamaras}) y soy yo quien dibuja lo que ve cada una, en una textura que
 * luego enseñan las teles, los monitores, la pantalla grande y el móvil. Solo se dibujan las cámaras que tengo en pantalla,
 * una por fotograma y a unas 15 imágenes por segundo cada una.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CamarasCliente {
    private CamarasCliente() {}

    /** Con Embeddium (o Rubidium/Sodium) el mundo lo dibuja él: sabe solo qué se ve desde cada cámara. */
    public static final boolean EMBEDDIUM = ModList.get().isLoaded("embeddium") || ModList.get().isLoaded("rubidium") || ModList.get().isLoaded("sodium");

    /** Se está dibujando una cámara de vigilancia (la cámara del móvil no debe copiar esa imagen). */
    public static volatile boolean dibujando;

    /** Cada cuánto se vuelve a dibujar una misma cámara (milisegundos). */
    private static final long INTERVALO = 66;

    // ------------------------------------------------------------------ ver
    /** Las cámaras que me manda el servidor, por canal. */
    private static final Map<Integer, SenalCamara> SENALES = new HashMap<>();
    private static final Map<Integer, Long> VISTOS = new HashMap<>();
    private static List<Integer> lista = List.of();
    private static Map<Integer, String> NOMBRES = Map.of();

    /** Nombre de la cámara de un canal (el de la cámara renombrada), o "". */
    public static String nombre(int canal) {
        return NOMBRES.getOrDefault(canal, "");
    }

    /** La tele enseña este canal (se llama al dibujarla). 0 = automático: se pide la lista y se rota. */
    public static void visto(int canal) {
        VISTOS.put(canal, Util.getMillis());
    }

    private static long listaPedida;

    /** Pedir la lista de cámaras con sus nombres (rótulos, flechas de la pantalla grande y del móvil). */
    public static void pedirLista() {
        listaPedida = Util.getMillis();
    }

    /** Canal que enseña de verdad una tele: el suyo, o en automático el que toca (rota cada 6 s entre los que existen). */
    public static int efectivo(int canal) {
        if (canal != 0) return canal;
        if (lista.isEmpty()) return 0;
        return lista.get((int) ((Util.getMillis() / 6000) % lista.size()));
    }

    @Nullable
    public static SenalCamara senal(int canal) {
        return SENALES.get(canal);
    }

    /** ¿Hay imagen? (se ha dibujado hace menos de dos segundos) */
    public static boolean hayEnvio(int canal) {
        SenalCamara s = SENALES.get(canal);
        return s != null && s.rl != null && s.total > 0 && Util.getMillis() - s.ultimo < 2000;
    }

    /** Imágenes dibujadas de un canal (para las pruebas). */
    public static int recibidos(int canal) {
        SenalCamara s = SENALES.get(canal);
        return s == null ? 0 : s.total;
    }

    /** Lo que se ve ahora por ese canal, para mirarlo en las pruebas (hay que cerrarla), o null. */
    @Nullable
    public static NativeImage captura(int canal) {
        SenalCamara s = SENALES.get(canal);
        return s == null || s.salida == null || s.total == 0 ? null : com.miscelanea.client.movil.viejo.MovilCaptura.descargar(s.salida);
    }

    /** Para las pruebas: cuántas cámaras me manda el servidor y cuántas secciones del mundo se ven desde esa. */
    public static String estado(int canal) {
        SenalCamara s = SENALES.get(canal);
        return SENALES.size() + " señales, " + MundoCamaras.cuantos() + " trozos de cámara guardados"
                + (s == null ? ", el canal no llega" : ", canal " + canal + (s.lista ? " listo" : " esperando a la cámara") + ", " + s.secciones() + " secciones a la vista");
    }

    /** ¿Cae ese trozo de mundo en la zona de alguna cámara que estoy viendo? */
    public static boolean enZona(int x, int z) {
        for (SenalCamara s : SENALES.values()) if (s.cubre(x, z, 1)) return true;
        return false;
    }

    public static void recibir(int tipo, FriendlyByteBuf b) {
        try {
            switch (tipo) {
                case CamarasRed.S_SENALES -> {
                    int n = Math.min(32, b.readVarInt());
                    Set<Integer> llegan = new HashSet<>();
                    for (int i = 0; i < n; i++) {
                        int canal = b.readVarInt();
                        BlockPos pos = b.readBlockPos();
                        int radio = b.readUnsignedByte();
                        boolean lista = b.readBoolean();
                        double ox = b.readDouble(), oy = b.readDouble(), oz = b.readDouble();
                        float yaw = b.readFloat(), pitch = b.readFloat();
                        llegan.add(canal);
                        SenalCamara s = SENALES.get(canal);
                        if (s != null && (!s.pos.equals(pos) || s.radio != radio)) {
                            s.cerrar();
                            s = null;
                        }
                        if (s == null) {
                            s = new SenalCamara(canal, pos, radio);
                            SENALES.put(canal, s);
                        }
                        s.lista = lista;
                        s.ox = ox;
                        s.oy = oy;
                        s.oz = oz;
                        s.yaw = yaw;
                        s.pitch = pitch;
                    }
                    SENALES.entrySet().removeIf(e -> {
                        if (llegan.contains(e.getKey())) return false;
                        e.getValue().cerrar();
                        return true;
                    });
                }
                case CamarasRed.S_LISTA -> {
                    int n = Math.min(100, b.readVarInt());
                    List<Integer> l = new ArrayList<>();
                    Map<Integer, String> nombres = new HashMap<>();
                    for (int i = 0; i < n; i++) {
                        int c = b.readVarInt();
                        l.add(c);
                        nombres.put(c, b.readUtf(32));
                    }
                    lista = l;
                    NOMBRES = nombres;
                }
                default -> {
                }
            }
        } catch (Exception ignored) {
        }
    }

    /** Al salir del mundo o cambiar de dimensión: se olvida todo. */
    public static void limpiar() {
        for (SenalCamara s : SENALES.values()) s.cerrar();
        SENALES.clear();
        VISTOS.clear();
        MundoCamaras.limpiar();
        lista = List.of();
        NOMBRES = Map.of();
        falsa = null;
    }

    @SubscribeEvent
    public static void salir(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) {
        limpiar();
        nivelAnterior = null;
    }

    private static net.minecraft.client.multiplayer.ClientLevel nivelAnterior;

    // ------------------------------------------------------------------ cada tick: decir qué se mira
    private static int tick;
    private static boolean mirabaAlgo;

    /*
     * Mientras se dibuja una cámara, lo que le pasa al jugador (catalejo, correr, borrachera, sustos, retroceso de las
     * armas...) no puede salir en la imagen: el ángulo de visión y el giro son los de la cámara, y nada más.
     */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void fovCamara(net.minecraftforge.client.event.ViewportEvent.ComputeFov e) {
        if (dibujando && e.usedConfiguredFov()) e.setFOV(Minecraft.getInstance().options.fov().get());
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void giroCamara(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles e) {
        if (!dibujando || falsa == null) return;
        e.setYaw(falsa.getYRot());
        e.setPitch(falsa.getXRot());
        e.setRoll(0);
    }

    @SubscribeEvent
    public static void tic(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        // otro mundo (otra dimensión): lo que había era del anterior
        if (mc.level != nivelAnterior) {
            if (nivelAnterior != null) limpiar();
            nivelAnterior = mc.level;
        }
        if (++tick % 10 != 0) return;
        long ahora = Util.getMillis();
        VISTOS.values().removeIf(t -> ahora - t > 700);
        Set<Integer> c = new TreeSet<>(VISTOS.keySet());
        // en automático también interesan los canales que rota la tele (el 0 en sí solo pide la lista de cámaras)
        if (c.contains(0)) c.add(efectivo(0));
        if (ahora - listaPedida < 700) c.add(0);
        if (c.isEmpty() && !mirabaAlgo) return;
        mirabaAlgo = !c.isEmpty();
        CamarasRed.alServidor(CamarasRed.C_VER, b -> {
            b.writeVarInt(c.size());
            for (int x : c) b.writeVarInt(x);
        });
    }

    // ------------------------------------------------------------------ cada fotograma: dibujar una de las cámaras que miro
    private static ArmorStand falsa;
    private static net.minecraft.client.Camera camaraPropia;
    private static boolean avisado;

    /** ¿Tengo esa cámara en pantalla ahora (en una tele, en la pantalla grande o en el móvil)? */
    private static boolean enPantalla(int canal, long ahora) {
        Long t = VISTOS.get(canal);
        if (t != null && ahora - t < 1000) return true;
        Long auto = VISTOS.get(0);
        return auto != null && ahora - auto < 1000 && efectivo(0) == canal;
    }

    @SubscribeEvent
    public static void fotograma(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END || SENALES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.level != nivelAnterior) return;
        long ahora = Util.getMillis();
        // la que lleva más tiempo sin dibujarse de las que tengo en pantalla
        SenalCamara toca = null;
        for (SenalCamara s : SENALES.values()) {
            if (!s.lista || ahora - s.ultimo < INTERVALO || !enPantalla(s.canal, ahora)) continue;
            if (toca == null || s.ultimo < toca.ultimo) toca = s;
        }
        if (toca != null) dibujar(mc, toca);
    }

    /** Dibuja el mundo desde la cámara en su textura, dejando el juego como estaba. */
    private static void dibujar(Minecraft mc, SenalCamara s) {
        var gr = mc.gameRenderer;
        LevelRenderer lr = mc.levelRenderer;
        var acceso = (LevelRendererAccessor) lr;
        Window ventana = mc.getWindow();
        RenderTarget original = mc.getMainRenderTarget();
        Entity camaraAntes = mc.getCameraEntity();
        CameraType tipoAntes = mc.options.getCameraType();
        net.minecraft.client.Camera camJugador = gr.getMainCamera();
        var miraAntes = mc.hitResult;
        var entidadMiraAntes = mc.crosshairPickEntity;
        Matrix4f proyAntes = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting ordenAntes = RenderSystem.getVertexSorting();
        int anchoAntes = ventana.getWidth(), altoAntes = ventana.getHeight();
        float mareo = mc.player.spinningEffectIntensity, mareoAntes = mc.player.oSpinningEffectIntensity;
        // con gráficos "fabulosos" el juego dibuja por capas en texturas del tamaño de la ventana: aquí no
        RenderTarget capa1 = acceso.miscelanea$translucido(), capa2 = acceso.miscelanea$objetos(), capa3 = acceso.miscelanea$particulas(),
                capa4 = acceso.miscelanea$clima(), capa5 = acceso.miscelanea$nubes();
        PostChain cadena = acceso.miscelanea$transparencia();
        ObjectArrayList<LevelRenderer.RenderChunkInfo> seccionesJugador = EMBEDDIUM ? null : lr.renderChunksInFrustum.clone();
        boolean bien = false;
        try {
            MundoCamaras.comprobarFabrica(mc);
            s.prepararLienzos();
            if (falsa == null || falsa.level() != mc.level) falsa = new ArmorStand(mc.level, s.ox, s.oy, s.oz);
            // los pies en el punto exacto de la lente: la cámara propia (camaraPropia) nunca pasa por el tic del juego, así que
            // su "altura de los ojos" es siempre 0 y mira desde los pies de esta entidad. (Antes se le restaba la altura de los
            // ojos y la imagen salía desde casi dos bloques más abajo: desde dentro del suelo.)
            falsa.moveTo(s.ox, s.oy, s.oz, s.yaw, s.pitch);
            falsa.setYHeadRot(s.yaw);
            falsa.yHeadRotO = s.yaw;
            falsa.xo = falsa.xOld = falsa.getX();
            falsa.yo = falsa.yOld = falsa.getY();
            falsa.zo = falsa.zOld = falsa.getZ();
            falsa.yRotO = s.yaw;
            falsa.xRotO = s.pitch;
            if (camaraPropia == null) camaraPropia = new net.minecraft.client.Camera();
            mc.renderBuffers().bufferSource().endBatch();      // lo que quedara por pintar del jugador, antes de cambiar nada
            dibujando = true;
            ((MinecraftAccessor) mc).miscelanea$setCameraEntity(falsa);
            ((GameRendererAccessor) gr).miscelanea$setMainCamera(camaraPropia);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            gr.setRenderHand(false);
            gr.setRenderBlockOutline(false);
            mc.player.spinningEffectIntensity = mc.player.oSpinningEffectIntensity = 0;
            ventana.setWidth(SenalCamara.ANCHO);      // la proporción de la imagen sale de la ventana
            ventana.setHeight(SenalCamara.ALTO);
            acceso.miscelanea$translucido(null);
            acceso.miscelanea$objetos(null);
            acceso.miscelanea$particulas(null);
            acceso.miscelanea$clima(null);
            acceso.miscelanea$nubes(null);
            acceso.miscelanea$transparencia(null);
            if (!EMBEDDIUM) {
                s.descubrir();
                s.aplicar(lr.renderChunksInFrustum);
            }
            s.lienzo.setClearColor(0.05F, 0.05F, 0.07F, 1.0F);
            s.lienzo.clear(Minecraft.ON_OSX);
            s.lienzo.bindWrite(true);
            ((MinecraftAccessor) mc).miscelanea$setMainRenderTarget(s.lienzo);
            gr.renderLevel(mc.getFrameTime(), Util.getNanos(), new PoseStack());
            if (!EMBEDDIUM) s.recortar(new Frustum(lr.getFrustum()).offsetToFullyIncludeCameraCube(8));
            bien = true;
        } catch (Throwable t) {
            if (!avisado) {
                avisado = true;
                Miscelanea.LOGGER.warn("[Cámaras] No se pudo dibujar desde la cámara del canal {}", s.canal, t);
            }
            s.ultimo = Util.getMillis() + 2000;      // se deja descansar un par de segundos antes de volver a intentarlo
        } finally {
            // todo vuelve a como lo tenía el jugador
            if (seccionesJugador != null) {
                lr.renderChunksInFrustum.clear();
                lr.renderChunksInFrustum.addAll(seccionesJugador);
            }
            acceso.miscelanea$translucido(capa1);
            acceso.miscelanea$objetos(capa2);
            acceso.miscelanea$particulas(capa3);
            acceso.miscelanea$clima(capa4);
            acceso.miscelanea$nubes(capa5);
            acceso.miscelanea$transparencia(cadena);
            ventana.setWidth(anchoAntes);
            ventana.setHeight(altoAntes);
            mc.player.spinningEffectIntensity = mareo;
            mc.player.oSpinningEffectIntensity = mareoAntes;
            ((MinecraftAccessor) mc).miscelanea$setMainRenderTarget(original);
            ((MinecraftAccessor) mc).miscelanea$setCameraEntity(camaraAntes);
            ((GameRendererAccessor) gr).miscelanea$setMainCamera(camJugador);
            mc.options.setCameraType(tipoAntes);
            mc.hitResult = miraAntes;
            mc.crosshairPickEntity = entidadMiraAntes;
            gr.setRenderHand(true);
            gr.setRenderBlockOutline(true);
            RenderSystem.setProjectionMatrix(proyAntes, ordenAntes);
            dibujando = false;
            if (bien && s.lienzo != null) s.publicar();
            original.bindWrite(true);
        }
    }

    public static List<Integer> lista() {
        return lista;
    }

    /** Fija el canal de una tele (lo comprueba el servidor: hay que estar cerca). */
    public static void fijarCanal(BlockPos pos, int canal) {
        CamarasRed.alServidor(CamarasRed.C_CANAL, b -> {
            b.writeBlockPos(pos);
            b.writeVarInt(canal);
        });
    }

    // ------------------------------------------------------------------ imagen de estática (sin señal)
    private static DynamicTexture estatica;
    private static ResourceLocation estaticaRl;
    private static long ultEstatica;
    private static final Random RND = new Random();

    /** Textura de ruido que se rehace unas 12 veces por segundo. */
    public static ResourceLocation estatica() {
        if (estatica == null || estatica.getPixels() == null) {
            estatica = new DynamicTexture(128, 72, false);
            estatica.setFilter(true, false);
            estaticaRl = Minecraft.getInstance().getTextureManager().register("miscelanea_estatica_tele", estatica);
            ultEstatica = 0;
        }
        long ahora = Util.getMillis();
        if (ahora - ultEstatica > 80) {
            ultEstatica = ahora;
            NativeImage p = estatica.getPixels();
            for (int y = 0; y < 72; y++)
                for (int x = 0; x < 128; x++) {
                    int v = 30 + RND.nextInt(150);
                    if (RND.nextInt(40) == 0) v = 230;
                    p.setPixelRGBA(x, y, 0xFF000000 | (v << 16) | (v << 8) | v);
                }
            estatica.upload();
        }
        return estaticaRl;
    }
}
