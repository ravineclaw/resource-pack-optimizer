package dev.ravineclaw.rpo;

import java.util.Map;
import java.util.Set;

final class ChunkRules {
	static final Map<String, ModCompat.Rule> RULES = Map.ofEntries(
		Map.entry(
			"net.fabricmc.fabric.mixin.client.renderer.block.particle.LevelExtractorMixin",
			new ModCompat.Rule(Set.of("getParticleMaterialProxy", "captureViewBlockingPosition"), () -> true)
		),
		Map.entry("net.fabricmc.fabric.mixin.client.renderer.block.render.LevelExtractorMixin", new ModCompat.Rule(Set.of("hasMaterialFlagProxy"), () -> true)),
		Map.entry(
			"net.fabricmc.fabric.mixin.client.rendering.LevelExtractorMixin",
			new ModCompat.Rule(Set.of("afterBlockOutlineExtraction", "afterExtractLevel", "onReload"), ModCompat::noInvalidateListeners)
		),
		Map.entry(
			"net.fabricmc.fabric.mixin.client.renderer.block.render.LevelRendererMixin",
			new ModCompat.Rule(Set.of("beforeCreateRandom", "cancelCollectParts", "submitBreakingBlockModelProxy"), () -> true)
		),
		Map.entry(
			"net.fabricmc.fabric.mixin.client.rendering.LevelRendererMixin",
			new ModCompat.Rule(
				Set.of(
					"beforeRender",
					"prepareChunkRenders",
					"wrapRenderOpaqueTerrain",
					"onCreatePoseStack",
					"afterCollectSubmits",
					"afterRenderSolidFeatures",
					"afterRenderTranslucentFeatures",
					"afterRenderClassicTranslucentFeatures",
					"afterRenderOitTranslucentFeatures",
					"beforeRenderBlockOutline",
					"beforeCollectGizmos",
					"wrapRenderTranslucentTerrain",
					"endMainRender"
				),
				() -> true
			)
		),
		Map.entry(
			"net.caffeinemc.mods.sodium.mixin.core.render.world.LevelExtractorMixin",
			new ModCompat.Rule(
				Set.of("setRenderer", "extractVisibleBlockEntities", "replaceBlockEntityIteration", "cullTerrain", "cancel"),
				Set.of("sectionStatistics", "setBlocksDirty", "setSectionDirtyWithNeighbors", "setBlockDirty", "setSectionDirty", "countRenderedSections"),
				() -> true
			)
		),
		Map.entry("net.irisshaders.iris.mixin.MixinLevelRenderer_SkipRendering", new ModCompat.Rule(Set.of("skipRenderEntities"), () -> true))
	);

	private ChunkRules() {
	}
}
