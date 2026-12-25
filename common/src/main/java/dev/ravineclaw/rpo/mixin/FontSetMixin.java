package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.font.GlyphProvider;
import dev.ravineclaw.rpo.FontSelection;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(FontSet.class)
public abstract class FontSetMixin implements FontSelection.Source {
	@Shadow
	@Final
	private Int2ObjectMap<IntList> glyphsByWidth;

	@Shadow
	protected abstract List<GlyphProvider> selectProviders(List<GlyphProvider.Conditional> providers, Set<FontOption> options);

	@Override
	public FontSelection.Selection rpo$select(final List<GlyphProvider.Conditional> providers, final Set<FontOption> options) {
		return new FontSelection.Selection(this.selectProviders(providers, options), this.glyphsByWidth);
	}

	@WrapMethod(method = "selectProviders")
	private List<GlyphProvider> rpo$usePrepared(
		final List<GlyphProvider.Conditional> providers, final Set<FontOption> options, final Operation<List<GlyphProvider>> original
	) {
		FontSelection.Selection prepared = FontSelection.find(providers, options);
		if (prepared == null) {
			return original.call(providers, options);
		}

		this.glyphsByWidth.putAll(prepared.glyphsByWidth());
		return prepared.providers();
	}
}
