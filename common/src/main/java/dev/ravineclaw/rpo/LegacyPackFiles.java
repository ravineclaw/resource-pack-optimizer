package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.legacy.PackFiles;
import dev.ravineclaw.rpo.mixin.PathPackResourcesAccessor;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jspecify.annotations.Nullable;

public final class LegacyPackFiles implements PackFiles {
	private static final String ASSETS = "assets/";

	private interface Layer {
		void names(Collection<String> names) throws IOException;

		@Nullable IoSupplier<InputStream> file(String name);
	}

	private final List<Layer> layers;

	private LegacyPackFiles(final List<Layer> layers) {
		this.layers = layers;
	}

	public static @Nullable LegacyPackFiles of(final PackResources pack) {
		List<Layer> layers = new ArrayList<>();
		return collect(pack, layers) ? new LegacyPackFiles(layers) : null;
	}

	private static boolean collect(final PackResources pack, final List<Layer> layers) {
		List<PackResources> parts = PackLayers.of(pack);
		if (parts != null) {
			for (PackResources layer : parts) {
				if (!collect(layer, layers)) {
					return false;
				}
			}

			return true;
		}

		if (pack instanceof FilePackResources) {
			ZipReader zip = PackFingerprints.zip(pack);
			return zip != null && layers.add(new ZipLayer(zip));
		}

		if (pack instanceof PathPackResources) {
			Path root = ((PathPackResourcesAccessor)pack).rpo$getRoot();
			return root.getFileSystem() == FileSystems.getDefault() && layers.add(new FolderLayer(root.resolve("assets")));
		}

		return false;
	}

	@Override
	public Collection<String> names() {
		Set<String> names = new HashSet<>();
		try {
			for (Layer layer : this.layers) {
				layer.names(names);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		return names;
	}

	@Override
	public boolean has(final String name) {
		return this.file(name) != null;
	}

	@Override
	public InputStream open(final String name) throws IOException {
		IoSupplier<InputStream> file = this.file(name);
		if (file == null) {
			throw new FileNotFoundException(name);
		}

		return file.get();
	}

	public @Nullable IoSupplier<InputStream> file(final String name) {
		for (Layer layer : this.layers) {
			IoSupplier<InputStream> file = layer.file(name);
			if (file != null) {
				return file;
			}
		}

		return null;
	}

	private record ZipLayer(ZipReader zip) implements Layer {
		private String path(final String name) {
			return this.zip.prefix().isEmpty() ? ASSETS + name : this.zip.prefix() + "/" + ASSETS + name;
		}

		@Override
		public void names(final Collection<String> names) throws IOException {
			ZipFile file = this.zip.file();
			if (file == null) {
				throw new IOException("Can't open the pack");
			}

			String top = this.path("");
			Enumeration<ZipEntry> entries = ZipIndex.of(file).entriesWithPrefix(top);
			while (entries.hasMoreElements()) {
				ZipEntry entry = entries.nextElement();
				if (!entry.isDirectory()) {
					names.add(entry.getName().substring(top.length()));
				}
			}
		}

		@Override
		public @Nullable IoSupplier<InputStream> file(final String name) {
			ZipFile file = this.zip.file();
			ZipEntry entry = file == null ? null : ZipIndex.of(file).entry(file, this.path(name));
			return entry == null || entry.isDirectory() ? null : new ZipEntrySupplier(file, entry);
		}
	}

	private record FolderLayer(Path assets) implements Layer {
		@Override
		public void names(final Collection<String> names) throws IOException {
			if (!Files.isDirectory(this.assets)) {
				return;
			}

			try (Stream<Path> files = Files.walk(this.assets, FileVisitOption.FOLLOW_LINKS)) {
				files.filter(Files::isRegularFile).forEach(file -> names.add(this.assets.relativize(file).toString().replace('\\', '/')));
			} catch (UncheckedIOException e) {
				throw e.getCause();
			}
		}

		@Override
		public @Nullable IoSupplier<InputStream> file(final String name) {
			Path file = this.assets.resolve(name);
			return Files.isRegularFile(file) ? IoSupplier.create(file) : null;
		}
	}
}
