package dev.ravineclaw.rpo;

import java.io.InputStream;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jspecify.annotations.Nullable;

final class PackOpening {
	private PackOpening() {
	}

	static @Nullable IoSupplier<InputStream> vanilla(final Identifier id) {
		return Minecraft.getInstance().getVanillaPackResources().fullResources().getResource(PackType.CLIENT_RESOURCES, id);
	}

	static @Nullable PackResources full(final Pack.ResourcesSupplier supplier, final PackLocationInfo location, final Pack.Metadata metadata) {
		return only(supplier.openResources(location, metadata));
	}

	static @Nullable PackResources open(final Pack pack) {
		return only(pack.open());
	}

	private static @Nullable PackResources only(final Stream<PackResources> opened) {
		List<PackResources> parts = opened.toList();
		if (parts.size() == 1) {
			return parts.getFirst();
		}

		parts.forEach(PackResources::close);
		return null;
	}
}
