package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.mixin.TextureSlotValueAccessor;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public final class MeshFootprint {
	private static final List<String> FLUIDS = List.of("block/water_still", "block/water_flow", "block/water_overlay", "block/lava_still", "block/lava_flow");
	private static final AtomicInteger GENERATION = new AtomicInteger();

	private record Footprint(InputRecording files, Set<Identifier> textures) {
	}

	private static volatile @Nullable Footprint live;
	private static volatile CompletableFuture<Boolean> filesUnchanged = CompletableFuture.completedFuture(Boolean.FALSE);
	private static volatile @Nullable ResourceManager manager;

	private MeshFootprint() {
	}

	public static void beginReload() {
		GENERATION.incrementAndGet();
		filesUnchanged = CompletableFuture.completedFuture(Boolean.FALSE);
		manager = null;
	}

	public static void compare(final ResourceManager current, final Executor executor) {
		manager = current;
		Footprint footprint = live;
		if (footprint != null) {
			filesUnchanged = CompletableFuture.supplyAsync(() -> footprint.files().matches(current), executor).exceptionally(t -> Boolean.FALSE);
		}
	}

	public static boolean unchanged() {
		Footprint footprint = live;
		return footprint != null && filesUnchanged.getNow(Boolean.FALSE) && BlockTextures.unchangedFor(footprint.textures());
	}

	public static void reloadFinished(final @Nullable ParsedModels parsed) {
		ResourceManager current = manager;
		if (live != null && filesUnchanged.getNow(Boolean.FALSE)) {
			return;
		}

		live = null;
		if (parsed == null || current == null || !InputRecording.isTrackable(current)) {
			return;
		}

		int generation = GENERATION.get();
		CompletableFuture.runAsync(() -> {
			Footprint footprint = read(current, parsed);
			synchronized (GENERATION) {
				if (GENERATION.get() == generation) {
					live = footprint;
				}
			}
		}, Util.backgroundExecutor()).exceptionally(t -> {
			ResourcePackOptimizer.LOGGER.debug("Couldn't read what the chunk meshes depend on", t);
			return null;
		});
	}

	public static void clear() {
		synchronized (GENERATION) {
			GENERATION.incrementAndGet();
			live = null;
			manager = null;
			filesUnchanged = CompletableFuture.completedFuture(Boolean.FALSE);
		}
	}

	private static @Nullable Footprint read(final ResourceManager current, final ParsedModels parsed) {
		InputRecording recording = InputRecording.start(current);
		recording.manager().listResourceStacks("blockstates", id -> id.getPath().endsWith(".json"));
		Set<Identifier> models = new HashSet<>();
		Deque<Identifier> open = new ArrayDeque<>();
		Set<BlockStateModel.UnbakedRoot> roots = Collections.newSetFromMap(new IdentityHashMap<>());
		roots.addAll(parsed.blockStates().models().values());
		for (BlockStateModel.UnbakedRoot root : roots) {
			if (!isVanilla(root)) {
				return null;
			}

			root.resolveDependencies(id -> {
				if (models.add(id)) {
					open.add(id);
				}
			});
		}

		Set<Identifier> textures = new HashSet<>();
		for (String fluid : FLUIDS) {
			textures.add(Identifier.withDefaultNamespace(fluid));
		}

		textures.add(MissingTextureAtlasSprite.getLocation());
		while (!open.isEmpty()) {
			Identifier id = open.poll();
			recording.recordLookup(current, id.withPath("models/" + id.getPath() + ".json"));
			UnbakedModel model = parsed.models().get(id);
			if (model == null) {
				continue;
			}

			if (!isVanilla(model)) {
				return null;
			}

			Identifier parent = model.parent();
			if (parent != null && models.add(parent)) {
				open.add(parent);
			}

			for (Object contents : model.textureSlots().values().values()) {
				if (contents instanceof TextureSlotValueAccessor value) {
					textures.add(value.rpo$getMaterial().sprite());
				} else if (!contents.getClass().getName().endsWith("$Reference")) {
					return null;
				}
			}
		}

		return recording.isUntrackable() ? null : new Footprint(recording, Set.copyOf(textures));
	}

	private static boolean isVanilla(final Object value) {
		return value.getClass().getName().startsWith("net.minecraft.");
	}
}
