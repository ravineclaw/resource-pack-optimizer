package dev.ravineclaw.rpo;

import dev.ravineclaw.rpo.legacy.LegacyEntry;
import dev.ravineclaw.rpo.legacy.LegacyPlan;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jspecify.annotations.Nullable;

public final class LegacyPackResources implements PackResources {
	private final PackResources pack;
	private final PackResources untouched;
	private final LegacyInfo info;
	private final LegacyPackFiles files;
	private @Nullable LegacyPlan plan;
	private boolean planned;

	LegacyPackResources(final PackResources pack, final PackResources untouched, final LegacyInfo info, final LegacyPackFiles files) {
		this.pack = pack;
		this.untouched = untouched;
		this.info = info;
		this.files = files;
	}

	public PackResources pack() {
		return this.pack;
	}

	public LegacyInfo info() {
		return this.info;
	}

	public LegacyPackFiles files() {
		return this.files;
	}

	public synchronized @Nullable LegacyPlan plan() {
		if (!this.planned) {
			this.plan = LegacyPacks.plan(this);
			this.planned = true;
		}

		return this.plan;
	}

	public static boolean isShader(final String path) {
		return path.startsWith("shaders/") || path.startsWith("post_effect/");
	}

	private PackResources source(final String path) {
		return isShader(path) ? this.untouched : this.pack;
	}

	@Override
	public @Nullable IoSupplier<InputStream> getRootResource(final String... path) {
		return this.untouched.getRootResource(path);
	}

	@Override
	public @Nullable IoSupplier<InputStream> getResource(final PackType type, final Identifier location) {
		LegacyPlan plan = type == PackType.CLIENT_RESOURCES ? this.plan() : null;
		if (plan != null) {
			String path = location.getNamespace() + "/" + location.getPath();
			LegacyEntry entry = plan.entry(path, this.files);
			if (entry != null) {
				return this.supplier(plan, path, entry);
			}

			if (plan.hides(path)) {
				return null;
			}
		}

		return this.source(location.getPath()).getResource(type, location);
	}

	private @Nullable IoSupplier<InputStream> supplier(final LegacyPlan plan, final String path, final LegacyEntry entry) {
		return entry instanceof LegacyEntry.Moved moved ? this.files.file(moved.source()) : new LegacySupplier(plan, this.files, path, entry);
	}

	@Override
	public void listResources(final PackType type, final String namespace, final String directory, final PackResources.ResourceOutput output) {
		LegacyPlan plan = type == PackType.CLIENT_RESOURCES ? this.plan() : null;
		PackResources source = this.source(directory + "/");
		if (plan == null) {
			source.listResources(type, namespace, directory, output);
			return;
		}

		Set<String> translated = new HashSet<>();
		plan.list(namespace + "/" + directory + "/", this.files, (path, entry) -> {
			Identifier id = Identifier.tryBuild(namespace, path.substring(namespace.length() + 1));
			IoSupplier<InputStream> supplier = id == null ? null : this.supplier(plan, path, entry);
			if (supplier != null) {
				translated.add(path);
				output.accept(id, supplier);
			}
		});
		source.listResources(type, namespace, directory, (id, supplier) -> {
			String path = id.getNamespace() + "/" + id.getPath();
			if (!translated.contains(path) && !plan.hides(path)) {
				output.accept(id, supplier);
			}
		});
	}

	@Override
	public Set<String> getNamespaces(final PackType type) {
		Set<String> namespaces = new HashSet<>(this.pack.getNamespaces(type));
		if (type == PackType.CLIENT_RESOURCES && !namespaces.isEmpty()) {
			namespaces.add(Identifier.DEFAULT_NAMESPACE);
		}

		return namespaces;
	}

	@Override
	public <T> @Nullable T getMetadataSection(final MetadataSectionType<T> metadataSerializer) throws IOException {
		return this.untouched.getMetadataSection(metadataSerializer);
	}

	@Override
	public PackLocationInfo location() {
		return this.untouched.location();
	}

	@Override
	public void close() {
		this.pack.close();
		this.untouched.close();
	}
}
