package dev.ravineclaw.rpo;

import com.mojang.blaze3d.platform.NativeImage;
import dev.ravineclaw.rpo.mixin.NativeImageAccessor;

public final class ImagePixels {
	private ImagePixels() {
	}

	public static long address(final NativeImage image) {
		return ((NativeImageAccessor)(Object)image).rpo$getPixels();
	}
}
