package dev.ravineclaw.rpo;

import com.mojang.renderpearl.api.textures.GpuTexture;
import java.lang.reflect.Method;
import net.minecraft.client.renderer.texture.TextureAtlas;

final class IrisTextures {
	private IrisTextures() {
	}

	static Method find(final Class<?> tracker) throws ReflectiveOperationException {
		return tracker.getMethod("trackTexture", GpuTexture.class, Object.class);
	}

	static void track(final Method track, final Object tracker, final TextureAtlas atlas) throws ReflectiveOperationException {
		track.invoke(tracker, atlas.getTexture().texture(), atlas);
	}
}
