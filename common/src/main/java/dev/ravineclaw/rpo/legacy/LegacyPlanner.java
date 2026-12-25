package dev.ravineclaw.rpo.legacy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

final class LegacyPlanner {
	private static final String NS = LegacyRules.MINECRAFT;
	private static final int MAX_TEXT = 8 << 20;
	private static final int MAX_DEPTH = 64;
	private static final Set<String> KNOWN = Set.of(
		"textures", "models", "blockstates", "items", "equipment", "lang", "font", "particles", "atlases", "sounds", "sounds.json", "shaders", "post_effect", "texts", "waypoint_style"
	);
	private static final Set<String> EXTENSIONS = Set.of("png", "json", "ogg", "lang", "mcmeta", "txt", "bin", "fsh", "vsh", "glsl");

	private final PackFiles pack;
	private final PackFiles vanilla;
	private final int packFormat;
	private final int gameFormat;
	private final List<LegacyRules.Step> steps;
	private final LegacyRefs refs;
	private final Set<String> names;
	private final TreeMap<String, LegacyEntry> nodes = new TreeMap<>();
	private final Map<String, Optional<LegacyPng.Size>> sizes = new HashMap<>();
	private final Set<String> used = new HashSet<>();
	private final Set<String> dropped = new HashSet<>();
	private final Set<String> lost = new TreeSet<>();
	private final Map<String, JsonObject> models = new HashMap<>();
	private final Map<String, String> modelSources = new HashMap<>();
	private final Map<String, JsonObject> droppedModels = new HashMap<>();
	private final Set<String> usedModels = new HashSet<>();
	private final Set<String> usedSprites = new HashSet<>();
	private final Set<String> usedSounds = new HashSet<>();
	private final Set<String> itemModels = new HashSet<>();
	private final Set<String> stateModels = new HashSet<>();

	LegacyPlanner(final PackFiles pack, final PackFiles vanilla, final int packFormat, final int gameFormat) {
		this.pack = pack;
		this.vanilla = vanilla;
		this.packFormat = packFormat;
		this.gameFormat = gameFormat;
		this.steps = LegacyRules.get().between(packFormat, gameFormat);
		this.refs = new LegacyRefs(this.steps);
		this.names = new HashSet<>(pack.names());
	}

	LegacyPlan build() {
		for (String name : this.names) {
			this.nodes.put(name, new LegacyEntry.Moved(name));
		}

		for (LegacyRules.Step step : this.steps) {
			for (LegacyRules.Action action : step.actions) {
				this.apply(action);
			}

			for (String pattern : step.stale) {
				if (this.nodes.containsKey(NS + pattern)) {
					this.lost.add(NS + pattern);
				}
			}
		}

		this.metadata();
		this.languages();
		this.texts();
		this.dropBrokenModels();
		this.states();
		this.itemDefinitions();
		this.atlases();
		this.check();
		TreeMap<String, LegacyEntry> entries = new TreeMap<>();
		this.nodes.forEach((path, entry) -> {
			if (!(entry instanceof LegacyEntry.Moved moved) || !moved.source().equals(path)) {
				entries.put(path, entry);
			}
		});
		Set<String> hidden = new HashSet<>();
		for (String name : this.names) {
			if (!this.nodes.containsKey(name) && (this.dropped.contains(name) || LegacyJson.Kind.of(name) != null || this.vanilla.has(name))) {
				hidden.add(name);
			}
		}

		return new LegacyPlan(entries, hidden, new ArrayList<>(this.lost), this.refs, LegacyPlan.id(this.packFormat, this.gameFormat));
	}

	private void apply(final LegacyRules.Action action) {
		switch (action) {
			case LegacyRules.Rename rename -> this.rename(rename);
			case LegacyRules.Lowercase ignored -> this.lowercase();
			case LegacyRules.Picture picture -> this.draw(picture);
			case LegacyRules.Copy copy -> this.copy(copy);
			case LegacyRules.Drop drop -> this.drop(drop);
			case LegacyRules.Attach attach -> this.attach(attach);
			case LegacyRules.Mask mask -> this.mask(mask);
		}
	}

	private void lowercase() {
		for (String name : List.copyOf(this.nodes.keySet())) {
			String lower = name.toLowerCase(Locale.ROOT);
			if (!lower.equals(name)) {
				LegacyEntry entry = this.nodes.remove(name);
				this.nodes.putIfAbsent(lower, entry);
			}
		}
	}

