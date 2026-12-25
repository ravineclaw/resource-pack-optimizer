package dev.ravineclaw.rpo.legacy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;

final class LegacyRules {
	static final String MINECRAFT = "minecraft/";
	private static volatile LegacyRules loaded;
	private static volatile Map<String, String> language;

	final List<Step> steps;
	final long checksum;

	private LegacyRules(final List<Step> steps, final long checksum) {
		this.steps = steps;
		this.checksum = checksum;
	}

	enum Flag {
		LOWERCASE,
		FLATTEN,
		LANG,
		ATLAS,
		UNICODE,
		ITEMS,
		METADATA,
		ITEMATLAS,
		PALETTES,
		SHADE
	}

	sealed interface Action {
	}

	record Rename(Map<String, String> files, List<String[]> folders) implements Action {
	}

	record Lowercase() implements Action {
	}

	record Picture(String from, String to, LegacyShape shape, int minFormat, int maxFormat, String unless, String meta) implements Action {
	}

	record Copy(String from, String to) implements Action {
	}

	record Drop(String path, int width, int height, boolean exact, String when) implements Action {
	}

	record Mask(String folder) implements Action {
	}

	record Attach(String path, int width, int height, String meta) implements Action {
	}

	static final class Step {
		final int since;
		final int upTo;
		final String label;
		final List<Action> actions = new ArrayList<>();
		final Map<String, String> sprites = new HashMap<>();
		final Map<String, String> models = new HashMap<>();
		final Map<String, String> states = new HashMap<>();
		final Map<String, String> sounds = new HashMap<>();
		final Map<String, String> events = new HashMap<>();
		final List<String[]> folders = new ArrayList<>();
		final List<String> stale = new ArrayList<>();
		final List<String> gone = new ArrayList<>();
		final EnumSet<Flag> flags = EnumSet.noneOf(Flag.class);
		private Rename rename;

		private Step(final int since, final int upTo, final String label) {
			this.since = since;
			this.upTo = upTo;
			this.label = label;
		}

		private Rename rename() {
			if (this.rename == null) {
				this.rename = new Rename(new HashMap<>(), this.folders);
				this.actions.add(this.rename);
			}

			return this.rename;
		}

		String sprite(final String path) {
			String renamed = this.sprites.get(path);
			if (renamed != null) {
				return renamed;
			}

			for (String[] folder : this.folders) {
				if (folder[0].startsWith("textures/") && path.startsWith(folder[0].substring(9))) {
					return folder[1].substring(9) + path.substring(folder[0].length() - 9);
				}
			}

			return path;
		}
	}

	List<Step> between(final int packFormat, final int gameFormat) {
		List<Step> found = new ArrayList<>();
		for (Step step : this.steps) {
			if (packFormat <= step.upTo && gameFormat >= step.since) {
				found.add(step);
			}
		}

		return found;
	}

	static LegacyRules get() {
		LegacyRules rules = loaded;
		if (rules == null) {
			synchronized (LegacyRules.class) {
				rules = loaded;
				if (rules == null) {
					rules = load();
					loaded = rules;
				}
			}
		}

		return rules;
	}

	static Map<String, String> language() {
		Map<String, String> keys = language;
		if (keys == null) {
			keys = new HashMap<>();
			for (String line : lines("lang.txt", new CRC32())) {
				int space = line.lastIndexOf(' ');
				keys.put(line.substring(0, space), line.substring(space + 1));
			}

			language = keys;
		}

		return keys;
	}

