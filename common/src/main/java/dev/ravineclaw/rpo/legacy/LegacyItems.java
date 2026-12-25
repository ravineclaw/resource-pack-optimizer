package dev.ravineclaw.rpo.legacy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

final class LegacyItems {
	private static final int MAX_CELLS = 4096;
	private static final Set<String> NATIVE = Set.of(
		"pulling", "pull", "charged", "firework", "blocking", "throwing", "broken", "cast", "tooting", "brushing", "angle", "time", "filled", "level", "trim_type", "honey_level"
	);

	private final String id;
	private final JsonObject vanilla;
	private final Set<String> vanillaModels = new HashSet<>();
	private final Map<String, JsonElement> tints = new LinkedHashMap<>();
	private final Predicate<String> usable;
	private JsonElement firstTints;
	private boolean special;

	LegacyItems(final String id, final JsonObject vanilla, final Predicate<String> usable) {
		this.id = id;
		this.vanilla = vanilla;
		this.usable = usable;
		this.collect(vanilla);
	}

	record Override(Map<String, Double> predicate, String model) {
	}

	record Result(JsonObject definition, boolean complete) {
		static final Result NOTHING = new Result(null, true);
		static final Result LOST = new Result(null, false);
	}

	private void collect(final JsonElement element) {
		if (element instanceof JsonArray list) {
			list.forEach(this::collect);
		} else if (element instanceof JsonObject object) {
			for (String key : List.of("model", "base")) {
				String model = LegacyJson.string(object, key);
				if (model != null) {
					this.vanillaModels.add(LegacyRefs.full(model));
					if (object.has("tints")) {
						this.tints.putIfAbsent(LegacyRefs.full(model), object.get("tints"));
						this.firstTints = this.firstTints == null ? object.get("tints") : this.firstTints;
					}
				}
			}

			this.special |= "special".equals(LegacyJson.simple(LegacyJson.string(object, "type")));
			object.entrySet().forEach(entry -> this.collect(entry.getValue()));
		}
	}

	static List<Override> overrides(final JsonObject model) {
		List<Override> overrides = new ArrayList<>();
		if (model.get("overrides") instanceof JsonArray list) {
			for (JsonElement element : list) {
				if (!(element instanceof JsonObject object) || LegacyJson.string(object, "model") == null) {
					continue;
				}

				Map<String, Double> predicate = new LinkedHashMap<>();
				if (object.get("predicate") instanceof JsonObject values) {
					for (Map.Entry<String, JsonElement> value : values.entrySet()) {
						if (value.getValue() instanceof JsonPrimitive number && number.isNumber()) {
							predicate.put(LegacyJson.simple(value.getKey()), number.getAsDouble());
						}
					}
				}

				overrides.add(new Override(predicate, LegacyRefs.full(LegacyJson.string(object, "model"))));
			}
		}

		return overrides;
	}

	Result convert(final List<Override> overrides) {
		String own = this.id.replaceFirst(":", ":item/");
		boolean known = this.vanillaModels.contains(own);
		String root = this.vanilla.get("model") instanceof JsonObject model ? LegacyJson.simple(LegacyJson.string(model, "type")) : "";
		List<Override> custom = new ArrayList<>();
		for (Override override : overrides) {
			if (!NATIVE.containsAll(override.predicate.keySet()) || !this.vanillaModels.contains(override.model) && !override.model.equals(own)) {
				custom.add(override);
			}
		}

		if (custom.isEmpty()) {
			if (known || !"model".equals(root) && !"composite".equals(root)) {
				return Result.NOTHING;
			}

			return this.usable.test(own) ? new Result(this.define(this.plain(own)), true) : Result.LOST;
		}

		JsonElement vanillaTree = this.vanilla.get("model");
		JsonElement base = !known && this.usable.test(own) && "model".equals(root) ? this.plain(own) : vanillaTree;
		boolean onlyData = custom.stream().allMatch(override -> override.predicate.getOrDefault("custom_model_data", 0.0) > 0.0);
		boolean complete = true;
		List<Override> usableOverrides = new ArrayList<>();
		Set<String> axes = new TreeSet<>();
		for (Override override : overrides) {
			boolean supported = this.usable.test(override.model);
			for (String key : override.predicate.keySet()) {
				supported &= this.axis(key) != null;
			}

			if (supported) {
				usableOverrides.add(override);
				axes.addAll(override.predicate.keySet());
			} else if (custom.contains(override)) {
				complete = false;
			} else if (!onlyData) {
				return Result.LOST;
			}
		}

		if (usableOverrides.stream().noneMatch(custom::contains) || !onlyData && this.special) {
			return Result.LOST;
		}

		if (!onlyData && !known && base == vanillaTree) {
			return Result.LOST;
		}

		List<String> order = new ArrayList<>(axes);
		order.remove("custom_model_data");
		if (axes.contains("custom_model_data")) {
			order.addFirst("custom_model_data");
		}

		long cells = 1L;
		for (String axis : order) {
			cells *= this.thresholds(axis, usableOverrides).size() + 1;
			if (cells > MAX_CELLS) {
				return Result.LOST;
			}
		}

		JsonElement none = onlyData ? base : known && this.usable.test(own) ? this.plain(own) : base;
		JsonElement tree = this.tree(order, 0, usableOverrides, new LinkedHashMap<>(), none, onlyData ? base : null);
		return new Result(this.define(tree), complete);
	}

