package dev.ravineclaw.rpo.mixin;

import dev.ravineclaw.rpo.TerrainHandoff;
import java.util.Arrays;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ViewArea.class)
public abstract class ViewAreaMixin implements TerrainHandoff.Area {
	@Shadow
	public SectionRenderDispatcher.RenderSection[] sections;

	@Override
	public Iterable<SectionRenderDispatcher.RenderSection> rpo$sections() {
		return Arrays.asList(this.sections);
	}
}
