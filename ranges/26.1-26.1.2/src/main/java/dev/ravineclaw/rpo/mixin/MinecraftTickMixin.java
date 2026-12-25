package dev.ravineclaw.rpo.mixin;

import dev.ravineclaw.rpo.BackgroundReload;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftTickMixin {
	@Inject(method = "tick", at = @At("HEAD"))
	private void rpo$tickBackgroundReload(final CallbackInfo ci) {
		BackgroundReload.tick();
	}
}
