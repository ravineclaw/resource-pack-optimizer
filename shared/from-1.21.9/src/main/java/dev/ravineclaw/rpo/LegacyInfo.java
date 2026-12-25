package dev.ravineclaw.rpo;

import java.util.List;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import org.jspecify.annotations.Nullable;

public record LegacyInfo(int format, int gameFormat, List<String> overlays) {
	public interface Holder {
		@Nullable LegacyInfo rpo$legacy();

		void rpo$setLegacy(@Nullable LegacyInfo legacy);
	}

	public static @Nullable LegacyInfo of(
		final PackMetadataSection pack, final @Nullable OverlayMetadataSection overlays, final PackFormat game, final PackType type
	) {
		PackFormat newest = pack.supportedFormats().maxInclusive();
		if (type != PackType.CLIENT_RESOURCES || newest.compareTo(game) >= 0) {
			return null;
		}

		List<String> layers = overlays == null
			? List.of()
			: overlays.overlays()
				.stream()
				.filter(overlay -> overlay.isApplicable(game) || overlay.isApplicable(newest) || overlay.isApplicable(PackFormat.of(newest.major())))
				.map(OverlayMetadataSection.OverlayEntry::overlay)
				.toList();
		return new LegacyInfo(newest.major(), game.major(), layers);
	}
}
