package dev.ravineclaw.rpo;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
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
		Set<Identifier> models = new HashSet<>();
		Deque<Identifier> open = new ArrayDeque<>();
		for (List<Resource> files : recording.manager().listResourceStacks("blockstates", id -> id.getPath().endsWith(".json")).values()) {
			for (Resource file : files) {
				collectModels(parse(file), models, open);
			}
		}

		Set<Identifier> textures = new HashSet<>();
		for (String fluid : FLUIDS) {
			textures.add(Identifier.withDefaultNamespace(fluid));
		}

		textures.add(MissingTextureAtlasSprite.getLocation());
		while (!open.isEmpty()) {
			Identifier id = open.poll();
			Optional<Resource> file = recording.manager().getResource(id.withPath("models/" + id.getPath() + ".json"));
			if (file.isEmpty() || !(parse(file.get()) instanceof JsonObject model)) {
				continue;
			}

			for (String key : model.keySet()) {
				if (key.equals("loader") || key.indexOf(':') >= 0) {
					return null;
				}
			}

			add(model.get("parent"), models, open);
			if (model.get("textures") instanceof JsonObject slots) {
				for (Map.Entry<String, JsonElement> slot : slots.entrySet()) {
					Identifier texture = identifier(slot.getValue());
					if (texture != null) {
						textures.add(texture);
					}
				}
			}
		}

		return recording.isUntrackable() ? null : new Footprint(recording, Set.copyOf(textures));
	}

	private static @Nullable JsonElement parse(final Resource file) {
		try (Reader reader = file.openAsReader()) {
			return JsonParser.parseReader(reader);
		} catch (IOException | JsonParseException e) {
			return null;
		}
	}

	private static void collectModels(final @Nullable JsonElement element, final Set<Identifier> models, final Deque<Identifier> open) {
		if (element instanceof JsonObject object) {
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				if (entry.getKey().equals("model")) {
					add(entry.getValue(), models, open);
				} else {
					collectModels(entry.getValue(), models, open);
				}
			}
		} else if (element instanceof JsonArray array) {
			for (JsonElement child : array) {
				collectModels(child, models, open);
			}
		}
	}

	private static void add(final @Nullable JsonElement name, final Set<Identifier> models, final Deque<Identifier> open) {
		Identifier id = identifier(name);
		if (id != null && models.add(id)) {
			open.add(id);
		}
	}

	private static @Nullable Identifier identifier(final @Nullable JsonElement name) {
		return name instanceof JsonPrimitive text && text.isString() && !text.getAsString().startsWith("#") ? Identifier.tryParse(text.getAsString()) : null;
	}
}
