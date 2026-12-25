package dev.ravineclaw.rpo.sodium.mixin.v09;

import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion", remap = false)
public interface RenderRegionAccessor {
	@Accessor(value = "sections", remap = false)
	RenderSection[] rpo$sections();
}
