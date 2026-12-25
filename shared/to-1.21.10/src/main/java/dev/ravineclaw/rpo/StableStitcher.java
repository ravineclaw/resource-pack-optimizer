package dev.ravineclaw.rpo;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.Stitcher;
import org.jspecify.annotations.Nullable;

public final class StableStitcher extends Stitcher<SpriteContents> {
	private final int maxSize;
	private final int mipLevel;
	private final List<SpriteContents> entries = new ArrayList<>();
	private StablePlacement.@Nullable Layout layout;
	private StablePlacement.@Nullable Size size;

	public StableStitcher(final int maxWidth, final int maxHeight, final int mipLevel) {
		super(maxWidth, maxHeight, mipLevel);
		this.maxSize = Math.min(maxWidth, maxHeight);
		this.mipLevel = mipLevel;
	}

	public int mipLevel() {
		return this.mipLevel;
	}

	public int padding() {
		return 0;
	}

	public StablePlacement.@Nullable Layout layout() {
		return this.layout;
	}

	@Override
	public void registerSprite(final SpriteContents entry) {
		this.entries.add(entry);
		super.registerSprite(entry);
	}

	@Override
	public void stitch() {
		List<StablePlacement.Request> requests = this.requests();
		try {
			this.layout = StableAtlas.place(requests, this.mipLevel, 0, this.maxSize);
		} catch (RuntimeException e) {
			ResourcePackOptimizer.LOGGER.warn("Couldn't keep block textures in place, arranging them normally", e);
		}

		if (this.layout != null) {
			this.size = new StablePlacement.Size(this.layout.width(), this.layout.height());
			return;
		}

		super.stitch();
		long used = 0L;
		for (StablePlacement.Request request : requests) {
			used += (long)request.width() * request.height();
		}

		this.size = StablePlacement.withHeadroom(super.getWidth(), super.getHeight(), used, this.maxSize);
	}

	@Override
	public int getWidth() {
		return this.size != null ? this.size.width() : super.getWidth();
	}

	@Override
	public int getHeight() {
		return this.size != null ? this.size.height() : super.getHeight();
	}

	@Override
	public void gatherSprites(final Stitcher.SpriteLoader<SpriteContents> loader) {
		if (this.layout == null) {
			super.gatherSprites(loader);
			return;
		}

		for (SpriteContents entry : this.entries) {
			StablePlacement.Slot slot = this.layout.slots().get(entry.name().toString());
			loader.load(entry, slot.x(), slot.y());
		}
	}

	private List<StablePlacement.Request> requests() {
		List<StablePlacement.Request> requests = new ArrayList<>(this.entries.size());
		for (SpriteContents entry : this.entries) {
			requests.add(
				new StablePlacement.Request(
					entry.name().toString(),
					StablePlacement.slotSize(entry.width(), 0, this.mipLevel),
					StablePlacement.slotSize(entry.height(), 0, this.mipLevel)
				)
			);
		}

		return requests;
	}
}
