package com.miscelanea.movil.marco;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * El marco de la pared: qué foto de la galería nueva enseña (su id) y en qué foto de la galería de su dueño se quedó,
 * para que el siguiente clic pase a la de al lado.
 *
 * <p>Los marcos que se colgaron con el móvil de antes guardan el número de una copia vieja
 * ({@code miscelanea_movil/adjuntos/<n>.jpg}) en {@code foto}: al cargarse en el servidor, {@link Marcos#traerVieja} la
 * pasa una vez a la galería nueva y el marco sigue enseñándola. El número viejo se queda apuntado ({@code fotoVieja}).
 */
public class MarcoFotoBlockEntity extends BlockEntity {

    /** La foto que se enseña (id de la galería nueva), o "" si el marco está vacío (o aún trae la vieja). */
    private String id = "";
    /** En qué foto de la galería del dueño se quedó, para que el siguiente clic pase a la de al lado. */
    private int indice = -1;
    /** La copia del móvil de antes que enseñaba, o -1. */
    private int vieja = -1;

    public MarcoFotoBlockEntity(BlockPos p, BlockState s) {
        super(com.miscelanea.registry.ModBlocks.MARCO_FOTO_BE.get(), p, s);
    }

    public String id() {
        return id;
    }

    public int indice() {
        return indice;
    }

    public int vieja() {
        return vieja;
    }

    public void poner(String foto, int indiceGaleria) {
        String antes = id;
        id = foto == null ? "" : foto;
        if (level instanceof ServerLevel sl) Marcos.cambiaFoto(sl, worldPosition, antes, id);
        indice = indiceGaleria;
        setChanged();
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // un marco del móvil de antes: su foto pasa a la galería nueva (una sola vez, en el hilo del servidor)
        if (level instanceof ServerLevel sl && id.isEmpty() && vieja >= 0) sl.getServer().execute(() -> Marcos.traerVieja(this));
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        if (!id.isEmpty()) t.putString("id", id);
        t.putInt("indice", indice);
        // lo viejo se conserva tal cual (por si hay que volver al móvil de antes)
        if (vieja >= 0) t.putInt("foto", vieja);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        id = t.getString("id");
        indice = t.contains("indice") ? t.getInt("indice") : -1;
        vieja = t.contains("foto") ? t.getInt("foto") : -1;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = new CompoundTag();
        // al cliente solo le hace falta qué foto enseña
        if (!id.isEmpty()) t.putString("id", id);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag t) {
        id = t.getString("id");
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt) {
        CompoundTag t = pkt.getTag();
        id = t == null ? "" : t.getString("id");
    }
}
