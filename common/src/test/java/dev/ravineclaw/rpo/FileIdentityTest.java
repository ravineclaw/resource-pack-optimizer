package dev.ravineclaw.rpo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.hash.HashFunction;
import com.google.common.hash.Hashing;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileIdentityTest {
	@SuppressWarnings("deprecation")
	private static final HashFunction SHA1 = Hashing.sha1();

	@Test
	void touchingAVerifiedFileKeepsItsIdentity(@TempDir final Path directory) throws IOException {
		Path pack = verified(directory, "one");
		String before = FileIdentity.of(pack, FileIdentity.attributes(pack));
		FileIdentity.Verified known = FileIdentity.beforeTouch(pack);
		assertNotNull(known);
		Files.setLastModifiedTime(pack, FileTime.from(Instant.now().plusSeconds(60)));
		FileIdentity.touched(pack, known);
		assertEquals(before, FileIdentity.of(pack, FileIdentity.attributes(pack)));
		assertNotNull(FileIdentity.knownHash(pack, SHA1));
		assertTrue(FileIdentity.isSettled(pack, FileIdentity.attributes(pack)));
	}

	@Test
	void changedFileLosesItsIdentity(@TempDir final Path directory) throws IOException {
		Path pack = verified(directory, "one");
		Files.writeString(pack, "two");
		Files.setLastModifiedTime(pack, FileTime.from(Instant.now().plusSeconds(60)));
		assertNull(FileIdentity.knownHash(pack, SHA1));
		assertNull(FileIdentity.beforeTouch(pack));
		assertFalse(FileIdentity.of(pack, FileIdentity.attributes(pack)).startsWith("hash:"));
		assertFalse(FileIdentity.isSettled(pack, FileIdentity.attributes(pack)));
	}

	@Test
	void anotherHashFunctionIsNotMixedUp(@TempDir final Path directory) throws IOException {
		Path pack = verified(directory, "one");
		assertNull(FileIdentity.knownHash(pack, Hashing.sha256()));
	}

	private static Path verified(final Path directory, final String content) throws IOException {
		Path pack = Files.writeString(directory.resolve("pack.zip"), content);
		FileIdentity.hashed(pack, FileIdentity.attributes(pack), SHA1, SHA1.hashBytes(Files.readAllBytes(pack)));
		assertNotNull(FileIdentity.knownHash(pack, SHA1));
		return pack;
	}
}
