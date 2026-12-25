package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.ravineclaw.rpo.BlockAtlas;
import dev.ravineclaw.rpo.ReuseGuard;
import dev.ravineclaw.rpo.RpoSettings;
import dev.ravineclaw.rpo.StableAtlas;
import dev.ravineclaw.rpo.StableStitcher;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpriteLoader.class)
public abstract class BlockPositionsMixin {
	@Shadow
	@Final
	private Identifier location;

	@WrapOperation(method = "stitch", at = @At(value = "NEW", target = "(III)Lnet/minecraft/client/renderer/texture/Stitcher;"))
	private Stitcher<SpriteContents> rpo$keepPositions(
		final int maxWidth,
		final int maxHeight,
		final int mipLevel,
		final Operation<Stitcher<SpriteContents>> original,
		@Share("stitcher") final LocalRef<StableStitcher> stable
	) {
		if (!RpoSettings.active() || !BlockAtlas.is(this.location) || !ReuseGuard.untouched("block texture positions", ReuseGuard.LAYOUT)) {
			return original.call(maxWidth, maxHeight, mipLevel);
		}

		StableStitcher stitcher = new StableStitcher(maxWidth, maxHeight, mipLevel);
		stable.set(stitcher);
		return stitcher;
	}

	@Inject(method = "stitch", at = @At("RETURN"))
	private void rpo$rememberPositions(
		final CallbackInfoReturnable<SpriteLoader.Preparations> cir, @Share("stitcher") final LocalRef<StableStitcher> stable
	) {
		StableStitcher stitcher = stable.get();
		if (stitcher != null) {
			StableAtlas.built(cir.getReturnValue(), stitcher);
		}
	}
}
