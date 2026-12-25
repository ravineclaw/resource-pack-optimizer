package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

class MixinTargetsTest {
	private static final ClassLoader LOADER = MixinTargetsTest.class.getClassLoader();
	private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

	@Test
	void everyMixinFitsTheGame() throws IOException {
		Set<String> targets = targets();
		assertTrue(targets.size() > 20, () -> "Only found " + targets);
		List<String> failed = new ArrayList<>();
		for (String target : targets) {
			try {
				Class<?> loaded = Class.forName(target, false, LOADER);
				if (!isChanged(loaded)) {
					failed.add(target + ": no mixin was applied");
				}
			} catch (Throwable t) {
				StringBuilder causes = new StringBuilder(target);
				for (Throwable cause = t; cause != null; cause = cause.getCause()) {
					causes.append("\n    ").append(cause);
				}

				failed.add(causes.toString());
			}
		}

		assertEquals("", String.join("\n", failed));
	}

	@Test
	void everyMixinIsListed() throws Exception {
		JsonObject config = config();
		Set<String> listed = new TreeSet<>();
		config.getAsJsonArray("client").forEach(mixin -> listed.add(mixin.getAsString()));
		String folder = config.get("package").getAsString().replace('.', '/') + "/";
		Path classes = Path.of(LOADER.getResource(folder + listed.iterator().next() + ".class").toURI()).getParent();
		Set<String> found = new TreeSet<>();
		try (Stream<Path> files = Files.list(classes)) {
			for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
				ClassNode node = new ClassNode();
				new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_CODE);
				if (node.invisibleAnnotations != null && node.invisibleAnnotations.stream().anyMatch(annotation -> annotation.desc.equals(MIXIN))) {
					found.add(node.name.substring(folder.length()));
				}
			}
		}

		assertEquals(found, listed);
	}

	private static boolean isChanged(final Class<?> loaded) {
		return Stream.concat(Arrays.stream(loaded.getDeclaredMethods()).map(Method::getName), Arrays.stream(loaded.getInterfaces()).map(Class::getName))
			.anyMatch(name -> name.contains("rpo$") || name.startsWith("dev.ravineclaw.rpo."));
	}

	private static Set<String> targets() throws IOException {
		Set<String> targets = new TreeSet<>();
		JsonObject config = config();
		String folder = config.get("package").getAsString().replace('.', '/') + "/";
		for (JsonElement mixin : config.getAsJsonArray("client")) {
			try (InputStream stream = LOADER.getResourceAsStream(folder + mixin.getAsString() + ".class")) {
				ClassNode node = new ClassNode();
				new ClassReader(stream).accept(node, ClassReader.SKIP_CODE);
				for (AnnotationNode annotation : node.invisibleAnnotations) {
					if (annotation.desc.equals(MIXIN)) {
						addTargets(annotation.values, targets);
					}
				}
			}
		}

		return targets;
	}

	private static JsonObject config() throws IOException {
		try (InputStream stream = LOADER.getResourceAsStream("resource_pack_optimizer.mixins.json")) {
			return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static void addTargets(final List<Object> values, final Set<String> targets) {
		for (int i = 0; i < values.size(); i += 2) {
			if (values.get(i).equals("value") || values.get(i).equals("targets")) {
				for (Object target : (List<?>)values.get(i + 1)) {
					targets.add(target instanceof Type type ? type.getClassName() : target.toString().replace('/', '.'));
				}
			}
		}
	}
}
