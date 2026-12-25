package dev.ravineclaw.rpo.legacy;

import java.util.List;
import java.util.Map;

public sealed interface LegacyEntry {
	List<String> sources();

	record Moved(String source) implements LegacyEntry {
		@Override
		public List<String> sources() {
			return List.of(this.source);
		}
	}

	record Drawn(String source, List<LegacyShape> shapes) implements LegacyEntry {
		@Override
		public List<String> sources() {
			return List.of(this.source);
		}
	}

	record Text(String source, LegacyJson.Kind kind, Map<String, String> textures) implements LegacyEntry {
		@Override
		public List<String> sources() {
			return List.of(this.source);
		}
	}

	record Made(byte[] bytes, List<String> sources, String picture) implements LegacyEntry {
	}
}
