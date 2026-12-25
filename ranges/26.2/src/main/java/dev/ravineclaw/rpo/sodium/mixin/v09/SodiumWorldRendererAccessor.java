package dev.ravineclaw.rpo.sodium.mixin.v09;

import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
public interface SodiumWorldRendererAccessor {
	@Accessor(value = "renderSectionManager", remap = false)
	RenderSectionManager rpo$manager();

	@Accessor(value = "uniformBufferManager", remap = false)
	UniformBufferManager rpo$uniforms();

	@Accessor(value = "renderDistance", remap = false)
	int rpo$renderDistance();
}
