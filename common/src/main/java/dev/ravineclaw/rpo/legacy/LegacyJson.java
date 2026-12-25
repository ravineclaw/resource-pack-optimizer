package dev.ravineclaw.rpo.legacy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class LegacyJson {
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	private static final Pattern NUMBER_FORMAT = Pattern.compile("%(\\d+\\$)?[\\d.]*[df]");

	private LegacyJson() {
	}

	enum Kind {
		MODEL,
		STATE,
		ITEM,
		ATLAS,
		FONT,
		SOUNDS,
		LANG;

		static Kind of(final String path) {
			int slash = path.indexOf('/');
			String rest = path.substring(slash + 1);
			if (rest.equals("sounds.json")) {
				return SOUNDS;
			}

			if (!rest.endsWith(".json")) {
				return null;
			}

			return rest.startsWith("models/") ? MODEL
				: rest.startsWith("blockstates/") ? STATE
				: rest.startsWith("items/") ? ITEM
				: rest.startsWith("atlases/") ? ATLAS
				: rest.startsWith("font/") ? FONT
				: null;
		}
	}

	static String text(final byte[] bytes) {
		String text = new String(bytes, StandardCharsets.UTF_8);
		return !text.isEmpty() && text.charAt(0) == '﻿' ? text.substring(1) : text;
	}

	static JsonObject parse(final byte[] bytes) throws IOException {
		try {
			if (JsonParser.parseString(text(bytes)) instanceof JsonObject object) {
				return object;
			}
		} catch (JsonParseException | IllegalStateException | StackOverflowError e) {
			throw new IOException("Broken JSON", e);
		}

		throw new IOException("Not a JSON object");
	}

	static byte[] bytes(final JsonElement element) {
		return GSON.toJson(element).getBytes(StandardCharsets.UTF_8);
	}

	static String string(final JsonObject object, final String key) {
		return object.get(key) instanceof JsonPrimitive value && value.isString() ? value.getAsString() : null;
	}

	private static boolean rename(final JsonObject object, final String key, final String renamed) {
		if (renamed.equals(string(object, key))) {
			return false;
		}

		object.addProperty(key, renamed);
		return true;
	}

	static boolean convert(final Kind kind, final JsonObject root, final LegacyRefs refs, final String path) {
		return switch (kind) {
			case MODEL -> model(root, refs);
			case STATE -> state(root, refs, path);
			case ITEM -> item(root, refs);
			case ATLAS -> atlas(root, refs);
			case FONT -> font(root, refs);
			case SOUNDS -> sounds(root, refs);
			case LANG -> false;
		};
	}

	private static boolean model(final JsonObject root, final LegacyRefs refs) {
		boolean changed = false;
		String parent = string(root, "parent");
		if (parent != null) {
			if (refs.has(LegacyRules.Flag.ITEMS) && LegacyRefs.full(parent).equals("minecraft:builtin/entity")) {
				root.remove("parent");
				changed = true;
			} else {
				changed |= rename(root, "parent", refs.model(parent));
			}
		}

		if (root.get("textures") instanceof JsonObject textures) {
			for (Map.Entry<String, JsonElement> texture : List.copyOf(textures.entrySet())) {
				if (texture.getValue() instanceof JsonObject material) {
					String sprite = string(material, "sprite");
					changed |= sprite != null && rename(material, "sprite", refs.sprite(sprite));
				} else {
					String sprite = string(textures, texture.getKey());
					changed |= sprite != null && rename(textures, texture.getKey(), refs.sprite(sprite));
				}
			}
		}

		if (root.get("overrides") instanceof JsonArray overrides) {
			for (JsonElement element : overrides) {
				if (element instanceof JsonObject override) {
					String model = string(override, "model");
					changed |= model != null && rename(override, "model", refs.model(model));
				}
			}
		}

		if (refs.has(LegacyRules.Flag.SHADE) && root.get("elements") instanceof JsonArray elements) {
			for (JsonElement element : elements) {
				if (element instanceof JsonObject box && box.has("shade")) {
					if (box.get("shade") instanceof JsonPrimitive shade && shade.isBoolean() && !shade.getAsBoolean() && !box.has("shade_direction_override")) {
						box.addProperty("shade_direction_override", "up");
					}

					box.remove("shade");
					changed = true;
				}
			}
		}

		return changed;
	}

	private static boolean state(final JsonObject root, final LegacyRefs refs, final String path) {
		boolean flatten = refs.has(LegacyRules.Flag.FLATTEN);
		boolean changed = false;
		if (root.get("variants") instanceof JsonObject variants) {
			if (flatten) {
				JsonObject renamed = new JsonObject();
				for (Map.Entry<String, JsonElement> variant : variants.entrySet()) {
					String key = flattenKey(variant.getKey(), path);
					if (key == null || !key.equals(variant.getKey())) {
						changed = true;
					}

					if (key != null && !renamed.has(key)) {
						renamed.add(key, variant.getValue());
					}
				}

				root.add("variants", renamed);
				variants = renamed;
			}

			for (Map.Entry<String, JsonElement> variant : variants.entrySet()) {
				changed |= variant(variant.getValue(), refs, flatten);
			}
		}

		if (root.get("multipart") instanceof JsonArray parts) {
			for (JsonElement part : parts) {
				changed |= part instanceof JsonObject object && object.has("apply") && variant(object.get("apply"), refs, flatten);
			}
		}

		return changed;
	}

	private static String flattenKey(final String key, final String path) {
		if (key.equals("normal")) {
			return "";
		}

		boolean slab = path.endsWith("_slab.json");
		if (path.endsWith("_log.json") && key.equals("axis=none")) {
			return null;
		}

		if (!slab) {
			return key;
		}

		List<String> kept = new ArrayList<>();
		for (String part : key.split(",")) {
			if (!part.equals("variant=default")) {
				kept.add(part.startsWith("half=") ? "type=" + part.substring(5) : part);
			}
		}

		return String.join(",", kept);
	}

	private static boolean variant(final JsonElement element, final LegacyRefs refs, final boolean flatten) {
		boolean changed = false;
		if (element instanceof JsonArray list) {
			for (JsonElement choice : list) {
				changed |= choice instanceof JsonObject && variant(choice, refs, flatten);
			}
		} else if (element instanceof JsonObject object) {
			String model = string(object, "model");
			if (model != null) {
				String full = model;
				if (flatten) {
					int colon = model.indexOf(':');
					full = model.substring(0, colon + 1) + "block/" + model.substring(colon + 1);
				}

				changed = rename(object, "model", refs.model(full));
			}
		}

		return changed;
	}

	private static boolean item(final JsonElement element, final LegacyRefs refs) {
		boolean changed = false;
		if (element instanceof JsonArray list) {
			for (JsonElement child : list) {
				changed |= item(child, refs);
			}
		} else if (element instanceof JsonObject object) {
			for (Map.Entry<String, JsonElement> entry : List.copyOf(object.entrySet())) {
				String value = string(object, entry.getKey());
				if (value == null) {
					changed |= item(entry.getValue(), refs);
				} else if (entry.getKey().equals("model") || entry.getKey().equals("base")) {
					changed |= rename(object, entry.getKey(), refs.model(value));
				}
			}
		}

		return changed;
	}

	private static boolean atlas(final JsonObject root, final LegacyRefs refs) {
		boolean changed = false;
		if (!(root.get("sources") instanceof JsonArray sources)) {
			return false;
		}

		for (JsonElement element : sources) {
			if (!(element instanceof JsonObject source)) {
				continue;
			}

			String resource = string(source, "resource");
			if (resource != null && !refs.sprite(resource).equals(resource)) {
				if ("single".equals(simple(string(source, "type"))) && !source.has("sprite")) {
					source.addProperty("sprite", resource);
				}

				source.addProperty("resource", refs.sprite(resource));
				changed = true;
			}

			if (source.get("textures") instanceof JsonArray textures) {
				for (int i = 0; i < textures.size(); i++) {
					if (textures.get(i) instanceof JsonPrimitive texture && !refs.sprite(texture.getAsString()).equals(texture.getAsString())) {
						textures.set(i, new JsonPrimitive(refs.sprite(texture.getAsString())));
						changed = true;
					}
				}
			}

			if (refs.has(LegacyRules.Flag.PALETTES) && "paletted_permutations".equals(simple(string(source, "type")))) {
				String key = string(source, "palette_key");
				changed |= key != null && rename(source, "palette_key", palette(refs.sprite(key)));
				if (source.get("permutations") instanceof JsonObject permutations) {
					for (String name : List.copyOf(permutations.keySet())) {
						String value = string(permutations, name);
						changed |= value != null && rename(permutations, name, palette(refs.sprite(value)));
					}
				}
			}
		}

		return changed;
	}

	private static String palette(final String sprite) {
		int colon = sprite.indexOf(':');
		String path = sprite.substring(colon + 1);
		return path.startsWith("palettes/") ? sprite.substring(0, colon + 1) + path.substring(9) : sprite;
	}

	static String simple(final String type) {
		return type != null && type.startsWith("minecraft:") ? type.substring(10) : type;
	}

	private static boolean font(final JsonObject root, final LegacyRefs refs) {
		boolean changed = false;
		if (!(root.get("providers") instanceof JsonArray providers)) {
			return false;
		}

		JsonArray kept = new JsonArray();
		for (JsonElement element : providers) {
			if (element instanceof JsonObject provider) {
				if (refs.has(LegacyRules.Flag.UNICODE) && "legacy_unicode".equals(simple(string(provider, "type")))) {
					changed = true;
					continue;
				}

				String file = string(provider, "file");
				if (file != null && file.endsWith(".png")) {
					changed |= rename(provider, "file", refs.sprite(file.substring(0, file.length() - 4)) + ".png");
				}
			}

			kept.add(element);
		}

		root.add("providers", kept);
		return changed;
	}

	private static boolean sounds(final JsonObject root, final LegacyRefs refs) {
		boolean changed = false;
		for (Map.Entry<String, JsonElement> event : List.copyOf(root.entrySet())) {
			if (event.getValue() instanceof JsonObject definition && definition.get("sounds") instanceof JsonArray sounds) {
				for (int i = 0; i < sounds.size(); i++) {
					if (sounds.get(i) instanceof JsonPrimitive sound) {
						String renamed = refs.sound(sound.getAsString());
						if (!renamed.equals(sound.getAsString())) {
							sounds.set(i, new JsonPrimitive(renamed));
							changed = true;
						}
					} else if (sounds.get(i) instanceof JsonObject sound && string(sound, "name") != null) {
						String name = string(sound, "name");
						String renamed = "event".equals(string(sound, "type")) ? refs.event(name) : refs.sound(name);
						changed |= !renamed.isEmpty() && rename(sound, "name", renamed);
					}
				}
			}

			String renamed = refs.event(event.getKey());
			if (!renamed.equals(event.getKey())) {
				root.remove(event.getKey());
				changed = true;
				if (!renamed.isEmpty() && !root.has(renamed)) {
					root.add(renamed, event.getValue());
				}
			}
		}

		return changed;
	}

	static byte[] language(final byte[] bytes) {
		JsonObject result = new JsonObject();
		for (String line : text(bytes).split("\\R")) {
			int split = line.indexOf('=');
			if (split > 0 && line.charAt(0) != '#') {
				String key = LegacyRules.language().getOrDefault(line.substring(0, split), line.substring(0, split));
				result.addProperty(key, NUMBER_FORMAT.matcher(line.substring(split + 1)).replaceAll("%$1s"));
			}
		}

		return bytes(result);
	}
}
