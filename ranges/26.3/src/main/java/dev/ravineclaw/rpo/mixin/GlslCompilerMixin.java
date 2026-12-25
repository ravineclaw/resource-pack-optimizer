package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.backend.api.SpvModule;
import com.mojang.renderpearl.frontend.shaders.GlslCompiler;
import com.mojang.renderpearl.frontend.shaders.SPIRVModule;
import dev.ravineclaw.rpo.SpirvCache;
import net.minecraft.client.renderer.ShaderDefines;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GlslCompiler.class)
public abstract class GlslCompilerMixin {
	@Shadow
	@Final
	private boolean isZeroToOne;
	@Shadow
	@Final
	private boolean shaderDrawParameters;

	@WrapMethod(method = "compileToSpv")
	private SpvModule rpo$shareIdenticalCompiles(
		final String name,
		final String source,
		final ShaderType type,
		final ShaderDefines shaderDefines,
		final ShaderSource shaderSource,
		final Operation<SpvModule> original
	) throws Exception {
		if (!SpirvCache.usable()) {
			return original.call(name, source, type, shaderDefines, shaderSource);
		}

		return new SPIRVModule(
			SpirvCache.compile(this, this::rpo$flags, name, source, type, shaderDefines, shaderSource, using -> original.call(name, source, type, shaderDefines, using).spv()), type
		);
	}

	@Unique
	private String rpo$flags() {
		return this.isZeroToOne + "|" + this.shaderDrawParameters + "|" + RenderSystem.getDevice().getDeviceInfo().hintsAndWorkarounds().isExplicitDepthRequired();
	}
}
