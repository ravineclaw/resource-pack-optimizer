package dev.ravineclaw.rpo.legacy;

import java.io.IOException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public final class LegacySheets {
	private static final long MAX_PIXELS = 12L << 20;
	private static final Map<Key, Slot> SLOTS = new LinkedHashMap<>(16, 0.75F, true);
	private static long pixels;

	private LegacySheets() {
	}

	private record Key(LegacyPlan plan, String source) {
	}

	private static final class Slot {
		private LegacyImage image;
		private boolean read;
		private boolean counted;
	}

	interface Reader {
		LegacyImage read() throws IOException;
	}

	static LegacyImage get(final LegacyPlan plan, final String source, final Reader reader) {
		Key key = new Key(plan, source);
		Slot slot;
		synchronized (SLOTS) {
			slot = SLOTS.computeIfAbsent(key, k -> new Slot());
		}

		LegacyImage image;
		synchronized (slot) {
			if (!slot.read) {
				try {
					slot.image = reader.read();
				} catch (IOException e) {
					slot.image = null;
				}

				slot.read = true;
			}

			image = slot.image;
		}

		synchronized (SLOTS) {
			if (image == null) {
				SLOTS.remove(key, slot);
			} else if (!slot.counted && SLOTS.get(key) == slot) {
				slot.counted = true;
				pixels += image.pixels.length;
				trim(key);
			}
		}

		return image;
	}

	private static void trim(final Key keep) {
		Iterator<Map.Entry<Key, Slot>> all = SLOTS.entrySet().iterator();
		while (pixels > MAX_PIXELS && all.hasNext()) {
			Map.Entry<Key, Slot> oldest = all.next();
			if (oldest.getValue().counted && !oldest.getKey().equals(keep)) {
				pixels -= oldest.getValue().image.pixels.length;
				all.remove();
			}
		}
	}

	public static void clear() {
		synchronized (SLOTS) {
			SLOTS.clear();
			pixels = 0L;
		}
	}
}
