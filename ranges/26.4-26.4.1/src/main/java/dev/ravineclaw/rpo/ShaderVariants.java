package dev.ravineclaw.rpo;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.OptionsRenderState;

public final class ShaderVariants {
	private ShaderVariants() {
	}

	public static Set<?> wanted() {
		OptionsRenderState options = new OptionsRenderState();
		Minecraft.getInstance().options.extractRenderState(options);
		ShaderManager.PipelineCompilationContext context = new ShaderManager.PipelineCompilationContext(options, RenderSystem.isMultidrawIndirectAvailable());
		return RenderPipelines.dynamicPipelinesToPrecompile(context).collect(Collectors.toUnmodifiableSet());
	}
}
