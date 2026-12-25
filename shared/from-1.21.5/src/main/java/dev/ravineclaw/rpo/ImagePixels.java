package dev.ravineclaw.rpo;

import com.mojang.blaze3d.platform.NativeImage;

public final class ImagePixels {
	private ImagePixels() {
	}

	public static long address(final NativeImage image) {
		return image.getPointer();
	}
}
