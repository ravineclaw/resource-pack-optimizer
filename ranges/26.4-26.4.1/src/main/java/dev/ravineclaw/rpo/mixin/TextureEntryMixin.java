package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ravineclaw.rpo.InputRecording;
import dev.ravineclaw.rpo.KeptTexture;
import dev.ravineclaw.rpo.LoadedTexture;
import dev.ravineclaw.rpo.ReuseGuard;
import dev.ravineclaw.rpo.RpoSettings;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.renderer.texture.CubemapTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.renderer.texture.TextureProviderMipped2d;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.minecraft.client.renderer.texture.TextureManager$Entry")
public abstract class TextureEntryMixin {
	@Shadow
	@Final
	private TextureProvider<?, ?> provider;
	@Shadow
	private @Nullable TextureHandle current;
	@Shadow
	private @Nullable CompletableFuture<?> pendingReload;

	@Unique
	private volatile @Nullable LoadedTexture rpo$applied;
	@Unique
	private volatile @Nullable LoadedTexture rpo$pending;

	@Unique
	private boolean rpo$readsOnlyFiles() {
		Class<?> type = this.provider.getClass();
		return type == TextureProvider2d.class || type == TextureProviderMipped2d.class || type == CubemapTextureProvider.class;
	}

	@WrapMethod(method = "loadContents")
	private TextureProvider.IntermediaryResources rpo$keepUnchanged(
		final ResourceManager manager, final Operation<TextureProvider.IntermediaryResources> original
	) {
		if (!RpoSettings.active() || !this.rpo$readsOnlyFiles() || !InputRecording.isTrackable(manager) || !ReuseGuard.untouched("textures", ReuseGuard.TEXTURES)) {
			return original.call(manager);
		}

		LoadedTexture applied = this.rpo$applied;
		if (applied != null && applied.result() == this.current && applied.inputs().matches(manager)) {
			return KeptTexture.INSTANCE;
		}

		InputRecording recording = InputRecording.start(manager);
		TextureProvider.IntermediaryResources contents = original.call(recording.manager());
		this.rpo$pending = new LoadedTexture(recording, contents);
		return contents;
	}

	@WrapMethod(method = "finishReload")
	private void rpo$finishUnlessKept(final Operation<Void> original) {
		CompletableFuture<?> reload = this.pendingReload;
		Object contents = reload != null && reload.isDone() && !reload.isCompletedExceptionally() ? reload.join() : null;
		LoadedTexture pending = this.rpo$pending;
		this.rpo$pending = null;
		if (contents == KeptTexture.INSTANCE) {
			this.pendingReload = null;
			return;
		}

		this.rpo$applied = null;
		original.call();
		TextureHandle created = this.current;
		if (pending != null && created != null && contents != null && pending.result() == contents) {
			this.rpo$applied = new LoadedTexture(pending.inputs(), created);
		}
	}
}