	private void rename(final LegacyRules.Rename rename) {
		TreeMap<String, String> moves = new TreeMap<>();
		rename.files().forEach((from, to) -> {
			if (!from.equals(to) && this.nodes.containsKey(NS + from)) {
				moves.put(NS + from, NS + to);
			}
		});
		for (String[] folder : rename.folders()) {
			boolean everywhere = folder[0].startsWith("models/");
			for (String name : this.nodes.keySet()) {
				int slash = name.indexOf('/');
				if (name.startsWith(folder[0], slash + 1) && (everywhere || name.startsWith(NS))) {
					String base = name.endsWith(".mcmeta") ? name.substring(0, name.length() - 7) : name;
					if (!moves.containsKey(name) && !moves.containsKey(base)) {
						moves.put(name, name.substring(0, slash + 1) + folder[1] + name.substring(slash + 1 + folder[0].length()));
					}
				}
			}
		}

		Map<String, LegacyEntry> taken = new HashMap<>();
		for (String from : moves.keySet()) {
			taken.put(from, this.nodes.remove(from));
			LegacyEntry meta = moves.containsKey(from + ".mcmeta") ? null : this.nodes.remove(from + ".mcmeta");
			if (meta != null) {
				taken.put(from + ".mcmeta", meta);
			}
		}

		moves.forEach((from, to) -> {
			LegacyEntry entry = taken.get(from);
			LegacyEntry meta = moves.containsKey(from + ".mcmeta") ? null : taken.get(from + ".mcmeta");
			String target = this.nodes.putIfAbsent(to, entry) == null ? to : this.nodes.putIfAbsent(from, entry) == null ? from : null;
			if (target == null) {
				this.used.addAll(entry.sources());
			} else if (meta != null) {
				this.nodes.putIfAbsent(target + ".mcmeta", meta);
			}

			if (!to.equals(target)) {
				this.used.addAll(entry.sources());
				if (meta != null) {
					this.used.addAll(meta.sources());
				}
			}
		});
	}

	private LegacyPng.Size size(final LegacyEntry entry) {
		if (!(entry instanceof LegacyEntry.Moved) && !(entry instanceof LegacyEntry.Drawn)) {
			return null;
		}

		LegacyPng.Size size = this.sizes.computeIfAbsent(entry.sources().getFirst(), name -> {
			try (InputStream in = this.pack.open(name)) {
				return Optional.of(LegacyPng.size(in));
			} catch (IOException | RuntimeException e) {
				return Optional.empty();
			}
		}).orElse(null);
		if (entry instanceof LegacyEntry.Drawn drawn) {
			for (LegacyShape shape : drawn.shapes()) {
				size = size == null ? null : shape.size(size);
			}
		}

		return size;
	}

	private void draw(final LegacyRules.Picture picture) {
		String from = NS + picture.from();
		String to = NS + picture.to();
		LegacyEntry entry = this.nodes.get(from);
		if (entry == null
			|| this.packFormat < picture.minFormat()
			|| this.packFormat > picture.maxFormat()
			|| picture.unless() != null && this.names.contains(NS + picture.unless())) {
			return;
		}

		if (!from.equals(to) && this.nodes.containsKey(to)) {
			this.used.addAll(entry.sources());
			return;
		}

		LegacyPng.Size size = this.size(entry);
		if (size == null || picture.shape().size(size) == null) {
			return;
		}

		List<LegacyShape> shapes = new ArrayList<>();
		if (entry instanceof LegacyEntry.Drawn drawn) {
			shapes.addAll(drawn.shapes());
		}

		shapes.add(picture.shape());
		String source = entry.sources().getFirst();
		this.used.add(source);
		this.nodes.put(to, new LegacyEntry.Drawn(source, List.copyOf(shapes)));
		if (picture.meta() != null) {
			this.nodes.putIfAbsent(to + ".mcmeta", new LegacyEntry.Made(picture.meta().getBytes(StandardCharsets.UTF_8), List.of(source), source));
		}
	}

	private void copy(final LegacyRules.Copy copy) {
		LegacyEntry entry = this.nodes.get(NS + copy.from());
		if (entry == null) {
			return;
		}

		this.used.addAll(entry.sources());
		LegacyEntry meta = this.nodes.get(NS + copy.from() + ".mcmeta");
		if (meta != null) {
			this.used.addAll(meta.sources());
		}

		if (this.nodes.putIfAbsent(NS + copy.to(), entry) == null && meta != null) {
			this.nodes.putIfAbsent(NS + copy.to() + ".mcmeta", meta);
		}
	}

