package dev.ravineclaw.rpo.mixin;

import dev.ravineclaw.rpo.ChunkGuard;
import dev.ravineclaw.rpo.ReloadChanges;
import dev.ravineclaw.rpo.ResourcePackOptimizer;
import dev.ravineclaw.rpo.RpoSettings;
import dev.ravineclaw.rpo.StableAtlas;
import dev.ravineclaw.rpo.TerrainHandoff;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.world.level.block.LeavesBlock;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	private CloudRenderer cloudRenderer;
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
	@Shadow
	private @Nullable ViewArea viewArea;
	@Shadow
	private @Nullable SectionRenderDispatcher sectionRenderDispatcher;
	@Shadow
	private @Nullable ClientLevel level;

	@Inject(method = "allChanged", at = @At("HEAD"), cancellable = true)
	private void rpo$keepMeshes(final CallbackInfo ci) {
		TerrainHandoff.request(false);
		ClientLevel current = this.level;
		if (current != null
			&& RpoSettings.active()
			&& ReloadChanges.isFinishingReload()
			&& !TerrainHandoff.active()
			&& ReloadChanges.meshInputsUnchanged()
			&& ChunkGuard.canKeepChunks()) {
			ResourcePackOptimizer.LOGGER.debug("Nothing chunk meshes depend on changed; keeping the built chunks");
			TerrainHandoff.withdraw();
			if (this.sectionRenderDispatcher != null) {
				this.sectionRenderDispatcher.setLevel(current, this.rpo$newCompiler());
			}

			this.cloudRenderer.markForRebuild();
			StableAtlas.meshesRebuilt();
			ReloadChanges.chunksKept();
			ci.cancel();
			return;
		}

		TerrainHandoff.request(ReloadChanges.isFinishingReload());
		if (!TerrainHandoff.requested()) {
			StableAtlas.meshesRebuilt();
		}

		if (this.rpo$handOff(current)) {
			ci.cancel();
		} else {
			TerrainHandoff.abort();
		}
	}

	@Unique
	private boolean rpo$handOff(final @Nullable ClientLevel current) {
		SectionRenderDispatcher sections = this.sectionRenderDispatcher;
		ViewArea area = this.viewArea;
		if (current == null || sections == null || area == null || area.getViewDistance() != this.minecraft.options.getEffectiveRenderDistance()) {
			return false;
		}

		SectionCompiler compiler = this.rpo$newCompiler();
		if (!TerrainHandoff.start(compiler, sections, area)) {
			return false;
		}

		current.clearTintCaches();
		sections.setLevel(current, compiler);
		this.cloudRenderer.markForRebuild();
		LeavesBlock.setCutoutLeaves(this.minecraft.options.cutoutLeaves().get());
		sections.clearCompileQueue();
		for (SectionRenderDispatcher.RenderSection section : area.sections) {
			((SectionTasksInvoker)section).rpo$cancelTasks();
			section.setDirty(false);
		}

		return true;
	}

	@Unique
	private SectionCompiler rpo$newCompiler() {
		return new SectionCompiler(
			this.minecraft.options.ambientOcclusion().get(),
			this.minecraft.options.cutoutLeaves().get(),
			this.minecraft.getModelManager().getBlockStateModelSet(),
			this.minecraft.getModelManager().getFluidStateModelSet(),
			this.minecraft.getBlockColors(),
			this.minecraft.getBlockEntityRenderDispatcher()
		);
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void rpo$abortHandoff(final CallbackInfo ci) {
		TerrainHandoff.abort();
	}

	@Inject(method = "prepareChunkRenders", at = @At("HEAD"))
	private void rpo$handoffFrame(final CallbackInfoReturnable<?> cir) {
		TerrainHandoff.frame(this.viewArea, this.visibleSections);
	}
}
