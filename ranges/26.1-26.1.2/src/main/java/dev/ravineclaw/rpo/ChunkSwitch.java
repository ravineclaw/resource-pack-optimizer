package dev.ravineclaw.rpo;

import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import org.jspecify.annotations.Nullable;

public final class ChunkSwitch {
	private ChunkSwitch() {
	}

	public static boolean offer(final GpuTexture oldTexture, final GpuTextureView oldView) {
		return TerrainHandoff.offer(oldTexture, oldView);
	}

	public static void request(final boolean reload) {
		TerrainHandoff.request(reload);
	}

	public static boolean requested() {
		return TerrainHandoff.requested();
	}

	public static void withdraw() {
		TerrainHandoff.withdraw();
	}

	public static void watch() {
	}

	public static boolean filled() {
		return true;
	}

	public static @Nullable String gaps() {
		return null;
	}

	public static boolean active() {
		return TerrainHandoff.active();
	}

	public static boolean busy() {
		return TerrainHandoff.active() || TerrainHandoff.offered();
	}

	public static boolean offered() {
		return TerrainHandoff.offered();
	}

	public static boolean shown() {
		return true;
	}

	public static @Nullable String lastResult() {
		return TerrainHandoff.lastResult();
	}

	public static void tick() {
		TerrainHandoff.tick();
	}
}
