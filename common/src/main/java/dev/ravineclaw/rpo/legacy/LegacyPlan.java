package dev.ravineclaw.rpo.legacy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

public final class LegacyPlan {
	private static final int CODE_VERSION = 1;
	private static final int MAX_FILE = 64 << 20;
	private static final int MAX_TEXT = 8 << 20;

	private final String[] paths;
	private final LegacyEntry[] entries;
	private final Set<String> hidden;
	private final List<String> lost;
	private final LegacyRefs refs;
	private final long id;
	private final Map<String, Boolean> pictures = new ConcurrentHashMap<>();

	LegacyPlan(final TreeMap<String, LegacyEntry> entries, final Set<String> hidden, final List<String> lost, final LegacyRefs refs, final long id) {
		this.paths = entries.keySet().toArray(String[]::new);
		this.entries = entries.values().toArray(LegacyEntry[]::new);
		this.hidden = Set.copyOf(hidden);
		this.lost = List.copyOf(lost);
		this.refs = refs;
		this.id = id;
	}

	public static boolean applies(final int packFormat, final int gameFormat) {
		return packFormat > 0 && packFormat < gameFormat && !LegacyRules.get().between(packFormat, gameFormat).isEmpty();
	}

	public static long id(final int packFormat, final int gameFormat) {
		long id = LegacyRules.get().checksum << 32 ^ (long)CODE_VERSION << 24 ^ (long)packFormat << 12 ^ gameFormat;
		return id * 0x9E3779B97F4A7C15L;
	}

	public static LegacyPlan build(final PackFiles pack, final PackFiles vanilla, final int packFormat, final int gameFormat) {
		return new LegacyPlanner(pack, vanilla, packFormat, gameFormat).build();
	}

	public boolean isEmpty() {
		return this.paths.length == 0 && this.hidden.isEmpty();
	}

	public boolean isComplete() {
		return this.lost.isEmpty();
	}

	public List<String> lost() {
		return this.lost;
	}

	public long id() {
		return this.id;
	}

	public int size() {
		return this.paths.length;
	}

	public boolean hides(final String path) {
		return this.hidden.contains(path);
	}

	public LegacyEntry entry(final String path, final PackFiles pack) {
		int index = Arrays.binarySearch(this.paths, path);
		return index < 0 || !this.usable(this.entries[index], pack) ? null : this.entries[index];
	}

	public void list(final String prefix, final PackFiles pack, final BiConsumer<String, LegacyEntry> output) {
		int index = Arrays.binarySearch(this.paths, prefix);
		for (int i = index < 0 ? -index - 1 : index; i < this.paths.length && this.paths[i].startsWith(prefix); i++) {
			if (this.usable(this.entries[i], pack)) {
				output.accept(this.paths[i], this.entries[i]);
			}
		}
	}

	private boolean usable(final LegacyEntry entry, final PackFiles pack) {
		String picture = entry instanceof LegacyEntry.Drawn drawn ? drawn.source() : entry instanceof LegacyEntry.Made made ? made.picture() : null;
		if (picture == null) {
			return true;
		}

		Boolean known = this.pictures.get(picture);
		if (known == null) {
			try {
				known = this.sheet(picture, pack) != null;
			} catch (RuntimeException e) {
				return false;
			}

			this.pictures.put(picture, known);
		}

		return known;
	}

	public boolean picturesReadable(final PackFiles pack) {
		for (LegacyEntry entry : this.entries) {
			if (!this.usable(entry, pack)) {
				return false;
			}
		}

		return true;
	}

	private LegacyImage sheet(final String source, final PackFiles pack) {
		return LegacySheets.get(this, source, () -> {
			try (InputStream in = new ByteArrayInputStream(pack.read(source, MAX_FILE))) {
				return LegacyPng.read(in);
			}
		});
	}

	public InputStream open(final LegacyEntry entry, final PackFiles pack) throws IOException {
		return switch (entry) {
			case LegacyEntry.Moved moved -> pack.open(moved.source());
			case LegacyEntry.Made made -> new ByteArrayInputStream(made.bytes());
			case LegacyEntry.Text text -> new ByteArrayInputStream(LegacyPlanner.convert(text, pack.read(text.source(), MAX_TEXT), this.refs));
			case LegacyEntry.Drawn drawn -> {
				LegacyImage image = this.sheet(drawn.source(), pack);
				if (image == null) {
					throw new IOException("Can't read " + drawn.source());
				}

				for (LegacyShape shape : drawn.shapes()) {
					image = shape.apply(image);
				}

				yield new ByteArrayInputStream(LegacyPng.write(image));
			}
		};
	}
}
