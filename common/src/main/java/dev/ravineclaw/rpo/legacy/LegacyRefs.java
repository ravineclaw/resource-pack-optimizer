package dev.ravineclaw.rpo.legacy;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

final class LegacyRefs {
	private final List<LegacyRules.Step> steps;
	private final EnumSet<LegacyRules.Flag> flags = EnumSet.noneOf(LegacyRules.Flag.class);

	LegacyRefs(final List<LegacyRules.Step> steps) {
		this.steps = steps;
		for (LegacyRules.Step step : steps) {
			this.flags.addAll(step.flags);
		}
	}

	boolean has(final LegacyRules.Flag flag) {
		return this.flags.contains(flag);
	}

	private String mapped(final String ref, final BiFunction<LegacyRules.Step, String, String> rename) {
		if (ref.isEmpty() || ref.charAt(0) == '#') {
			return ref;
		}

		String clean = this.has(LegacyRules.Flag.LOWERCASE) ? ref.toLowerCase(Locale.ROOT) : ref;
		int colon = clean.indexOf(':');
		if (colon >= 0 && !clean.startsWith("minecraft:")) {
			return clean;
		}

		String path = clean.substring(colon + 1);
		String result = path;
		for (LegacyRules.Step step : this.steps) {
			result = rename.apply(step, result);
		}

		return result.equals(path) ? clean : colon < 0 ? result : "minecraft:" + result;
	}

	String sprite(final String ref) {
		return this.mapped(ref, LegacyRules.Step::sprite);
	}

	String model(final String ref) {
		return this.mapped(ref, (step, path) -> step.models.getOrDefault(path, path));
	}

	String sound(final String ref) {
		return this.mapped(ref, (step, path) -> step.sounds.getOrDefault(path, path));
	}

	String event(final String name) {
		String result = name;
		for (LegacyRules.Step step : this.steps) {
			result = step.events.getOrDefault(result, result);
			if (result.isEmpty()) {
				return result;
			}
		}

		return result;
	}

	static String full(final String ref) {
		return ref.indexOf(':') < 0 ? "minecraft:" + ref : ref;
	}

	static String file(final String kind, final String ref, final String extension) {
		String id = full(ref);
		int colon = id.indexOf(':');
		return id.substring(0, colon) + "/" + kind + "/" + id.substring(colon + 1) + extension;
	}

	static String id(final String file, final String kind, final String extension) {
		int slash = file.indexOf('/');
		return file.substring(0, slash) + ":" + file.substring(slash + kind.length() + 2, file.length() - extension.length());
	}
}
