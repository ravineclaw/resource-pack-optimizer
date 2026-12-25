package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.legacy.LegacyEntry;
import dev.ravineclaw.rpo.legacy.LegacyPlan;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.TreeMap;
import java.util.zip.CRC32C;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

record LegacySource(WeakReference<LegacyPackResources> pack, PackFingerprints.Source files) implements PackFingerprints.Source {
	@Override
	public void append(final PackType type, final Identifier id, final String path, final LongArrayList out) {
		LegacyPackResources pack = this.pack.get();
		if (pack == null) {
			out.add(PackFingerprints.UNKNOWN);
			return;
		}

		LegacyPlan plan = type == PackType.CLIENT_RESOURCES ? pack.plan() : null;
		LegacyEntry entry = plan == null ? null : plan.entry(path, pack.files());
		if (entry != null) {
			this.append(plan, entry, type, id, path, out);
		} else if (plan != null && plan.hides(path)) {
			out.add(PackFingerprints.ABSENT);
		} else {
			this.files.append(type, id, path, out);
		}
	}

	private void append(final LegacyPlan plan, final LegacyEntry entry, final PackType type, final Identifier id, final String path, final LongArrayList out) {
		String recipe = switch (entry) {
			case LegacyEntry.Moved ignored -> "";
			case LegacyEntry.Drawn drawn -> path + "<" + drawn.source();
			case LegacyEntry.Text text -> path + "<" + text.source() + new TreeMap<>(text.textures());
			case LegacyEntry.Made made -> new String(made.bytes(), StandardCharsets.UTF_8);
		};
		if (!(entry instanceof LegacyEntry.Made)) {
			this.files.append(type, id, entry.sources().getFirst(), out);
		}

		CRC32C check = new CRC32C();
		check.update(recipe.getBytes(StandardCharsets.UTF_8));
		out.add(PackFingerprints.hashMix(plan.id() ^ check.getValue(), PackFingerprints.hashString(recipe)) & Long.MAX_VALUE);
	}

	@Override
	public long version(final PackType type) {
		LegacyPackResources pack = this.pack.get();
		long version = this.files.version(type);
		return pack == null || version == PackFingerprints.UNKNOWN
			? PackFingerprints.UNKNOWN
			: PackFingerprints.hashMix(version, LegacyPlan.id(pack.info().format(), pack.info().gameFormat()));
	}
}
