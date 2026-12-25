package dev.ravineclaw.rpo.mixin;

import dev.ravineclaw.rpo.LegacyInfo;
import net.minecraft.server.packs.repository.Pack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Pack.Metadata.class)
public abstract class PackMetadataMixin implements LegacyInfo.Holder {
	@Unique
	private volatile @Nullable LegacyInfo rpo$legacy;

	@Override
	public @Nullable LegacyInfo rpo$legacy() {
		return this.rpo$legacy;
	}

	@Override
	public void rpo$setLegacy(final @Nullable LegacyInfo legacy) {
		this.rpo$legacy = legacy;
	}
}
