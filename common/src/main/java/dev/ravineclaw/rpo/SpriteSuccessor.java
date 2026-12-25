package dev.ravineclaw.rpo;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;

public interface SpriteSuccessor {
	@Nullable TextureAtlasSprite rpo$successor();

	void rpo$setSuccessor(TextureAtlasSprite sprite);

	static TextureAtlasSprite latest(final TextureAtlasSprite sprite) {
		TextureAtlasSprite current = sprite;
		while (current instanceof SpriteSuccessor link) {
			TextureAtlasSprite next = link.rpo$successor();
			if (next == null) {
				return current;
			}

			current = next;
		}

		return current;
	}
}
