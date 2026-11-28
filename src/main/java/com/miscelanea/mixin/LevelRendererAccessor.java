package com.miscelanea.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Para dibujar el mundo desde una cámara de vigilancia (ver CamarasCliente): la fábrica de secciones de dibujado del juego
 * (para preparar las de la zona de la cámara) y las capas de los gráficos "fabulosos", que se quitan mientras se dibuja una
 * cámara porque son del tamaño de la ventana.
 */
@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
    @Accessor("chunkRenderDispatcher")
    ChunkRenderDispatcher miscelanea$fabrica();

    @Accessor("translucentTarget")
    RenderTarget miscelanea$translucido();

    @Accessor("translucentTarget")
    void miscelanea$translucido(RenderTarget t);

    @Accessor("itemEntityTarget")
    RenderTarget miscelanea$objetos();

    @Accessor("itemEntityTarget")
    void miscelanea$objetos(RenderTarget t);

    @Accessor("particlesTarget")
    RenderTarget miscelanea$particulas();

    @Accessor("particlesTarget")
    void miscelanea$particulas(RenderTarget t);

    @Accessor("weatherTarget")
    RenderTarget miscelanea$clima();

    @Accessor("weatherTarget")
    void miscelanea$clima(RenderTarget t);

    @Accessor("cloudsTarget")
    RenderTarget miscelanea$nubes();

    @Accessor("cloudsTarget")
    void miscelanea$nubes(RenderTarget t);

    @Accessor("transparencyChain")
    PostChain miscelanea$transparencia();

    @Accessor("transparencyChain")
    void miscelanea$transparencia(PostChain c);
}
