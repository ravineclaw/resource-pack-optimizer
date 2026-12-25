package dev.ravineclaw.rpo.mixin;

import dev.ravineclaw.rpo.ReloadOrigin;
import dev.ravineclaw.rpo.ReloadTasks;
import dev.ravineclaw.rpo.ResourcePackOptimizer;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class ReloadRequestMixin {
	@Inject(method = {"reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;", "delayTextureReload"}, at = @At("HEAD"))
	private void rpo$rememberCaller(final CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		ReloadOrigin.requested(Minecraft.class.getName());
	}

	@Inject(
		method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;dropAllTasks()V", shift = At.Shift.AFTER)
	)
	private void rpo$keepReloadTasks(final CallbackInfo ci) {
		Minecraft self = (Minecraft)(Object)this;
		int restored = ReloadTasks.restoreDropped(task -> self.schedule(self.wrapRunnable(task)));
		if (restored > 0) {
			ResourcePackOptimizer.LOGGER.debug("Kept {} reload steps that disconnecting would have dropped", restored);
		}
	}
}