	private void drop(final LegacyRules.Drop drop) {
		String path = NS + drop.path();
		if (!(this.nodes.get(path) instanceof LegacyEntry.Moved moved) || drop.when() != null && !this.names.contains(NS + drop.when())) {
			return;
		}

		if (drop.width() > 0) {
			LegacyPng.Size size = this.size(moved);
			boolean current = size != null && (drop.exact() ? size.width() == drop.width() && size.height() == drop.height() : size.hasShape(drop.width(), drop.height()));
			if (size == null || current) {
				return;
			}
		}

		this.remove(path);
	}

	private void mask(final LegacyRules.Mask mask) {
		for (Map.Entry<String, LegacyEntry> node : this.nodes.subMap(NS + mask.folder(), NS + mask.folder() + Character.MAX_VALUE).entrySet()) {
			if (node.getKey().endsWith(".png") && node.getValue() instanceof LegacyEntry.Moved moved && this.size(moved) != null) {
				node.setValue(new LegacyEntry.Drawn(moved.source(), List.of(new LegacyShape.Mask())));
			}
		}
	}

	private void remove(final String path) {
		LegacyEntry entry = this.nodes.remove(path);
		LegacyEntry meta = this.nodes.remove(path + ".mcmeta");
		this.dropped.add(path);
		this.dropped.add(path + ".mcmeta");
		this.lost.addAll(entry.sources());
		if (meta != null) {
			this.used.addAll(meta.sources());
		}
	}

	private void attach(final LegacyRules.Attach attach) {
		String path = NS + attach.path();
		LegacyEntry entry = this.nodes.get(path);
		if (entry == null || this.nodes.containsKey(path + ".mcmeta")) {
			return;
		}

		LegacyPng.Size size = this.size(entry);
		if (size != null && size.hasShape(attach.width(), attach.height())) {
			String picture = entry instanceof LegacyEntry.Drawn drawn ? drawn.source() : null;
			this.nodes.put(path + ".mcmeta", new LegacyEntry.Made(attach.meta().getBytes(StandardCharsets.UTF_8), entry.sources(), picture));
		}
	}

	private void metadata() {
		if (!this.refs.has(LegacyRules.Flag.METADATA)) {
			return;
		}

		for (Map.Entry<String, LegacyEntry> node : this.nodes.entrySet()) {
			String path = node.getKey();
			int slash = path.indexOf('/') + 1;
			if (path.endsWith(".png.mcmeta")
				&& path.startsWith("textures/", slash)
				&& !path.startsWith("textures/block/", slash)
				&& !path.startsWith("textures/item/", slash)
				&& node.getValue() instanceof LegacyEntry.Moved moved) {
				JsonObject root;
				try {
					root = LegacyJson.parse(this.pack.read(moved.source(), MAX_TEXT));
				} catch (IOException | RuntimeException e) {
					root = null;
				}

				if (root == null || root.has("texture") && !readable(root.get("texture"))) {
					JsonObject fixed = root == null ? new JsonObject() : root;
					fixed.remove("texture");
					this.used.add(moved.source());
					node.setValue(new LegacyEntry.Made(LegacyJson.bytes(fixed), List.of(moved.source()), null));
				}
			}
		}
	}

	private static boolean readable(final JsonElement texture) {
		if (!(texture instanceof JsonObject object)) {
			return false;
		}

		for (String key : List.of("blur", "clamp")) {
			if (object.has(key) && !(object.get(key) instanceof JsonPrimitive value && value.isBoolean())) {
				return false;
			}
		}

		return true;
	}

	private void languages() {
		if (!this.refs.has(LegacyRules.Flag.LANG)) {
			return;
		}

		for (String name : List.copyOf(this.nodes.keySet())) {
			int slash = name.indexOf('/');
			if (name.startsWith("lang/", slash + 1) && name.endsWith(".lang") && this.nodes.get(name) instanceof LegacyEntry.Moved moved) {
				this.used.add(moved.source());
				this.nodes.putIfAbsent(name.substring(0, name.length() - 5) + ".json", new LegacyEntry.Text(moved.source(), LegacyJson.Kind.LANG, Map.of()));
			}
		}
	}

