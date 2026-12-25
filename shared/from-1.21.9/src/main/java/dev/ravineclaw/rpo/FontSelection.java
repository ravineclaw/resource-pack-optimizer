package dev.ravineclaw.rpo;

import com.google.common.collect.Lists;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.jspecify.annotations.Nullable;

public final class FontSelection {
	public record Selection(List<GlyphProvider> providers, Int2ObjectMap<IntList> glyphsByWidth) {
	}

	private record Key(List<GlyphProvider.Conditional> providers, Set<FontOption> options) {
	}

	public interface Source {
		Selection rpo$select(List<GlyphProvider.Conditional> providers, Set<FontOption> options);
	}

	private static final Map<Key, Selection> PREPARED = new ConcurrentHashMap<>();

	private FontSelection() {
	}

	public static void prepare(final List<GlyphProvider.Conditional> loaded, final Set<FontOption> options) {
		if (!RpoSettings.active()) {
			return;
		}

		try {
			List<GlyphProvider.Conditional> providers = List.copyOf(Lists.reverse(loaded));
			Set<FontOption> chosen = Set.copyOf(options);
			PREPARED.put(new Key(providers, chosen), ((Source)new FontSet(null)).rpo$select(providers, chosen));
		} catch (RuntimeException | LinkageError e) {
			ResourcePackOptimizer.LOGGER.debug("Couldn't prepare a font ahead of time", e);
		}
	}

	public static @Nullable Selection find(final List<GlyphProvider.Conditional> providers, final Set<FontOption> options) {
		return PREPARED.isEmpty() ? null : PREPARED.get(new Key(providers, options));
	}

	public static void clear() {
		PREPARED.clear();
	}
}
