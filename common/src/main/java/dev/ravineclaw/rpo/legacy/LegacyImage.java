package dev.ravineclaw.rpo.legacy;

import java.io.IOException;

final class LegacyImage {
	final int width;
	final int height;
	final int[] pixels;

	LegacyImage(final int width, final int height) {
		this(width, height, new int[Math.multiplyExact(width, height)]);
	}

	LegacyImage(final int width, final int height, final int[] pixels) {
		this.width = width;
		this.height = height;
		this.pixels = pixels;
	}

	LegacyImage crop(final int x, final int y, final int w, final int h) throws IOException {
		if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > this.width || y + h > this.height) {
			throw new IOException("Region outside of a " + this.width + "x" + this.height + " image");
		}

		LegacyImage result = new LegacyImage(w, h);
		for (int row = 0; row < h; row++) {
			System.arraycopy(this.pixels, (y + row) * this.width + x, result.pixels, row * w, w);
		}

		return result;
	}

	void put(final LegacyImage part, final int x, final int y) throws IOException {
		if (x < 0 || y < 0 || x + part.width > this.width || y + part.height > this.height) {
			throw new IOException("Part outside of a " + this.width + "x" + this.height + " image");
		}

		for (int row = 0; row < part.height; row++) {
			System.arraycopy(part.pixels, row * part.width, this.pixels, (y + row) * this.width + x, part.width);
		}
	}

	LegacyImage turned(final Turn turn) {
		boolean swap = turn == Turn.ROT90 || turn == Turn.ROT270;
		LegacyImage result = new LegacyImage(swap ? this.height : this.width, swap ? this.width : this.height);
		for (int y = 0; y < this.height; y++) {
			for (int x = 0; x < this.width; x++) {
				int toX = switch (turn) {
					case MIRROR_H, ROT180 -> this.width - 1 - x;
					case MIRROR_V -> x;
					case ROT90 -> this.height - 1 - y;
					case ROT270 -> y;
				};
				int toY = switch (turn) {
					case MIRROR_H -> y;
					case MIRROR_V, ROT180 -> this.height - 1 - y;
					case ROT90 -> x;
					case ROT270 -> this.width - 1 - x;
				};
				result.pixels[toY * result.width + toX] = this.pixels[y * this.width + x];
			}
		}

		return result;
	}

	enum Turn {
		MIRROR_H,
		MIRROR_V,
		ROT90,
		ROT180,
		ROT270;

		static Turn of(final String name) {
			return switch (name) {
				case "mirrorH" -> MIRROR_H;
				case "mirrorV" -> MIRROR_V;
				case "rot90" -> ROT90;
				case "rot180" -> ROT180;
				case "rot270" -> ROT270;
				default -> throw new IllegalArgumentException(name);
			};
		}
	}
}
