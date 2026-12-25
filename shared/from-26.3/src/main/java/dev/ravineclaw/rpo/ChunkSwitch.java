package dev.ravineclaw.rpo;

public final class ChunkSwitch {
	private ChunkSwitch() {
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

	public static boolean active() {
		return TerrainHandoff.active();
	}

	public static void tick() {
		TerrainHandoff.tick();
	}
}
