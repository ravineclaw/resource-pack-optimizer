package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.mixin.CompositePackResourcesAccessor;
import java.util.List;
import net.minecraft.server.packs.CompositePackResources;
import net.minecraft.server.packs.PackResources;
import org.jspecify.annotations.Nullable;

final class PackLayers {
	private PackLayers() {
	}

	static @Nullable List<PackResources> of(final PackResources pack) {
		return pack instanceof CompositePackResources layered ? ((CompositePackResourcesAccessor)layered).rpo$getPackResourcesStack() : null;
	}
}
