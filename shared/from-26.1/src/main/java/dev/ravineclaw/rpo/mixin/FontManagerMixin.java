package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.font.GlyphProvider;
import dev.ravineclaw.rpo.FontSelection;
import dev.ravineclaw.rpo.GlyphCacheReset;
import dev.ravineclaw.rpo.InputRecording;
import dev.ravineclaw.rpo.ListenerReuse;
import dev.ravineclaw.rpo.ReuseGuard;
import dev.ravineclaw.rpo.RpoSettings;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.font.AtlasGlyphProvider;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Unit;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FontManager.class)
public abstract class FontManagerMixin {
	@Shadow
	@Final
	private Map<Identifier, AtlasGlyphProvider> atlasProviders;
	@Shadow
	@Final
	private AtlasManager atlasManager;

	@Shadow
	private static Set<FontOption> getFontOptions(final Options options) {
		throw new AssertionError();
	}

	@Unique
	private volatile @Nullable InputRecording rpo$applied;
	@Unique
	private volatile @Nullable InputRecording rpo$pending;
	@Unique
	private volatile boolean rpo$runVanilla;

	@Inject(method = "reload", at = @At("HEAD"), cancellable = true)
	private void rpo$keepUnchanged(
		final PreparableReloadListener.SharedState currentReload,
		final Executor taskExecutor,
		final PreparableReloadListener.PreparationBarrier preparationBarrier,
		final Executor reloadExecutor,
		final CallbackInfoReturnable<CompletableFuture<Void>> cir
	) {
		if (this.rpo$runVanilla) {
			this.rpo$runVanilla = false;
			return;
		}

		FontSelection.clear();
		ResourceManager manager = currentReload.resourceManager();
		if (!RpoSettings.active() || !InputRecording.isTrackable(manager) || !ReuseGuard.untouched("fonts", ReuseGuard.FONTS)) {
			this.rpo$applied = null;
			this.rpo$pending = null;
			return;
		}

		FontManager self = (FontManager)(Object)this;
		cir.setReturnValue(ListenerReuse.inputsMatch(this.rpo$applied, currentReload, taskExecutor).thenCompose(keep -> {
			if (keep) {
				return preparationBarrier.wait(Unit.INSTANCE).thenAcceptAsync(unused -> this.rpo$refreshAtlasGlyphs(), reloadExecutor);
			}

			this.rpo$pending = InputRecording.start(manager);
			this.rpo$runVanilla = true;
			return self.reload(currentReload, taskExecutor, preparationBarrier, reloadExecutor);
		}));
	}

	@Unique
	private void rpo$refreshAtlasGlyphs() {
		FontManager self = (FontManager)(Object)this;
		this.atlasProviders.clear();
		this.atlasManager.forEach((atlasId, atlasTexture) -> this.atlasProviders.put(atlasId, new AtlasGlyphProvider(atlasTexture)));
		((GlyphCacheReset)((FontAccessor)self.createFont()).rpo$provider()).rpo$invalidate();
		((GlyphCacheReset)((FontAccessor)self.createFontFilterFishy()).rpo$provider()).rpo$invalidate();
	}

	@WrapOperation(
		method = "reload",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/resources/PreparableReloadListener$SharedState;resourceManager()Lnet/minecraft/server/packs/resources/ResourceManager;"
		)
	)
	private ResourceManager rpo$recordReads(final PreparableReloadListener.SharedState currentReload, final Operation<ResourceManager> original) {
		ResourceManager manager = original.call(currentReload);
		InputRecording pending = this.rpo$pending;
		return pending != null ? pending.manager() : manager;
	}

	@Inject(method = "finalizeProviderLoading", at = @At("RETURN"))
	private void rpo$selectEarly(final List<GlyphProvider.Conditional> list, final GlyphProvider.Conditional fallback, final CallbackInfo ci) {
		FontSelection.prepare(list, getFontOptions(Minecraft.getInstance().options));
	}

	@Inject(method = "apply", at = @At("HEAD"))
	private void rpo$forgetApplied(final CallbackInfo ci) {
		this.rpo$applied = null;
	}

	@Inject(method = "apply", at = @At("RETURN"))
	private void rpo$rememberApplied(final CallbackInfo ci) {
		FontSelection.clear();
		this.rpo$applied = this.rpo$pending;
		this.rpo$pending = null;
	}
}
