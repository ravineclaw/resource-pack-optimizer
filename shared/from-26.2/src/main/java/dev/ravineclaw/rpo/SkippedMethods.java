package dev.ravineclaw.rpo;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class SkippedMethods {
	private static final Map<String, List<String>> METHODS = Map.of(
		"net.minecraft.client.renderer.extract.LevelExtractor",
		List.of("allChanged"),
		"net.minecraft.client.sounds.SoundManager",
		List.of("<init>", "prepare", "apply"),
		"net.minecraft.client.sounds.SoundEngine",
		List.of("<init>", "reload", "loadLibrary", "destroy"),
		"net.minecraft.client.renderer.texture.TextureManager",
		List.of("<init>", "reload", "loadContents")
	);

	private SkippedMethods() {
	}

	public static @Nullable List<String> of(final String className) {
		return METHODS.get(className);
	}
}
