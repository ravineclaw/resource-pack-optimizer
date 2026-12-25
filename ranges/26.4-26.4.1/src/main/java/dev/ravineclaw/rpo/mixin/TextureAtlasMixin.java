package dev.ravineclaw.rpo.mixin;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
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
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TextureAtlas.class)
public abstract class TextureAtlasMixin {
	@Shadow
	@Final
	private TextureManager textureManager;
	@Shadow
	@Final
	private Identifier location;
	@Shadow
	private @Nullable TextureResources texture;
	@Shadow
	private int width;
	@Shadow
	private int height;
	@Shadow
	private int mipLevelCount;
	@Shadow
	private int maxMipLevel;
	@Shadow
	private List<TextureAtlasSprite> sprites;
	@Shadow
	private List<SpriteContents.AnimationState> animatedTexturesStates;
	@Shadow
	private Map<Identifier, TextureAtlasSprite> texturesByName;
	@Shadow
	private @Nullable TextureAtlasSprite missingSprite;
	@Shadow
	private GpuTextureView[] mipViews;
	@Shadow
	private @Nullable GpuBuffer spriteUbos;

	@Unique
	private AtlasBuilder.@Nullable Built rpo$prebuilt;

	@Shadow
	protected abstract void uploadAnimationFrames();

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
		this.rpo$linkSprites(preparations);

		AtlasStaging.Staged staged = AtlasStaging.take(this.location, preparations);
		if (staged != null) {
			if (this.rpo$swapIn(staged, preparations)) {
				AtlasReuse.uploadFinished(this.location, preparations);
				this.rpo$rememberPositions(preparations);
				ci.cancel();
				return;
			}

			AtlasStaging.release(staged);
		}

		this.rpo$prebuilt = AtlasBuilder.take(this.location, preparations.regions());
	}

	@Unique
	@SuppressWarnings("deprecation")
	private boolean rpo$swapIn(final AtlasStaging.Staged staged, final SpriteLoader.Preparations preparations) {
		Map<Identifier, TextureAtlasSprite> byName = Map.copyOf(preparations.regions());
		TextureAtlasSprite missing = byName.get(MissingTextureAtlasSprite.getLocation());
		if (missing == null || SharedConstants.DEBUG_DUMP_TEXTURE_ATLAS) {
			return false;
		}

		List<AutoCloseable> old = new ArrayList<>(this.sprites);
		old.addAll(this.animatedTexturesStates);
		if (this.spriteUbos != null) {
			old.add(this.spriteUbos);
		}

		old.addAll(List.of(this.mipViews));
		TextureResources replaced = this.texture;
		if (replaced != null && !(this.location.equals(TextureAtlas.LOCATION_BLOCKS) && TerrainHandoff.offer(replaced.texture(), replaced.textureView()))) {
			old.add(replaced.textureView());
			old.add(replaced.texture());
		}

		TextureResources next = new TextureResources(staged.texture(), staged.view(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		this.texture = next;
		this.textureManager.registerProvider(this.location, new ExternalTextureProvider(next));
		this.width = preparations.width();
		this.height = preparations.height();
		this.maxMipLevel = preparations.mipLevel();
		this.mipLevelCount = preparations.mipLevel() + 1;
		this.mipViews = staged.mipViews();
		this.texturesByName = byName;
		this.missingSprite = missing;
		this.sprites = ImmutableList.copyOf(preparations.regions().values());
		this.spriteUbos = staged.spriteUbos();
		this.animatedTexturesStates = ImmutableList.copyOf(staged.states());
		ModCompat.atlasSwapped((TextureAtlas)(Object)this);
		FramePump.closeLater(old);
		return true;
	}

	@Unique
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
		}
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void rpo$forget(final CallbackInfo ci) {
		AtlasReuse.forget(this.location);
		AtlasStaging.discard(this.location);
	}

	@Inject(method = "uploadInitialContents", at = @At("HEAD"), cancellable = true)
	private void rpo$uploadPrebuilt(final CallbackInfo ci) {
		AtlasBuilder.Built built = this.rpo$prebuilt;
		this.rpo$prebuilt = null;
		TextureResources resources = this.texture;
		if (built == null || resources == null) {
			if (built != null) {
				built.close();
			}

			return;
		}

		try {
			AtlasBuilder.Level[] levels = built.levels();
			if (levels.length != this.mipLevelCount) {
				return;
			}

			for (int level = 0; level < levels.length; level++) {
				if (levels[level].width() != Math.max(1, this.width >> level) || levels[level].height() != Math.max(1, this.height >> level)) {
					return;
				}
			}

			CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
			for (int level = 0; level < levels.length; level++) {
				for (AtlasBuilder.Tile tile : levels[level].tiles()) {
					encoder.writeToTexture(resources.texture(), tile.pixels(), level, 0, tile.x(), tile.y(), tile.width(), tile.height());
				}
			}

			this.uploadAnimationFrames();
			ci.cancel();
		} catch (RuntimeException e) {
			ResourcePackOptimizer.LOGGER.warn("Fast upload of atlas {} failed, falling back to vanilla", this.location, e);
		} finally {
			built.close();
		}
	}
}
