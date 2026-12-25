package dev.ravineclaw.rpo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Optional;
import java.util.function.Supplier;

final class AtlasPasses {
	private AtlasPasses() {
	}

	static boolean isLoaded(final RenderPipeline pipeline) {
		return RenderSystem.getCompiledPipelineNullable(pipeline) != null;
	}

	static RenderPass open(final CommandEncoder encoder, final Supplier<String> label, final GpuTextureView view) {
		return encoder.createRenderPass(label, view, Optional.empty());
	}
}
