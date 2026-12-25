package dev.ravineclaw.rpo;

import java.lang.reflect.Field;

final class FabricEvents {
	private FabricEvents() {
	}

	static Field handlers(final Object event) throws NoSuchFieldException {
		for (Class<?> type = event.getClass(); type != null; type = type.getSuperclass()) {
			for (Field field : type.getDeclaredFields()) {
				if (field.getName().equals("handlers")) {
					field.setAccessible(true);
					return field;
				}
			}
		}

		throw new NoSuchFieldException("handlers in " + event.getClass().getName());
	}
}
