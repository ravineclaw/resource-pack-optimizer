package dev.ravineclaw.rpo.mixin;

<<<<<<< mine
import dev.ravineclaw.rpo.ReloadChanges;
import dev.ravineclaw.rpo.ResourcePackOptimizer;
import dev.ravineclaw.rpo.ReuseGuard;
import dev.ravineclaw.rpo.RpoSettings;
=======
import dev.ravineclaw.rpo.MeshKeeper;
import dev.ravineclaw.rpo.TerrainHandoff;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.CloudRenderer;
>>>>>>> v1.5-26.2
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
<<<<<<< mine
public abstract class LevelRendererMixin {
	@Inject(method = "allChanged", at = @At("HEAD"), cancellable = true)
	private void rpo$skipUnneededRebuild(final CallbackInfo ci) {
		if (RpoSettings.active()
			&& ReloadChanges.isFinishingReload() && ReloadChanges.meshInputsUnchanged() && ReuseGuard.untouched("chunk meshes", ReuseGuard.CHUNKS)) {
			ResourcePackOptimizer.LOGGER.debug("Nothing chunk meshes depend on changed; keeping the built chunks");
			ci.cancel();
		}
=======
public abstract class LevelRendererMixin implements MeshKeeper {
	@Shadow
	@Final
	private ModelManager modelManager;
	@Shadow
	private @Nullable ViewArea viewArea;
	@Shadow
	private @Nullable SectionRenderDispatcher sectionRenderDispatcher;
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;

	@Shadow
	public abstract CloudRenderer cloudRenderer();

	@Inject(method = "invalidateCompiledGeometry", at = @At("HEAD"), cancellable = true)
	private void rpo$keepMeshesUntilRebuilt(final ClientLevel level, final Options options, final Camera camera, final BlockColors blockColors, final CallbackInfo ci) {
		SectionRenderDispatcher sections = this.sectionRenderDispatcher;
		ViewArea area = this.viewArea;
		if (sections == null || area == null || area.getViewDistance() != options.getEffectiveRenderDistance()) {
			TerrainHandoff.abort();
			return;
		}

		SectionCompiler compiler = new SectionCompiler(
			options.ambientOcclusion().get(),
			options.cutoutLeaves().get(),
			this.modelManager.getBlockStateModelSet(),
			this.modelManager.getFluidStateModelSet(),
			blockColors
		);
		if (!TerrainHandoff.start(compiler, sections, area)) {
			TerrainHandoff.abort();
			return;
		}

		sections.setCompiler(compiler);
		this.cloudRenderer().markForRebuild();
		LeavesBlock.setCutoutLeaves(options.cutoutLeaves().get());
		sections.clearCompileQueue();
		ci.cancel();
	}

	@Override
	public void rpo$keepMeshes() {
		if (this.sectionRenderDispatcher == null || FabricLoader.getInstance().isModLoaded("sodium")) {
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		this.sectionRenderDispatcher.setCompiler(
			new SectionCompiler(
				minecraft.options.ambientOcclusion().get(),
				minecraft.options.cutoutLeaves().get(),
				this.modelManager.getBlockStateModelSet(),
				this.modelManager.getFluidStateModelSet(),
				minecraft.getBlockColors()
			)
		);
		this.cloudRenderer().markForRebuild();
	}

	@Inject(method = "resetLevelRenderData", at = @At("HEAD"))
	private void rpo$abortHandoff(final CallbackInfo ci) {
		TerrainHandoff.abort();
	}

	@Inject(method = {"prepareChunkRenders", "prepareChunkRendersIndirect"}, at = @At("HEAD"))
	private void rpo$handoffFrame(final CallbackInfoReturnable<?> cir) {
		TerrainHandoff.frame(this.viewArea, this.visibleSections);
>>>>>>> v1.5-26.2
	}
}
