package dev.ravineclaw.rpo;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.function.Supplier;
import net.minecraft.client.renderer.RenderPassLayouts;

final class AtlasPasses {
	private AtlasPasses() {
	}

	static boolean isLoaded(final RenderPipeline pipeline) {
		return RenderSystem.getCompiledPipelineNullable(pipeline, RenderPassLayouts.COLOR_ONLY.subpass(0)) != null;
	}

	static RenderPass open(final CommandEncoder encoder, final Supplier<String> label, final GpuTextureView view) {
		return encoder.createRenderPass(label, RenderPassLayouts.COLOR_ONLY, view);
	}
}
