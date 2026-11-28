package com.miscelanea.camaras;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** La cámara de vigilancia (ver {@link MontadoBlock}). */
public class VigilanciaBlock extends MontadoBlock {
    public VigilanciaBlock(Properties p) {
        super(p, VigilanciaBlockEntity::new, () -> CamarasRegistro.VIGILANCIA_BE.get());
    }

    @Override
    protected double[] caja() { return new double[]{4.5, 2.5, 0, 11.5, 12, 16}; }

    /** Al romperla (no al descargarse su zona) deja de estar apuntada en el mundo. */
    @Override
    public void onRemove(net.minecraft.world.level.block.state.BlockState s, net.minecraft.world.level.Level l, net.minecraft.core.BlockPos p,
                         net.minecraft.world.level.block.state.BlockState nuevo, boolean movido) {
        if (!s.is(nuevo.getBlock()) && l instanceof net.minecraft.server.level.ServerLevel sl) CamarasGuardadas.de(sl).quitar(p);
        super.onRemove(s, l, p, nuevo, movido);
    }

    @Override
    protected int canalMin() { return 1; }

    @Override
    protected int canalActual(BlockEntity be) { return be instanceof VigilanciaBlockEntity v ? v.canal() : 1; }

    @Override
    protected void ponerCanal(BlockEntity be, int canal) {
        if (be instanceof VigilanciaBlockEntity v) v.canal(canal);
    }
}