	static byte[] convert(final LegacyEntry.Text entry, final byte[] bytes, final LegacyRefs refs) throws IOException {
		if (entry.kind() == LegacyJson.Kind.LANG) {
			return LegacyJson.language(bytes);
		}

		JsonObject root = LegacyJson.parse(bytes);
		LegacyJson.convert(entry.kind(), root, refs, entry.source());
		if (!entry.textures().isEmpty()) {
			JsonObject textures = root.get("textures") instanceof JsonObject object ? object : new JsonObject();
			new TreeMap<>(entry.textures()).forEach(textures::addProperty);
			root.add("textures", textures);
		}

		return LegacyJson.bytes(root);
	}

	private void texts() {
		for (Map.Entry<String, LegacyEntry> node : this.nodes.entrySet()) {
			String path = node.getKey();
			LegacyJson.Kind kind = LegacyJson.Kind.of(path);
			if (kind == null || !(node.getValue() instanceof LegacyEntry.Moved moved)) {
				continue;
			}

			JsonObject root;
			boolean changed;
			try {
				byte[] bytes = this.pack.read(moved.source(), MAX_TEXT);
				root = LegacyJson.parse(bytes);
				if (kind == LegacyJson.Kind.SOUNDS && root.keySet().stream().anyMatch(event -> this.refs.event(event).isEmpty())) {
					this.lost.add(moved.source());
				}

				changed = LegacyJson.convert(kind, root, this.refs, moved.source());
			} catch (IOException | RuntimeException | StackOverflowError e) {
				this.lost.add(moved.source());
				continue;
			}

			if (changed) {
				node.setValue(new LegacyEntry.Text(moved.source(), kind, Map.of()));
			}

			this.collect(kind, path, root);
			if (kind == LegacyJson.Kind.MODEL) {
				this.modelSources.put(LegacyRefs.id(path, "models", ".json"), moved.source());
			}
		}
	}

	private void collect(final LegacyJson.Kind kind, final String path, final JsonObject root) {
		switch (kind) {
			case MODEL -> {
				String id = LegacyRefs.id(path, "models", ".json");
				this.models.put(id, root);
				this.use(this.usedModels, LegacyJson.string(root, "parent"));
				this.usedSprites.addAll(this.sprites(root));
				for (LegacyItems.Override override : LegacyItems.overrides(root)) {
					this.usedModels.add(override.model());
					this.itemModels.add(override.model());
				}

				if (id.contains(":item/")) {
					this.itemModels.add(id);
				}
			}
			case STATE -> {
				this.modelRefs(root, this.usedModels);
				this.modelRefs(root, this.stateModels);
			}
			case ITEM -> {
				this.modelRefs(root, this.usedModels);
				this.modelRefs(root, this.itemModels);
			}
			case ATLAS -> {
				for (JsonObject source : objects(root.get("sources"))) {
					this.use(this.usedSprites, LegacyJson.string(source, "resource"));
					String directory = LegacyJson.string(source, "source");
					if (directory != null) {
						this.useFolder("textures/" + directory + "/");
					}
				}
			}
			case FONT -> {
				for (JsonObject provider : objects(root.get("providers"))) {
					String file = LegacyJson.string(provider, "file");
					if (file != null) {
						this.usedSprites.add(LegacyRefs.full(file.endsWith(".png") ? file.substring(0, file.length() - 4) : file));
					}
				}
			}
			case SOUNDS -> {
				for (Map.Entry<String, JsonElement> event : root.entrySet()) {
					if (event.getValue() instanceof JsonObject definition && definition.get("sounds") instanceof JsonArray sounds) {
						for (JsonElement sound : sounds) {
							String name = sound instanceof JsonObject object ? LegacyJson.string(object, "name") : sound instanceof JsonPrimitive value ? value.getAsString() : null;
							this.use(this.usedSounds, name);
						}
					}
				}
			}
			case LANG -> {
			}
		}
	}

	private static List<JsonObject> objects(final JsonElement element) {
		List<JsonObject> found = new ArrayList<>();
		if (element instanceof JsonArray list) {
			for (JsonElement child : list) {
				if (child instanceof JsonObject object) {
					found.add(object);
				}
			}
		}

		return found;
	}

	private void useFolder(final String folder) {
		for (String name : this.nodes.keySet()) {
			if (name.startsWith(folder, name.indexOf('/') + 1) && name.endsWith(".png")) {
				this.usedSprites.add(LegacyRefs.id(name, "textures", ".png"));
			}
		}
	}

