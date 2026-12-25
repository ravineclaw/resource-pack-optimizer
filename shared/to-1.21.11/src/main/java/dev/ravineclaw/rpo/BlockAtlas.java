package dev.ravineclaw.rpo;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;

public final class BlockAtlas {
	private BlockAtlas() {
	}

	@SuppressWarnings("deprecation")
	public static boolean is(final Identifier atlas) {
		return atlas.equals(TextureAtlas.LOCATION_BLOCKS);
	}

	public static CompletableFuture<Void> describeAfter(
		final CompletableFuture<Void> mipmaps,
		final Identifier atlas,
		final Map<Identifier, TextureAtlasSprite> regions,
		final int width,
		final int height,
		final int mipLevel,
		final Executor executor
	) {
		return is(atlas) ? BlockTextures.describeAfter(mipmaps, regions, width, height, mipLevel, executor) : mipmaps;
	}

	public static void uploaded(final Identifier atlas, final SpriteLoader.Preparations preparations) {
		if (is(atlas)) {
			StableAtlas.uploaded(preparations);
			BlockTextures.blocksUploaded(preparations.regions());
			BlockTextures.itemsUploaded(Map.of());
		}
	}
}
