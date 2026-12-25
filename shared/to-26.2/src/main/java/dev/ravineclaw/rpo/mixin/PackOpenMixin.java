package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ravineclaw.rpo.LegacyPacks;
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
			target = "Lnet/minecraft/server/packs/repository/Pack$ResourcesSupplier;openFull(Lnet/minecraft/server/packs/PackLocationInfo;Lnet/minecraft/server/packs/repository/Pack$Metadata;)Lnet/minecraft/server/packs/PackResources;"
		)
	)
	private PackResources rpo$translateOldPack(
		final Pack.ResourcesSupplier supplier, final PackLocationInfo location, final Pack.Metadata metadata, final Operation<PackResources> original
	) {
		return LegacyPacks.open(supplier, location, metadata, original.call(supplier, location, metadata));
	}
}
