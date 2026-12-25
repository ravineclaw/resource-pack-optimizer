package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ravineclaw.rpo.LegacyPacks;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Pack.class)
public abstract class PackOpenMixin {
	@WrapOperation(
		method = "open",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/repository/Pack$ResourcesSupplier;openResources(Lnet/minecraft/server/packs/PackLocationInfo;Lnet/minecraft/server/packs/repository/Pack$Metadata;)Ljava/util/stream/Stream;"
		)
	)
	private Stream<PackResources> rpo$translateOldPack(
		final Pack.ResourcesSupplier supplier, final PackLocationInfo location, final Pack.Metadata metadata, final Operation<Stream<PackResources>> original
	) {
		Stream<PackResources> opened = original.call(supplier, location, metadata);
		if (LegacyPacks.info(location, metadata) == null) {
			return opened;
		}

		List<PackResources> parts = opened.toList();
		return parts.size() == 1 ? Stream.of(LegacyPacks.open(supplier, location, metadata, parts.getFirst())) : parts.stream();
	}
}
