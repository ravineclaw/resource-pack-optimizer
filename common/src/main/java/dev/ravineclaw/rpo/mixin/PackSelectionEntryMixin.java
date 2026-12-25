package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.ravineclaw.rpo.TranslatedPack;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.gui.screens.packs.PackSelectionModel$EntryBase")
public abstract class PackSelectionEntryMixin {
	@Shadow
	@Final
	private Pack pack;

	@ModifyReturnValue(method = "getCompatibility", at = @At("RETURN"))
	private PackCompatibility rpo$translatedIsCompatible(final PackCompatibility compatibility) {
		return compatibility == PackCompatibility.TOO_OLD && ((TranslatedPack)this.pack).rpo$isTranslated() ? PackCompatibility.COMPATIBLE : compatibility;
	}
}
