package dev.ravineclaw.rpo;

import java.util.Map;
import java.util.Set;

final class ChunkRules {
	static final Map<String, ModCompat.Rule> RULES = Map.ofEntries(
		Map.entry(
			"net.fabricmc.fabric.mixin.client.rendering.LevelRendererMixin",
			new ModCompat.Rule(
				Set.of(
					"beforeRender",
					"afterBlockOutlineExtraction",
					"afterExtractLevel",
					"wrapRenderOpaqueTerrain",
					"onCreatePoseStack",
					"afterCollectSubmits",
					"afterRenderSolidFeatures",
					"afterRenderTranslucentFeatures",
					"beforeRenderBlockOutline",
					"beforeCollectGizmos",
					"wrapRenderTranslucentTerrain",
					"endMainRender",
					"onReload"
				),
				ModCompat::noInvalidateListeners
			)
		),
		Map.entry("net.fabricmc.fabric.mixin.client.renderer.block.render.LevelRendererMixin", new ModCompat.Rule(Set.of("hasMaterialFlagProxy"), () -> true)),
		Map.entry(
			"net.caffeinemc.mods.sodium.mixin.core.render.world.LevelRendererMixin",
			new ModCompat.Rule(Set.of("nullifyBuiltChunkStorage", "onReload", "onClearVisibleSections"), () -> true)
		)
	);

	private ChunkRules() {
	}
}
