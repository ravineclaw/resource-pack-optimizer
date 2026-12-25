package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class StablePlacementTest {
	private static final int[] SIZES = {16, 16, 16, 16, 32, 32, 64, 128};

	@Test
	void randomReloadsNeverMoveOrOverlapSprites() {
		int placed = 0;
		int refused = 0;
		for (int seed = 0; seed < 40; seed++) {
			Random random = new Random(seed);
			int mipLevel = random.nextInt(5);
			int padding = random.nextBoolean() ? 0 : 1 << mipLevel;
			Map<String, int[]> sprites = new HashMap<>();
			StablePlacement.Layout layout = empty(1024, 1024, mipLevel, padding);
			for (int reload = 0; reload < 50; reload++) {
				change(sprites, random);
				List<StablePlacement.Request> requests = requests(sprites, mipLevel, padding);
				Collections.shuffle(requests, random);
				StablePlacement.Layout next = StablePlacement.place(layout, requests, mipLevel, padding, 4096, false);
				if (next == null) {
					refused++;
					sprites.keySet().removeIf(name -> random.nextInt(3) > 0);
					layout = layout.withoutGhosts();
					continue;
				}

				placed++;
				assertValid(next, requests);
				assertKept(layout, next, requests);
				Collections.shuffle(requests, random);
				assertEquals(next, StablePlacement.place(layout, requests, mipLevel, padding, 4096, false));
				layout = random.nextInt(4) == 0 ? next : next.withoutGhosts();
			}
		}

		assertTrue(placed > 1000, "placed " + placed);
		assertTrue(refused > 0, "refused " + refused);
	}

	@Test
	void freedSlotsStayBlockedUntilReleased() {
		StablePlacement.Layout old = new StablePlacement.Layout(32, 16, 0, 0, Map.of("a", slot(0), "b", slot(16)), List.of());
		List<StablePlacement.Request> swapped = List.of(new StablePlacement.Request("a", 16, 16), new StablePlacement.Request("c", 16, 16));
		assertNull(StablePlacement.place(old, swapped, 0, 0, 1024, false));
		StablePlacement.Layout removed = StablePlacement.place(old, List.of(new StablePlacement.Request("a", 16, 16)), 0, 0, 1024, false);
		assertNotNull(removed);
		assertEquals(List.of(slot(16)), removed.ghosts());
		assertNull(StablePlacement.place(removed, swapped, 0, 0, 1024, false));
		StablePlacement.Layout reused = StablePlacement.place(removed.withoutGhosts(), swapped, 0, 0, 1024, false);
		assertNotNull(reused);
		assertEquals(slot(16), reused.slots().get("c"));
	}

	@Test
	void differentMipLevelOrPaddingIsRefused() {
		StablePlacement.Layout old = empty(1024, 1024, 4, 16);
		List<StablePlacement.Request> requests = List.of(new StablePlacement.Request("a", 48, 48));
		assertNotNull(StablePlacement.place(old, requests, 4, 16, 1024, false));
		assertNull(StablePlacement.place(old, requests, 3, 16, 1024, false));
		assertNull(StablePlacement.place(old, requests, 4, 8, 1024, false));
		assertNull(StablePlacement.place(old, requests, 4, 16, 512, false));
		assertNull(StablePlacement.place(old, List.of(new StablePlacement.Request("a", 50, 48)), 4, 16, 1024, false));
		assertNull(StablePlacement.place(null, requests, 4, 16, 1024, false));
	}

	@Test
	void overlappingOldLayoutIsRefused() {
		StablePlacement.Layout old = new StablePlacement.Layout(64, 64, 0, 0, Map.of("a", slot(0), "b", new StablePlacement.Slot(8, 0, 16, 16)), List.of());
		List<StablePlacement.Request> requests = List.of(new StablePlacement.Request("a", 16, 16), new StablePlacement.Request("b", 16, 16));
		assertNull(StablePlacement.place(old, requests, 0, 0, 1024, false));
	}

	@Test
	void oversizedAtlasMayShrinkOnlyWhenAllowed() {
		StablePlacement.Layout old = empty(4096, 4096, 0, 0);
		List<StablePlacement.Request> requests = List.of(new StablePlacement.Request("a", 16, 16));
		assertNotNull(StablePlacement.place(old, requests, 0, 0, 8192, false));
		assertNull(StablePlacement.place(old, requests, 0, 0, 8192, true));
	}

	@Test
	void headroomLeavesFreeSpaceAndRespectsLimits() {
		assertEquals(new StablePlacement.Size(2048, 1024), StablePlacement.withHeadroom(1024, 512, 440_000L, 16384));
		assertEquals(new StablePlacement.Size(2048, 2048), StablePlacement.withHeadroom(2048, 2048, 3_000_000L, 16384));
		assertEquals(new StablePlacement.Size(1024, 1024), StablePlacement.withHeadroom(1024, 1024, 1_000_000L, 1024));
		assertEquals(new StablePlacement.Size(8192, 4096), StablePlacement.withHeadroom(8192, 4096, 33_000_000L, 16384));
	}

	private static StablePlacement.Slot slot(final int x) {
		return new StablePlacement.Slot(x, 0, 16, 16);
	}

	private static StablePlacement.Layout empty(final int width, final int height, final int mipLevel, final int padding) {
		return new StablePlacement.Layout(width, height, mipLevel, padding, Map.of(), List.of());
	}

	private static void change(final Map<String, int[]> sprites, final Random random) {
		sprites.keySet().removeIf(name -> random.nextInt(12) == 0);
		int added = random.nextInt(60);
		for (int i = 0; i < added; i++) {
			sprites.put("sprite" + random.nextInt(600), new int[] {SIZES[random.nextInt(SIZES.length)], SIZES[random.nextInt(SIZES.length)]});
		}
	}

	private static List<StablePlacement.Request> requests(final Map<String, int[]> sprites, final int mipLevel, final int padding) {
		List<StablePlacement.Request> requests = new ArrayList<>();
		sprites.forEach((name, size) -> requests.add(
			new StablePlacement.Request(name, StablePlacement.slotSize(size[0], padding, mipLevel), StablePlacement.slotSize(size[1], padding, mipLevel))
		));
		return requests;
	}

	private static void assertValid(final StablePlacement.Layout layout, final List<StablePlacement.Request> requests) {
		assertEquals(requests.size(), layout.slots().size());
		boolean[] used = new boolean[layout.width() * layout.height()];
		List<StablePlacement.Slot> all = new ArrayList<>(layout.slots().values());
		all.addAll(layout.ghosts());
		int unit = 1 << layout.mipLevel();
		for (StablePlacement.Slot slot : all) {
			assertEquals(0, (slot.x() | slot.y() | slot.width() | slot.height()) % unit);
			assertTrue(slot.x() >= 0 && slot.y() >= 0 && slot.x() + slot.width() <= layout.width() && slot.y() + slot.height() <= layout.height());
			for (int y = slot.y(); y < slot.y() + slot.height(); y++) {
				for (int x = slot.x(); x < slot.x() + slot.width(); x++) {
					assertFalse(used[y * layout.width() + x], "overlap");
					used[y * layout.width() + x] = true;
				}
			}
		}

		for (StablePlacement.Request request : requests) {
			assertTrue(layout.slots().get(request.name()).sameSize(request));
		}
	}

	private static void assertKept(final StablePlacement.Layout old, final StablePlacement.Layout next, final List<StablePlacement.Request> requests) {
		for (StablePlacement.Request request : requests) {
			StablePlacement.Slot before = old.slots().get(request.name());
			if (before != null && before.sameSize(request)) {
				assertEquals(before, next.slots().get(request.name()));
			}
		}
	}
}
