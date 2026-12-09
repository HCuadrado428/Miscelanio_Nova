package com.miscelanea.rave;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Un trozo de la pantalla de vídeo; el de abajo a la izquierda guarda qué vídeo del móvil enseña toda la pantalla (un
 * vídeo de la galería nueva, por su id) y desde cuándo. Los de antes (un vídeo corto del móvil viejo, {@code Clip}) ya no
 * se enseñan: el número se conserva en el bloque, pero la pantalla se queda vacía hasta que se ponga otro.
 */
public class PantallaVideoBlockEntity extends BlockEntity {
    @Nullable
    private UUID dueno;
    private String video = "";
    /** El vídeo corto del móvil de antes que enseñaba (-1 si ninguno). Solo se guarda. */
    private int clipViejo = -1;
    private long inicio;

    public PantallaVideoBlockEntity(BlockPos p, BlockState s) {
        super(RaveRegistro.PANTALLA_BE.get(), p, s);
    }

    @Nullable public UUID dueno() { return dueno; }
    public String video() { return video; }
    public long inicio() { return inicio; }

    public void poner(@Nullable UUID quien, String id) {
        dueno = quien;
        video = quien == null || id == null ? "" : id;
        clipViejo = -1;
        inicio = level == null ? 0 : level.getGameTime();
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** ¿Enseña un vídeo? */
    public boolean conVideo() { return dueno != null && !video.isEmpty(); }

    /** Se queda con el vídeo de otro panel (desde el mismo momento) y se lo quita a ese. */
    void quitarVideoA(PantallaVideoBlockEntity otro) {
        dueno = otro.dueno;
        video = otro.video;
        clipViejo = otro.clipViejo;
        inicio = otro.inicio;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        if (otro != this) otro.poner(null, "");
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        if (dueno != null) t.putUUID("Dueno", dueno);
        if (!video.isEmpty()) t.putString("Video", video);
        if (clipViejo >= 0) t.putInt("Clip", clipViejo);
        t.putLong("Inicio", inicio);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        dueno = t.hasUUID("Dueno") ? t.getUUID("Dueno") : null;
        video = t.getString("Video");
        clipViejo = t.contains("Clip") ? t.getInt("Clip") : -1;
        inicio = t.getLong("Inicio");
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
