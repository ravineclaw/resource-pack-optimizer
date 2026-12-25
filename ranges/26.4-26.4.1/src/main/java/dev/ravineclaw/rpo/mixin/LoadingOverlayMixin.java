package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ravineclaw.rpo.BackgroundReload;
import dev.ravineclaw.rpo.ReloadChanges;
import dev.ravineclaw.rpo.RpoSettings;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	private ReloadInstance reload;
	@Shadow
	@Final
	private boolean fadeIn;
	@Shadow
	private float currentProgress;
	@Shadow
	private long fadeOutStart;
	@Shadow
	private long fadeInStart;

	@Shadow
	public abstract void tick();

	@ModifyExpressionValue(method = "fadeOutAnim", at = @At(value = "CONSTANT", args = "floatValue=1000.0"), require = 0)
	private float rpo$noFadeOut(final float original) {
		return RpoSettings.active() ? 1.0F : original;
	}

	@ModifyExpressionValue(method = "fadeInAnim", at = @At(value = "CONSTANT", args = "floatValue=500.0"), require = 0)
	private float rpo$noFadeIn(final float original) {
		return RpoSettings.active() ? 1.0F : original;
	}

	@ModifyExpressionValue(method = "isReadyToFadeOut", at = @At(value = "CONSTANT", args = "longValue=1000"), require = 0)
	private long rpo$noMinimumDuration(final long original) {
		return RpoSettings.active() ? 0L : original;
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
	private void rpo$markFinish(final Consumer<Object> onFinish, final Object result, final Operation<Void> original) {
		if (result instanceof Optional<?> optional && optional.isEmpty()) {
			ReloadChanges.finishReload(() -> original.call(onFinish, result));
		} else {
			original.call(onFinish, result);
		}
	}

	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"), require = 0)
	private int rpo$blackBackground(final int brandBackground) {
		return RpoSettings.active() ? ARGB.color(255, 0, 0, 0) : brandBackground;
	}

	@Unique
	private boolean rpo$isInGame() {
		return this.fadeIn && (RpoSettings.active() || BackgroundReload.isCurrent(this));
	}

	@Inject(method = "update", at = @At("HEAD"), cancellable = true)
	private void rpo$updateInGameReload(final DeltaTracker deltaTracker, final CallbackInfo ci) {
		if (RpoSettings.active() && this.fadeOutStart == -1L && this.fadeInStart != -1L && this.reload.isDone()) {
			this.tick();
		}

		if (!this.rpo$isInGame()) {
			return;
		}

		ci.cancel();
		if (this.fadeInStart == -1L) {
			this.fadeInStart = Util.getMillis();
		}

		if (this.fadeOutStart > -1L) {
			if (!BackgroundReload.finish(this) && this.minecraft.gui.overlay() == (Object)this) {
				this.minecraft.gui.setOverlay(null);
			}

			return;
		}

		float step = 1.0F - (float)Math.pow(0.5, deltaTracker.getRealtimeDeltaTicks());
		this.currentProgress = Math.clamp(Math.max(this.currentProgress, Mth.lerp(step, this.currentProgress, this.reload.getActualProgress())), 0.0F, 1.0F);
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void rpo$drawInGameReload(final GuiGraphicsExtractor graphics, final CallbackInfo ci) {
		if (!this.rpo$isInGame()) {
			return;
		}

		ci.cancel();
		if (!BackgroundReload.isCurrent(this)) {
			if (this.minecraft.gui.screen() != null) {
				this.minecraft.gui.screen().extractRenderStateWithTooltipAndSubtitles(graphics);
			} else {
				this.minecraft.gui.hud.extractDeferredSubtitles();
			}
		}

		if (this.fadeOutStart > -1L) {
			return;
		}

		graphics.nextStratum();
		int width = graphics.guiWidth();
		graphics.fill(0, 0, width, 2, ARGB.color(96, 0, 0, 0));
		graphics.fill(0, 0, Mth.ceil(width * this.currentProgress), 2, ARGB.color(220, 255, 255, 255));
	}
}
