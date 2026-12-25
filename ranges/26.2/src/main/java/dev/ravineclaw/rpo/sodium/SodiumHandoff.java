package dev.ravineclaw.rpo.sodium;

import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.ravineclaw.rpo.BackgroundReload;
import dev.ravineclaw.rpo.FramePump;
import dev.ravineclaw.rpo.ReloadChanges;
import dev.ravineclaw.rpo.ResourcePackOptimizer;
import dev.ravineclaw.rpo.ReuseGuard;
import dev.ravineclaw.rpo.RpoSettings;
import dev.ravineclaw.rpo.StableAtlas;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.jspecify.annotations.Nullable;

public final class SodiumHandoff {
	private enum State {
		IDLE,
		OFFERED,
		STARTING,
		SWITCHING
	}

	private static final long TIMEOUT_NANOS = 3_000_000_000L;
	private static final long LONGEST_COUNTED_FRAME_NANOS = 100_000_000L;
	private static final long SURROUNDINGS_NANOS = 500_000_000L;
	private static final int IDLE_FRAMES = 4;
	private static final long MANY_HELD_BYTES = 192L << 20;
	private static final long MAX_HELD_BYTES = 512L << 20;
	private static final long BYTES_PER_FRAME = 24L << 20;

	private static final Map<Object, Object> HELD = new IdentityHashMap<>();
	private static final Set<Object> OUTDATED = Collections.newSetFromMap(new IdentityHashMap<>());

	private static State state = State.IDLE;
	private static @Nullable SodiumChunks chunks;
	private static @Nullable Object manager;
	private static @Nullable GpuTexture texture;
	private static @Nullable GpuTextureView view;
	private static boolean requested;
	private static boolean outpaced;
	private static boolean shown;
	private static boolean rebuildWanted;
	private static boolean checked;
	private static @Nullable String refusal;
	private static boolean resultsHooked;
	private static boolean atlasHooked;
	private static boolean sizeHooked;
	private static long startedAt;
	private static long startNanos;
	private static long lastFrame;
	private static long waited;
	private static long strandedSince;
	private static long heldBytes;
	private static long visibleReady;
	private static int idleFrames;
	private static int blank;
	private static int waiting;
	private static @Nullable String switched;
	private static long lastTick;
	private static long lastFrameNanos;
	private static volatile @Nullable String lastResult;
	private static int handoffs;

	private SodiumHandoff() {
	}

	public static boolean offer(final GpuTexture oldTexture, final GpuTextureView oldView) {
		if (state == State.SWITCHING) {
			outpaced = true;
			if (view != null) {
				return false;
			}

			texture = oldTexture;
			view = oldView;
			return true;
		}

		if (state != State.IDLE || !usable()) {
			return false;
		}

		texture = oldTexture;
		view = oldView;
		shown = false;
		state = State.OFFERED;
		return true;
	}

	public static void atlasReplaced() {
		if (state == State.SWITCHING) {
			outpaced = true;
		}
	}

	public static void request(final boolean reload) {
		requested = reload && (state != State.IDLE || ReloadChanges.isUnchanged(ReloadChanges.BLOCK_ATLAS)) && usable();
	}

	public static boolean requested() {
		return requested;
	}

	public static void withdraw() {
		requested = false;
		if (state == State.OFFERED) {
			finish();
		}
	}

	public static boolean active() {
		return state == State.SWITCHING;
	}

	public static boolean busy() {
		return state != State.IDLE || requested || switched != null || !HELD.isEmpty();
	}

	public static boolean offered() {
		return state == State.OFFERED;
	}

	public static boolean shown() {
		return shown;
	}

	public static @Nullable String lastResult() {
		return lastResult;
	}

	public static GpuTextureView atlas(final GpuTextureView current) {
		atlasHooked = true;
		GpuTextureView old = view;
		shown |= old != null;
		return old != null ? old : current;
	}

	public static int atlasWidth(final int current) {
		sizeHooked = true;
		GpuTexture old = texture;
		return old != null ? old.getWidth(0) : current;
	}

	public static int atlasHeight(final int current) {
		GpuTexture old = texture;
		return old != null ? old.getHeight(0) : current;
	}

	public static boolean start(final Object renderer) {
		boolean wanted = requested;
		requested = false;
		SodiumChunks sodium = chunks;
		if (!wanted || sodium == null || !usable()) {
			abort();
			return false;
		}

		try {
			Object current = sodium.manager(renderer);
			if (current == null || state == State.SWITCHING && current != manager || !sodium.sameRenderDistance(renderer)) {
				abort();
				return false;
			}

			state = State.STARTING;
			long begun = System.nanoTime();
			dropHeld();
			sodium.restartWorkers(current);
			sodium.rebuildAll(current, OUTDATED::add);
			sodium.continueFrame(renderer);
			manager = current;
			startedAt = System.nanoTime();
			startNanos = startedAt - begun;
			lastFrame = startedAt;
			waited = 0L;
			visibleReady = 0L;
			idleFrames = 0;
			blank = 0;
			outpaced = false;
			state = State.SWITCHING;
			return true;
		} catch (Throwable t) {
			fail(t);
			finish();
			return false;
		}
	}

