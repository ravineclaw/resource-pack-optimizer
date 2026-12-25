package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SpriteCacheTest {
	private static final SpriteCache.MipKey MIPS = new SpriteCache.MipKey(false, MipmapStrategy.MEAN, 0.0F);
	private final Path file = FabricLoader.getInstance().getGameDir().resolve("cache/resource_pack_optimizer/sprites.bin");

	@BeforeEach
	void start() throws IOException {
		SharedConstants.tryDetectVersion();
		this.empty();
		SpriteDiskCache.prefetchNow();
	}

	@AfterEach
	void empty() throws IOException {
		SpriteCache.clear();
		Files.deleteIfExists(this.file);
	}

	@Test
	void imagesSurviveSavingAndReading() throws Exception {
		SpriteCache.Key same = this.add(1, true);
		SpriteCache.Key different = this.add(2, false);
		this.saveAndRead();
		this.check(same, 1, true);
		this.check(different, 2, false);
	}

	@Test
	void unusedImagesAreDroppedAfterSomeSessions() throws Exception {
		SpriteCache.Key key = this.add(1, true);
		for (int session = 0; session < 6; session++) {
			this.saveAndRead();
			assertNotNull(find(key), "session " + session);
		}

		this.saveAndRead();
		assertNull(find(key));
	}

	@Test
	void damagedIndexIsNotUsed() throws Exception {
		this.add(1, true);
		SpriteDiskCache.markDirty();
		SpriteDiskCache.flush();
		try (RandomAccessFile bytes = new RandomAccessFile(this.file.toFile(), "rw")) {
			bytes.seek(bytes.length() - 40L);
			int old = bytes.read();
			bytes.seek(bytes.length() - 40L);
			bytes.write(old ^ 1);
		}

		SpriteCache.clear();
		SpriteDiskCache.prefetchNow();
		assertTrue(SpriteCache.snapshot().isEmpty());
	}

	private SpriteCache.Key add(final int seed, final boolean sameFirstLevel) {
		SpriteCache.Key key = SpriteCache.key(new byte[] {(byte)seed});
		assertTrue(SpriteCache.adopt(key, image(8, seed), Map.of(), 0));
		NativeImage[] mips = {image(8, sameFirstLevel ? seed : seed + 50), image(4, seed + 100)};
		SpriteCache.storeMips(find(key), MIPS, mips);
		for (NativeImage mip : mips) {
			mip.close();
		}

		this.check(key, seed, sameFirstLevel);
		return key;
	}

	private void check(final SpriteCache.Key key, final int seed, final boolean sameFirstLevel) {
		SpriteCache.Entry entry = find(key);
		assertNotNull(entry);
		try {
			boolean[] shared = new boolean[1];
			entry.withImages((original, chains) -> {
				this.assertImage(original, seed);
				shared[0] = chains.get(MIPS)[0] == original;
				return 0L;
			});
			assertEquals(sameFirstLevel, shared[0]);
			this.assertImage(entry.original(), seed);
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	private void assertImage(final NativeImage image, final int seed) {
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				assertEquals(pixel(seed, x, y), image.getPixel(x, y));
			}
		}
	}

	private void saveAndRead() throws Exception {
		SpriteDiskCache.markDirty();
		SpriteDiskCache.flush();
		SpriteCache.clear();
		SpriteDiskCache.prefetchNow();
	}

	private static SpriteCache.Entry find(final SpriteCache.Key key) {
		return SpriteCache.snapshot().stream().filter(entry -> entry.key().equals(key)).findFirst().orElse(null);
	}

	private static NativeImage image(final int size, final int seed) {
		NativeImage image = new NativeImage(size, size, false);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				image.setPixel(x, y, pixel(seed, x, y));
			}
		}

		return image;
	}

	private static int pixel(final int seed, final int x, final int y) {
		return 0xFF000000 | seed << 16 | x << 8 | y;
	}
}
