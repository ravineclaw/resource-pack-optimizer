package dev.ravineclaw.rpo.mixin;

import dev.ravineclaw.rpo.BackgroundReload;
import dev.ravineclaw.rpo.ResourcePackOptimizer;
import dev.ravineclaw.rpo.RpoSettings;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.PackReloadConfig;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DownloadedPackSource.class)
public abstract class DownloadedPackSourceMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private PackReloadConfig.@Nullable Callbacks pendingReload;
	@Unique
	private @Nullable List<PackReloadConfig.IdAndPath> rpo$loading;
	@Unique
	private @Nullable List<PackReloadConfig.IdAndPath> rpo$loaded;

	@Inject(method = "startReload", at = @At("HEAD"), cancellable = true)
	private void rpo$keepSamePacks(final PackReloadConfig.Callbacks callbacks, final CallbackInfo ci) {
		List<PackReloadConfig.IdAndPath> wanted = List.copyOf(callbacks.packsToLoad());
		if (RpoSettings.active()
			&& !wanted.isEmpty()
			&& wanted.equals(this.rpo$loaded)
			&& this.pendingReload == null
			&& this.minecraft.gui.overlay() == null
			&& BackgroundReload.current() == null) {
			ResourcePackOptimizer.LOGGER.debug("The server sent the packs that are already loaded, keeping them");
			callbacks.onSuccess();
			ci.cancel();
			return;
		}

		this.rpo$loaded = null;
		this.rpo$loading = wanted;
	}

	@Inject(method = "onReloadSuccess", at = @At("HEAD"))
	private void rpo$rememberLoaded(final CallbackInfo ci) {
		if (this.pendingReload != null) {
			this.rpo$loaded = this.rpo$loading;
			this.rpo$loading = null;
		}
	}

	@Inject(method = {"onRecovery", "onRecoveryFailure"}, at = @At("HEAD"))
	private void rpo$forgetFailed(final CallbackInfo ci) {
		this.rpo$loading = null;
		this.rpo$loaded = null;
	}
}
