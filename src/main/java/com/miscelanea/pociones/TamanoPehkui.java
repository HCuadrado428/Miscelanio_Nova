package com.miscelanea.pociones;

import com.miscelanea.Miscelanea;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import virtuoel.pehkui.api.ScaleData;
import virtuoel.pehkui.api.ScaleModifier;
import virtuoel.pehkui.api.ScaleRegistries;
import virtuoel.pehkui.api.ScaleType;
import virtuoel.pehkui.api.ScaleTypes;
import virtuoel.pehkui.api.TypedScaleModifier;

/**
 * Gigante y enano con Pehkui (API de Pehkui 3.8 para Forge 1.20.1; solo se carga esta clase si Pehkui está instalado,
 * ver {@link Tamanos#elegirModo}). Se apunta una escala propia, {@code miscelanea:pocion}, que multiplica el ancho y el
 * alto de Pehkui ({@code pehkui:width} y {@code pehkui:height}); de ellos salen la caja, los ojos, el modelo, la cámara
 * en tercera persona y el plano cercano. No se toca la escala base ({@code pehkui:base}) para que no cambien también la
 * velocidad, el alcance ni el daño (eso lo deciden las pociones, igual que sin Pehkui) y para no pisar lo que pongan
 * otros mods o un admin con {@code /scale}. No se guarda con la criatura (no es persistente): la vuelve a poner el
 * estado de la poción, que sí se guarda.
 */
final class TamanoPehkui {

    private TamanoPehkui() {}

    private static ScaleType tipo;
    private static ScaleModifier multiplicador;

    static void registrar() {
        if (tipo != null) return;
        multiplicador = ScaleRegistries.register(ScaleRegistries.SCALE_MODIFIERS, new ResourceLocation(Miscelanea.MOD_ID, "pocion_multiplier"),
                new TypedScaleModifier(() -> tipo));
        tipo = ScaleRegistries.register(ScaleRegistries.SCALE_TYPES, new ResourceLocation(Miscelanea.MOD_ID, "pocion"),
                ScaleType.Builder.create().affectsDimensions().addDependentModifier(multiplicador).build());
        ScaleTypes.WIDTH.getDefaultBaseValueModifiers().add(multiplicador);
        ScaleTypes.HEIGHT.getDefaultBaseValueModifiers().add(multiplicador);
    }

    /** Pone esa escala al momento (solo el servidor: Pehkui la manda a quien la ve). */
    static void fijar(Entity e, float escala) {
        if (tipo == null) return;
        ScaleData d = tipo.getScaleData(e);
        if (d.getTargetScale() == escala && d.getBaseScale() == escala) return;
        d.setScaleTickDelay(0);
        d.setScale(escala);
    }

    /** La escala de la poción que tiene ahora en Pehkui (1 si no hay). */
    static float actual(Entity e) {
        return tipo == null ? 1.0F : tipo.getScaleData(e).getScale();
    }
}
