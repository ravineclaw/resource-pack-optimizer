package dev.ravineclaw.rpo;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class MergedCalls {
	private static final Map<String, Map<String, Set<String>>> CALLS = new ConcurrentHashMap<>();

	private MergedCalls() {
	}

	public static void capture(final String className, final ClassNode node) {
		if (!ReuseGuard.checksSingleMethods(className)) {
			return;
		}

		Map<String, Set<String>> calls = new HashMap<>();
		for (MethodNode method : node.methods) {
			Set<String> called = calls.computeIfAbsent(method.name, name -> new HashSet<>());
			for (AbstractInsnNode instruction : method.instructions) {
				if (instruction instanceof MethodInsnNode call && call.owner.equals(node.name)) {
					called.add(call.name);
				} else if (instruction instanceof InvokeDynamicInsnNode dynamic) {
					for (Object argument : dynamic.bsmArgs) {
						if (argument instanceof Handle handle && handle.getOwner().equals(node.name)) {
							called.add(handle.getName());
						}
					}
				}
			}
		}

		CALLS.put(className, calls);
	}

	public static @Nullable Set<String> reachable(final String className, final Collection<String> roots) {
		Map<String, Set<String>> calls = CALLS.get(className);
		if (calls == null || !calls.keySet().containsAll(roots)) {
			return null;
		}

		Set<String> found = new HashSet<>(roots);
		Deque<String> open = new ArrayDeque<>(roots);
		while (!open.isEmpty()) {
			for (String called : calls.getOrDefault(open.poll(), Set.of())) {
				if (found.add(called)) {
					open.add(called);
				}
			}
		}

		return found;
	}
}
