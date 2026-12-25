package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FolderIndexTest {
	@Test
	void unchangedFolderKeepsItsVersion(@TempDir final Path folder) throws IOException {
		write(folder, "a/b.png", "one", 60);
		write(folder, "c.json", "two", 0);
		FolderIndex first = FolderIndex.read(folder);
		FolderIndex second = FolderIndex.read(folder);
		assertEquals(first.version(), second.version());
		assertArrayEquals(first.tokens("a/b.png"), second.tokens("A/B.png"));
		assertNull(first.tokens("missing"));
	}

	@Test
	void editsAddedAndRemovedFilesAreNoticed(@TempDir final Path folder) throws IOException {
		write(folder, "a.png", "one", 60);
		long original = FolderIndex.read(folder).version();
		write(folder, "a.png", "two", 30);
		long edited = FolderIndex.read(folder).version();
		assertNotEquals(original, edited);
		write(folder, "b.png", "one", 60);
		assertNotEquals(edited, FolderIndex.read(folder).version());
		Files.delete(folder.resolve("b.png"));
		assertEquals(edited, FolderIndex.read(folder).version());
	}

	@Test
	void secondSaveWithTheSameTimeIsNoticed(@TempDir final Path folder) throws IOException {
		Path file = write(folder, "a.png", "one", 0);
		FileTime time = Files.getLastModifiedTime(file);
		long before = FolderIndex.read(folder).version();
		Files.writeString(file, "two");
		Files.setLastModifiedTime(file, time);
		assertNotEquals(before, FolderIndex.read(folder).version());
	}

	@Test
	void largeFolderIsFast(@TempDir final Path folder) throws IOException {
		for (int i = 0; i < 5_000; i++) {
			write(folder, "textures/" + i % 50 + "/" + i + ".png", "x", 60);
		}

		long start = System.nanoTime();
		assertNotNull(FolderIndex.read(folder).tokens("textures/0/0.png"));
		FolderIndex.read(folder).version();
		long millis = (System.nanoTime() - start) / 1_000_000L;
		assertTrue(millis < 15_000L, "took " + millis + " ms");
	}

	private static Path write(final Path folder, final String name, final String content, final long secondsAgo) throws IOException {
		Path file = folder.resolve(name);
		Files.createDirectories(file.getParent());
		Files.writeString(file, content);
		Files.setLastModifiedTime(file, FileTime.from(Instant.now().minusSeconds(secondsAgo)));
		return file;
	}
}
