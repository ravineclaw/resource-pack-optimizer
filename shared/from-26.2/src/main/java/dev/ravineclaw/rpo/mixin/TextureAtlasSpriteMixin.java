package dev.ravineclaw.rpo.mixin;

import dev.ravineclaw.rpo.SpriteSuccessor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(TextureAtlasSprite.class)
public abstract class TextureAtlasSpriteMixin implements SpriteSuccessor {
	@Unique
	private volatile @Nullable TextureAtlasSprite rpo$successor;

	@Override
	public @Nullable TextureAtlasSprite rpo$successor() {
		return this.rpo$successor;
	}

	@Override
	public void rpo$setSuccessor(final TextureAtlasSprite sprite) {
		this.rpo$successor = sprite;
	}
}
