package dev.ravineclaw.rpo.sodium.mixin.v09;

import java.util.ArrayList;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkJobCollector;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public interface RenderSectionManagerAccessor {
	@Mutable
	@Accessor(value = "builder", remap = false)
	void rpo$setBuilder(ChunkBuilder builder);

	@Accessor(value = "lastBlockingCollector", remap = false)
	void rpo$setLastBlockingCollector(@Nullable ChunkJobCollector collector);

	@Accessor(value = "chunkRenderer", remap = false)
	ChunkRenderer rpo$chunkRenderer();

	@Accessor(value = "level", remap = false)
	ClientLevel rpo$level();

	@Invoker(value = "collectChunkBuildResults", remap = false)
	ArrayList<BuilderTaskOutput> rpo$collectResults();
}
