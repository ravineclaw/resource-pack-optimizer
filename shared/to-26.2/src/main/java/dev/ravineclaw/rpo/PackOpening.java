package dev.ravineclaw.rpo;

import java.io.InputStream;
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
		return Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES, id);
	}

	static @Nullable PackResources full(final Pack.ResourcesSupplier supplier, final PackLocationInfo location, final Pack.Metadata metadata) {
		return supplier.openFull(location, metadata);
	}

	static @Nullable PackResources open(final Pack pack) {
		return pack.open();
	}
}
