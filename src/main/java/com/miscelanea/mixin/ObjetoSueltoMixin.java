package com.miscelanea.mixin;

import com.miscelanea.pociones.ObjetoSuelto;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.UUID;

/** Imán: de quién es cada objeto suelto y si lo ve quien lo atrae ({@link ObjetoSuelto}). */
@Mixin(ItemEntity.class)
public abstract class ObjetoSueltoMixin implements ObjetoSuelto {

    @Shadow
    private UUID thrower;
    @Shadow
    private UUID target;

    @Unique
    private UUID miscelanea$deMuerto;
    @Unique
    private long miscelanea$vistoEn = Long.MIN_VALUE / 2;
    @Unique
    private int miscelanea$vistoPor = Integer.MIN_VALUE;
    @Unique
    private boolean miscelanea$visto;

    @Override
    public UUID miscelanea$lanzador() {
        return thrower;
    }

    @Override
    public UUID miscelanea$para() {
        return target;
    }

    @Override
    public UUID miscelanea$deMuerto() {
        return miscelanea$deMuerto;
    }

    @Override
    public void miscelanea$deMuerto(UUID quien) {
        miscelanea$deMuerto = quien;
    }

    @Override
    public long miscelanea$vistoEn() {
        return miscelanea$vistoEn;
    }

    @Override
    public int miscelanea$vistoPor() {
        return miscelanea$vistoPor;
    }

    @Override
    public boolean miscelanea$visto() {
        return miscelanea$visto;
    }

    @Override
    public void miscelanea$visto(long en, int por, boolean ve) {
        miscelanea$vistoEn = en;
        miscelanea$vistoPor = por;
        miscelanea$visto = ve;
    }
}
