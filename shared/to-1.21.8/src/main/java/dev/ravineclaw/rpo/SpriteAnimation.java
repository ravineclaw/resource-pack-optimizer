package dev.ravineclaw.rpo;

import net.minecraft.client.renderer.texture.SpriteContents;

public final class SpriteAnimation {
	private SpriteAnimation() {
	}

	public static boolean has(final SpriteContents contents) {
		return contents.getUniqueFrames().distinct().limit(2L).count() > 1L;
	}
}
