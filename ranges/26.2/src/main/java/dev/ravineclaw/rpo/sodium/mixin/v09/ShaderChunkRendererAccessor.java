package dev.ravineclaw.rpo.sodium.mixin.v09;

import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer", remap = false)
public interface ShaderChunkRendererAccessor {
	@Accessor(value = "vertexType", remap = false)
	ChunkVertexType rpo$vertexType();
}
