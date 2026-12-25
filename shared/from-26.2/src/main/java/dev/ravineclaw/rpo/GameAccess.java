package dev.ravineclaw.rpo;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

public final class GameAccess {
	private GameAccess() {
	}

	public static @Nullable Overlay overlay(final Minecraft minecraft) {
		return minecraft.gui.overlay();
	}

	public static void setOverlay(final Minecraft minecraft, final @Nullable Overlay overlay) {
		minecraft.gui.setOverlay(overlay);
	}

	public static @Nullable Screen screen(final Minecraft minecraft) {
		return minecraft.gui.screen();
	}

	public static void setScreen(final Minecraft minecraft, final @Nullable Screen screen) {
		minecraft.gui.setScreen(screen);
	}

	public static void extractSubtitles(final Minecraft minecraft) {
		minecraft.gui.hud.extractDeferredSubtitles();
	}

	public static void clearChat(final Minecraft minecraft) {
		minecraft.gui.hud.getChat().clearMessages(false);
	}

	public static RenderTarget mainRenderTarget(final Minecraft minecraft) {
		return minecraft.gameRenderer.mainRenderTarget();
	}

	public static int renderedSections(final Minecraft minecraft) {
		return minecraft.levelExtractor.countRenderedSections();
	}

	public static void rebuildChunks(final Minecraft minecraft) {
		minecraft.levelExtractor.allChanged();
	}
}
