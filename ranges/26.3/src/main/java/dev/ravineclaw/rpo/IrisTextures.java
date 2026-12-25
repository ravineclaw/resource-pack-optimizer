package dev.ravineclaw.rpo;

import java.lang.reflect.Method;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;

final class IrisTextures {
	private IrisTextures() {
	}

	static Method find(final Class<?> tracker) throws ReflectiveOperationException {
		return tracker.getMethod("trackTexture", int.class, AbstractTexture.class);
	}

	static void track(final Method track, final Object tracker, final TextureAtlas atlas) throws ReflectiveOperationException {
		Object texture = atlas.getTexture();
		track.invoke(tracker, texture.getClass().getMethod("iris$getGlId").invoke(texture), atlas);
	}
}
