package dev.ravineclaw.rpo;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

public final class FileIdentity {
	private static final long SETTLED_MILLIS = 3_000L;
	private static final Map<Path, Verified> VERIFIED = new ConcurrentHashMap<>();

	public record Verified(long size, FileTime modified, String function, HashCode hash) {
		private boolean matches(final BasicFileAttributes attributes) {
			return attributes.isRegularFile() && attributes.size() == this.size && attributes.lastModifiedTime().equals(this.modified);
		}
	}

	private FileIdentity() {
	}

	public static @Nullable HashCode knownHash(final Path file, final HashFunction function) {
		Verified verified = verified(file, attributes(file));
		return verified != null && verified.function().equals(function.toString()) ? verified.hash() : null;
	}

	public static @Nullable BasicFileAttributes attributes(final Path file) {
		try {
			return Files.readAttributes(file, BasicFileAttributes.class);
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	public static void hashed(final Path file, final @Nullable BasicFileAttributes before, final HashFunction function, final HashCode hash) {
		BasicFileAttributes after = attributes(file);
		if (before == null || after == null || !after.isRegularFile() || after.size() != before.size() || !after.lastModifiedTime().equals(before.lastModifiedTime())) {
			return;
		}

		VERIFIED.put(key(file), new Verified(after.size(), after.lastModifiedTime(), function.toString(), hash));
	}

	public static @Nullable Verified beforeTouch(final Path file) {
		return verified(file, attributes(file));
	}

	public static void touched(final Path file, final Verified before) {
		BasicFileAttributes after = attributes(file);
		if (after != null && after.isRegularFile() && after.size() == before.size()) {
			VERIFIED.put(key(file), new Verified(after.size(), after.lastModifiedTime(), before.function(), before.hash()));
		}
	}

	public static String of(final Path file, final BasicFileAttributes attributes) {
		Verified verified = verified(file, attributes);
		return verified != null ? "hash:" + verified.hash() : Long.toString(attributes.lastModifiedTime().toMillis());
	}

	public static boolean isSettled(final Path file, final BasicFileAttributes attributes) {
		return verified(file, attributes) != null || System.currentTimeMillis() - attributes.lastModifiedTime().toMillis() >= SETTLED_MILLIS;
	}

	private static @Nullable Verified verified(final Path file, final @Nullable BasicFileAttributes attributes) {
		Verified verified = VERIFIED.get(key(file));
		return verified != null && attributes != null && verified.matches(attributes) ? verified : null;
	}

	private static Path key(final Path file) {
		return file.toAbsolutePath().normalize();
	}
}
