package com.miscelanea.client.movil;

import com.miscelanea.movil.PoseMovil;
import com.miscelanea.movil.MovilRegistro;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.jetbrains.annotations.NotNull;

/**
 * Pose de usar el móvil (playerAnimator, de Miscelánea): el brazo que lo sujeta sube delante de la cara con la pantalla
 * hacia los ojos y la cabeza baja un poco. Los ángulos salen de simular la cadena de vanilla (brazo → ItemInHandLayer →
 * transformación thirdperson del modelo {@code movil.json}). La pose de cada uno la cuenta el servidor
 * ({@link PoseMovil}); el selfie de la cámara pone la suya ({@code PoseSelfieMixin}).
 */
public class AnimMovil implements IAnimation {
    private static final float[] MIRAR = {-1.362F, -0.472F, 0.034F};
    private final AbstractClientPlayer p;
    private float peso, pesoO;

    public AnimMovil(AbstractClientPlayer p) {
        this.p = p;
    }

    @Override
    public void tick() {
        pesoO = peso;
        int m = PoseMovilCliente.de(p);
        peso = Mth.clamp(peso + (m != PoseMovil.NADA ? 0.25F : -0.2F), 0, 1);
    }

    @Override
    public boolean isActive() {
        if (CarasCliente.dibujandoCara) return false;     // la cara del móvil, sin el brazo delante
        // haciéndose un selfie con la cámara nueva, el brazo lo pone ella (ver PoseSelfieMixin)
        if (com.miscelanea.client.movil.fotos.SelfiesCliente.modo(p) != com.miscelanea.movil.fotos.Selfies.NADA) return false;
        return peso > 0 || pesoO > 0 || PoseMovilCliente.de(p) != PoseMovil.NADA;
    }

    @Override
    public void setupAnim(float tickDelta) {}

    /** El brazo que sujeta el móvil: el de la mano que lo tiene, o el de la mano libre. */
    public static boolean izquierda(AbstractClientPlayer p) {
        HumanoidArm principal = p.getMainArm();
        boolean enPrincipal = MovilRegistro.esMovil(p.getMainHandItem()), enOtra = MovilRegistro.esMovil(p.getOffhandItem());
        boolean usaPrincipal = enPrincipal || (!enOtra && (p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty()));
        HumanoidArm brazo = usaPrincipal ? principal : principal.getOpposite();
        return brazo == HumanoidArm.LEFT;
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String parte, @NotNull TransformType type, float td, @NotNull Vec3f v) {
        if (type != TransformType.ROTATION) return v;
        float x = Mth.lerp(td, pesoO, peso);
        float k = x * x * (3 - 2 * x);
        if (k <= 0) return v;
        float[] a = MIRAR;
        boolean izq = izquierda(p);
        return switch (parte) {
            case "rightArm" -> izq ? v : new Vec3f(Mth.lerp(k, v.getX(), a[0]), Mth.lerp(k, v.getY(), a[1]), Mth.lerp(k, v.getZ(), a[2]));
            case "leftArm" -> !izq ? v : new Vec3f(Mth.lerp(k, v.getX(), a[0]), Mth.lerp(k, v.getY(), -a[1]), Mth.lerp(k, v.getZ(), -a[2]));
            case "head" -> new Vec3f(Mth.lerp(k, v.getX(), 0.38F), Mth.lerp(k * 0.6F, v.getY(), (izq ? 1 : -1) * 0.18F), v.getZ());
            default -> v;
        };
    }
}
