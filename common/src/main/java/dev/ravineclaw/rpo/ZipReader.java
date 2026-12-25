package dev.ravineclaw.rpo;

import java.util.zip.ZipFile;
import org.jspecify.annotations.Nullable;

interface ZipReader {
	@Nullable ZipFile file();

	String prefix();
}
