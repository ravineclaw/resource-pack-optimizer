package dev.ravineclaw.rpo;

public final class ChunkGuard {
	private static final String[] REBUILD = {
		"net.minecraft.client.renderer.extract.LevelExtractor"
	};
	private static final String[] HANDOFF = {
		"net.minecraft.client.renderer.LevelRenderer",
		"net.minecraft.client.renderer.ViewArea",
		"net.minecraft.client.renderer.chunk.SectionRenderDispatcher",
		"net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection",
		"net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$CompileTask",
		"net.minecraft.client.renderer.chunk.CompiledSectionMesh",
		"net.minecraft.client.renderer.chunk.ChunkSectionsToRender",
		"net.minecraft.client.renderer.extract.LevelExtractor"
	};

	private ChunkGuard() {
	}

	public static boolean canKeepChunks() {
		return ReuseGuard.untouched("chunk meshes", REBUILD);
	}

	public static boolean canHandOff() {
		return ReuseGuard.untouched("chunk meshes until rebuilt", HANDOFF);
	}
}