	private void use(final Set<String> set, final String ref) {
		if (ref != null && !ref.isEmpty() && ref.charAt(0) != '#') {
			set.add(LegacyRefs.full(ref));
		}
	}

	private void modelRefs(final JsonElement element, final Set<String> found) {
		if (element instanceof JsonArray list) {
			list.forEach(child -> this.modelRefs(child, found));
		} else if (element instanceof JsonObject object) {
			this.use(found, LegacyJson.string(object, "model"));
			this.use(found, LegacyJson.string(object, "base"));
			object.entrySet().forEach(entry -> this.modelRefs(entry.getValue(), found));
		}
	}

	private Set<String> sprites(final JsonObject model) {
		Set<String> found = new TreeSet<>();
		if (model.get("textures") instanceof JsonObject textures) {
			for (Map.Entry<String, JsonElement> texture : textures.entrySet()) {
				String sprite = texture.getValue() instanceof JsonObject material ? LegacyJson.string(material, "sprite") : LegacyJson.string(textures, texture.getKey());
				this.use(found, sprite);
			}
		}

		return found;
	}

	private boolean hasModel(final String ref) {
		String id = ref;
		for (int depth = 0; depth < MAX_DEPTH; depth++) {
			if (id.equals("minecraft:builtin/generated") || id.equals("minecraft:builtin/missing") || id.equals("minecraft:builtin/entity")) {
				return true;
			}

			JsonObject model = this.models.get(id);
			if (model == null) {
				return this.vanilla.has(LegacyRefs.file("models", id, ".json"));
			}

			String parent = LegacyJson.string(model, "parent");
			if (parent == null || parent.isEmpty() || model.has("elements")) {
				return true;
			}

			id = LegacyRefs.full(parent);
		}

		return false;
	}

	private void dropBrokenModels() {
		for (String id : new TreeSet<>(this.models.keySet())) {
			if (this.hasModel(id)) {
				continue;
			}

			String path = LegacyRefs.file("models", id, ".json");
			if (this.vanilla.has(path)) {
				this.remove(path);
				this.droppedModels.put(id, this.models.remove(id));
			} else {
				this.lost.addAll(this.nodes.get(path).sources());
			}
		}
	}

	private void states() {
		for (String path : List.copyOf(this.nodes.keySet())) {
			if (!path.startsWith(NS + "blockstates/") || !path.endsWith(".json") || !this.vanilla.has(path)) {
				continue;
			}

			LegacyEntry entry = this.nodes.get(path);
			String source = entry.sources().getFirst();
			try {
				byte[] bytes = this.pack.read(source, MAX_TEXT);
				JsonObject root = LegacyJson.parse(entry instanceof LegacyEntry.Text text ? convert(text, bytes, this.refs) : bytes);
				Set<String> wanted = new HashSet<>();
				this.modelRefs(root, wanted);
				if (!wanted.stream().allMatch(this::hasModel)) {
					this.remove(path);
				} else if (!properties(LegacyJson.parse(this.vanilla.read(path, MAX_TEXT))).containsAll(properties(root))) {
					this.lost.add(source);
				}
			} catch (IOException | RuntimeException | StackOverflowError e) {
				this.lost.add(source);
			}
		}
	}

	private static Set<String> properties(final JsonObject state) {
		Set<String> found = new HashSet<>();
		if (state.get("variants") instanceof JsonObject variants) {
			for (String key : variants.keySet()) {
				for (String part : key.split(",")) {
					if (!part.isEmpty()) {
						found.add(part.split("=", 2)[0]);
					}
				}
			}
		}

		for (JsonObject part : objects(state.get("multipart"))) {
			conditions(part.get("when"), found);
		}

		return found;
	}

