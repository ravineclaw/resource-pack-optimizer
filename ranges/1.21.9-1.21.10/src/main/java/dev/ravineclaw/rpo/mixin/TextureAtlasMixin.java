package dev.ravineclaw.rpo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.ravineclaw.rpo.AtlasBuilder;
import dev.ravineclaw.rpo.AtlasReuse;
import dev.ravineclaw.rpo.AtlasStaging;
import dev.ravineclaw.rpo.BlockTextures;
import dev.ravineclaw.rpo.FramePump;
import dev.ravineclaw.rpo.ModCompat;
import dev.ravineclaw.rpo.ReloadChanges;
import dev.ravineclaw.rpo.ResourcePackOptimizer;
import dev.ravineclaw.rpo.RpoSettings;
import dev.ravineclaw.rpo.SpriteSuccessor;
import dev.ravineclaw.rpo.StableAtlas;
import dev.ravineclaw.rpo.TerrainHandoff;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TextureAtlas.class)
public abstract class TextureAtlasMixin extends AbstractTexture {
	@Shadow
	@Final
	private ResourceLocation location;
	@Shadow
	private List<SpriteContents> sprites;
	@Shadow
	private List<TextureAtlasSprite.Ticker> animatedTextures;
	@Shadow
	private Map<ResourceLocation, TextureAtlasSprite> texturesByName;
	@Shadow
	@Nullable
	private TextureAtlasSprite missingSprite;
	@Shadow
	private int width;
	@Shadow
	private int height;
	@Shadow
	private int mipLevel;

	@Unique
	private AtlasBuilder.@Nullable Built rpo$prebuilt;
	@Unique
	private boolean rpo$tilesWritten;
	@Unique
	private boolean rpo$uploading;

	@Inject(method = "upload", at = @At("HEAD"), cancellable = true)
	private void rpo$takePrebuilt(final SpriteLoader.Preparations preparations, final CallbackInfo ci) {
		if (this.rpo$prebuilt != null) {
			this.rpo$prebuilt.close();
			this.rpo$prebuilt = null;
		}

		if (!RpoSettings.active()) {
			AtlasReuse.forget(this.location);
			return;
		}

		if (AtlasReuse.isUploaded(this.location, preparations)) {
			ReloadChanges.unchanged("atlas:" + this.location);
			ci.cancel();
			return;
		}

		AtlasReuse.uploadStarted(this.location);
<<<<<<< mine
		this.rpo$uploading = true;
		this.rpo$releasePrebuilt();
		AtlasStaging.Staged staged = AtlasStaging.take(
			this.location, preparations.regions(), preparations.width(), preparations.height(), preparations.mipLevel()
		);
=======
		this.rpo$linkSprites(preparations);

		AtlasStaging.Staged staged = AtlasStaging.take(this.location, preparations);
>>>>>>> v1.5-26.2
		if (staged != null) {
			if (this.rpo$swapIn(staged, preparations)) {
				this.rpo$uploading = false;
				AtlasReuse.uploadFinished(this.location, preparations);
				this.rpo$rememberPositions(preparations);
				ci.cancel();
				return;
			}

			AtlasStaging.release(staged);
		}

		AtlasBuilder.Built built = AtlasBuilder.take(this.location, preparations.regions());
		if (built != null && !rpo$matches(built, preparations)) {
			built.close();
			built = null;
		}

		this.rpo$prebuilt = built;
	}

	@Unique
	@SuppressWarnings("deprecation")
	private boolean rpo$swapIn(final AtlasStaging.Staged staged, final SpriteLoader.Preparations preparations) {
		Map<ResourceLocation, TextureAtlasSprite> byName = Map.copyOf(preparations.regions());
		TextureAtlasSprite missing = byName.get(MissingTextureAtlasSprite.getLocation());
		if (missing == null || SharedConstants.DEBUG_DUMP_TEXTURE_ATLAS) {
			return false;
		}

		List<SpriteContents> contents = new ArrayList<>();
		List<TextureAtlasSprite.Ticker> tickers = new ArrayList<>();
		for (TextureAtlasSprite sprite : preparations.regions().values()) {
			contents.add(sprite.contents());
			TextureAtlasSprite.Ticker ticker = sprite.createTicker();
			if (ticker != null) {
				tickers.add(ticker);
			}
		}

		List<AutoCloseable> old = new ArrayList<>(this.sprites);
		old.addAll(this.animatedTextures);
		boolean handedOff = this.location.equals(TextureAtlas.LOCATION_BLOCKS)
			&& this.texture != null
			&& this.textureView != null
			&& TerrainHandoff.offer(this.texture, this.textureView);
		if (!handedOff) {
			if (this.textureView != null) {
				old.add(this.textureView);
			}

			if (this.texture != null) {
				old.add(this.texture);
			}
		}

		this.texture = staged.texture();
		this.textureView = staged.view();
		this.width = preparations.width();
		this.height = preparations.height();
		this.mipLevel = preparations.mipLevel();
		this.setFilter(false, this.mipLevel > 1);
		this.texturesByName = byName;
		this.missingSprite = missing;
		this.sprites = List.copyOf(contents);
		this.animatedTextures = List.copyOf(tickers);
		ModCompat.atlasSwapped((TextureAtlas)(Object)this);
		FramePump.closeLater(old);
		return true;
	}

