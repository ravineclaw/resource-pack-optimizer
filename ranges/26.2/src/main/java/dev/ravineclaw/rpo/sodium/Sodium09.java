package dev.ravineclaw.rpo.sodium;

import dev.ravineclaw.rpo.sodium.mixin.v09.RenderRegionAccessor;
import dev.ravineclaw.rpo.sodium.mixin.v09.RenderSectionAccessor;
import dev.ravineclaw.rpo.sodium.mixin.v09.RenderSectionManagerAccessor;
import dev.ravineclaw.rpo.sodium.mixin.v09.ShaderChunkRendererAccessor;
import dev.ravineclaw.rpo.sodium.mixin.v09.SodiumWorldRendererAccessor;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;
import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkUpdateTypes;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionFlags;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataUnsafe;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.util.iterator.ByteIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

final class Sodium09 implements SodiumChunks {
	private static final String RENDER = "net.caffeinemc.mods.sodium.client.render.";
	private static final String[] CLASSES = {
		RENDER + "SodiumWorldRenderer",
		RENDER + "chunk.RenderSectionManager",
		RENDER + "chunk.RenderSection",
		RENDER + "chunk.region.RenderRegion",
		RENDER + "chunk.region.RenderRegionManager",
		RENDER + "chunk.data.SectionRenderDataStorage",
		RENDER + "chunk.compile.executor.ChunkBuilder",
		RENDER + "chunk.compile.ChunkBuildOutput",
		RENDER + "chunk.terrain.TerrainRenderPass",
		RENDER + "chunk.ShaderChunkRenderer",
		RENDER + "chunk.DefaultChunkRenderer",
		RENDER + "chunk.UniformBufferManager"
	};

	@Override
	public String[] classes() {
		return CLASSES;
	}

	@Override
	public @Nullable Object renderer() {
		return SodiumWorldRenderer.instanceNullable();
	}

	@Override
	public @Nullable Object manager(final Object renderer) {
		return ((SodiumWorldRendererAccessor)renderer).rpo$manager();
	}

	@Override
	public boolean hooked(final Object renderer) {
		return renderer instanceof SodiumWorldRendererAccessor state
			&& state.rpo$manager() instanceof RenderSectionManagerAccessor manager
			&& manager.rpo$chunkRenderer() instanceof ShaderChunkRendererAccessor
			&& RenderRegionAccessor.class.isAssignableFrom(RenderRegion.class)
			&& RenderSectionAccessor.class.isAssignableFrom(RenderSection.class);
	}

	@Override
	public boolean sameRenderDistance(final Object renderer) {
		return ((SodiumWorldRendererAccessor)renderer).rpo$renderDistance() == Minecraft.getInstance().options.getEffectiveRenderDistance();
	}

	@Override
	public void restartWorkers(final Object manager) {
		RenderSectionManager sections = (RenderSectionManager)manager;
		RenderSectionManagerAccessor state = (RenderSectionManagerAccessor)manager;
		ChunkBuilder old = sections.getBuilder();
		ChunkBuilder next = new ChunkBuilder(state.rpo$level(), ((ShaderChunkRendererAccessor)state.rpo$chunkRenderer()).rpo$vertexType());
		state.rpo$setBuilder(next);
		state.rpo$setLastBlockingCollector(null);
		old.shutdown();
		for (BuilderTaskOutput output : state.rpo$collectResults()) {
			output.destroy();
		}
	}

	@Override
	public void rebuildAll(final Object manager, final Consumer<Object> outdated) {
		RenderSectionManager sections = (RenderSectionManager)manager;
		ClientLevel level = ((RenderSectionManagerAccessor)manager).rpo$level();
		long now = System.nanoTime();
		for (RenderRegion region : sections.regions.getLoadedRegions()) {
			for (RenderSection section : ((RenderRegionAccessor)region).rpo$sections()) {
				if (section == null || section.isDisposed()) {
					continue;
				}

				((RenderSectionAccessor)section).rpo$runningJobs().clear();
				int pending = section.getPendingUpdate();
				if (!section.isBuilt()) {
					if (pending == 0) {
						section.setPendingUpdate(ChunkUpdateTypes.INITIAL_BUILD, now);
					}
				} else if (hasGeometry(section)) {
					outdated.accept(section);
					section.setPendingUpdate(ChunkUpdateTypes.join(pending, ChunkUpdateTypes.REBUILD), now);
				} else if (!isAir(level, section)) {
					section.setPendingUpdate(ChunkUpdateTypes.join(pending, ChunkUpdateTypes.REBUILD), now);
				}
			}
		}

		sections.markGraphDirty();
	}

	private static boolean hasGeometry(final RenderSection section) {
		return (section.getRegion().getSectionFlags(section.getSectionIndex()) & RenderSectionFlags.MASK_HAS_BLOCK_GEOMETRY) != 0;
	}

