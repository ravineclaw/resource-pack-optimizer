package dev.ravineclaw.rpo.sodium.mixin;

import dev.ravineclaw.rpo.SpriteSuccessor;
import dev.ravineclaw.rpo.sodium.SodiumSprites;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.texture.SpriteUtilImpl", remap = false)
public abstract class SpriteUtilImplMixin implements SodiumSprites.Forwarding {
	@ModifyVariable(method = "markSpriteActive", at = @At("HEAD"), argsOnly = true, remap = false)
	private TextureAtlasSprite rpo$useCurrentSprite(final TextureAtlasSprite sprite) {
		return sprite != null ? SpriteSuccessor.latest(sprite) : null;
	}
}
