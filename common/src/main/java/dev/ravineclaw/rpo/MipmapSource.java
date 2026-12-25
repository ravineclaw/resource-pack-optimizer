package dev.ravineclaw.rpo;

import java.lang.reflect.Method;
import java.util.TreeSet;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

public final class MipmapSource {
	private static final String OWN_MIXINS = "dev.ravineclaw.rpo.";
	private static final String SODIUM_MIXINS = "net.caffeinemc.";

	private MipmapSource() {
	}

	public static String id() {
		TreeSet<String> mixins = new TreeSet<>();
		for (Class<?> type : new Class<?>[] {MipmapGenerator.class, SpriteContents.class}) {
			for (Method method : type.getDeclaredMethods()) {
				MixinMerged merged = method.getAnnotation(MixinMerged.class);
				if (merged != null && !merged.mixin().startsWith(OWN_MIXINS)) {
					mixins.add(merged.mixin());
				}
			}
		}

		if (mixins.stream().anyMatch(mixin -> mixin.startsWith(SODIUM_MIXINS))) {
			FabricLoader.getInstance().getModContainer("sodium").ifPresent(mod -> mixins.add(mod.getMetadata().getVersion().getFriendlyString()));
		}

		return String.join(",", mixins);
	}
}
