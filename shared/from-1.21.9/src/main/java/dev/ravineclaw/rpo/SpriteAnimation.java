package dev.ravineclaw.rpo;

import net.minecraft.client.renderer.texture.SpriteContents;

public final class SpriteAnimation {
	private SpriteAnimation() {
	}

	public static boolean has(final SpriteContents contents) {
		return contents.isAnimated();
	}
}
