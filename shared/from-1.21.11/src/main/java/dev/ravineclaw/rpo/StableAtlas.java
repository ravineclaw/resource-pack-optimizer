package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.mixin.TextureAtlasSpriteAccessor;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public final class StableAtlas {
	private record Built(SpriteLoader.Preparations preparations, StablePlacement.@Nullable Layout layout, boolean kept) {
	}

	private static @Nullable Built built;
	private static StablePlacement.@Nullable Layout live;
	private static boolean lastKept;

	private StableAtlas() {
	}

	public static StablePlacement.@Nullable Layout place(
		final List<StablePlacement.Request> requests, final int mipLevel, final int padding, final int maxSize
	) {
		StablePlacement.Layout old;
		synchronized (StableAtlas.class) {
			old = live;
		}

		boolean noWorld = Minecraft.getInstance().level == null;
		return StablePlacement.place(old != null && noWorld ? old.withoutGhosts() : old, requests, mipLevel, padding, maxSize, noWorld);
	}

	public static void built(final SpriteLoader.Preparations preparations, final StableStitcher stitcher) {
		StablePlacement.Layout kept = stitcher.layout();
		Built next = new Built(preparations, kept != null ? kept : read(preparations, stitcher.padding()), kept != null);
		synchronized (StableAtlas.class) {
			built = next;
		}
	}

	public static synchronized void uploaded(final SpriteLoader.Preparations preparations) {
		Built finished = built;
		built = null;
		if (finished == null || finished.preparations() != preparations) {
			live = null;
			lastKept = false;
			return;
		}

		live = finished.layout();
		lastKept = finished.kept();
	}

	public static synchronized void meshesRebuilt() {
		if (live != null) {
			live = live.withoutGhosts();
		}
	}

	public static synchronized void clear() {
		built = null;
		live = null;
		lastKept = false;
	}

	public static synchronized boolean lastKept() {
		return lastKept;
	}

	private static StablePlacement.@Nullable Layout read(final SpriteLoader.Preparations preparations, final int padding) {
		int mipLevel = preparations.mipLevel();
		Map<String, StablePlacement.Slot> slots = new HashMap<>(preparations.regions().size() * 2);
		for (Map.Entry<Identifier, TextureAtlasSprite> entry : preparations.regions().entrySet()) {
			TextureAtlasSprite sprite = entry.getValue();
			SpriteContents contents = sprite.contents();
			if (((TextureAtlasSpriteAccessor)sprite).rpo$getPadding() != padding) {
				return null;
			}

			slots.put(
				entry.getKey().toString(),
				new StablePlacement.Slot(
					sprite.getX(),
					sprite.getY(),
					StablePlacement.slotSize(contents.width(), padding, mipLevel),
					StablePlacement.slotSize(contents.height(), padding, mipLevel)
				)
			);
		}

		return new StablePlacement.Layout(preparations.width(), preparations.height(), mipLevel, padding, Map.copyOf(slots), List.of());
	}
}
