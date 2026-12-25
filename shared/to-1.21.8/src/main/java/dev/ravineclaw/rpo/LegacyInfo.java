package dev.ravineclaw.rpo;

import java.util.List;
import java.util.Set;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import org.jspecify.annotations.Nullable;

public record LegacyInfo(int format, int gameFormat, List<String> overlays) {
	private static final Set<Integer> RESOURCE_FORMATS = Set.of(34, 42, 46, 55, 63, 64);

	public interface Holder {
		@Nullable LegacyInfo rpo$legacy();

		void rpo$setLegacy(@Nullable LegacyInfo legacy);
	}

	public static @Nullable LegacyInfo of(final PackMetadataSection pack, final @Nullable OverlayMetadataSection overlays, final int game) {
		int declared = pack.packFormat();
		int newest = pack.supportedFormats().filter(range -> range.isValueInRange(declared)).map(range -> range.maxInclusive()).orElse(declared);
		if (!RESOURCE_FORMATS.contains(game) || newest >= game) {
			return null;
		}

		List<String> layers = overlays == null
			? List.of()
			: overlays.overlays()
				.stream()
				.filter(overlay -> overlay.isApplicable(game) || overlay.isApplicable(newest))
				.map(OverlayMetadataSection.OverlayEntry::overlay)
				.toList();
		return new LegacyInfo(newest, game, layers);
	}
}
