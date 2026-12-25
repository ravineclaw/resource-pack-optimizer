package dev.ravineclaw.rpo;

import com.mojang.blaze3d.platform.NativeImage;
import dev.ravineclaw.rpo.mixin.SpriteContentsAccessor;
import dev.ravineclaw.rpo.mixin.TextureAtlasSpriteAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class BlockTextures {
	private record State(int x, int y, int width, int height, int padding, boolean animated, long alpha) {
	}

	private record Atlas(Object regions, int width, int height, int mipLevel, Map<Identifier, State> states) {
	}

	private static volatile @Nullable Atlas pending;
	private static volatile @Nullable Atlas live;
	private static volatile @Nullable Atlas previous;
	private static volatile @Nullable Set<Identifier> liveItems;
	private static volatile @Nullable Set<Identifier> previousItems;

	private BlockTextures() {
	}

	public static CompletableFuture<Void> describeAfter(
		final CompletableFuture<Void> ready,
		final Map<Identifier, TextureAtlasSprite> regions,
		final int width,
		final int height,
		final int mipLevel,
		final Executor executor
	) {
		pending = null;
		return ready.thenComposeAsync(unused -> {
			List<TextureAtlasSprite> sprites = new ArrayList<>(regions.values());
			Map<Identifier, State> states = new ConcurrentHashMap<>(sprites.size() * 2);
			int chunkCount = Math.min(sprites.size(), Math.max(1, Runtime.getRuntime().availableProcessors()));
			CompletableFuture<?>[] tasks = new CompletableFuture<?>[chunkCount];
			for (int chunk = 0; chunk < chunkCount; chunk++) {
				int first = chunk;
				tasks[chunk] = CompletableFuture.runAsync(() -> {
					for (int i = first; i < sprites.size(); i += chunkCount) {
						State state = describe(sprites.get(i));
						if (state != null) {
							states.put(sprites.get(i).contents().name(), state);
						}
					}
				}, executor);
			}

			return CompletableFuture.allOf(tasks).handle((result, error) -> {
				if (error == null && states.size() == regions.size()) {
					pending = new Atlas(regions, width, height, mipLevel, states);
				}

				return null;
			});
		}, executor);
	}

	public static void beginReload() {
		previous = live;
		previousItems = liveItems;
	}

	public static void blocksUploaded(final Map<Identifier, TextureAtlasSprite> regions) {
		Atlas finished = pending;
		pending = null;
		live = finished != null && finished.regions() == regions ? finished : null;
	}

	public static void itemsUploaded(final Map<Identifier, TextureAtlasSprite> regions) {
		liveItems = Set.copyOf(regions.keySet());
	}

	public static void clear() {
		pending = null;
		live = null;
		previous = null;
		liveItems = null;
		previousItems = null;
	}

	public static boolean unchangedFor(final Set<Identifier> textures) {
		Atlas before = previous;
		Atlas after = live;
		Set<Identifier> itemsBefore = previousItems;
		Set<Identifier> itemsAfter = liveItems;
		if (before == null || after == null || itemsBefore == null || itemsAfter == null) {
			return false;
		}

		if (before == after && itemsBefore == itemsAfter) {
			return true;
		}

		if (before.width() != after.width() || before.height() != after.height() || before.mipLevel() != after.mipLevel()) {
			return false;
		}

		for (Identifier texture : textures) {
			State old = before.states().get(texture);
			State now = after.states().get(texture);
			if (old == null ? now != null : !old.equals(now)) {
				return false;
			}

			if (itemsBefore.contains(texture) != itemsAfter.contains(texture)) {
				return false;
			}
		}

		return true;
	}

	private static @Nullable State describe(final TextureAtlasSprite sprite) {
		SpriteContents contents = sprite.contents();
		NativeImage image = ((SpriteContentsAccessor)contents).rpo$getByMipLevel()[0];
		if (image == null || image.format() != NativeImage.Format.RGBA) {
			return null;
		}

		return new State(
			sprite.getX(),
			sprite.getY(),
			contents.width(),
			contents.height(),
			((TextureAtlasSpriteAccessor)sprite).rpo$getPadding(),
			contents.isAnimated(),
			alphaPattern(image.getPointer(), image.getWidth(), image.getHeight())
		);
	}

	private static long alphaPattern(final long pixels, final int width, final int height) {
		long hash = width * 0x9E3779B97F4A7C15L ^ height;
		long end = pixels + (long)width * height * 4L;
		long word = 0L;
		int filled = 0;
		for (long pixel = pixels; pixel < end; pixel += 4L) {
			int alpha = MemoryUtil.memGetByte(pixel + 3L) & 0xFF;
			word = word << 2 | (alpha == 255 ? 3 : alpha > 25 ? 2 : alpha > 0 ? 1 : 0);
			if (++filled == 32) {
				hash = mix(hash, word);
				word = 0L;
				filled = 0;
			}
		}

		return mix(hash, word);
	}

	private static long mix(final long hash, final long word) {
		long mixed = (hash ^ word) * 0xBF58476D1CE4E5B9L;
		return (mixed ^ mixed >>> 31) * 0x94D049BB133111EBL;
	}
}