	@SuppressWarnings("unchecked")
	public static <T> ArrayList<T> collected(final Object source, final ArrayList<T> results) {
		resultsHooked = true;
		SodiumChunks sodium = chunks;
		if (state != State.SWITCHING && HELD.isEmpty() || source != manager || sodium == null) {
			return results;
		}

		try {
			return (ArrayList<T>)(state == State.SWITCHING ? frame(sodium, (ArrayList<Object>)results) : releaseMore(sodium, (ArrayList<Object>)results));
		} catch (Throwable t) {
			for (Object output : results) {
				if (HELD.get(sodium.section(output)) != output) {
					destroyQuietly(sodium, output);
				}
			}

			fail(t);
			state = State.OFFERED;
			rebuildWanted = true;
			return new ArrayList<>();
		}
	}

	private static ArrayList<Object> frame(final SodiumChunks sodium, final ArrayList<Object> results) {
		ArrayList<Object> passed = new ArrayList<>();
		for (Object output : results) {
			Object section = sodium.section(output);
			if (sodium.isBuild(output) && !sodium.isRemoved(section) && (sodium.hasMesh(output) || OUTDATED.contains(section) || HELD.containsKey(section))) {
				hold(sodium, section, output);
			} else {
				passed.add(output);
			}
		}

		long now = System.nanoTime();
		waited += Math.min(now - lastFrame, LONGEST_COUNTED_FRAME_NANOS);
		lastFrame = now;
		int[] counts = new int[2];
		sodium.forEachVisible(manager, section -> {
			if (OUTDATED.contains(section) && !HELD.containsKey(section)) {
				counts[0]++;
			}

			if (!sodium.isDrawn(section)) {
				counts[1]++;
			}
		});
		waiting = counts[0];
		blank = Math.max(blank, counts[1]);
		sodium.keepWorking(manager);
		idleFrames = results.isEmpty() && sodium.isIdle(manager) ? idleFrames + 1 : 0;
		if (waiting == 0 && visibleReady == 0L) {
			visibleReady = waited;
		}

		return !outpaced && isReady() ? commit(sodium, passed) : passed;
	}

	private static boolean isReady() {
		if (waited >= TIMEOUT_NANOS || heldBytes >= MAX_HELD_BYTES) {
			return true;
		}

		return waiting == 0 && (idleFrames >= IDLE_FRAMES || waited - visibleReady >= SURROUNDINGS_NANOS || heldBytes >= MANY_HELD_BYTES);
	}

	private static void hold(final SodiumChunks sodium, final Object section, final Object output) {
		Object previous = HELD.get(section);
		if (previous != null && sodium.submitted(previous) >= sodium.submitted(output)) {
			sodium.destroy(output);
			return;
		}

		long bytes = sodium.bytes(output);
		HELD.put(section, output);
		heldBytes += bytes;
		if (previous != null) {
			heldBytes -= sodium.bytes(previous);
			sodium.destroy(previous);
		}
	}

	private static ArrayList<Object> commit(final SodiumChunks sodium, final ArrayList<Object> passed) {
		Set<Object> visible = Collections.newSetFromMap(new IdentityHashMap<>());
		sodium.forEachVisible(manager, visible::add);
		List<Object> outdated = new ArrayList<>();
		int unfinished = 0;
		for (Object section : OUTDATED) {
			boolean held = HELD.containsKey(section);
			if (!sodium.isRemoved(section) && !(held && visible.contains(section))) {
				outdated.add(section);
				unfinished += held ? 0 : 1;
			}
		}

		sodium.empty(outdated);
		switched = String.format(
			"#%d: started in %.1f ms, %d sections held (%.1f MiB), visible ones ready after %d ms, switched after %d ms%s, %d not rebuilt yet, at most %d visible sections without a mesh",
			++handoffs,
			startNanos / 1.0E6,
			HELD.size(),
			heldBytes / 1048576.0,
			visibleReady / 1_000_000L,
			(System.nanoTime() - startedAt) / 1_000_000L,
			waiting > 0 ? " (gave up waiting, " + waiting + " visible left)" : "",
			unfinished,
			blank
		);
		OUTDATED.clear();
		finish();
		for (Object section : visible) {
			Object output = HELD.remove(section);
			if (output != null) {
				release(sodium, section, output, passed);
			}
		}

		return releaseMore(sodium, passed);
	}

