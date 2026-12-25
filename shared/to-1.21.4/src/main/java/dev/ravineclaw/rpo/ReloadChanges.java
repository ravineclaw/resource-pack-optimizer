package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.sodium.SodiumSprites;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.PreparableReloadListener;

public final class ReloadChanges {
	public static final String BLOCK_ATLAS = "atlas:minecraft:textures/atlas/blocks.png";
	public static final String MODELS = "models";
<<<<<<< mine
	private static final Set<String> MESH_INPUTS = Set.of(BLOCK_ATLAS, MODELS, "colormap:grass", "colormap:foliage");
=======
	private static final Set<String> COLOR_MAPS = Set.of("colormap:grass", "colormap:foliage", "colormap:dry_foliage");

	private static final List<String> HARMLESS_LISTENERS = List.of(
		"dev.isxander.yacl3.gui.image.YACLImageReloadListener",
		"net.uku3lig.ukulib.config.ConfigManagerReloader",
		"net.raphimc.immediatelyfast.feature.sign_text_buffering.SignTextCache"
	);
>>>>>>> v1.5-26.2

	private static final Set<String> UNCHANGED = ConcurrentHashMap.newKeySet();
	private static volatile boolean onlyVanillaListeners;
	private static volatile boolean leftovers;
	private static boolean running;
	private static boolean meshesOutdated;
	private static boolean chunksKept;
	private static final ThreadLocal<Boolean> FINISHING = ThreadLocal.withInitial(() -> Boolean.FALSE);

	private ReloadChanges() {
	}

	public static void failed() {
		InputRecording.reloadFailed();
		leftovers = true;
	}

	public static void begin(final List<PreparableReloadListener> listeners) {
		if (leftovers) {
			leftovers = InputRecording.isRecovering();
			AtlasBuilder.clear();
			AtlasStaging.discardAll();
		}

		UNCHANGED.clear();
		meshesOutdated |= running;
		running = true;
		chunksKept = false;
		BlockTextures.beginReload();
		MeshFootprint.beginReload();
		ReloadOrigin.beginReload();
		boolean vanilla = true;
		for (PreparableReloadListener listener : listeners) {
			String name = listener.getClass().getName();
			vanilla &= name.startsWith("net.minecraft.") || HARMLESS_LISTENERS.stream().anyMatch(name::startsWith);
		}

		onlyVanillaListeners = vanilla;
	}

	public static void unchanged(final String what) {
		UNCHANGED.add(what);
	}

	public static boolean isUnchanged(final String what) {
		return UNCHANGED.contains(what);
	}

	public static void finishReload(final Runnable finish) {
		FINISHING.set(Boolean.TRUE);
		try {
			finish.run();
			running = false;
			meshesOutdated = false;
			if (RpoSettings.active() && Minecraft.getInstance().getModelManager() instanceof ParsedModels.Holder models) {
				MeshFootprint.reloadFinished(models.rpo$parsedModels());
			}
		} finally {
			FINISHING.set(Boolean.FALSE);
		}
	}

	public static boolean isFinishingReload() {
		return FINISHING.get();
	}

	public static boolean meshInputsUnchanged() {
		if (!onlyVanillaListeners || meshesOutdated || ReloadOrigin.everything() || !UNCHANGED.containsAll(COLOR_MAPS)) {
			return false;
		}

		return isUnchanged(BLOCK_ATLAS) && isUnchanged(MODELS) || SodiumSprites.ready() && MeshFootprint.unchanged();
	}

	public static void chunksKept() {
		chunksKept = true;
	}

	public static boolean wereChunksKept() {
		return chunksKept;
	}
}
