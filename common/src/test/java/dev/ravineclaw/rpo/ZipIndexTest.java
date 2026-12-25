package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ZipIndexTest {
	@TempDir
	Path folder;

	@Test
	void findsTheSameEntriesAsTheZipFile() throws IOException {
		try (ZipFile zip = this.zip("a.zip", "pack.mcmeta", "assets/", "assets/b/x.png", "assets/a/y.png", "assetsother.txt")) {
			ZipIndex index = ZipIndex.of(zip);
			for (String name : List.of("pack.mcmeta", "assets/", "assets", "assets/b/x.png", "assets/a/y.png")) {
				ZipEntry entry = index.entry(zip, name);
				assertNotNull(entry, name);
				assertEquals(zip.getEntry(name).getName(), entry.getName());
			}

			assertNull(index.entry(zip, "assets/b"));
			assertNull(index.entry(zip, "missing"));
			assertSame(index, ZipIndex.of(zip));
		}
	}

	@Test
	void listsOnlyThePrefixInOrder() throws IOException {
		try (ZipFile zip = this.zip("a.zip", "pack.mcmeta", "assets/b/x.png", "assets/a/y.png", "assetsother.txt")) {
			List<String> names = Collections.list(ZipIndex.of(zip).entriesWithPrefix("assets/")).stream().map(ZipEntry::getName).toList();
			assertEquals(List.of("assets/a/y.png", "assets/b/x.png"), names);
			assertFalse(ZipIndex.of(zip).entriesWithPrefix("data/").hasMoreElements());
		}
	}

	@Test
	void hashDependsOnContentAndNotOnOrder() throws IOException {
		try (ZipFile first = this.zip("a.zip", "a.txt", "b.txt");
			ZipFile reordered = this.zip("b.zip", "b.txt", "a.txt");
			ZipFile other = this.zip("c.zip", "a.txt", "c.txt")) {
			assertEquals(ZipIndex.of(first).contentHash(), ZipIndex.of(reordered).contentHash());
			assertNotEquals(ZipIndex.of(first).contentHash(), ZipIndex.of(other).contentHash());
		}
	}

	private ZipFile zip(final String file, final String... names) throws IOException {
		Path path = this.folder.resolve(file);
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(path))) {
			for (String name : names) {
				out.putNextEntry(new ZipEntry(name));
				if (!name.endsWith("/")) {
					out.write(name.getBytes(StandardCharsets.UTF_8));
				}

				out.closeEntry();
			}
		}

		return new ZipFile(path.toFile());
	}

	@Test
	void sameContentHasTheSameHash(@TempDir final Path folder) throws IOException {
		assertEquals(hash(zip(folder, "a.zip", "one", false), 60), hash(zip(folder, "b.zip", "one", false), 90));
		assertNotEquals(hash(zip(folder, "a2.zip", "one", false), 60), hash(zip(folder, "c.zip", "two", false), 60));
	}

	@Test
	void falseChecksumsFallBackToTheWholeFile(@TempDir final Path folder) throws IOException {
		Path pack = zip(folder, "a.zip", "one", true);
		long first = hash(pack, 60);
		assertEquals(first, hash(pack, 60, false));
		Files.move(zip(folder, "b.zip", "two", true), pack, StandardCopyOption.REPLACE_EXISTING);
		assertNotEquals(first, hash(pack, 30));
		assertEquals(PackFingerprints.UNKNOWN, hash(pack, 0));
	}

	@Test
	void entriesReadFromANewlyOpenedFile(@TempDir final Path folder) throws IOException {
		Path pack = zip(folder, "a.zip", "one", false);
		Files.setLastModifiedTime(pack, FileTime.from(Instant.now().minusSeconds(60)));
		ZipIndex index;
		try (ZipFile zip = new ZipFile(pack.toFile())) {
			index = ZipIndex.of(zip);
			assertFalse(index.isMisleading());
		}

		try (ZipFile zip = new ZipFile(pack.toFile())) {
			assertTrue(index == ZipIndex.of(zip));
			ZipEntry entry = ZipIndex.of(zip).entry(zip, "assets/a.txt");
			assertEquals("one", new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8));
		}
	}

	private static long hash(final Path pack, final long secondsAgo) throws IOException {
		return hash(pack, secondsAgo, true);
	}

	private static long hash(final Path pack, final long secondsAgo, final boolean touch) throws IOException {
		if (touch) {
			Files.setLastModifiedTime(pack, FileTime.from(Instant.now().minusSeconds(secondsAgo)));
		}

		try (ZipFile zip = new ZipFile(pack.toFile())) {
			return ZipIndex.of(zip).contentHash();
		}
	}

	private static Path zip(final Path folder, final String name, final String content, final boolean falseChecksums) throws IOException {
		Path file = folder.resolve(name);
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
			out.putNextEntry(new ZipEntry("assets/a.txt"));
			out.write(content.getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
		}

		if (falseChecksums) {
			byte[] bytes = Files.readAllBytes(file);
			for (int i = 0; i < bytes.length - 20; i++) {
				if (bytes[i] == 'P' && bytes[i + 1] == 'K' && bytes[i + 2] == 1 && bytes[i + 3] == 2) {
					bytes[i + 16] = bytes[i + 17] = bytes[i + 18] = bytes[i + 19] = 0;
				}
			}

			Files.write(file, bytes);
		}

		return file;
	}
}
