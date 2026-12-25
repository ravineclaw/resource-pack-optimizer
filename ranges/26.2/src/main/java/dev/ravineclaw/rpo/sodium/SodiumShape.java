package dev.ravineclaw.rpo.sodium;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

public final class SodiumShape {
	private static final String RENDER = "net/caffeinemc/mods/sodium/client/render/";
	private static final String CHUNK = RENDER + "chunk/";
	private static final String VERSIONS = ">=0.9.4 <0.9.5-";
	private static final Map<String, List<String>> MEMBERS = Map.ofEntries(
		Map.entry(
			RENDER + "SodiumWorldRenderer",
			List.of("reload()V", "uniformBufferManager L" + CHUNK + "UniformBufferManager;", "renderDistance I", "renderSectionManager L" + CHUNK + "RenderSectionManager;", "instanceNullable()L" + RENDER + "SodiumWorldRenderer;")
		),
		Map.entry(
			CHUNK + "RenderSectionManager",
			List.of(
				"collectChunkBuildResults()Ljava/util/ArrayList;",
				"destroy()V",
				"markGraphDirty()V",
				"getChunkRenderer()L" + CHUNK + "ChunkRenderer;",
				"getRenderLists()L" + CHUNK + "lists/SortedRenderLists;",
				"builder L" + CHUNK + "compile/executor/ChunkBuilder;",
				"lastBlockingCollector L" + CHUNK + "compile/executor/ChunkJobCollector;",
				"chunkRenderer L" + CHUNK + "ChunkRenderer;",
				"level Lnet/minecraft/client/multiplayer/ClientLevel;",
				"regions L" + CHUNK + "region/RenderRegionManager;"
			)
		),
		Map.entry(CHUNK + "ShaderChunkRenderer", List.of("vertexType L" + CHUNK + "vertex/format/ChunkVertexType;")),
		Map.entry(
			CHUNK + "compile/executor/ChunkBuilder",
			List.of(
				"<init>(Lnet/minecraft/client/multiplayer/ClientLevel;L" + CHUNK + "vertex/format/ChunkVertexType;)V",
				"shutdown()V",
				"isBuildQueueEmpty()Z",
				"getBusyThreadCount()I"
			)
		),
		Map.entry(CHUNK + "compile/BuilderTaskOutput", List.of("section L" + CHUNK + "RenderSection;", "submitTime I", "destroy()V", "getResultSize()J")),
		Map.entry(CHUNK + "compile/ChunkBuildOutput", List.of("meshes Ljava/util/Map;")),
		Map.entry(
			CHUNK + "RenderSection",
			List.of(
				"runningJobs Ljava/util/List;",
				"getPendingUpdate()I",
				"setPendingUpdate(IJ)V",
				"isDisposed()Z",
				"isBuilt()Z",
				"getSectionIndex()I",
				"getRegion()L" + CHUNK + "region/RenderRegion;",
				"getChunkX()I",
				"getChunkY()I",
				"getChunkZ()I"
			)
		),
		Map.entry(
			CHUNK + "region/RenderRegion",
			List.of(
				"sections [L" + CHUNK + "RenderSection;",
				"getSectionFlags(I)I",
				"getStorage(L" + CHUNK + "terrain/TerrainRenderPass;)L" + CHUNK + "data/SectionRenderDataStorage;",
				"onGeometryBufferChange()V"
			)
		),
		Map.entry(
			CHUNK + "region/RenderRegionManager",
			List.of("getLoadedRegions()Ljava/util/Collection;", "getForChunk(III)L" + CHUNK + "region/RenderRegion;")
		),
		Map.entry(CHUNK + "data/SectionRenderDataStorage", List.of("removeVertexData(I)V", "getDataPointer(I)J")),
		Map.entry(CHUNK + "data/SectionRenderDataUnsafe", List.of("getSliceMask(J)I")),
		Map.entry(CHUNK + "ChunkUpdateTypes", List.of("REBUILD I", "INITIAL_BUILD I", "join(II)I")),
		Map.entry(CHUNK + "RenderSectionFlags", List.of("MASK_HAS_BLOCK_GEOMETRY I", "MASK_IS_BUILT I")),
		Map.entry(CHUNK + "lists/ChunkRenderList", List.of("getRegion()L" + CHUNK + "region/RenderRegion;", "sectionsWithGeometryIterator(Z)L" + RENDER.replace("render/", "util/iterator/") + "ByteIterator;")),
		Map.entry(CHUNK + "LocalSectionIndex", List.of("pack(III)I")),
		Map.entry(CHUNK + "terrain/TerrainRenderPass", List.of("getAtlas()Lcom/mojang/blaze3d/textures/GpuTextureView;")),
		Map.entry(CHUNK + "terrain/DefaultTerrainRenderPasses", List.of("ALL [L" + CHUNK + "terrain/TerrainRenderPass;")),
		Map.entry(CHUNK + "ChunkRenderer", List.of("rotate()V")),
		Map.entry(
			CHUNK + "UniformBufferManager",
			List.of(
				"prepareFrame()V",
				"update(L" + CHUNK + "ChunkRenderMatrices;L" + RENDER.replace("render/", "util/") + "FogParameters;L" + RENDER + "viewport/CameraTransform;)V"
			)
		)
	);

	private static final class State {
		private static final @Nullable String PROBLEM = check();
	}

	private SodiumShape() {
	}

	public static @Nullable String problem() {
		return State.PROBLEM;
	}

	private static @Nullable String check() {
		ModContainer sodium = FabricLoader.getInstance().getModContainer("sodium").orElse(null);
		if (sodium == null) {
			return "Sodium isn't installed";
		}

		String version = sodium.getMetadata().getVersion().getFriendlyString();
		try {
			if (!VersionPredicate.parse(VERSIONS).test(sodium.getMetadata().getVersion())) {
				return "Sodium " + version + " isn't supported yet";
			}

			for (Map.Entry<String, List<String>> entry : MEMBERS.entrySet()) {
				Path file = sodium.findPath(entry.getKey() + ".class").orElse(null);
				if (file == null) {
					return "Sodium " + version + " has no " + entry.getKey();
				}

				Set<String> members = members(file);
				for (String member : entry.getValue()) {
					if (!members.contains(member)) {
						return "Sodium " + version + " has no " + member + " in " + entry.getKey();
					}
				}
			}

			return null;
		} catch (VersionParsingException | IOException | RuntimeException e) {
			return "Sodium " + version + " couldn't be checked (" + e + ")";
		}
	}

	private static Set<String> members(final Path file) throws IOException {
		try (InputStream stream = Files.newInputStream(file)) {
			ClassNode node = new ClassNode();
			new ClassReader(stream).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			Set<String> members = new HashSet<>();
			for (MethodNode method : node.methods) {
				members.add(method.name + method.desc);
			}

			for (FieldNode field : node.fields) {
				members.add(field.name + " " + field.desc);
			}

			return members;
		}
	}
}
