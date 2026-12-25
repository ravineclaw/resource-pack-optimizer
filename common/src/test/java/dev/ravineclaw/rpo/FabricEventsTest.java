package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class FabricEventsTest {
	private static class ArrayEvent {
		private final Object[] handlers = {"listener"};
	}

	private static class StableEvent extends ArrayEvent {
	}

	@Test
	void findsListenersInParentClasses() throws ReflectiveOperationException {
		StableEvent event = new StableEvent();
		assertArrayEquals(new Object[] {"listener"}, (Object[])FabricEvents.handlers(event).get(event));
	}

	@Test
	void refusesOtherEvents() {
		assertThrows(NoSuchFieldException.class, () -> FabricEvents.handlers(new Object()));
	}
}
