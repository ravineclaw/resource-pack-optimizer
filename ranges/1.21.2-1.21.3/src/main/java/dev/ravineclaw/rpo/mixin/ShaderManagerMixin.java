package dev.ravineclaw.rpo.mixin;

import dev.ravineclaw.rpo.PostChainReset;
<<<<<<< mine
import dev.ravineclaw.rpo.ShaderCacheOwner;
=======
import dev.ravineclaw.rpo.ReloadOrigin;
import dev.ravineclaw.rpo.ResourcePackOptimizer;
>>>>>>> v1.5-26.2
import dev.ravineclaw.rpo.RpoSettings;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShaderManager.class)
public abstract class ShaderManagerMixin implements ShaderCacheOwner {
	@Unique
	private ShaderManager.@Nullable Configs rpo$lastConfigs;
	@Unique
	private @Nullable PostChainReset rpo$createdCache;
	@Unique
	private @Nullable PostChainReset rpo$currentCache;

	@Override
	public void rpo$cacheCreated(final PostChainReset cache) {
		this.rpo$createdCache = cache;
	}

	@Inject(method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("HEAD"), cancellable = true)
	private void rpo$skipUnchanged(final ShaderManager.Configs preparations, final ResourceManager manager, final ProfilerFiller profiler, final CallbackInfo ci) {
		ShaderManager.Configs last = this.rpo$lastConfigs;
		PostChainReset current = this.rpo$currentCache;
		this.rpo$lastConfigs = null;
		this.rpo$currentCache = null;
		boolean same;
		try {
<<<<<<< mine
			same = last != null && current != null && last.equals(preparations);
=======
			same = last != null && !ReloadOrigin.everything() && last.equals(preparations);
>>>>>>> v1.5-26.2
		} catch (RuntimeException e) {
			same = false;
		}

		if (!RpoSettings.active()) {
			return;
		}

		if (same) {
			current.rpo$reset();
			this.rpo$lastConfigs = last;
			this.rpo$currentCache = current;
			ci.cancel();
		}
	}

	@Inject(method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("RETURN"))
	private void rpo$rememberConfigs(final ShaderManager.Configs preparations, final ResourceManager manager, final ProfilerFiller profiler, final CallbackInfo ci) {
		this.rpo$lastConfigs = preparations;
		this.rpo$currentCache = this.rpo$createdCache;
	}

	@Inject(method = {"getProgram", "getPostChain"}, at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
	private void rpo$forgetOnRecovery(final CallbackInfoReturnable<?> ci) {
		this.rpo$lastConfigs = null;
		this.rpo$currentCache = null;
	}
}
