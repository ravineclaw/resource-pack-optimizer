package dev.ravineclaw.rpo;

import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.minecraft.client.renderer.ShaderDefines;
import org.lwjgl.system.MemoryUtil;

public final class SpirvCache {
	private static final String[] CLASSES = {
		"com.mojang.blaze3d.pipeline.GlslCompiler",
		"com.mojang.renderpearl.frontend.shaders.SPIRVModule"
	};
	private static final List<Holder> CACHE = new ArrayList<>();
	private static final AtomicInteger COMPILED = new AtomicInteger();
	private static final AtomicInteger SHARED = new AtomicInteger();
	private static final AtomicInteger VERIFIED = new AtomicInteger();
	private static final AtomicInteger DIFFERENT = new AtomicInteger();

	private SpirvCache() {
	}

	public interface Compile {
		ByteBuffer call(ShaderSource source) throws Exception;
	}

	private record Holder(WeakReference<ShaderSource> source, Map<Key, CompletableFuture<byte[]>> compiled) {
	}

	private record Key(Object compiler, String name, String source, ShaderType type, ShaderDefines defines) {
	}

	public static boolean usable() {
		return RpoSettings.active() && ReuseGuard.untouched("compiled shaders", CLASSES);
	}

	public static ByteBuffer compile(
		final Object compiler,
		final Supplier<String> flags,
		final String name,
		final String source,
		final ShaderType type,
		final ShaderDefines defines,
		final ShaderSource shaderSource,
		final Compile original
	) throws Exception {
		Map<Key, CompletableFuture<byte[]>> compiled = compiledFor(shaderSource);

		Key key = new Key(compiler, name, source, type, defines);
		CompletableFuture<byte[]> mine = new CompletableFuture<>();
		CompletableFuture<byte[]> existing = compiled.putIfAbsent(key, mine);
		if (existing != null) {
			byte[] bytes;
			try {
				bytes = existing.join();
			} catch (CompletionException e) {
				return original.call(shaderSource);
			}

			SHARED.incrementAndGet();
			return copy(bytes);
		}

		SpirvDiskCache.Lookup lookup = null;
		try {
			lookup = SpirvDiskCache.lookup(flags.get(), name, source, type, defines);
			byte[] stored = SpirvDiskCache.find(lookup, shaderSource);
			if (stored != null && ReloadTimeline.ENABLED) {
				ByteBuffer fresh = original.call(shaderSource);
				byte[] bytes = bytes(fresh);
				MemoryUtil.memFree(fresh);
				(Arrays.equals(bytes, stored) ? VERIFIED : DIFFERENT).incrementAndGet();
			}

			if (stored != null) {
				mine.complete(stored);
				return copy(stored);
			}
		} catch (RuntimeException e) {
			lookup = null;
		}

		ByteBuffer spv;
		try {
			SpirvDiskCache.Recorder recorder = lookup != null ? new SpirvDiskCache.Recorder(shaderSource) : null;
			spv = original.call(recorder != null ? recorder : shaderSource);
			byte[] bytes = bytes(spv);
			mine.complete(bytes);
			if (recorder != null) {
				SpirvDiskCache.store(lookup, recorder.includes(), bytes);
			}
		} catch (Throwable t) {
			compiled.remove(key, mine);
			mine.completeExceptionally(t);
			throw t;
		}

		COMPILED.incrementAndGet();
		return spv;
	}

	private static byte[] bytes(final ByteBuffer spv) {
		byte[] bytes = new byte[spv.remaining()];
		spv.get(spv.position(), bytes);
		return bytes;
	}

	private static ByteBuffer copy(final byte[] bytes) {
		return MemoryUtil.memAlloc(bytes.length).put(0, bytes);
	}

	private static Map<Key, CompletableFuture<byte[]>> compiledFor(final ShaderSource shaderSource) {
		synchronized (CACHE) {
			CACHE.removeIf(holder -> holder.source().get() == null);
			for (Holder holder : CACHE) {
				if (holder.source().get() == shaderSource) {
					return holder.compiled();
				}
			}

			Holder holder = new Holder(new WeakReference<>(shaderSource), new ConcurrentHashMap<>());
			CACHE.add(holder);
			return holder.compiled();
		}
	}

	public static String stats() {
		return COMPILED.get() + " compiled, " + SHARED.get() + " shared, " + SpirvDiskCache.hits() + " from disk" + (VERIFIED.get() + DIFFERENT.get() > 0 ? " (" + VERIFIED.get() + " identical to a fresh compile, " + DIFFERENT.get() + " different)" : "");
	}

	public static void clear() {
		synchronized (CACHE) {
			CACHE.clear();
		}
	}
}
