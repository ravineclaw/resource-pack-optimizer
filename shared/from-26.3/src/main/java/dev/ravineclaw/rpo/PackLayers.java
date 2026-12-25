package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.mixin.OverlayedPackResourcesAccessor;
import java.util.List;
import net.minecraft.server.packs.OverlayedPackResources;
import net.minecraft.server.packs.PackResources;
import org.jspecify.annotations.Nullable;

final class PackLayers {
	private PackLayers() {
	}

	static @Nullable List<PackResources> of(final PackResources pack) {
		return pack instanceof OverlayedPackResources layered ? ((OverlayedPackResourcesAccessor)layered).rpo$getPackResourcesStack() : null;
	}
}
