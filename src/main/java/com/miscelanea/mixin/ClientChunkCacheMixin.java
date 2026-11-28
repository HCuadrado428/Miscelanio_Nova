package com.miscelanea.mixin;

import com.miscelanea.client.camaras.MundoCamaras;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Consumer;

/**
 * Cámaras de vigilancia: el juego solo guarda los trozos de mundo de alrededor del jugador y tira los demás. Los que manda el
 * servidor para las cámaras que estoy viendo caen lejos, así que se guardan aparte ({@link MundoCamaras}) y el mundo los
 * encuentra como si fueran suyos. Es lo mismo que hace SecurityCraft para sus marcos.
 */
@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin {
    @Shadow
    volatile ClientChunkCache.Storage storage;
    @Shadow
    @Final
    ClientLevel level;

    /** Llega un trozo: si cae fuera del alcance del jugador y es de una cámara, se guarda aparte en vez de tirarse. */
    @Inject(method = "replaceWithPacketData", at = @At("HEAD"), cancellable = true)
    private void miscelanea$trozoDeCamara(int x, int z, FriendlyByteBuf datos, CompoundTag etiqueta,
                                          Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> salida, CallbackInfoReturnable<LevelChunk> cir) {
        if (storage.inRange(x, z)) {
            if (MundoCamaras.hay()) MundoCamaras.reemplazado(x, z);
            return;
        }
        LevelChunk c = MundoCamaras.recibir(level, x, z, datos, etiqueta, salida);
        if (c != null) cir.setReturnValue(c);
    }

    /** Si el juego no tiene ese trozo pero es de una cámara, vale el guardado aparte. */
    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;", at = @At("RETURN"), cancellable = true)
    private void miscelanea$trozoDeCamara(int x, int z, ChunkStatus estado, boolean obligatorio, CallbackInfoReturnable<LevelChunk> cir) {
        if (!MundoCamaras.hay() || storage.inRange(x, z)) return;
        LevelChunk c = MundoCamaras.trozo(x, z);
        if (c != null) cir.setReturnValue(c);
    }

    /** El servidor deja de mandar un trozo: si era de una cámara, se suelta. */
    @Inject(method = "drop", at = @At("HEAD"))
    private void miscelanea$soltarTrozoDeCamara(int x, int z, CallbackInfo ci) {
        if (MundoCamaras.hay()) MundoCamaras.soltar(level, x, z);
    }
}
