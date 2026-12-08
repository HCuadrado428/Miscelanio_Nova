package com.miscelanea.client.pociones;

import com.miscelanea.Miscelanea;
import com.miscelanea.pociones.Pociones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Lo que las pociones hacen con los controles y la cámara de quien las lleva (en su cliente; quién las lleva lo decide
 * el servidor, que es quien pone los efectos):
 * <ul>
 *   <li><b>Controles cambiados</b>: delante ↔ detrás e izquierda ↔ derecha (también la de la broma «poción de
 *       controles», que pone el mismo efecto).</li>
 *   <li><b>Mareo</b>: al andar se va en zigzag, y la cámara se balancea despacio (con el ajuste de accesibilidad
 *       «Efectos de distorsión»).</li>
 * </ul>
 * Las teclas se tocan justo después de que el juego las lea ({@link MovementInputUpdateEvent}); la cámara, al calcular
 * sus ángulos.
 */
@Mod.EventBusSubscriber(modid = Miscelanea.MOD_ID, value = Dist.CLIENT)
public final class ControlesCliente {

    private ControlesCliente() {}

    /** Mareo: cuánto se tuerce el paso (normal y fuerte). */
    public static final float ZIGZAG = 0.6F, ZIGZAG_FUERTE = 0.95F;
    /** Para la prueba en el juego: fotogramas en los que el mareo ha girado la cámara y el giro más grande (grados). */
    public static int fotogramasMareo;
    public static float giroMareoMax;

    @SubscribeEvent
    public static void teclas(MovementInputUpdateEvent e) {
        if (e.getEntity() instanceof LocalPlayer j) cambiar(j, e.getInput());
    }

    static void cambiar(LocalPlayer j, Input in) {
        if (in == null) return;
        if (j.hasEffect(Pociones.CONTROLES_CAMBIADOS.efecto())) {
            boolean b = in.up;
            in.up = in.down;
            in.down = b;
            b = in.left;
            in.left = in.right;
            in.right = b;
            in.forwardImpulse = -in.forwardImpulse;
            in.leftImpulse = -in.leftImpulse;
        }
        MobEffectInstance mareo = j.getEffect(Pociones.MAREO.efecto());
        if (mareo != null && (in.forwardImpulse != 0.0F || in.leftImpulse != 0.0F)) {
            float k = mareo.getAmplifier() > 0 ? ZIGZAG_FUERTE : ZIGZAG;
            float t = j.level().getGameTime() % 1000000L;
            // el zigzag, y de vez en cuando un traspiés
            float lado = Mth.sin(t * 0.13F) * k + Mth.sin(t * 0.041F + 1.7F) * k * 0.4F;
            in.leftImpulse = Mth.clamp(in.leftImpulse + lado * Math.max(Math.abs(in.forwardImpulse), 0.5F), -1.0F, 1.0F);
        }
    }

    /** Mareo: la cámara se balancea. */
    @SubscribeEvent
    public static void camara(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        MobEffectInstance mareo = mc.player.getEffect(Pociones.MAREO.efecto());
        if (mareo == null) return;
        float k = (mareo.getAmplifier() > 0 ? 1.7F : 1.0F) * mc.options.screenEffectScale().get().floatValue();
        // entra y sale poco a poco
        int quedan = mareo.isInfiniteDuration() ? 1000 : mareo.getDuration();
        k *= Mth.clamp(quedan / 40.0F, 0.0F, 1.0F);
        if (k <= 0.0F) return;
        float t = (mc.level == null ? 0 : mc.level.getGameTime() % 1000000L) + (float) e.getPartialTick();
        float giro = Mth.sin(t * 0.07F) * 7.0F * k;
        fotogramasMareo++;
        giroMareoMax = Math.max(giroMareoMax, Math.abs(giro));
        e.setRoll(e.getRoll() + giro);
        e.setPitch(e.getPitch() + Mth.sin(t * 0.05F + 1.0F) * 2.5F * k);
        e.setYaw(e.getYaw() + Mth.sin(t * 0.031F + 2.0F) * 2.0F * k);
    }
}