	private static List<String> lines(final String file, final CRC32 crc) {
		List<String> lines = new ArrayList<>();
		try (InputStream in = LegacyRules.class.getResourceAsStream(file)) {
			if (in == null) {
				throw new IllegalStateException("Missing " + file);
			}

			BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			String line;
			while ((line = reader.readLine()) != null) {
				crc.update(line.getBytes(StandardCharsets.UTF_8));
				crc.update(10);
				if (!line.isEmpty()) {
					lines.add(line);
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		return lines;
	}

	private static LegacyRules load() {
		CRC32 crc = new CRC32();
		List<Step> steps = new ArrayList<>();
		Map<String, String> metas = new HashMap<>();
		Step step = null;
		List<LegacyShape.Part> parts = null;
		int unitsW = 0;
		int unitsH = 0;
		for (String line : lines("rules.txt", crc)) {
			String[] word = line.split(" ");
			if (word[0].equals("meta")) {
				metas.put(word[1], line.substring(word[0].length() + word[1].length() + 2));
				continue;
			}

			if (word[0].equals("step")) {
				step = new Step(Integer.parseInt(word[1]), Integer.parseInt(word[2]), word[3]);
				steps.add(step);
				continue;
			}

			switch (word[0]) {
				case "tex" -> {
					step.sprites.put(word[1], word[2]);
					step.rename().files.put(texture(word[1]), texture(word[2]));
				}
				case "model" -> {
					step.models.put(word[1], word[2]);
					step.rename().files.put("models/" + word[1] + ".json", "models/" + word[2] + ".json");
				}
				case "state" -> {
					step.states.put(word[1], word[2]);
					step.rename().files.put("blockstates/" + word[1] + ".json", "blockstates/" + word[2] + ".json");
				}
				case "sound" -> {
					step.sounds.put(word[1].toLowerCase(Locale.ROOT), word[2]);
					step.rename().files.put("sounds/" + word[1] + ".ogg", "sounds/" + word[2] + ".ogg");
				}
				case "move" -> step.rename().files.put(word[1], word[2]);
				case "folder" -> {
					step.rename();
					step.folders.add(new String[] {word[1], word[2]});
				}
				case "event" -> step.events.put(word[1], word[2].equals("-") ? "" : word[2]);
				case "copy" -> step.actions.add(new Copy(texture(word[1]), texture(word[2])));
				case "drop" -> {
					boolean shaped = word.length > 4;
					String when = word.length == 4 ? texture(word[3]) : null;
					step.actions.add(new Drop(word[1], shaped ? Integer.parseInt(word[3]) : 0, shaped ? Integer.parseInt(word[4]) : 0, shaped && word[2].equals("exactly"), when));
				}
				case "mask" -> step.actions.add(new Mask(word[1]));
				case "stale" -> step.stale.add(word[1]);
				case "gone" -> step.gone.add(word[1]);
				case "attach" -> step.actions.add(new Attach(texture(word[1]), Integer.parseInt(word[2]), Integer.parseInt(word[3]), metas.get(word[4])));
				case "crop" -> {
					LegacyShape shape = new LegacyShape.Crop(
						Integer.parseInt(word[3]), Integer.parseInt(word[4]), Integer.parseInt(word[5]), Integer.parseInt(word[6]), Integer.parseInt(word[7]),
						Integer.parseInt(word[8])
					);
					step.actions.add(picture(word, 9, word[1], word[2], shape, metas));
				}
				case "compose" -> {
					parts = new ArrayList<>();
					unitsW = Integer.parseInt(word[5]);
					unitsH = Integer.parseInt(word[6]);
					LegacyShape shape = new LegacyShape.Compose(Integer.parseInt(word[2]), Integer.parseInt(word[3]), unitsW, unitsH, parts);
					step.actions.add(picture(word, 7, word[4], word[1], shape, metas));
				}
				case "part" -> {
					List<LegacyImage.Turn> turns = new ArrayList<>();
					if (word.length > 7) {
						for (String turn : word[7].split(",")) {
							turns.add(LegacyImage.Turn.of(turn));
						}
					}

					LegacyShape.Crop from = new LegacyShape.Crop(
						Integer.parseInt(word[1]), Integer.parseInt(word[2]), Integer.parseInt(word[3]), Integer.parseInt(word[4]), unitsW, unitsH
					);
					parts.add(new LegacyShape.Part(from, Integer.parseInt(word[5]), Integer.parseInt(word[6]), List.copyOf(turns)));
				}
				case "strip" -> {
					int count = Integer.parseInt(word[3]);
					for (int i = 0; i < count; i++) {
						String target = String.format(Locale.ROOT, word[2], i);
						step.actions.add(new Picture(texture(word[1]), texture(target), new LegacyShape.Frame(i, count), 0, Integer.MAX_VALUE, null, null));
					}
				}
				case "lowercase" -> {
					step.flags.add(Flag.LOWERCASE);
					step.actions.add(new Lowercase());
				}
				default -> step.flags.add(Flag.valueOf(word[0].toUpperCase(Locale.ROOT)));
			}
		}

		lines("lang.txt", crc);
		return new LegacyRules(List.copyOf(steps), crc.getValue());
	}

	private static Picture picture(
		final String[] word, final int from, final String source, final String target, final LegacyShape shape, final Map<String, String> metas
	) {
		int min = 0;
		int max = Integer.MAX_VALUE;
		String unless = null;
		String meta = null;
		for (int i = from; i + 1 < word.length; i += 2) {
			switch (word[i]) {
				case "from" -> min = Integer.parseInt(word[i + 1]);
				case "to" -> max = Integer.parseInt(word[i + 1]);
				case "unless" -> unless = texture(word[i + 1]);
				case "meta" -> meta = metas.get(word[i + 1]);
				default -> throw new IllegalStateException(word[i]);
			}
		}

		return new Picture(texture(source), texture(target), shape, min, max, unless, meta);
	}

	private static String texture(final String path) {
		return "textures/" + path + ".png";
	}

	static boolean matches(final String pattern, final String path) {
		int gap = pattern.indexOf('~');
		if (gap < 0) {
			return pattern.equals(path);
		}

		return path.length() >= pattern.length() - 1 && path.startsWith(pattern.substring(0, gap)) && path.endsWith(pattern.substring(gap + 1));
	}
}
