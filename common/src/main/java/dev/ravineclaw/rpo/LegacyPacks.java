package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.legacy.LegacyPlan;
import dev.ravineclaw.rpo.legacy.LegacySheets;
import dev.ravineclaw.rpo.legacy.PackFiles;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jspecify.annotations.Nullable;

public final class LegacyPacks {
	private static final int KEPT_PLANS = 12;
	private static final Map<Long, SoftReference<LegacyPlan>> PLANS = new LinkedHashMap<>(16, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(final Map.Entry<Long, SoftReference<LegacyPlan>> eldest) {
			return this.size() > KEPT_PLANS;
		}
	};
	private static final PackFiles VANILLA = new PackFiles() {
		private @Nullable IoSupplier<InputStream> file(final String name) {
			int slash = name.indexOf('/');
			Identifier id = slash < 0 ? null : Identifier.tryBuild(name.substring(0, slash), name.substring(slash + 1));
			return id == null ? null : PackOpening.vanilla(id);
		}

		@Override
		public Collection<String> names() {
			return List.of();
		}

		@Override
		public boolean has(final String name) {
			return this.file(name) != null;
		}

		@Override
		public InputStream open(final String name) throws IOException {
			IoSupplier<InputStream> file = this.file(name);
			if (file == null) {
				throw new FileNotFoundException(name);
			}

			return file.get();
		}
	};

	private LegacyPacks() {
	}

	public static @Nullable LegacyInfo info(final PackLocationInfo location, final Pack.Metadata metadata) {
		if (!RpoSettings.requested() || location.source() == PackSource.SERVER) {
			return null;
		}

		LegacyInfo info = ((LegacyInfo.Holder)(Object)metadata).rpo$legacy();
		return info != null && LegacyPlan.applies(info.format(), info.gameFormat()) ? info : null;
	}

	public static PackResources open(final Pack.ResourcesSupplier supplier, final PackLocationInfo location, final Pack.Metadata metadata, final PackResources opened) {
		LegacyInfo info = info(location, metadata);
		if (info == null) {
			return opened;
		}

		PackResources layered = opened;
		try {
			if (!info.overlays().equals(metadata.overlays())) {
				PackResources wanted = PackOpening.full(
					supplier, location, new Pack.Metadata(metadata.description(), metadata.compatibility(), metadata.requestedFeatures(), info.overlays())
				);
				if (wanted == null) {
					return opened;
				}

				layered = wanted;
			}

			LegacyPackFiles files = LegacyPackFiles.of(layered);
			if (files != null) {
				return new LegacyPackResources(layered, opened, info, files);
			}
		} catch (RuntimeException e) {
			ResourcePackOptimizer.LOGGER.warn("Can't translate older pack {}, loading it as it is", location.id(), e);
		}

		if (layered != opened) {
			layered.close();
		}

		return opened;
	}

	static @Nullable LegacyPlan plan(final LegacyPackResources pack) {
		LegacyInfo info = pack.info();
		long version = PackFingerprints.version(pack.pack(), PackType.CLIENT_RESOURCES);
		long key = PackFingerprints.hashMix(version, LegacyPlan.id(info.format(), info.gameFormat()));
		if (version != PackFingerprints.UNKNOWN) {
			synchronized (PLANS) {
				SoftReference<LegacyPlan> known = PLANS.get(key);
				LegacyPlan plan = known == null ? null : known.get();
				if (plan != null) {
					return plan.isEmpty() ? null : plan;
				}
			}
		}

		LegacyPlan plan;
		long start = System.nanoTime();
		try {
			plan = LegacyPlan.build(pack.files(), VANILLA, info.format(), info.gameFormat());
		} catch (RuntimeException | StackOverflowError e) {
			ResourcePackOptimizer.LOGGER.warn("Can't translate older pack {}, loading it as it is", pack.packId(), e);
			return null;
		}

		if (!plan.isEmpty()) {
			ResourcePackOptimizer.LOGGER.info(
				"Translated older pack {} (format {} to {}): {} files, {} left as they are, {} ms",
				pack.packId(), info.format(), info.gameFormat(), plan.size(), plan.lost().size(), (System.nanoTime() - start) / 1_000_000L
			);
			if (!plan.isComplete() && (ReloadTimeline.ENABLED || ResourcePackOptimizer.LOGGER.isDebugEnabled())) {
				ResourcePackOptimizer.LOGGER.info("Not translated in {}: {}", pack.packId(), plan.lost());
			}
		}

		if (version != PackFingerprints.UNKNOWN) {
			synchronized (PLANS) {
				PLANS.put(key, new SoftReference<>(plan));
			}
		}

		return plan.isEmpty() ? null : plan;
	}

	public static boolean isFullyTranslated(final Pack pack) {
		try (PackResources opened = PackOpening.open(pack)) {
			LegacyPlan plan = opened instanceof LegacyPackResources legacy ? legacy.plan() : null;
			return plan != null && plan.isComplete() && plan.picturesReadable(((LegacyPackResources)opened).files());
		} catch (RuntimeException e) {
			ResourcePackOptimizer.LOGGER.debug("Can't check older pack {}", pack.getId(), e);
			return false;
		} finally {
			LegacySheets.clear();
		}
	}
}
