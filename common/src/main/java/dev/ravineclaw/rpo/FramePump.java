package dev.ravineclaw.rpo;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;

public final class FramePump {
	private static final long BACKGROUND_BUDGET_NANOS = 4_000_000L;
	private static final long LONGEST_BACKGROUND_BUDGET_NANOS = 8_000_000L;
	private static final long MENU_BUDGET_NANOS = 12_000_000L;
	private static final long CLEANUP_BUDGET_NANOS = 2_000_000L;
	private static final Queue<Step> STEPS = new ConcurrentLinkedQueue<>();
	private static long lastPump;

	private FramePump() {
	}

	public interface Step {
		boolean run(long deadline);

		void fail(Throwable t);
	}

	public static void submit(final Step step) {
		STEPS.add(step);
	}

	public static void closeLater(final List<? extends AutoCloseable> resources) {
		if (!resources.isEmpty()) {
			submit(new Closer(new ArrayList<>(resources)));
		}
	}

	private static long budget(final long now) {
		long lastFrame = now - lastPump;
		if (Minecraft.getInstance().level == null) {
			return MENU_BUDGET_NANOS;
		}

		return Math.clamp(lastFrame / 4L, BACKGROUND_BUDGET_NANOS, LONGEST_BACKGROUND_BUDGET_NANOS);
	}

	public static void pump() {
		long now = System.nanoTime();
		long budget = budget(now);
		lastPump = now;
		if (STEPS.isEmpty()) {
			return;
		}

		long deadline = BackgroundReload.current() != null ? now + budget : Long.MAX_VALUE;
		Step step;
		while ((step = STEPS.peek()) != null) {
			boolean done;
			try {
				done = step.run(deadline);
			} catch (Throwable t) {
				done = true;
				try {
					step.fail(t);
				} catch (Throwable ignored) {
				}
			}

			if (done) {
				STEPS.poll();
			} else if (deadline == Long.MAX_VALUE) {
				return;
			}

			if (System.nanoTime() >= deadline) {
				return;
			}
		}
	}

	private static final class Closer implements Step {
		private final List<? extends AutoCloseable> resources;
		private int next;

		private Closer(final List<? extends AutoCloseable> resources) {
			this.resources = resources;
		}

		@Override
		public boolean run(final long deadline) {
			long stop = Minecraft.getInstance().level != null ? Math.min(deadline, System.nanoTime() + CLEANUP_BUDGET_NANOS) : deadline;
			while (this.next < this.resources.size()) {
				if (System.nanoTime() >= stop) {
					return false;
				}

				AutoCloseable resource = this.resources.get(this.next++);
				try {
					resource.close();
				} catch (Exception e) {
					ResourcePackOptimizer.LOGGER.debug("Couldn't close {}", resource, e);
				}
			}

			return true;
		}

		@Override
		public void fail(final Throwable t) {
			ResourcePackOptimizer.LOGGER.debug("Couldn't close old resources", t);
		}
	}
}
