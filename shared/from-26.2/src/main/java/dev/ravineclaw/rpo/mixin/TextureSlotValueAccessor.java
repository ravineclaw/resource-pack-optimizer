package dev.ravineclaw.rpo.mixin;

import net.minecraft.client.resources.model.sprite.Material;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.resources.model.sprite.TextureSlots$Value")
public interface TextureSlotValueAccessor {
	@Accessor("material")
	Material rpo$getMaterial();
}
