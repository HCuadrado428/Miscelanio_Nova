package com.miscelanea.client.pociones;

import com.miscelanea.pociones.Tamanos;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Gigante y enano en el cliente (modo propio; con Pehkui lo hace Pehkui): el plano cercano de la cámara, la sombra y la
 * distancia de la cámara en tercera persona, a escala. El alcance va con los atributos de Forge ({@link Tamanos}), igual
 * en el servidor y en el cliente.
 */
public final class TamanoCliente {

    private TamanoCliente() {}

    /** La escala que se dibuja de esa entidad (1 si no es una criatura o va por Pehkui). */
    public static float escala(Entity e) {
        return e instanceof LivingEntity v ? Tamanos.escalaPropia(v) : 1.0F;
    }

    /**
     * El plano cercano de la cámara (0,05 bloques): si quien mira es más pequeño de lo normal, a su escala. Si no, con la
     * caja tan estrecha y el campo de visión alto, las esquinas de ese plano se meten en la pared que tiene pegada y se ve
     * a través (rayos X).
     */
    public static float planoCercano(float cerca) {
        Minecraft mc = Minecraft.getInstance();
        float s = escala(mc.getCameraEntity());
        return s < 1.0F ? cerca * s : cerca;
    }
}
