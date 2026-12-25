package dev.ravineclaw.rpo.sodium.mixin.v09;

import dev.ravineclaw.rpo.sodium.SodiumHandoff;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer", remap = false)
public abstract class SodiumWorldRendererMixin {
	@Inject(method = "reload", at = @At("HEAD"), cancellable = true, remap = false)
	private void rpo$keepChunksUntilRebuilt(final CallbackInfo ci) {
		if (SodiumHandoff.start(this)) {
			ci.cancel();
		}
	}
}
