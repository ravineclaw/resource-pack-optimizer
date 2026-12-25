package dev.ravineclaw.rpo;

import net.minecraft.client.gui.font.FontSet;

public final class EmptyFontSet {
	private EmptyFontSet() {
	}

	public static FontSet create() {
		return new FontSet(null, null);
	}
}
