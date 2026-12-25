package dev.ravineclaw.rpo;

public final class ChunkGuard {
	private static final String[] REBUILD = {
		"net.minecraft.client.renderer.LevelRenderer"
	};
	private static final String[] HANDOFF = {
		"net.minecraft.client.renderer.LevelRenderer",
		"net.minecraft.client.renderer.ViewArea",
		"net.minecraft.client.renderer.chunk.SectionRenderDispatcher",
		"net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection",
		"net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$RebuildTask",
		"net.minecraft.client.renderer.chunk.CompiledSectionMesh",
		"net.minecraft.client.renderer.chunk.ChunkSectionsToRender"
	};

	private ChunkGuard() {
	}

	public static boolean canKeepChunks() {
		return ReuseGuard.untouched("chunk meshes", REBUILD);
	}

	public static boolean canHandOff() {
		return ReuseGuard.wholeClassesUntouched("chunk meshes until rebuilt", HANDOFF);
	}
}
