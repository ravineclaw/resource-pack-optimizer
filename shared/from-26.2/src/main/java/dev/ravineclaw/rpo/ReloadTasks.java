package dev.ravineclaw.rpo;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

public final class ReloadTasks {
	private static final Set<Task> WAITING = new LinkedHashSet<>();

	private ReloadTasks() {
	}

	public static Executor tracked(final Executor mainThread) {
		return command -> {
			Task task = new Task(command);
			synchronized (WAITING) {
				WAITING.add(task);
			}

			try {
				mainThread.execute(task);
			} catch (RuntimeException | Error e) {
				task.claim();
				throw e;
			}
		};
	}

	public static int restoreDropped(final Executor queue) {
		List<Task> dropped;
		synchronized (WAITING) {
			dropped = new ArrayList<>(WAITING);
		}

		dropped.forEach(queue::execute);
		return dropped.size();
	}

	private static final class Task implements Runnable {
		private final Runnable command;

		private Task(final Runnable command) {
			this.command = command;
		}

		private boolean claim() {
			synchronized (WAITING) {
				return WAITING.remove(this);
			}
		}

		@Override
		public void run() {
			if (this.claim()) {
				this.command.run();
			}
		}
	}
}
