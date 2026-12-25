package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SpirvDiskCacheTest {
	private static final ShaderSource NO_INCLUDES = new ShaderSource() {
		@Override
		public String getShader(final Identifier id, final ShaderType type) {
			return null;
		}

		@Override
		public CachedIncludeSource getInclude(final Identifier id) {
			return null;
		}

		@Override
		public void close() {
		}
	};
	private final Path file = FabricLoader.getInstance().getGameDir().resolve("cache/resource_pack_optimizer/shaders.bin");

	@AfterEach
	void delete() throws IOException {
		Files.deleteIfExists(this.file);
	}

	@Test
	void damagedFileIsDeleted() throws Exception {
		SharedConstants.tryDetectVersion();
		byte[] spv = new byte[4096];
		for (int i = 0; i < spv.length; i++) {
			spv[i] = (byte)(i * i >> 3);
		}

		SpirvDiskCache.Lookup lookup = SpirvDiskCache.lookup("test", "test", "source", ShaderType.VERTEX, ShaderDefines.EMPTY);
		SpirvDiskCache.prefetchNow();
		SpirvDiskCache.store(lookup, new SpirvDiskCache.Include[0], spv);
		SpirvDiskCache.flush();
		assertTrue(Files.exists(this.file));
		SpirvDiskCache.prefetchNow();
		assertTrue(Files.exists(this.file));
		assertArrayEquals(spv, SpirvDiskCache.find(lookup, NO_INCLUDES));

		for (long position : new long[] {0L, 10L, 15L, 200L, Files.size(this.file) - 10L}) {
			byte[] intact = Files.readAllBytes(this.file);
			try (RandomAccessFile bytes = new RandomAccessFile(this.file.toFile(), "rw")) {
				bytes.seek(position);
				int old = bytes.read();
				bytes.seek(position);
				bytes.write(old ^ 1);
			}

			SpirvDiskCache.prefetchNow();
			assertFalse(Files.exists(this.file), "changed byte " + position);
			assertNull(SpirvDiskCache.find(lookup, NO_INCLUDES));
			Files.write(this.file, intact);
			SpirvDiskCache.prefetchNow();
			assertArrayEquals(spv, SpirvDiskCache.find(lookup, NO_INCLUDES));
		}
	}
}
