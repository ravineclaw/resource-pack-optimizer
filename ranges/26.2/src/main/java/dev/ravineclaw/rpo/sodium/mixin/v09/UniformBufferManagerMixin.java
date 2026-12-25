package dev.ravineclaw.rpo.sodium.mixin.v09;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.ravineclaw.rpo.sodium.SodiumHandoff;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager", remap = false)
public abstract class UniformBufferManagerMixin {
	@ModifyExpressionValue(
		method = "update",
		at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/mixin/core/render/texture/TextureAtlasAccessor;sodium$getWidth()I", remap = false),
		remap = false,
		require = 2
	)
	private int rpo$matchingAtlasWidth(final int width) {
		return SodiumHandoff.atlasWidth(width);
	}

	@ModifyExpressionValue(
		method = "update",
		at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/mixin/core/render/texture/TextureAtlasAccessor;sodium$getHeight()I", remap = false),
		remap = false,
		require = 2
	)
	private int rpo$matchingAtlasHeight(final int height) {
		return SodiumHandoff.atlasHeight(height);
	}
}
