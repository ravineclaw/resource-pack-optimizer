package dev.ravineclaw.rpo.legacy;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.TreeMap;
import java.util.TreeSet;

final class TestPack implements PackFiles {
	final TreeMap<String, byte[]> files = new TreeMap<>();

	TestPack text(final String name, final String content) {
		this.files.put("minecraft/" + name, content.replace('\'', '"').getBytes(StandardCharsets.UTF_8));
		return this;
	}

	TestPack raw(final String name, final byte[] content) {
		this.files.put(name, content);
		return this;
	}

	TestPack image(final String name, final int width, final int height) {
		return this.image(name, width, height, 1);
	}

	TestPack image(final String name, final int width, final int height, final int seed) {
		this.files.put("minecraft/textures/" + name + ".png", LegacyPng.write(picture(width, height, seed)));
		return this;
	}

	static LegacyImage picture(final int width, final int height, final int seed) {
		LegacyImage image = new LegacyImage(width, height);
		for (int i = 0; i < image.pixels.length; i++) {
			image.pixels[i] = 0xFF000000 | (i * 31 + seed * 7919) & 0xFFFFFF;
		}

		return image;
	}

	TestPack models(final String... names) {
		for (String name : names) {
			this.text("models/" + name + ".json", "{}");
		}

		return this;
	}

	LegacyPlan plan(final TestPack vanilla, final int from, final int to) {
		return LegacyPlan.build(this, vanilla, from, to);
	}

	byte[] served(final LegacyPlan plan, final String name) throws IOException {
		String path = "minecraft/" + name;
		LegacyEntry entry = plan.entry(path, this);
		if (entry != null) {
			try (InputStream in = plan.open(entry, this)) {
				return in.readAllBytes();
			}
		}

		return plan.hides(path) ? null : this.files.get(path);
	}

	String servedText(final LegacyPlan plan, final String name) throws IOException {
		byte[] bytes = this.served(plan, name);
		return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8).replace('"', '\'');
	}

	LegacyImage servedImage(final LegacyPlan plan, final String name) throws IOException {
		byte[] bytes = this.served(plan, "textures/" + name + ".png");
		return bytes == null ? null : LegacyPng.read(new ByteArrayInputStream(bytes));
	}

	LegacyImage own(final String name) throws IOException {
		return LegacyPng.read(new ByteArrayInputStream(this.files.get("minecraft/textures/" + name + ".png")));
	}

	@Override
	public Collection<String> names() {
		return new TreeSet<>(this.files.keySet());
	}

	@Override
	public boolean has(final String name) {
		return this.files.containsKey(name);
	}

	@Override
	public InputStream open(final String name) throws IOException {
		byte[] bytes = this.files.get(name);
		if (bytes == null) {
			throw new FileNotFoundException(name);
		}

		return new ByteArrayInputStream(bytes);
	}
}
