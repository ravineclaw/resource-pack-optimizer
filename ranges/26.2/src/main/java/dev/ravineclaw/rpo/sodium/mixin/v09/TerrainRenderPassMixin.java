package dev.ravineclaw.rpo.sodium.mixin.v09;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.ravineclaw.rpo.sodium.SodiumHandoff;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass", remap = false)
public abstract class TerrainRenderPassMixin {
	@ModifyReturnValue(method = "getAtlas", at = @At("RETURN"), remap = false)
	private GpuTextureView rpo$drawWithMatchingAtlas(final GpuTextureView atlas) {
		return SodiumHandoff.atlas(atlas);
	}
}
