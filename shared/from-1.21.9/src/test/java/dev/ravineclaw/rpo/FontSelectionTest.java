package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.common.collect.Lists;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class FontSelectionTest {
	private record Letters(String letters, float width) implements GlyphProvider {
		@Override
		public UnbakedGlyph getGlyph(final int codepoint) {
			if (this.letters.indexOf(codepoint) < 0) {
				return null;
			}

			return new UnbakedGlyph() {
				@Override
				public GlyphInfo info() {
					return GlyphInfo.simple(Letters.this.width);
				}

				@Override
				public BakedGlyph bake(final UnbakedGlyph.Stitcher stitcher) {
					return stitcher.getMissing();
				}
			};
		}

		@Override
		public IntSet getSupportedGlyphs() {
			return new IntOpenHashSet(this.letters.chars().toArray());
		}
	}

	@AfterEach
	void forget() {
		FontSelection.clear();
	}

	@Test
	void preparedSelectionIsWhatTheGameWouldChoose() {
		GlyphProvider.Conditional hidden = new GlyphProvider.Conditional(new Letters("ab", 3.0F), FontOption.Filter.ALWAYS_PASS);
		GlyphProvider.Conditional wide = new GlyphProvider.Conditional(new Letters("abc", 7.5F), FontOption.Filter.ALWAYS_PASS);
		GlyphProvider.Conditional unicode = new GlyphProvider.Conditional(new Letters("abcd", 9.0F), new FontOption.Filter(Map.of(FontOption.UNIFORM, true)));
		List<GlyphProvider.Conditional> loaded = new ArrayList<>(List.of(hidden, wide, unicode));
		for (Set<FontOption> options : List.of(EnumSet.noneOf(FontOption.class), EnumSet.of(FontOption.UNIFORM))) {
			FontSelection.clear();
			FontSelection.Selection expected = ((FontSelection.Source)new FontSet(null)).rpo$select(Lists.reverse(loaded), options);
			FontSelection.prepare(loaded, options);
			FontSelection.Selection prepared = FontSelection.find(Lists.reverse(loaded), options);
			assertNotNull(prepared);
			assertEquals(expected, prepared);
			assertEquals(expected, ((FontSelection.Source)new FontSet(null)).rpo$select(Lists.reverse(loaded), options));
		}
	}

	@Test
	void otherOptionsOrProvidersAreNotServed() {
		GlyphProvider.Conditional letters = new GlyphProvider.Conditional(new Letters("ab", 3.0F), FontOption.Filter.ALWAYS_PASS);
		GlyphProvider.Conditional more = new GlyphProvider.Conditional(new Letters("abc", 3.0F), FontOption.Filter.ALWAYS_PASS);
		FontSelection.prepare(List.of(letters), EnumSet.noneOf(FontOption.class));
		assertNull(FontSelection.find(List.of(letters), EnumSet.of(FontOption.UNIFORM)));
		assertNull(FontSelection.find(List.of(more), EnumSet.noneOf(FontOption.class)));
	}
}