	private static boolean isAir(final ClientLevel level, final RenderSection section) {
		LevelChunkSection[] chunk = level.getChunk(section.getChunkX(), section.getChunkZ()).getSections();
		int index = level.getSectionIndexFromSectionY(section.getChunkY());
		return index < 0 || index >= chunk.length || chunk[index].hasOnlyAir();
	}

	@Override
	public void continueFrame(final Object renderer) {
		SodiumWorldRendererAccessor state = (SodiumWorldRendererAccessor)renderer;
		state.rpo$uniforms().prepareFrame();
		state.rpo$manager().getChunkRenderer().rotate();
	}

	@Override
	public void keepWorking(final Object manager) {
		((RenderSectionManager)manager).markGraphDirty();
	}

	@Override
	public boolean isIdle(final Object manager) {
		ChunkBuilder builder = ((RenderSectionManager)manager).getBuilder();
		return builder.isBuildQueueEmpty() && builder.getBusyThreadCount() == 0;
	}

	@Override
	public boolean isBuild(final Object output) {
		return output instanceof ChunkBuildOutput;
	}

	@Override
	public boolean hasMesh(final Object output) {
		return !((ChunkBuildOutput)output).meshes.isEmpty();
	}

	@Override
	public Object section(final Object output) {
		return ((BuilderTaskOutput)output).section;
	}

	@Override
	public int submitted(final Object output) {
		return ((BuilderTaskOutput)output).submitTime;
	}

	@Override
	public long bytes(final Object output) {
		return ((BuilderTaskOutput)output).getResultSize();
	}

	@Override
	public void destroy(final Object output) {
		((BuilderTaskOutput)output).destroy();
	}

	@Override
	public boolean isRemoved(final Object section) {
		return ((RenderSection)section).isDisposed();
	}

	@Override
	public boolean isBuilt(final Object section) {
		return ((RenderSection)section).isBuilt();
	}

	@Override
	public boolean isDrawn(final Object section) {
		RenderSection render = (RenderSection)section;
		return isDrawn(render.getRegion(), render.getSectionIndex());
	}

	private static boolean isDrawn(final RenderRegion region, final int index) {
		for (TerrainRenderPass pass : DefaultTerrainRenderPasses.ALL) {
			var storage = region.getStorage(pass);
			if (storage != null && SectionRenderDataUnsafe.getSliceMask(storage.getDataPointer(index)) != 0) {
				return true;
			}
		}

		return false;
	}

	@Override
	public void rebuildAgain(final Object section) {
		RenderSection render = (RenderSection)section;
		render.setPendingUpdate(ChunkUpdateTypes.join(render.getPendingUpdate(), ChunkUpdateTypes.REBUILD), System.nanoTime());
	}

	@Override
	public void forEachVisible(final Object manager, final Consumer<Object> action) {
		Iterator<ChunkRenderList> lists = ((RenderSectionManager)manager).getRenderLists().iterator(false);
		while (lists.hasNext()) {
			ChunkRenderList list = lists.next();
			ByteIterator indices = list.sectionsWithGeometryIterator(false);
			if (indices == null) {
				continue;
			}

			RenderSection[] sections = ((RenderRegionAccessor)list.getRegion()).rpo$sections();
			while (indices.hasNext()) {
				RenderSection section = sections[indices.nextByteAsInt()];
				if (section != null) {
					action.accept(section);
				}
			}
		}
	}

	@Override
	public void empty(final Collection<Object> sections) {
		Set<RenderRegion> regions = Collections.newSetFromMap(new IdentityHashMap<>());
		for (Object value : sections) {
			RenderSection section = (RenderSection)value;
			RenderRegion region = section.getRegion();
			regions.add(region);
			for (TerrainRenderPass pass : DefaultTerrainRenderPasses.ALL) {
				var storage = region.getStorage(pass);
				if (storage != null) {
					storage.removeVertexData(section.getSectionIndex());
				}
			}
		}

		for (RenderRegion region : regions) {
			region.onGeometryBufferChange();
		}
	}

	@Override
	public long position(final Object section) {
		RenderSection render = (RenderSection)section;
		return SectionPos.asLong(render.getChunkX(), render.getChunkY(), render.getChunkZ());
	}

	@Override
	public boolean isDrawn(final Object manager, final long position) {
		int x = SectionPos.x(position);
		int y = SectionPos.y(position);
		int z = SectionPos.z(position);
		RenderRegion region = ((RenderSectionManager)manager).regions.getForChunk(x, y, z);
		return region != null
			&& isDrawn(
				region,
				LocalSectionIndex.pack(x & RenderRegion.REGION_WIDTH_M, y & RenderRegion.REGION_HEIGHT_M, z & RenderRegion.REGION_LENGTH_M)
			);
	}
}
