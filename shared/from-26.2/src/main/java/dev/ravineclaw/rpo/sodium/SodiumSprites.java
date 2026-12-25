package dev.ravineclaw.rpo.sodium;

import dev.ravineclaw.rpo.ResourcePackOptimizer;
import net.fabricmc.loader.api.FabricLoader;

public final class SodiumSprites {
	private static final String SPRITE_UTIL = "net.caffeinemc.mods.sodium.client.render.texture.SpriteUtilImpl";
	private static final class State {
		private static final boolean READY = check();
	}

	private SodiumSprites() {
	}

	public interface Forwarding {
	}

	public static boolean ready() {
		return State.READY;
	}

	private static boolean check() {
		if (!FabricLoader.getInstance().isModLoaded("sodium")) {
			return true;
		}

		try {
			if (Forwarding.class.isAssignableFrom(Class.forName(SPRITE_UTIL, false, SodiumSprites.class.getClassLoader()))) {
				return true;
			}
		} catch (ReflectiveOperationException | LinkageError e) {
			ResourcePackOptimizer.LOGGER.debug("Couldn't find Sodium's sprite tracking", e);
		}

		ResourcePackOptimizer.LOGGER.info("This Sodium version isn't supported yet, chunks are rebuilt when block textures change");
		return false;
	}
}
