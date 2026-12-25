package dev.ravineclaw.rpo;

import java.nio.file.Path;
import net.minecraft.client.Minecraft;

final class TextureDump {
	private TextureDump() {
	}

	static void write(final Minecraft minecraft, final Path directory) {
		minecraft.getTextureManager().dumpAllSheets(directory);
	}
}
