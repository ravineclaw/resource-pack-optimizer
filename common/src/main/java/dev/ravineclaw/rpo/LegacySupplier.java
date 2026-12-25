package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.legacy.LegacyEntry;
import dev.ravineclaw.rpo.legacy.LegacyPlan;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jspecify.annotations.Nullable;

public record LegacySupplier(LegacyPlan plan, LegacyPackFiles files, String path, LegacyEntry entry) implements IoSupplier<InputStream> {
	@Override
	public InputStream get() throws IOException {
		return this.plan.open(this.entry, this.files);
	}

	SpriteCache.@Nullable SourceKey sourceKey() {
		IoSupplier<InputStream> sheet = this.entry instanceof LegacyEntry.Drawn drawn ? this.files.file(drawn.source()) : null;
		SpriteCache.SourceKey key = sheet == null ? null : SpriteCache.sourceKey(sheet);
		return key == null
			? null
			: new SpriteCache.SourceKey(
				"legacy|" + Long.toHexString(this.plan.id()) + "|" + key.origin(), this.path + "<" + key.name(), key.crc(), key.size(), key.compressedSize(), key.time()
			);
	}
}
