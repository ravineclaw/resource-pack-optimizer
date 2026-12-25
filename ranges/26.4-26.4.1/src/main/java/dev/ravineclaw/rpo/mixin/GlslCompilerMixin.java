package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import dev.ravineclaw.rpo.SpirvCache;
import java.nio.ByteBuffer;
import java.util.List;
import net.minecraft.client.renderer.ShaderDefines;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GlslCompiler.class)
public abstract class GlslCompilerMixin {
	@WrapMethod(method = "compileToSpv")
	private ByteBuffer rpo$shareIdenticalCompiles(
		final String name,
		final String source,
		final ShaderType type,
		final ShaderDefines shaderDefines,
		final ShaderSource shaderSource,
		final DeviceInfo deviceInfo,
		final Operation<ByteBuffer> original
	) throws Exception {
		if (!SpirvCache.usable()) {
			return original.call(name, source, type, shaderDefines, shaderSource, deviceInfo);
		}

		String flags = deviceInfo.isZZeroToOne() + "|" + deviceInfo.features().shaderDrawParameters() + "|" + deviceInfo.hintsAndWorkarounds().isExplicitDepthRequired();
		return SpirvCache.compile(
			List.of(this, flags), () -> flags, name, source, type, shaderDefines, shaderSource, using -> original.call(name, source, type, shaderDefines, using, deviceInfo)
		);
	}
}
