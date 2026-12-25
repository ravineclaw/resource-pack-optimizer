package dev.ravineclaw.rpo.sodium;

import java.util.Collection;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

public interface SodiumChunks {
	String[] classes();

	@Nullable Object renderer();

	@Nullable Object manager(Object renderer);

	boolean hooked(Object renderer);

	boolean sameRenderDistance(Object renderer);

	void restartWorkers(Object manager);

	void rebuildAll(Object manager, Consumer<Object> outdated);

	void continueFrame(Object renderer);

	void keepWorking(Object manager);

	boolean isIdle(Object manager);

	boolean isBuild(Object output);

	boolean hasMesh(Object output);

	Object section(Object output);

	int submitted(Object output);

	long bytes(Object output);

	void destroy(Object output);

	boolean isRemoved(Object section);

	boolean isBuilt(Object section);

	boolean isDrawn(Object section);

	void rebuildAgain(Object section);

	void forEachVisible(Object manager, Consumer<Object> action);

	void empty(Collection<Object> sections);

	long position(Object section);

	boolean isDrawn(Object manager, long position);
}
