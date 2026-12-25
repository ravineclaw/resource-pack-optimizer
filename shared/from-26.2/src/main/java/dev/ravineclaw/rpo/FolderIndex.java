package dev.ravineclaw.rpo;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.zip.CRC32C;
import org.jspecify.annotations.Nullable;

public final class FolderIndex {
	private static final long DIRECTORY = -2L;
	private static final long RECENT_MILLIS = 3_000L;
	private static final Map<Path, Known> KNOWN = new ConcurrentHashMap<>();

	private record Entry(Path path, long details, boolean directory, boolean recent) {
	}

	private record Known(long details, boolean settled, long content, long token) {
	}

	private final Map<String, List<Entry>> files;
	private final boolean failed;
	private volatile long version;
	private volatile boolean versioned;

	private FolderIndex(final Map<String, List<Entry>> files, final boolean failed) {
		this.files = files;
		this.failed = failed;
	}

	public static FolderIndex read(final Path top) {
		Map<String, List<Entry>> files = new HashMap<>();
		if (!Files.isDirectory(top)) {
			return new FolderIndex(files, false);
		}

		long now = System.currentTimeMillis();
		try {
			Files.walkFileTree(top, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
				@Override
				public FileVisitResult preVisitDirectory(final Path directory, final BasicFileAttributes attributes) {
					if (!directory.equals(top)) {
						this.add(new Entry(directory, DIRECTORY, true, false));
					}

					return FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult visitFile(final Path file, final BasicFileAttributes attributes) {
					long modified = attributes.lastModifiedTime().to(TimeUnit.NANOSECONDS);
					long details = PackFingerprints.hashMix(PackFingerprints.hashStart(), attributes.size());
					details = PackFingerprints.hashMix(details, modified);
					details = PackFingerprints.hashMix(details, attributes.creationTime().to(TimeUnit.NANOSECONDS));
					this.add(new Entry(file, details, false, now - attributes.lastModifiedTime().toMillis() <= RECENT_MILLIS));
					return FileVisitResult.CONTINUE;
				}

				private void add(final Entry entry) {
					String key = top.relativize(entry.path()).toString().replace('\\', '/').toLowerCase(Locale.ROOT);
					files.computeIfAbsent(key, k -> new ArrayList<>(1)).add(entry);
				}
			});
		} catch (IOException | RuntimeException e) {
			ResourcePackOptimizer.LOGGER.debug("Couldn't index folder pack {}", top, e);
			return new FolderIndex(Map.of(), true);
		}

		return new FolderIndex(files, false);
	}

	public long @Nullable [] tokens(final String path) {
		if (this.failed) {
			return new long[] {PackFingerprints.UNKNOWN};
		}

		List<Entry> found = this.files.get(path.toLowerCase(Locale.ROOT));
		return found == null ? null : found.stream().mapToLong(FolderIndex::token).toArray();
	}

	public long version() {
		if (!this.versioned) {
			synchronized (this) {
				if (!this.versioned) {
					this.version = this.computeVersion();
					this.versioned = true;
				}
			}
		}

		return this.version;
	}

	private long computeVersion() {
		if (this.failed) {
			return PackFingerprints.UNKNOWN;
		}

		String[] keys = this.files.keySet().toArray(String[]::new);
		Arrays.sort(keys);
		long hash = PackFingerprints.hashStart();
		for (String key : keys) {
			hash = PackFingerprints.hashMix(hash, PackFingerprints.hashString(key));
			for (Entry entry : this.files.get(key)) {
				long token = token(entry);
				if (token == PackFingerprints.UNKNOWN) {
					return PackFingerprints.UNKNOWN;
				}

				hash = PackFingerprints.hashMix(hash, PackFingerprints.hashString(entry.path().getFileName().toString()));
				hash = PackFingerprints.hashMix(hash, token);
			}
		}

		return hash;
	}

	private static long token(final Entry entry) {
		if (entry.directory()) {
			return DIRECTORY;
		}

		Known known = KNOWN.get(entry.path());
		boolean sameDetails = known != null && known.details() == entry.details();
		if (sameDetails && known.settled()) {
			return known.token();
		}

		if (!sameDetails && !entry.recent()) {
			KNOWN.put(entry.path(), new Known(entry.details(), true, 0L, entry.details()));
			return entry.details();
		}

		long content = content(entry.path());
		if (content == PackFingerprints.UNKNOWN) {
			KNOWN.remove(entry.path());
			return PackFingerprints.UNKNOWN;
		}

		long token = sameDetails && known.content() == content ? known.token() : PackFingerprints.hashMix(entry.details(), content);
		KNOWN.put(entry.path(), new Known(entry.details(), !entry.recent(), content, token));
		return token;
	}

	private static long content(final Path file) {
		try (InputStream in = Files.newInputStream(file)) {
			CRC32C crc = new CRC32C();
			byte[] buffer = new byte[16384];
			long size = 0L;
			int read;
			while ((read = in.read(buffer)) > 0) {
				crc.update(buffer, 0, read);
				size += read;
			}

			return PackFingerprints.hashMix(crc.getValue(), size);
		} catch (IOException | SecurityException e) {
			return PackFingerprints.UNKNOWN;
		}
	}
}