	@Unique
<<<<<<< mine
	private static boolean rpo$matches(final AtlasBuilder.Built built, final SpriteLoader.Preparations preparations) {
		AtlasBuilder.Level[] levels = built.levels();
		if (levels.length != preparations.mipLevel() + 1) {
			return false;
=======
	@SuppressWarnings("deprecation")
	private void rpo$rememberPositions(final SpriteLoader.Preparations preparations) {
		if (this.location.equals(TextureAtlas.LOCATION_BLOCKS)) {
			StableAtlas.uploaded(preparations);
			BlockTextures.blocksUploaded(preparations.regions());
		} else if (this.location.equals(TextureAtlas.LOCATION_ITEMS)) {
			BlockTextures.itemsUploaded(preparations.regions());
		}
	}

	@Unique
	@SuppressWarnings("deprecation")
	private void rpo$linkSprites(final SpriteLoader.Preparations preparations) {
		if (!this.location.equals(TextureAtlas.LOCATION_BLOCKS)) {
			return;
		}

		for (Map.Entry<Identifier, TextureAtlasSprite> entry : this.texturesByName.entrySet()) {
			TextureAtlasSprite next = preparations.regions().get(entry.getKey());
			if (next != null && next != entry.getValue()) {
				((SpriteSuccessor)entry.getValue()).rpo$setSuccessor(next);
			}
		}
	}

	@Inject(method = "upload", at = @At("RETURN"))
	private void rpo$rememberUpload(final SpriteLoader.Preparations preparations, final CallbackInfo ci) {
		this.rpo$rememberPositions(preparations);
		if (RpoSettings.active()) {
			AtlasReuse.uploadFinished(this.location, preparations);
>>>>>>> v1.5-26.2
		}

		for (int level = 0; level < levels.length; level++) {
			if (levels[level].width() != Math.max(1, preparations.width() >> level) || levels[level].height() != Math.max(1, preparations.height() >> level)) {
				return false;
			}
		}

		return true;
	}

	@WrapOperation(
		method = "upload",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;uploadFirstFrame(Lcom/mojang/blaze3d/textures/GpuTexture;)V"
		)
	)
	private void rpo$uploadPrebuilt(final TextureAtlasSprite sprite, final GpuTexture texture, final Operation<Void> original) {
		AtlasBuilder.Built built = this.rpo$prebuilt;
		if (built != null && !this.rpo$tilesWritten) {
			try {
				CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
				AtlasBuilder.Level[] levels = built.levels();
				for (int level = 0; level < levels.length; level++) {
					for (AtlasBuilder.Tile tile : levels[level].tiles()) {
						encoder.writeToTexture(texture, tile.pixels(), NativeImage.Format.RGBA, level, 0, tile.x(), tile.y(), tile.width(), tile.height());
					}
				}

				this.rpo$tilesWritten = true;
			} catch (RuntimeException e) {
				ResourcePackOptimizer.LOGGER.warn("Fast upload of atlas {} failed, falling back to vanilla", this.location, e);
				this.rpo$releasePrebuilt();
				built = null;
			}
		}

		if (built != null && built.covered().contains(sprite)) {
			return;
		}

		original.call(sprite, texture);
	}

	@Inject(method = "upload", at = @At("RETURN"))
	private void rpo$rememberUpload(final SpriteLoader.Preparations preparations, final CallbackInfo ci) {
		this.rpo$uploading = false;
		this.rpo$releasePrebuilt();
		if (RpoSettings.active()) {
			AtlasReuse.uploadFinished(this.location, preparations);
		}
	}

	@Unique
	private void rpo$releasePrebuilt() {
		if (this.rpo$prebuilt != null) {
			this.rpo$prebuilt.close();
			this.rpo$prebuilt = null;
		}

		this.rpo$tilesWritten = false;
	}

	@Inject(method = "clearTextureData", at = @At("HEAD"))
	private void rpo$forget(final CallbackInfo ci) {
		if (!this.rpo$uploading) {
			AtlasReuse.forget(this.location);
			AtlasStaging.discard(this.location);
		}
	}
}
