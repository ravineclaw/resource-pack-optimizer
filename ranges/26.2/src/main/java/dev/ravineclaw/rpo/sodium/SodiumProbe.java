package dev.ravineclaw.rpo.sodium;

import java.util.Arrays;
import java.util.Locale;

public final class SodiumProbe {
	private static long[] watched = {};
	private static long startedAt;
	private static long lastFrame;
	private static long blankNanos;
	private static long filledAt;
	private static int most;
	private static int missing;

	private SodiumProbe() {
	}

	public static void watch() {
		SodiumChunks sodium = SodiumHandoff.chunks();
		Object renderer = sodium != null ? sodium.renderer() : null;
		Object manager = renderer != null ? sodium.manager(renderer) : null;
		if (manager == null) {
			watched = new long[0];
			return;
		}

		long[] positions = new long[16_384];
		int[] count = new int[1];
		sodium.forEachVisible(manager, section -> {
			if (count[0] < positions.length && sodium.isDrawn(section)) {
				positions[count[0]++] = sodium.position(section);
			}
		});
		watched = Arrays.copyOf(positions, count[0]);
		startedAt = System.nanoTime();
		lastFrame = startedAt;
		blankNanos = 0L;
		filledAt = 0L;
		most = 0;
		missing = 0;
	}

	public static void frame() {
		if (watched.length == 0) {
			return;
		}

		SodiumChunks sodium = SodiumHandoff.chunks();
		Object renderer = sodium != null ? sodium.renderer() : null;
		Object manager = renderer != null ? sodium.manager(renderer) : null;
		int empty = 0;
		for (long position : watched) {
			if (manager == null || !sodium.isDrawn(manager, position)) {
				empty++;
			}
		}

		long now = System.nanoTime();
		if (missing > 0) {
			blankNanos += now - lastFrame;
			filledAt = now;
		}

		missing = empty;
		most = Math.max(most, empty);
		lastFrame = now;
	}

	public static boolean filled() {
		return missing == 0;
	}

	public static String result() {
		return String.format(
			Locale.ROOT,
			"at most %d of %d visible sections without a mesh, for %d ms, all back after %d ms",
			most,
			watched.length,
			blankNanos / 1_000_000L,
			filledAt == 0L ? 0L : (filledAt - startedAt) / 1_000_000L
		);
	}

	public static boolean ready() {
		return watched.length > 0;
	}
}
