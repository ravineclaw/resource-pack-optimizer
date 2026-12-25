package dev.ravineclaw.rpo.sodium.mixin.v09;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.ravineclaw.rpo.sodium.SodiumHandoff;
import java.util.ArrayList;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public abstract class RenderSectionManagerMixin {
	@ModifyReturnValue(method = "collectChunkBuildResults", at = @At("RETURN"), remap = false)
	private ArrayList<BuilderTaskOutput> rpo$holdUntilSwitch(final ArrayList<BuilderTaskOutput> results) {
		return SodiumHandoff.collected(this, results);
	}

	@Inject(method = "destroy", at = @At("HEAD"), remap = false)
	private void rpo$dropHeld(final CallbackInfo ci) {
		SodiumHandoff.destroyed(this);
	}
}
