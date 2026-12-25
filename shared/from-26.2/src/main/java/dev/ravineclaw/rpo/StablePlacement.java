package dev.ravineclaw.rpo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class StablePlacement {
	private static final int MAX_CELLS = 1 << 22;
	private static final long MIN_FREE_PIXELS = 1L << 20;
	private static final long MAX_HEADROOM_PIXELS = 4096L * 4096L;
	private static final long OVERSIZED_PIXELS = 1L << 22;
	private static final Comparator<Request> ORDER = Comparator.comparingInt((Request request) -> -request.height())
		.thenComparingInt(request -> -request.width())
		.thenComparing(Request::name);

	private StablePlacement() {
	}

	public record Slot(int x, int y, int width, int height) {
		boolean sameSize(final Request request) {
			return this.width == request.width() && this.height == request.height();
		}
	}

	public record Request(String name, int width, int height) {
	}

	public record Layout(int width, int height, int mipLevel, int padding, Map<String, Slot> slots, List<Slot> ghosts) {
		public Layout withoutGhosts() {
			return this.ghosts.isEmpty() ? this : new Layout(this.width, this.height, this.mipLevel, this.padding, this.slots, List.of());
		}
	}

	public record Size(int width, int height) {
	}

	public static int slotSize(final int size, final int padding, final int mipLevel) {
		int unit = 1 << mipLevel;
		return (size + padding * 2 + unit - 1) / unit * unit;
	}

	public static @Nullable Layout place(
		final @Nullable Layout old, final List<Request> requests, final int mipLevel, final int padding, final int maxSize, final boolean mayShrink
	) {
		if (old == null || old.mipLevel() != mipLevel || old.padding() != padding || old.width() > maxSize || old.height() > maxSize) {
			return null;
		}

		if (mayShrink && isOversized(old, requests)) {
			return null;
		}

		Map<String, Slot> placed = new HashMap<>(requests.size() * 2);
		List<Request> remaining = new ArrayList<>();
		int bits = old.width() | old.height();
		for (Request request : requests) {
			if (request.width() <= 0 || request.height() <= 0) {
				return null;
			}

			bits |= request.width() | request.height();
			Slot slot = old.slots().get(request.name());
			if (slot != null && slot.sameSize(request)) {
				if (placed.put(request.name(), slot) != null) {
					return null;
				}
			} else {
				remaining.add(request);
			}
		}

		List<Slot> ghosts = new ArrayList<>(old.ghosts());
		for (Map.Entry<String, Slot> entry : old.slots().entrySet()) {
			if (!placed.containsKey(entry.getKey())) {
				ghosts.add(entry.getValue());
			}
		}

		List<Slot> blocked = new ArrayList<>(placed.size() + ghosts.size());
		blocked.addAll(placed.values());
		blocked.addAll(ghosts);
		for (Slot slot : blocked) {
			bits |= slot.x() | slot.y() | slot.width() | slot.height();
		}

		int cell = Integer.lowestOneBit(bits);
		if (cell < 1 << mipLevel || (long)(old.width() / cell) * (old.height() / cell) > MAX_CELLS) {
			return null;
		}

		Grid grid = new Grid(old.width() / cell, old.height() / cell, blocked.size() + remaining.size());
		for (Slot slot : blocked) {
			if (!grid.occupy(slot.x() / cell, slot.y() / cell, slot.width() / cell, slot.height() / cell)) {
				return null;
			}
		}

		remaining.sort(ORDER);
		for (Request request : remaining) {
			int width = request.width() / cell;
			int height = request.height() / cell;
			if (!grid.find(width, height)) {
				return null;
			}

			Slot slot = new Slot(grid.foundX * cell, grid.foundY * cell, request.width(), request.height());
			if (!grid.occupy(grid.foundX, grid.foundY, width, height) || placed.put(request.name(), slot) != null) {
				return null;
			}
		}

		return new Layout(old.width(), old.height(), mipLevel, padding, Map.copyOf(placed), List.copyOf(ghosts));
	}

	public static Size withHeadroom(final int width, final int height, final long usedPixels, final int maxSize) {
		int newWidth = width;
		int newHeight = height;
		while (true) {
			long area = (long)newWidth * newHeight;
			if (area <= 0L || area - usedPixels >= Math.max(area / 4L, MIN_FREE_PIXELS) || area * 2L > MAX_HEADROOM_PIXELS) {
				return new Size(newWidth, newHeight);
			}

			if (newWidth <= newHeight && newWidth * 2 <= maxSize) {
				newWidth *= 2;
			} else if (newHeight * 2 <= maxSize) {
				newHeight *= 2;
			} else if (newWidth * 2 <= maxSize) {
				newWidth *= 2;
			} else {
				return new Size(newWidth, newHeight);
			}
		}
	}

	private static boolean isOversized(final Layout old, final List<Request> requests) {
		long area = (long)old.width() * old.height();
		if (area <= OVERSIZED_PIXELS) {
			return false;
		}

		long used = 0L;
		for (Request request : requests) {
			used += (long)request.width() * request.height();
		}

		return used < area / 8L;
	}

	private static final class Grid {
		private final int width;
		private final int height;
		private final int[] owners;
		private final int[] rightEdges;
		private int count;
		private int lastWidth;
		private int lastHeight;
		private int foundX;
		private int foundY;

		private Grid(final int width, final int height, final int capacity) {
			this.width = width;
			this.height = height;
			this.owners = new int[width * height];
			this.rightEdges = new int[capacity + 1];
		}

		private boolean occupy(final int x, final int y, final int slotWidth, final int slotHeight) {
			if (x < 0 || y < 0 || x + slotWidth > this.width || y + slotHeight > this.height) {
				return false;
			}

			int owner = ++this.count;
			this.rightEdges[owner] = x + slotWidth;
			for (int row = y; row < y + slotHeight; row++) {
				int base = row * this.width;
				for (int column = x; column < x + slotWidth; column++) {
					if (this.owners[base + column] != 0) {
						return false;
					}

					this.owners[base + column] = owner;
				}
			}

			return true;
		}

		private boolean find(final int slotWidth, final int slotHeight) {
			boolean resume = slotWidth == this.lastWidth && slotHeight == this.lastHeight;
			int x = resume ? this.foundX : 0;
			int y = resume ? this.foundY : 0;
			this.lastWidth = slotWidth;
			this.lastHeight = slotHeight;
			for (; y + slotHeight <= this.height; y++, x = 0) {
				while (x + slotWidth <= this.width) {
					int next = this.blockedUntil(x, y, slotWidth, slotHeight);
					if (next < 0) {
						this.foundX = x;
						this.foundY = y;
						return true;
					}

					x = next;
				}
			}

			return false;
		}

		private int blockedUntil(final int x, final int y, final int slotWidth, final int slotHeight) {
			for (int row = y; row < y + slotHeight; row++) {
				int base = row * this.width;
				for (int column = x + slotWidth - 1; column >= x; column--) {
					int owner = this.owners[base + column];
					if (owner != 0) {
						return this.rightEdges[owner];
					}
				}
			}

			return -1;
		}
	}
}
