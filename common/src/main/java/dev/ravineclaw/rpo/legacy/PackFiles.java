package dev.ravineclaw.rpo.legacy;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;

public interface PackFiles {
	Collection<String> names();

	boolean has(String name);

	InputStream open(String name) throws IOException;

	default byte[] read(final String name, final int limit) throws IOException {
		try (InputStream in = this.open(name)) {
			byte[] bytes = in.readNBytes(limit + 1);
			if (bytes.length > limit) {
				throw new IOException(name + " is too large");
			}

			return bytes;
		}
	}
}
