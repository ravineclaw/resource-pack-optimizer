package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
}
