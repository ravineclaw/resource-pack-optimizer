package dev.ravineclaw.rpo.mixin;

import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SectionRenderDispatcher.RenderSection.class)
public interface SectionTasksInvoker {
	@Invoker("cancelTasks")
	void rpo$cancelTasks();
}
