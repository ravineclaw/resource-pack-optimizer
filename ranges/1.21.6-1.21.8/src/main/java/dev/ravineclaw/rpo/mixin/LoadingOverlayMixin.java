package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ravineclaw.rpo.BackgroundReload;
import dev.ravineclaw.rpo.ReloadChanges;
import dev.ravineclaw.rpo.RpoSettings;
import java.util.Optional;
import java.util.function.Consumer;
<<<<<<< mine
import java.util.function.IntSupplier;
import net.minecraft.Util;
=======
>>>>>>> v1.5-26.2
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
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
	private Consumer<Optional<Throwable>> onFinish;
	@Shadow
	@Final
	private boolean fadeIn;
	@Shadow
	private float currentProgress;
	@Shadow
	private long fadeOutStart;
	@Shadow
	private long fadeInStart;

<<<<<<< mine
	@ModifyConstant(method = "render", constant = @Constant(floatValue = 1000.0F))
=======
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "CONSTANT", args = "floatValue=1000.0"), require = 0)
>>>>>>> v1.5-26.2
	private float rpo$noFadeOut(final float original) {
		return RpoSettings.active() ? 1.0F : original;
	}

<<<<<<< mine
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
=======
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "CONSTANT", args = "floatValue=500.0"), require = 0)
	private float rpo$noFadeIn(final float original) {
		return RpoSettings.active() ? 1.0F : original;
	}

	@ModifyExpressionValue(method = "isReadyToFadeOut", at = @At(value = "CONSTANT", args = "longValue=1000"), require = 0)
	private long rpo$noMinimumDuration(final long original) {
		return RpoSettings.active() ? 0L : original;
	}

	@Shadow
	public abstract void tick();

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void rpo$finishPromptly(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a, final CallbackInfo ci) {
		if (RpoSettings.active() && this.fadeOutStart == -1L && this.fadeInStart != -1L && this.reload.isDone()) {
			this.tick();
		}
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
>>>>>>> v1.5-26.2
	private void rpo$markFinish(final Consumer<Object> onFinish, final Object result, final Operation<Void> original) {
		if (result instanceof Optional<?> optional && optional.isEmpty()) {
			ReloadChanges.finishReload(() -> original.call(onFinish, result));
		} else {
			original.call(onFinish, result);
		}
	}

<<<<<<< mine
	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"))
	private int rpo$blackBackground(final IntSupplier brandBackground) {
		return RpoSettings.active() ? ARGB.color(255, 0, 0, 0) : brandBackground.getAsInt();
=======
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"), require = 0)
	private int rpo$blackBackground(final int brandBackground) {
		return RpoSettings.active() ? ARGB.color(255, 0, 0, 0) : brandBackground;
>>>>>>> v1.5-26.2
	}

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void rpo$inGameReload(final GuiGraphics graphics, final int mouseX, final int mouseY, final float a, final CallbackInfo ci) {
		if (!this.fadeIn || !RpoSettings.active() && !BackgroundReload.isCurrent(this)) {
			return;
		}

		ci.cancel();
		boolean background = BackgroundReload.isCurrent(this);
		if (this.fadeInStart == -1L) {
			this.fadeInStart = Util.getMillis();
		}

		if (this.fadeOutStart > -1L) {
<<<<<<< mine
			this.rpo$close();
			if (this.minecraft.screen != null && !background) {
				this.minecraft.screen.renderWithTooltip(graphics, mouseX, mouseY, a);
=======
			if (BackgroundReload.finish(this)) {
				return;
			}

			if (this.minecraft.gui.overlay() == (Object)this) {
				this.minecraft.gui.setOverlay(null);
			}

			if (this.minecraft.gui.screen() != null) {
				this.minecraft.gui.screen().extractRenderStateWithTooltipAndSubtitles(graphics, mouseX, mouseY, a);
>>>>>>> v1.5-26.2
			}

			return;
		}

		if (this.minecraft.screen != null && !background) {
			this.minecraft.screen.renderWithTooltip(graphics, mouseX, mouseY, a);
		}

		if (this.reload.isDone()) {
			try {
				this.reload.checkExceptions();
				ReloadChanges.finishReload(() -> this.onFinish.accept(Optional.empty()));
			} catch (Throwable t) {
				this.onFinish.accept(Optional.of(t));
			}

			this.fadeOutStart = Util.getMillis();
			if (this.minecraft.screen != null) {
				this.minecraft.screen.init(this.minecraft, graphics.guiWidth(), graphics.guiHeight());
			}

			return;
		}

		graphics.nextStratum();
		this.currentProgress = Mth.clamp(Math.max(this.currentProgress, this.currentProgress * 0.8F + this.reload.getActualProgress() * 0.2F), 0.0F, 1.0F);
		int width = graphics.guiWidth();
		graphics.fill(0, 0, width, 2, ARGB.color(96, 0, 0, 0));
		graphics.fill(0, 0, Mth.ceil(width * this.currentProgress), 2, ARGB.color(220, 255, 255, 255));
	}

	@Unique
	private void rpo$close() {
		if (BackgroundReload.finish(this)) {
			return;
		}

		if (this.minecraft.getOverlay() == (Object)this) {
			this.minecraft.setOverlay(null);
		}
	}
}
