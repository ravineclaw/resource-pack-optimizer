package dev.ravineclaw.rpo;

import java.util.regex.Pattern;

public final class ReloadOrigin {
	private static final Pattern MERGED_HANDLER = Pattern.compile("^[A-Za-z]+\\$[a-z]{3}[0-9a-f]{3}\\$");
	private static final StackWalker WALKER = StackWalker.getInstance();
	private static volatile boolean requestedByMod;
	private static volatile boolean everything;

	private ReloadOrigin() {
	}

	public static void requested(final String gameClass) {
		String caller = WALKER.walk(
			frames -> frames.filter(frame -> !frame.getClassName().startsWith("dev.ravineclaw.rpo.ReloadOrigin"))
				.filter(frame -> !frame.getClassName().equals(gameClass) || isForeignHandler(frame.getMethodName()))
				.findFirst()
				.map(frame -> isGame(frame) ? null : frame.getClassName() + "." + frame.getMethodName())
				.orElse(null)
		);
		if (caller != null) {
			requestedByMod = true;
			ResourcePackOptimizer.LOGGER.info("{} asked for a reload, reloading everything in case its settings changed", caller);
		}
	}

	public static void beginReload() {
		everything = requestedByMod;
		requestedByMod = false;
	}

	public static boolean everything() {
		return everything;
	}

	private static boolean isGame(final StackWalker.StackFrame frame) {
		String name = frame.getClassName();
		return (name.startsWith("net.minecraft.") || name.startsWith("dev.ravineclaw.rpo.") || name.startsWith("java.")) && !isForeignHandler(frame.getMethodName());
	}

	private static boolean isForeignHandler(final String method) {
		return MERGED_HANDLER.matcher(method).find() && !method.contains("rpo$");
	}
}
