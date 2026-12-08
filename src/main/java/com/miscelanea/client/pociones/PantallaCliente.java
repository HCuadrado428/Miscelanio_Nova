package com.miscelanea.client.pociones;

import com.miscelanea.Miscelanea;
import com.miscelanea.mixin.PostChainAccessor;
import com.miscelanea.pociones.Pocion;
import com.miscelanea.pociones.Pociones;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Los efectos de pantalla de las pociones, solo en el cliente de quien la toma (quién la lleva lo decide el servidor:
 * aquí se mira el efecto del propio jugador). Son shaders de pantalla del juego ({@link PostChain}) con sus programas
 * en {@code assets/miscelanea/shaders/program/pocion_*} y sus cadenas en {@code assets/miscelanea/shaders/post/pocion_*}:
 * <ul>
 *   <li><b>sepia</b> (la fuerte, blanco y negro) y <b>ciego al color</b> (deuteranopía, la más común);</li>
 *   <li><b>visión térmica</b>: el mundo en tonos fríos; se aplica al acabar el nivel, antes que los contornos de calor
 *       ({@link TermicaCliente}) para que estos se vean de su color.</li>
 * </ul>
 * Los de después del mundo se aplican tras dibujar el mundo, la mano y los contornos, y antes del HUD
 * ({@code PantallaPocionesMixin}). Con un paquete de shaders de <b>Oculus</b> (o Iris) en uso se apagan (se avisa una
 * vez) para no romper su dibujo; los contornos de la térmica siguen. Si un shader no se puede cargar, se apaga ese y se
 * apunta en el registro ({@link #fallos()}); al recargar los recursos se cierran todos y se vuelven a intentar. Si una
 * cadena falla a medio crear, {@code PostChainCargaMixin} cierra lo que ya había hecho.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class PantallaCliente {

    private PantallaCliente() {}

    /** Un shader de pantalla: su cadena (se crea al usarlo y se libera al rato de no usarlo). */
    private static final class Efecto {
        final String nombre;
        final ResourceLocation ruta;
        PostChain cadena;
        int ancho, alto, sinUso;
        boolean fallo;

        Efecto(String nombre) {
            this.nombre = nombre;
            this.ruta = new ResourceLocation(Miscelanea.MOD_ID, "shaders/post/pocion_" + nombre + ".json");
        }
    }

    private static final Efecto SEPIA = new Efecto("sepia"), CIEGO = new Efecto("ciego_al_color"), TERMICA = new Efecto("vision_termica");
    private static final Efecto[] TODOS = {SEPIA, CIEGO, TERMICA};
    private static final List<String> FALLOS = new ArrayList<>();

    private static boolean shaders, avisado;
    private static int miraShaders;
    /** Térmica: donde se guarda la profundidad mientras se aplica su shader. */
    private static TextureTarget profundidad;

    /** La térmica, al acabar el nivel: antes que los contornos de calor (que el juego pone después del nivel). */
    @SubscribeEvent
    public static void nivel(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && TermicaCliente.activa()) termica(e.getPartialTick());
    }

    @SubscribeEvent
    public static void fuera(ClientPlayerNetworkEvent.LoggingOut e) {
        for (Efecto ef : TODOS) cerrar(ef);
        avisado = false;
    }

    /** Al recargar los recursos (F3+T, otro paquete de recursos) se cierran y se vuelven a intentar todos. */
    @Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Recarga {
        private Recarga() {}

        @SubscribeEvent
        public static void registrar(RegisterClientReloadListenersEvent e) {
            e.registerReloadListener((ResourceManagerReloadListener) recursos -> reiniciar());
        }
    }

    /** Cierra todas las cadenas y les quita la marca de fallo (se vuelven a cargar al usarlas). */
    public static void reiniciar() {
        for (Efecto e : TODOS) {
            cerrar(e);
            e.fallo = false;
        }
    }

    /**
     * El shader de la térmica borra la profundidad de la imagen principal: se guarda antes y se repone después, para que
     * lo que se dibuje luego siga quedando detrás de las paredes.
     */
    private static void termica(float parcial) {
        if (TERMICA.fallo || conShaders()) return;
        RenderTarget principal = Minecraft.getInstance().getMainRenderTarget();
        if (profundidad == null || profundidad.width != principal.width || profundidad.height != principal.height) {
            soltarProfundidad();
            profundidad = new TextureTarget(principal.width, principal.height, true, Minecraft.ON_OSX);
        }
        profundidad.copyDepthFrom(principal);
        try {
            aplicar(TERMICA, parcial, ef -> {});
        } finally {
            principal.copyDepthFrom(profundidad);
            principal.bindWrite(true);
        }
    }

    private static void soltarProfundidad() {
        if (profundidad != null) {
            profundidad.destroyBuffers();
            profundidad = null;
        }
    }

    /** Tras el mundo, la mano y los contornos, antes del HUD (lo llama {@code PantallaPocionesMixin}). */
    public static void trasMundo(float parcial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        MobEffectInstance sepia = mc.player.getEffect(Pociones.SEPIA.efecto());
        if (sepia != null) {
            float gris = sepia.getAmplifier() > 0 ? 1.0F : 0.0F, k = entrada(sepia);
            aplicar(SEPIA, parcial, ef -> {
                ef.safeGetUniform("Gris").set(gris);
                ef.safeGetUniform("Intensidad").set(k);
            });
        }
        MobEffectInstance ciego = mc.player.getEffect(Pociones.CIEGO_AL_COLOR.efecto());
        if (ciego != null) {
            float k = entrada(ciego);
            aplicar(CIEGO, parcial, ef -> ef.safeGetUniform("Intensidad").set(k));
        }
    }

    /** Entra y sale poco a poco (el primer y el último par de segundos). */
    private static float entrada(MobEffectInstance i) {
        if (i.isInfiniteDuration()) return 1.0F;
        return Mth.clamp(i.getDuration() / 40.0F, 0.0F, 1.0F);
    }

    private static void aplicar(Efecto ef, float parcial, Consumer<EffectInstance> uniformes) {
        if (ef.fallo || conShaders()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget principal = mc.getMainRenderTarget();
        try {
            int w = principal.width, h = principal.height;
            if (ef.cadena == null) {
                ef.cadena = new PostChain(mc.getTextureManager(), mc.getResourceManager(), principal, ef.ruta);
                ef.cadena.resize(w, h);
                ef.ancho = w;
                ef.alto = h;
                Miscelanea.LOGGER.info("[miscelanea] Shader de pantalla de la poción cargado: {}", ef.nombre);
            } else if (ef.ancho != w || ef.alto != h) {
                ef.cadena.resize(w, h);
                ef.ancho = w;
                ef.alto = h;
            }
            ef.sinUso = 0;
            for (PostPass p : ((PostChainAccessor) ef.cadena).miscelanea$pasadas()) uniformes.accept(p.getEffect());
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.resetTextureMatrix();
            ef.cadena.process(parcial);
        } catch (Exception ex) {
            ef.fallo = true;
            cerrar(ef);
            FALLOS.add(ef.nombre + ": " + ex);
            Miscelanea.LOGGER.error("[miscelanea] No se pudo usar el shader de pantalla de la poción {}: se apaga", ef.nombre, ex);
        } finally {
            principal.bindWrite(true);
            RenderSystem.enableDepthTest();
        }
    }

    private static void cerrar(Efecto ef) {
        if (ef == TERMICA) soltarProfundidad();
        if (ef.cadena != null) {
            try {
                ef.cadena.close();
            } catch (Exception ignorada) {
                // ya estaba cerrada
            }
            ef.cadena = null;
        }
    }

    // ------------------------------------------------------------------ Oculus / Iris

    /** Si hay un paquete de shaders de Oculus (o Iris) en uso: entonces no se ponen los de las pociones. */
    public static boolean conShaders() {
        return shaders;
    }

    private static boolean mirarShaders() {
        if (!ModList.get().isLoaded("oculus") && !ModList.get().isLoaded("iris")) return false;
        try {
            // Oculus es Iris para Forge y conserva su API
            Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object api = c.getMethod("getInstance").invoke(null);
            return (Boolean) c.getMethod("isShaderPackInUse").invoke(api);
        } catch (Throwable t) {
            // una versión que no conocemos: por si acaso, como si lo hubiera
            return true;
        }
    }

    // ------------------------------------------------------------------ cada tic

    @SubscribeEvent
    public static void tic(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (--miraShaders <= 0) {
            miraShaders = 40;
            shaders = mirarShaders();
        }
        boolean alguno = mc.player.hasEffect(Pociones.SEPIA.efecto()) || mc.player.hasEffect(Pociones.CIEGO_AL_COLOR.efecto()) || TermicaCliente.activa();
        if (shaders && alguno && !avisado) {
            avisado = true;
            mc.player.displayClientMessage(Component.translatable("pociones.miscelanea.shaders"), true);
        }
        // las cadenas que no se usan se liberan al rato
        for (Efecto ef : TODOS)
            if (ef.cadena != null && ++ef.sinUso > 100) cerrar(ef);
    }

    /** Si quien juega lleva alguna poción que ya se nota en su pantalla (entonces, en primera persona, sin burbujitas propias). */
    public static boolean enPantalla(LivingEntity e) {
        for (Pocion p : List.of(Pociones.SEPIA, Pociones.CIEGO_AL_COLOR, Pociones.MAREO, Pociones.VISION_TERMICA, Pociones.CONTROLES_CAMBIADOS,
                Pociones.SED_DE_SANGRE, Pociones.NIEBLA_VIVIENTE))
            if (e.hasEffect(p.efecto())) return true;
        return false;
    }

    // ------------------------------------------------------------------ para la prueba en el juego

    /** Los shaders que no se han podido cargar (vacío si todo va bien). */
    public static List<String> fallos() {
        return List.copyOf(FALLOS);
    }

    /** Si ese shader ({@code sepia}, {@code vision_termica}...) está cargado ahora. */
    public static boolean cargado(String nombre) {
        for (Efecto e : TODOS)
            if (e.nombre.equals(nombre)) return e.cadena != null && !e.fallo;
        return false;
    }
}