	private static void conditions(final JsonElement when, final Set<String> found) {
		if (when instanceof JsonArray list) {
			list.forEach(child -> conditions(child, found));
		} else if (when instanceof JsonObject object) {
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				if (entry.getKey().equals("OR") || entry.getKey().equals("AND")) {
					conditions(entry.getValue(), found);
				} else {
					found.add(entry.getKey());
				}
			}
		}
	}

	private void itemDefinitions() {
		if (!this.refs.has(LegacyRules.Flag.ITEMS)) {
			return;
		}

		for (String id : new TreeSet<>(this.modelSources.keySet())) {
			JsonObject model = this.models.getOrDefault(id, this.droppedModels.get(id));
			if (!id.startsWith("minecraft:item/") || model == null || this.droppedModels.containsKey(id) && !model.has("overrides")) {
				continue;
			}

			String item = "minecraft:" + id.substring(15);
			String path = LegacyRefs.file("items", item, ".json");
			if (this.nodes.containsKey(path) || !this.vanilla.has(path)) {
				continue;
			}

			String source = this.modelSources.get(id);
			LegacyItems.Result result;
			try {
				JsonObject definition = LegacyJson.parse(this.vanilla.read(path, MAX_TEXT));
				result = new LegacyItems(item, definition, this::hasModel).convert(LegacyItems.overrides(model));
			} catch (IOException | RuntimeException e) {
				result = LegacyItems.Result.LOST;
			}

			if (!result.complete()) {
				this.lost.add(source);
			} else if (result.definition() == null && Set.of("parent").containsAll(model.keySet())) {
				this.used.add(source);
			}

			if (result.definition() != null) {
				this.nodes.put(path, new LegacyEntry.Made(LegacyJson.bytes(result.definition()), List.of(source), null));
				this.modelRefs(result.definition(), this.usedModels);
				this.modelRefs(result.definition(), this.itemModels);
			}
		}
	}

	private void atlases() {
		Map<String, String> added = new TreeMap<>();
		Set<String> from = new TreeSet<>();
		if (this.refs.has(LegacyRules.Flag.ATLAS) && !this.nodes.containsKey(NS + "atlases/blocks.json")) {
			Set<String> wanted = new TreeSet<>();
			this.models.values().forEach(model -> wanted.addAll(this.sprites(model)));
			for (String sprite : wanted) {
				String path = sprite.substring(sprite.indexOf(':') + 1);
				LegacyEntry entry = this.nodes.get(LegacyRefs.file("textures", sprite, ".png"));
				if (entry != null && !path.startsWith("block/") && !path.startsWith("item/")) {
					added.put(sprite, sprite);
					from.addAll(entry.sources());
				}
			}
		}

		if (this.refs.has(LegacyRules.Flag.ITEMATLAS)) {
			Set<String> blockModels = this.blockModels();
			for (String id : blockModels) {
				JsonObject model = this.models.get(id);
				for (String sprite : model == null ? Set.<String>of() : this.sprites(model)) {
					if (sprite.contains(":item/") && this.hasTexture(sprite)) {
						added.put(sprite, sprite);
						from.addAll(this.nodes.get(LegacyRefs.file("models", id, ".json")).sources());
					}
				}
			}

			if (!this.nodes.containsKey(NS + "atlases/items.json")) {
				this.separateItemSprites(blockModels);
			}
		}

		this.addAtlas("blocks", added, List.of(), from);
	}

	private Set<String> blockModels() {
		Set<String> found = new TreeSet<>();
		List<String> open = new ArrayList<>(this.stateModels);
		for (String id : this.models.keySet()) {
			if (id.contains(":block/")) {
				open.add(id);
			}
		}

		while (!open.isEmpty()) {
			String id = open.removeLast();
			if (found.add(id) && this.models.get(id) instanceof JsonObject model && LegacyJson.string(model, "parent") != null) {
				open.add(LegacyRefs.full(LegacyJson.string(model, "parent")));
			}
		}

		return found;
	}

	private Map<String, String> allTextures(final JsonObject model) {
		Map<String, String> textures = new TreeMap<>();
		JsonObject current = model;
		for (int depth = 0; current != null && depth < MAX_DEPTH; depth++) {
			if (current.get("textures") instanceof JsonObject map) {
				for (String key : map.keySet()) {
					String sprite = LegacyJson.string(map, key);
					textures.putIfAbsent(key, sprite == null || sprite.isEmpty() ? "#" : sprite);
				}
			}

			String parent = LegacyJson.string(current, "parent");
			current = parent == null ? null : this.models.get(LegacyRefs.full(parent));
		}

		return textures;
	}

	private List<JsonObject> ownBlockSources() {
		LegacyEntry entry = this.nodes.get(NS + "atlases/blocks.json");
		if (entry == null) {
			return List.of();
		}

		try {
			byte[] bytes = this.pack.read(entry.sources().getFirst(), MAX_TEXT);
			return objects(LegacyJson.parse(entry instanceof LegacyEntry.Text text ? convert(text, bytes, this.refs) : bytes).get("sources"));
		} catch (IOException | RuntimeException e) {
			return List.of();
		}
	}

	private boolean makes(final JsonObject source, final String sprite) {
		String type = LegacyJson.simple(LegacyJson.string(source, "type"));
		if ("single".equals(type)) {
			String name = LegacyJson.string(source, source.has("sprite") ? "sprite" : "resource");
			return name != null && LegacyRefs.full(name).equals(sprite);
		}

		if ("directory".equals(type)) {
			String folder = LegacyJson.string(source, "source");
			String prefix = LegacyJson.string(source, "prefix");
			int colon = sprite.indexOf(':') + 1;
			return folder != null
				&& prefix != null
				&& sprite.startsWith(prefix, colon)
				&& this.hasTexture(sprite.substring(0, colon) + folder + "/" + sprite.substring(colon + prefix.length()));
		}

		if ("unstitch".equals(type)) {
			return objects(source.get("regions")).stream().anyMatch(region -> LegacyJson.string(region, "sprite") instanceof String name && LegacyRefs.full(name).equals(sprite));
		}

		if ("paletted_permutations".equals(type) && source.get("textures") instanceof JsonArray textures && source.get("permutations") instanceof JsonObject permutations) {
			String separator = LegacyJson.string(source, "separator");
			for (JsonElement texture : textures) {
				String start = texture instanceof JsonPrimitive name ? LegacyRefs.full(name.getAsString()) + (separator == null ? "_" : separator) : null;
				if (start != null && sprite.startsWith(start) && permutations.has(sprite.substring(start.length()))) {
					return true;
				}
			}
		}

		return false;
	}

	private boolean inItemAtlas(final String sprite, final Set<JsonObject> copied) {
		return sprite.contains(":item/") || sprite.startsWith("minecraft:trims/items/") || copied.stream().anyMatch(source -> this.makes(source, sprite));
	}

	private Map<String, String> mixedIn(final String id, final Set<JsonObject> copied) {
		JsonObject model = this.models.get(id);
		if (model == null) {
			return Map.of();
		}

		Map<String, String> others = new TreeMap<>();
		boolean mixed = false;
		for (Map.Entry<String, String> texture : this.allTextures(model).entrySet()) {
			if (texture.getValue().charAt(0) != '#') {
				String sprite = LegacyRefs.full(texture.getValue());
				if (this.inItemAtlas(sprite, copied)) {
					mixed = true;
				} else {
					others.put(texture.getKey(), sprite);
				}
			}
		}

		return mixed ? others : Map.of();
	}

	private void separateItemSprites(final Set<String> blockModels) {
		List<JsonObject> own = this.ownBlockSources();
		Set<JsonObject> copied = Collections.newSetFromMap(new IdentityHashMap<>());
		int known;
		do {
			known = copied.size();
			for (String id : this.itemModels) {
				for (String sprite : this.mixedIn(id, copied).values()) {
					if (!this.hasTexture(sprite)) {
						own.stream().filter(source -> this.makes(source, sprite)).findFirst().ifPresent(copied::add);
					}
				}
			}
		} while (copied.size() > known);

		Map<String, String> added = new TreeMap<>();
		Set<String> from = new TreeSet<>();
		for (String id : new TreeSet<>(this.itemModels)) {
			Map<String, String> replaced = new TreeMap<>();
			this.mixedIn(id, copied).forEach((key, sprite) -> {
				if (this.hasTexture(sprite)) {
					replaced.put(key, "minecraft:item/legacy/" + sprite.replace(':', '/'));
				}
			});
			if (replaced.isEmpty()) {
				continue;
			}

			String path = LegacyRefs.file("models", id, ".json");
			LegacyEntry entry = this.nodes.get(path);
			if (blockModels.contains(id)) {
				this.lost.addAll(entry.sources());
				continue;
			}

			replaced.values().forEach(alias -> added.put(alias, alias.substring(22).replaceFirst("/", ":")));
			from.addAll(entry.sources());
			this.nodes.put(path, new LegacyEntry.Text(entry.sources().getFirst(), LegacyJson.Kind.MODEL, Map.copyOf(replaced)));
		}

		if (!copied.isEmpty()) {
			from.addAll(this.nodes.get(NS + "atlases/blocks.json").sources());
		}

		this.addAtlas("items", added, own.stream().filter(copied::contains).toList(), from);
	}

	private boolean hasTexture(final String sprite) {
		String path = LegacyRefs.file("textures", sprite, ".png");
		return this.nodes.containsKey(path) || this.vanilla.has(path);
	}

	private void addAtlas(final String atlas, final Map<String, String> sprites, final List<JsonObject> copied, final Set<String> from) {
		if (sprites.isEmpty() && copied.isEmpty()) {
			return;
		}

		JsonArray sources = new JsonArray();
		copied.forEach(sources::add);
		for (Map.Entry<String, String> sprite : sprites.entrySet()) {
			JsonObject source = new JsonObject();
			source.addProperty("type", "minecraft:single");
			source.addProperty("resource", sprite.getValue());
			if (!sprite.getKey().equals(sprite.getValue())) {
				source.addProperty("sprite", sprite.getKey());
			}

			sources.add(source);
		}

		String path = NS + "atlases/" + atlas + ".json";
		LegacyEntry present = this.nodes.get(path);
		JsonObject root = new JsonObject();
		if (present != null) {
			try {
				String source = present.sources().getFirst();
				byte[] bytes = this.pack.read(source, MAX_TEXT);
				root = LegacyJson.parse(present instanceof LegacyEntry.Text text ? convert(text, bytes, this.refs) : bytes);
				from.add(source);
				this.used.add(source);
			} catch (IOException | RuntimeException e) {
				return;
			}

			if (root.get("sources") instanceof JsonArray before) {
				before.addAll(sources);
				sources = before;
			}
		}

		root.add("sources", sources);
		this.nodes.put(path, new LegacyEntry.Made(LegacyJson.bytes(root), List.copyOf(from), null));
	}

	private void check() {
		Set<String> gone = new HashSet<>();
		List<String> patterns = new ArrayList<>();
		for (LegacyRules.Step step : this.steps) {
			for (String pattern : step.gone) {
				if (pattern.indexOf('~') < 0) {
					gone.add(NS + pattern);
				} else {
					patterns.add(NS + pattern);
				}
			}
		}

		Map<String, Boolean> placed = new HashMap<>();
		this.nodes.forEach((path, entry) -> {
			if (!(entry instanceof LegacyEntry.Made)) {
				String base = path.endsWith(".mcmeta") ? path.substring(0, path.length() - 7) : path;
				boolean fine = gone.contains(base) || patterns.stream().anyMatch(pattern -> LegacyRules.matches(pattern, base)) || this.fits(base);
				placed.merge(entry.sources().getFirst(), fine, Boolean::logicalOr);
			}
		});
		for (String name : this.names) {
			String[] parts = name.split("/", 3);
			String top = parts.length < 2 ? "" : parts[1].toLowerCase(Locale.ROOT);
			if (this.isExtraMap(name) || !KNOWN.contains(top) || !EXTENSIONS.contains(name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT))) {
				continue;
			}

			boolean checked = name.startsWith(NS) || name.startsWith("realms/");
			if (top.equals("shaders") || top.equals("post_effect") || checked && !this.used.contains(name) && !placed.getOrDefault(name, false)) {
				this.lost.add(name);
			}
		}
	}

	private boolean isExtraMap(final String name) {
		String base = name.endsWith(".mcmeta") ? name.substring(0, name.length() - 7) : name;
		if (!base.endsWith("_n.png") && !base.endsWith("_s.png") && !base.endsWith("_e.png")) {
			return false;
		}

		String picture = base.substring(0, base.length() - 6) + ".png";
		return this.nodes.get(picture) instanceof LegacyEntry.Moved moved && moved.source().equals(picture);
	}

	private boolean fits(final String path) {
		if (this.vanilla.has(path)) {
			return true;
		}

		int slash = path.indexOf('/');
		if (path.startsWith("textures/", slash + 1) && path.endsWith(".png")) {
			return this.usedSprites.contains(LegacyRefs.id(path, "textures", ".png"));
		}

		if (path.startsWith("models/", slash + 1) && path.endsWith(".json")) {
			return this.usedModels.contains(LegacyRefs.id(path, "models", ".json"));
		}

		if (path.startsWith("sounds/", slash + 1) && path.endsWith(".ogg")) {
			return this.usedSounds.contains(LegacyRefs.id(path, "sounds", ".ogg"));
		}

		return path.startsWith("lang/", slash + 1)
			|| path.startsWith("items/", slash + 1)
			|| path.startsWith("equipment/", slash + 1)
			|| path.startsWith("font/", slash + 1) && path.endsWith(".json");
	}
}
