package dev.ravineclaw.rpo;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.jspecify.annotations.Nullable;

public final class BackgroundReload {
	private static volatile @Nullable LoadingOverlay current;

	private BackgroundReload() {
	}

	public static @Nullable LoadingOverlay current() {
		return current;
	}

	public static boolean isCurrent(final Object overlay) {
		return current != null && current == overlay;
	}

	public static void start(final LoadingOverlay overlay) {
		current = overlay;
	}

	public static void clear() {
		current = null;
	}

	public static boolean finish(final Object overlay) {
		if (!isCurrent(overlay)) {
			return false;
		}

		current = null;
		return true;
	}

	public static void tick() {
		LoadingOverlay overlay = current;
		if (overlay != null) {
			overlay.tick();
		}
	}

	public static void update(final DeltaTracker deltaTracker) {
		LoadingOverlay overlay = current;
		if (overlay != null) {
			overlay.update(deltaTracker);
		}
	}

	public static void extract(final GuiGraphicsExtractor graphics) {
		LoadingOverlay overlay = current;
		if (overlay != null) {
			overlay.extractRenderState(graphics);
		}
	}

	public static boolean isReloading() {
		return current() != null || GameAccess.overlay(Minecraft.getInstance()) != null;
	}
}
