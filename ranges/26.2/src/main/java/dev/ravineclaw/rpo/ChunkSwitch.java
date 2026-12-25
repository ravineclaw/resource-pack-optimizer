package dev.ravineclaw.rpo;

import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.ravineclaw.rpo.sodium.SodiumHandoff;
import dev.ravineclaw.rpo.sodium.SodiumProbe;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

public final class ChunkSwitch {
	private static final boolean SODIUM = FabricLoader.getInstance().isModLoaded("sodium");

	private ChunkSwitch() {
	}

	public static boolean offer(final GpuTexture oldTexture, final GpuTextureView oldView) {
		return SODIUM ? SodiumHandoff.offer(oldTexture, oldView) : TerrainHandoff.offer(oldTexture, oldView);
	}

	public static void atlasReplaced() {
		if (SODIUM) {
			SodiumHandoff.atlasReplaced();
		}
	}

	public static void request(final boolean reload) {
		if (SODIUM) {
			SodiumHandoff.request(reload);
		} else {
			TerrainHandoff.request(reload);
		}
	}

	public static boolean requested() {
		return SODIUM ? SodiumHandoff.requested() : TerrainHandoff.requested();
	}

	public static void withdraw() {
		if (SODIUM) {
			SodiumHandoff.withdraw();
		} else {
			TerrainHandoff.withdraw();
		}
	}

	public static void watch() {
		if (SODIUM) {
			SodiumProbe.watch();
		}
	}

	public static boolean filled() {
		return !SODIUM || SodiumProbe.filled();
	}

	public static @Nullable String gaps() {
		return SODIUM && SodiumProbe.ready() ? SodiumProbe.result() : null;
	}

	public static boolean active() {
		return SODIUM ? SodiumHandoff.active() : TerrainHandoff.active();
	}

	public static boolean busy() {
		return SODIUM ? SodiumHandoff.busy() : TerrainHandoff.active() || TerrainHandoff.offered();
	}

	public static boolean offered() {
		return SODIUM ? SodiumHandoff.offered() : TerrainHandoff.offered();
	}

	public static boolean shown() {
		return !SODIUM || SodiumHandoff.shown();
	}

	public static @Nullable String lastResult() {
		return SODIUM ? SodiumHandoff.lastResult() : TerrainHandoff.lastResult();
	}

	public static void tick() {
		if (SODIUM) {
			SodiumHandoff.tick();
			if (ReloadTimeline.ENABLED) {
				SodiumProbe.frame();
			}
		} else {
			TerrainHandoff.tick();
		}
	}
}
