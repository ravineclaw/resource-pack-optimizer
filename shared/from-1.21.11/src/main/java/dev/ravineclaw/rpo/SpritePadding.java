package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.mixin.TextureAtlasSpriteAccessor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

public final class SpritePadding {
	private SpritePadding() {
	}

	public static int of(final TextureAtlasSprite sprite) {
		return ((TextureAtlasSpriteAccessor)sprite).rpo$getPadding();
	}
}
