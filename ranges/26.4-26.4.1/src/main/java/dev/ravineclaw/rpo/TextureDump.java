package dev.ravineclaw.rpo;

import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;

final class TextureDump {
	private TextureDump() {
	}

	static void write(final Minecraft minecraft, final Path directory) {
		try {
			Files.createDirectories(directory);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		minecraft.getAtlasManager().forEach((id, atlas) -> {
			GpuTexture texture = atlas.getTexture().texture();
			TextureUtil.writeAsPNG(directory, atlas.location().toDebugFileName(), texture, texture.getMipLevels() - 1, argb -> argb);
			atlas.dumpSpriteNames(atlas.location(), directory);
		});
	}
}
