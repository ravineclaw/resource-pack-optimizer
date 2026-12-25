package dev.ravineclaw.rpo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import org.jspecify.annotations.Nullable;

public final class SkippedMethods {
	private record Method(String name, String descriptor) {
	}

	private static final Method CONSTRUCTOR = new Method("<init>", "");
	private static final Map<String, List<String>> METHODS = named(
		Map.of(
			"net.minecraft.class_761",
			List.of(new Method("method_3279", "()V")),
			"net.minecraft.class_1144",
			List.of(
				CONSTRUCTOR,
				new Method("method_18180", "(Lnet/minecraft/class_3300;Lnet/minecraft/class_3695;)Lnet/minecraft/class_1144$class_4009;"),
				new Method("method_18182", "(Lnet/minecraft/class_1144$class_4009;Lnet/minecraft/class_3300;Lnet/minecraft/class_3695;)V")
			),
			"net.minecraft.class_1140",
			List.of(CONSTRUCTOR, new Method("method_4837", "()V"), new Method("method_4846", "()V"), new Method("method_4856", "()V")),
			"net.minecraft.class_1060",
			List.of(
				CONSTRUCTOR,
				new Method("method_65876", "(Lnet/minecraft/class_2960;Lnet/minecraft/class_10537;)V"),
				new Method("method_65877", "(Lnet/minecraft/class_3300;Lnet/minecraft/class_2960;Lnet/minecraft/class_10537;)Lnet/minecraft/class_10539;")
			)
		)
	);

	private SkippedMethods() {
	}

	public static @Nullable List<String> of(final String className) {
		return METHODS.get(className);
	}

	private static Map<String, List<String>> named(final Map<String, List<Method>> intermediary) {
		MappingResolver names = FabricLoader.getInstance().getMappingResolver();
		Map<String, List<String>> result = new HashMap<>();
		intermediary.forEach(
			(owner, methods) -> result.put(
				names.mapClassName("intermediary", owner),
				methods.stream().map(method -> names.mapMethodName("intermediary", owner, method.name(), method.descriptor())).toList()
			)
		);
		return Map.copyOf(result);
	}
}
