package dev.ravineclaw.rpo.sodium.mixin.v09;

import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkJob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSection", remap = false)
public interface RenderSectionAccessor {
	@Accessor(value = "runningJobs", remap = false)
	List<ChunkJob> rpo$runningJobs();
}