	private JsonObject define(final JsonElement model) {
		JsonObject definition = new JsonObject();
		for (Map.Entry<String, JsonElement> entry : this.vanilla.entrySet()) {
			definition.add(entry.getKey(), entry.getKey().equals("model") ? model : entry.getValue());
		}

		return definition;
	}

	private JsonObject plain(final String model) {
		JsonObject object = new JsonObject();
		object.addProperty("type", "minecraft:model");
		object.addProperty("model", model);
		JsonElement tint = this.tints.getOrDefault(model, this.firstTints);
		if (tint != null) {
			object.add("tints", tint);
		}

		return object;
	}

	private List<Double> thresholds(final String axis, final List<Override> overrides) {
		TreeSet<Double> values = new TreeSet<>();
		boolean flag = this.axis(axis).flag;
		for (Override override : overrides) {
			Double value = override.predicate.get(axis);
			if (value != null) {
				values.add(flag && value > 0.0 && value <= 1.0 ? 1.0 : value);
			}
		}

		return new ArrayList<>(values);
	}

	private JsonElement tree(
		final List<String> axes, final int depth, final List<Override> overrides, final Map<String, Double> cell, final JsonElement none, final JsonElement untouched
	) {
		if (depth == axes.size()) {
			for (int i = overrides.size() - 1; i >= 0; i--) {
				boolean match = true;
				for (Map.Entry<String, Double> wanted : overrides.get(i).predicate.entrySet()) {
					match &= cell.get(wanted.getKey()) >= wanted.getValue();
				}

				if (match) {
					return this.plain(overrides.get(i).model);
				}
			}

			return none;
		}

		String name = axes.get(depth);
		Axis axis = this.axis(name);
		List<Double> thresholds = this.thresholds(name, overrides);
		boolean data = name.equals("custom_model_data") && untouched != null;
		JsonElement below = data ? untouched : this.cell(axes, depth, overrides, cell, none, axis.flag ? 0.0 : Double.NEGATIVE_INFINITY);
		if (axis.flag) {
			JsonElement on = this.cell(axes, depth, overrides, cell, none, 1.0);
			return on.equals(below) ? on : axis.build(on, below);
		}

		JsonArray entries = new JsonArray();
		JsonElement previous = below;
		for (double threshold : thresholds) {
			JsonElement model = this.cell(axes, depth, overrides, cell, none, threshold);
			if (!model.equals(previous)) {
				JsonObject entry = new JsonObject();
				entry.addProperty("threshold", threshold);
				entry.add("model", model);
				entries.add(entry);
				previous = model;
			}
		}

		if (entries.isEmpty()) {
			return below;
		}

		JsonObject object = new JsonObject();
		object.addProperty("type", "minecraft:range_dispatch");
		axis.fields.entrySet().forEach(field -> object.add(field.getKey(), field.getValue()));
		object.add("entries", entries);
		object.add("fallback", below);
		return object;
	}

	private JsonElement cell(
		final List<String> axes, final int depth, final List<Override> overrides, final Map<String, Double> cell, final JsonElement none, final double value
	) {
		cell.put(axes.get(depth), value);
		JsonElement result = this.tree(axes, depth + 1, overrides, cell, none, null);
		cell.remove(axes.get(depth));
		return result;
	}

	private record Axis(boolean flag, JsonObject fields, List<String> cases) {
		JsonElement build(final JsonElement on, final JsonElement off) {
			JsonObject object = new JsonObject();
			object.addProperty("type", this.cases.isEmpty() ? "minecraft:condition" : "minecraft:select");
			this.fields.entrySet().forEach(field -> object.add(field.getKey(), field.getValue()));
			if (this.cases.isEmpty()) {
				object.add("on_true", on);
				object.add("on_false", off);
				return object;
			}

			JsonArray when = new JsonArray();
			this.cases.forEach(when::add);
			JsonObject choice = new JsonObject();
			choice.add("when", when);
			choice.add("model", on);
			JsonArray choices = new JsonArray();
			choices.add(choice);
			object.add("cases", choices);
			object.add("fallback", off);
			return object;
		}
	}

	private static Axis property(final boolean flag, final String name) {
		JsonObject fields = new JsonObject();
		fields.addProperty("property", "minecraft:" + name);
		return new Axis(flag, fields, List.of());
	}

	private static Axis select(final String name, final String... cases) {
		return new Axis(true, property(true, name).fields, List.of(cases));
	}

	private Axis axis(final String predicate) {
		boolean crossbow = this.id.equals("minecraft:crossbow");
		return switch (predicate) {
			case "custom_model_data" -> property(false, "custom_model_data");
			case "damage" -> property(false, "damage");
			case "damaged" -> property(true, "damaged");
			case "cooldown" -> property(false, "cooldown");
			case "lefthanded" -> select("main_hand", "left");
			case "broken" -> property(true, "broken");
			case "pulling", "blocking", "throwing", "tooting" -> property(true, "using_item");
			case "cast" -> property(true, "fishing_rod/cast");
			case "charged" -> crossbow ? select("charge_type", "arrow", "rocket") : null;
			case "firework" -> crossbow ? select("charge_type", "rocket") : null;
			case "filled" -> property(false, "bundle/fullness");
			case "pull" -> {
				if (crossbow) {
					yield property(false, "crossbow/pull");
				}

				Axis axis = property(false, "use_duration");
				axis.fields.addProperty("scale", 0.05);
				yield axis;
			}
			case "brushing" -> {
				Axis axis = property(false, "use_cycle");
				axis.fields.addProperty("period", 10.0);
				axis.fields.addProperty("scale", 0.1);
				yield axis;
			}
			default -> null;
		};
	}
}