	private static ArrayList<Object> releaseMore(final SodiumChunks sodium, final ArrayList<Object> passed) {
		long bytes = 0L;
		for (Object output : passed) {
			bytes += sodium.bytes(output);
		}

		Iterator<Map.Entry<Object, Object>> held = HELD.entrySet().iterator();
		while (held.hasNext() && bytes < BYTES_PER_FRAME) {
			Map.Entry<Object, Object> entry = held.next();
			Object section = entry.getKey();
			Object output = entry.getValue();
			held.remove();
			bytes += sodium.bytes(output);
			release(sodium, section, output, passed);
		}

		if (HELD.isEmpty()) {
			heldBytes = 0L;
			manager = null;
		}

		return passed;
	}

	private static void release(final SodiumChunks sodium, final Object section, final Object output, final ArrayList<Object> passed) {
		if (!sodium.isRemoved(section) && !sodium.isBuilt(section)) {
			sodium.rebuildAgain(section);
		}

		passed.add(output);
	}

	public static void destroyed(final Object source) {
		if (state == State.OFFERED || source == manager) {
			abort();
		}
	}

	public static void abort() {
		requested = false;
		rebuildWanted = false;
		if (state == State.IDLE && HELD.isEmpty()) {
			return;
		}

		if (state == State.SWITCHING) {
			lastResult = "#" + ++handoffs + ": aborted";
		}

		dropHeld();
		finish();
	}

	public static void tick() {
		long now = System.nanoTime();
		if (switched != null) {
			lastResult = String.format("%s, switch frame %.1f ms after one of %.1f ms", switched, (now - lastTick) / 1.0E6, lastFrameNanos / 1.0E6);
			ResourcePackOptimizer.LOGGER.debug("Chunk mesh handoff: {}", lastResult);
			switched = null;
		}

		lastFrameNanos = now - lastTick;
		lastTick = now;
		if (state == State.IDLE) {
			strandedSince = 0L;
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			abort();
			return;
		}

		boolean reloading = BackgroundReload.current() != null || minecraft.gui.overlay() instanceof LoadingOverlay;
		if (requested || reloading || state == State.SWITCHING && !outpaced) {
			strandedSince = 0L;
		} else if (strandedSince == 0L) {
			strandedSince = now;
		} else if (now - strandedSince > TIMEOUT_NANOS) {
			strandedSince = 0L;
			rebuildWanted = true;
		}

		if (rebuildWanted) {
			rebuildWanted = false;
			minecraft.levelExtractor.allChanged();
		}
	}

	public static @Nullable SodiumChunks chunks() {
		return chunks != null || SodiumShape.problem() != null ? chunks : new Sodium09();
	}

	private static boolean usable() {
		if (!RpoSettings.active() || Minecraft.getInstance().level == null) {
			return false;
		}

		if (!checked) {
			checked = true;
			String problem = SodiumShape.problem();
			if (problem != null) {
				return refuse(problem);
			}

			chunks = new Sodium09();
		}

		SodiumChunks sodium = chunks;
		if (sodium == null) {
			return false;
		}

		try {
			Object renderer = sodium.renderer();
			if (renderer == null || !sodium.hooked(renderer) || !resultsHooked || !atlasHooked || !sizeHooked) {
				return refuse("its chunk renderer isn't hooked completely");
			}
		} catch (RuntimeException | LinkageError e) {
			return refuse("its chunk renderer isn't hooked completely");
		}

		if (shaderPackInUse()) {
			return refuse("a shader pack is in use");
		}

		return ReuseGuard.untouched("chunk meshes until rebuilt", sodium.classes());
	}

	private static boolean refuse(final String reason) {
		if (!reason.equals(refusal)) {
			refusal = reason;
			ResourcePackOptimizer.LOGGER.info("Sodium rebuilds chunks the normal way after texture changes: {}", reason);
		}

		return false;
	}

	private static boolean shaderPackInUse() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) {
			return false;
		}

		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			return !(api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null)) instanceof Boolean used) || used;
		} catch (ReflectiveOperationException | LinkageError e) {
			return true;
		}
	}

	private static void fail(final Throwable t) {
		ResourcePackOptimizer.LOGGER.warn("Couldn't keep Sodium's chunks until they are rebuilt, rebuilding them the normal way from now on", t);
		requested = false;
		dropHeld();
		chunks = null;
	}

	private static void dropHeld() {
		manager = null;
		SodiumChunks sodium = chunks;
		if (sodium != null) {
			for (Object output : HELD.values()) {
				destroyQuietly(sodium, output);
			}
		}

		HELD.clear();
		OUTDATED.clear();
		heldBytes = 0L;
	}

	private static void destroyQuietly(final SodiumChunks sodium, final Object output) {
		try {
			sodium.destroy(output);
		} catch (RuntimeException e) {
			ResourcePackOptimizer.LOGGER.debug("Couldn't free a held chunk mesh", e);
		}
	}

	private static void finish() {
		List<AutoCloseable> old = new ArrayList<>(2);
		if (view != null) {
			old.add(view);
		}

		if (texture != null) {
			old.add(texture);
		}

		view = null;
		texture = null;
		outpaced = false;
		state = State.IDLE;
		FramePump.closeLater(old);
		StableAtlas.meshesRebuilt();
	}
}
