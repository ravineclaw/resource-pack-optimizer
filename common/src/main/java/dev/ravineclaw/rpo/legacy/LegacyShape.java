package dev.ravineclaw.rpo.legacy;

import java.io.IOException;
import java.util.List;

sealed interface LegacyShape {
	LegacyPng.Size size(LegacyPng.Size input);

	LegacyImage apply(LegacyImage input) throws IOException;

	int SMOOTH = 4;

	private static int scale(final int value, final int size, final int units) {
		long scaled = (long)value * size;
		return scaled % units == 0 ? (int)(scaled / units) : size >= units * SMOOTH ? Math.round((float)scaled / units) : -1;
	}

	private static boolean fits(final LegacyPng.Size input, final int unitsW, final int unitsH) {
		if (input.hasShape(unitsW, unitsH)) {
			return true;
		}

		double stretch = (double)input.width() * unitsH / ((double)input.height() * unitsW);
		return input.width() >= unitsW * SMOOTH && input.height() >= unitsH * SMOOTH && stretch > 0.99 && stretch < 1.01;
	}

	record Crop(int x, int y, int w, int h, int unitsW, int unitsH) implements LegacyShape {
		@Override
		public LegacyPng.Size size(final LegacyPng.Size input) {
			int left = scale(this.x, input.width(), this.unitsW);
			int top = scale(this.y, input.height(), this.unitsH);
			int width = scale(this.w, input.width(), this.unitsW);
			int height = scale(this.h, input.height(), this.unitsH);
			return !fits(input, this.unitsW, this.unitsH) || left < 0 || top < 0 || width <= 0 || height <= 0 || left + width > input.width() || top + height > input.height()
				? null
				: new LegacyPng.Size(width, height);
		}

		@Override
		public LegacyImage apply(final LegacyImage input) throws IOException {
			LegacyPng.Size size = this.size(new LegacyPng.Size(input.width, input.height));
			if (size == null) {
				throw new IOException("Unexpected image size " + input.width + "x" + input.height);
			}

			return input.crop(scale(this.x, input.width, this.unitsW), scale(this.y, input.height, this.unitsH), size.width(), size.height());
		}
	}

	record Part(Crop from, int toX, int toY, List<LegacyImage.Turn> turns) {
	}

	record Compose(int width, int height, int unitsW, int unitsH, List<Part> parts) implements LegacyShape {
		@Override
		public LegacyPng.Size size(final LegacyPng.Size input) {
			int w = scale(this.width, input.width(), this.unitsW);
			int h = scale(this.height, input.height(), this.unitsH);
			if (w <= 0 || h <= 0 || !fits(input, this.unitsW, this.unitsH)) {
				return null;
			}

			for (Part part : this.parts) {
				LegacyPng.Size piece = part.from.size(input);
				int left = scale(part.toX, input.width(), this.unitsW);
				int top = scale(part.toY, input.height(), this.unitsH);
				if (piece == null || left < 0 || top < 0) {
					return null;
				}

				for (LegacyImage.Turn turn : part.turns) {
					piece = turn == LegacyImage.Turn.ROT90 || turn == LegacyImage.Turn.ROT270 ? new LegacyPng.Size(piece.height(), piece.width()) : piece;
				}

				if (left + piece.width() > w || top + piece.height() > h) {
					return null;
				}
			}

			return new LegacyPng.Size(w, h);
		}

		@Override
		public LegacyImage apply(final LegacyImage input) throws IOException {
			LegacyPng.Size size = this.size(new LegacyPng.Size(input.width, input.height));
			if (size == null) {
				throw new IOException("Unexpected image size " + input.width + "x" + input.height);
			}

			LegacyImage result = new LegacyImage(size.width(), size.height());
			for (Part part : this.parts) {
				LegacyImage piece = part.from.apply(input);
				for (LegacyImage.Turn turn : part.turns) {
					piece = piece.turned(turn);
				}

				result.put(piece, scale(part.toX, input.width, this.unitsW), scale(part.toY, input.height, this.unitsH));
			}

			return result;
		}
	}

	record Mask() implements LegacyShape {
		private static final int CLOTH = 0xEBEBEB;

		@Override
		public LegacyPng.Size size(final LegacyPng.Size input) {
			return input;
		}

		@Override
		public LegacyImage apply(final LegacyImage input) {
			LegacyImage result = new LegacyImage(input.width, input.height);
			for (int i = 0; i < input.pixels.length; i++) {
				int pixel = input.pixels[i];
				result.pixels[i] = pixel >>> 24 == 0 ? 0 : (pixel >> 16 & 255) << 24 | CLOTH;
			}

			return result;
		}
	}

	record Frame(int index, int count) implements LegacyShape {
		@Override
		public LegacyPng.Size size(final LegacyPng.Size input) {
			return input.height() % input.width() == 0 ? new LegacyPng.Size(input.width(), input.width()) : null;
		}

		@Override
		public LegacyImage apply(final LegacyImage input) throws IOException {
			if (input.height % input.width != 0) {
				throw new IOException("Unexpected image size " + input.width + "x" + input.height);
			}

			int frames = input.height / input.width;
			return input.crop(0, (int)((long)this.index * frames / this.count) * input.width, input.width, input.width);
		}
	}
}
