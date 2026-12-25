package dev.ravineclaw.rpo.mixin;

import dev.ravineclaw.rpo.BlockAtlas;
import dev.ravineclaw.rpo.SpriteSuccessor;
import java.util.Map;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TextureAtlas.class, priority = 900)
public abstract class BlockAtlasMixin {
	@Shadow
	@Final
	private Identifier location;
	@Shadow
	private Map<Identifier, TextureAtlasSprite> texturesByName;

	@Inject(method = "upload", at = @At("HEAD"))
	private void rpo$linkSprites(final SpriteLoader.Preparations preparations, final CallbackInfo ci) {
		if (!BlockAtlas.is(this.location)) {
			return;
		}

		for (Map.Entry<Identifier, TextureAtlasSprite> entry : this.texturesByName.entrySet()) {
			TextureAtlasSprite next = preparations.regions().get(entry.getKey());
			if (next != null && next != entry.getValue()) {
				((SpriteSuccessor)entry.getValue()).rpo$setSuccessor(next);
			}
		}
	}
}
