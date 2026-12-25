package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.mixin.TextureSlotValueAccessor;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public final class SlotTexture {
	private SlotTexture() {
	}

	public static @Nullable Identifier of(final Object contents) {
		return contents instanceof TextureSlotValueAccessor value ? value.rpo$getMaterial().texture() : null;
	}
}
