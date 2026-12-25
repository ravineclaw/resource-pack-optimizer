package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.ravineclaw.rpo.FileIdentity;
import dev.ravineclaw.rpo.LegacyInfo;
import dev.ravineclaw.rpo.LegacyPacks;
import dev.ravineclaw.rpo.RpoSettings;
import dev.ravineclaw.rpo.TranslatedPack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.util.Util;
import net.minecraft.world.flag.FeatureFlagSet;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Pack.class)
public abstract class PackMixin implements TranslatedPack {
	@Shadow
	@Final
	private PackLocationInfo location;
	@Shadow
	@Final
	private Pack.Metadata metadata;
	@Unique
	private volatile boolean rpo$translated;
	@Unique
	private boolean rpo$checkStarted;

	@Unique
	private static final Map<String, Pack.Metadata> RPO_METADATA_CACHE = new ConcurrentHashMap<>();

	@Unique
	private static @Nullable String rpo$cacheKey(final Pack.ResourcesSupplier resources, final PackFormat currentPackVersion, final PackType type) {
		try {
			Path fingerprinted;
			String kind;
			if (resources instanceof FilePackResources.FileResourcesSupplier) {
				fingerprinted = ((FileResourcesSupplierAccessor)resources).rpo$getContent().toPath();
				kind = "zip";
			} else if (resources instanceof PathPackResources.PathResourcesSupplier) {
				fingerprinted = ((PathResourcesSupplierAccessor)resources).rpo$getContent().resolve("pack.mcmeta");
				kind = "dir";
			} else {
				return null;
			}

			BasicFileAttributes attributes = Files.readAttributes(fingerprinted, BasicFileAttributes.class);
			if (!attributes.isRegularFile()) {
				return null;
			}

			return kind + '|' + fingerprinted.toAbsolutePath() + '|' + attributes.size() + '|' + FileIdentity.of(fingerprinted, attributes) + '|'
				+ type.name() + '|' + currentPackVersion;
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	@Inject(method = "readPackMetadata", at = @At("HEAD"), cancellable = true)
	private static void rpo$cachedMetadata(
		final PackLocationInfo location,
		final Pack.ResourcesSupplier resources,
		final PackFormat currentPackVersion,
		final PackType type,
		final CallbackInfoReturnable<Pack.Metadata> cir
	) {
		if (!RpoSettings.active()) {
			return;
		}

		String key = rpo$cacheKey(resources, currentPackVersion, type);
		if (key != null) {
			Pack.Metadata cached = RPO_METADATA_CACHE.get(key);
			if (cached != null) {
				cir.setReturnValue(cached);
			}
		}
	}

	@WrapOperation(
		method = "readPackMetadata",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/server/packs/metadata/pack/PackMetadataSection;description()Lnet/minecraft/network/chat/Component;"
		)
	)
	private static Component rpo$captureSection(
		final PackMetadataSection pack, final Operation<Component> original, @Share("section") final LocalRef<PackMetadataSection> section
	) {
		section.set(pack);
		return original.call(pack);
	}

	@WrapOperation(
		method = "readPackMetadata",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/OverlayMetadataSection;overlaysForVersion(Lnet/minecraft/server/packs/metadata/pack/PackFormat;)Ljava/util/List;")
	)
	private static List<String> rpo$captureOverlays(
		final OverlayMetadataSection overlays, final PackFormat version, final Operation<List<String>> original, @Share("overlays") final LocalRef<OverlayMetadataSection> overlaySection
	) {
		overlaySection.set(overlays);
		return original.call(overlays, version);
	}

	@WrapOperation(
		method = "readPackMetadata",
		at = @At(
			value = "NEW",
			target = "(Lnet/minecraft/network/chat/Component;Lnet/minecraft/server/packs/repository/PackCompatibility;Lnet/minecraft/world/flag/FeatureFlagSet;Ljava/util/List;)Lnet/minecraft/server/packs/repository/Pack$Metadata;"
		)
	)
	private static Pack.Metadata rpo$rememberOldFormat(
		final Component description,
		final PackCompatibility compatibility,
		final FeatureFlagSet requestedFeatures,
		final List<String> overlays,
		final Operation<Pack.Metadata> original,
		@Local(argsOnly = true) final PackFormat currentPackVersion,
		@Local(argsOnly = true) final PackType type,
		@Share("section") final LocalRef<PackMetadataSection> section,
		@Share("overlays") final LocalRef<OverlayMetadataSection> overlaySection
	) {
		Pack.Metadata metadata = original.call(description, compatibility, requestedFeatures, overlays);
		if (compatibility == PackCompatibility.TOO_OLD) {
			((LegacyInfo.Holder)(Object)metadata).rpo$setLegacy(LegacyInfo.of(section.get(), overlaySection.get(), currentPackVersion, type));
		}

		return metadata;
	}

	@Override
	public boolean rpo$isTranslated() {
		if (LegacyPacks.info(this.location, this.metadata) == null) {
			return false;
		}

		if (!this.rpo$checkStarted) {
			this.rpo$checkStarted = true;
			Util.backgroundExecutor().execute(() -> this.rpo$translated = LegacyPacks.isFullyTranslated((Pack)(Object)this));
		}

		return this.rpo$translated;
	}

	@Inject(method = "readPackMetadata", at = @At("RETURN"))
	private static void rpo$storeMetadata(
		final PackLocationInfo location,
		final Pack.ResourcesSupplier resources,
		final PackFormat currentPackVersion,
		final PackType type,
		final CallbackInfoReturnable<Pack.Metadata> cir
	) {
		Pack.Metadata metadata = cir.getReturnValue();
		if (metadata != null && RpoSettings.active()) {
			String key = rpo$cacheKey(resources, currentPackVersion, type);
			if (key != null) {
				RPO_METADATA_CACHE.put(key, metadata);
			}
		}
	}
}
