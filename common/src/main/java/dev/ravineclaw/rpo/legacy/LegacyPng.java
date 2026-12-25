package dev.ravineclaw.rpo.legacy;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

final class LegacyPng {
	private static final long SIGNATURE = 0x89504E470D0A1A0AL;
	private static final int IHDR = 0x49484452;
	private static final int PLTE = 0x504C5445;
	private static final int TRNS = 0x74524E53;
	private static final int IDAT = 0x49444154;
	private static final int IEND = 0x49454E44;
	private static final int MAX_SIDE = 16384;
	private static final int MAX_PIXELS = 1 << 26;
	private static final int[][] PASSES = {{0, 0, 8, 8}, {4, 0, 8, 8}, {0, 4, 4, 8}, {2, 0, 4, 4}, {0, 2, 2, 4}, {1, 0, 2, 2}, {0, 1, 1, 2}};

	private LegacyPng() {
	}

	record Size(int width, int height) {
		boolean hasShape(final int w, final int h) {
			return (long)this.width * h == (long)this.height * w;
		}
	}

	private record Header(int width, int height, int depth, int color, boolean interlaced) {
		int channels() {
			return switch (this.color) {
				case 0, 3 -> 1;
				case 4 -> 2;
				case 2 -> 3;
				default -> 4;
			};
		}

		int rowBytes(final int pixels) {
			return (pixels * this.channels() * this.depth + 7) / 8;
		}
	}

	static Size size(final InputStream stream) throws IOException {
		Header header = header(new DataInputStream(stream));
		return new Size(header.width, header.height);
	}

	private static Header header(final DataInputStream in) throws IOException {
		if (in.readLong() != SIGNATURE || in.readInt() != 13 || in.readInt() != IHDR) {
			throw new IOException("Not a PNG");
		}

		int width = in.readInt();
		int height = in.readInt();
		int depth = in.readUnsignedByte();
		int color = in.readUnsignedByte();
		int compression = in.readUnsignedByte();
		int filter = in.readUnsignedByte();
		int interlace = in.readUnsignedByte();
		in.readInt();
		boolean depthOk = switch (color) {
			case 0 -> depth == 1 || depth == 2 || depth == 4 || depth == 8 || depth == 16;
			case 3 -> depth == 1 || depth == 2 || depth == 4 || depth == 8;
			case 2, 4, 6 -> depth == 8 || depth == 16;
			default -> false;
		};
		if (!depthOk || compression != 0 || filter != 0 || interlace > 1) {
			throw new IOException("Unsupported PNG");
		}

		if (width <= 0 || height <= 0 || width > MAX_SIDE || height > MAX_SIDE || (long)width * height > MAX_PIXELS) {
			throw new IOException("Unsupported PNG size " + width + "x" + height);
		}

		return new Header(width, height, depth, color, interlace == 1);
	}

	static LegacyImage read(final InputStream stream) throws IOException {
		DataInputStream in = new DataInputStream(stream);
		Header header = header(in);
		int total = 0;
		int[][] passes = header.interlaced ? PASSES : new int[][] {{0, 0, 1, 1}};
		for (int[] pass : passes) {
			int w = passSize(header.width, pass[0], pass[2]);
			int h = passSize(header.height, pass[1], pass[3]);
			if (w > 0) {
				total = Math.addExact(total, Math.multiplyExact(h, header.rowBytes(w) + 1));
			}
		}

		byte[] raw = new byte[total];
		int filled = 0;
		int[] palette = null;
		byte[] transparency = null;
		Inflater inflater = new Inflater();
		try {
			while (true) {
				int length = in.readInt();
				int type = in.readInt();
				if (length < 0) {
					throw new IOException("Broken PNG chunk");
				}

				if (type == IEND) {
					break;
				}

				if (type == PLTE || type == TRNS) {
					if (length > 768) {
						throw new IOException("Broken PNG chunk");
					}

					byte[] data = in.readNBytes(length);
					if (type == TRNS) {
						transparency = data;
					} else {
						palette = new int[data.length / 3];
						for (int i = 0; i < palette.length; i++) {
							palette[i] = 0xFF000000 | (data[i * 3] & 255) << 16 | (data[i * 3 + 1] & 255) << 8 | data[i * 3 + 2] & 255;
						}
					}
				} else if (type == IDAT) {
					byte[] buffer = new byte[Math.min(length, 32768)];
					int left = length;
					while (left > 0) {
						int read = in.readNBytes(buffer, 0, Math.min(left, buffer.length));
						if (read == 0) {
							throw new IOException("Truncated PNG");
						}

						left -= read;
						inflater.setInput(buffer, 0, read);
						while (filled < total && !inflater.needsInput() && !inflater.finished()) {
							int count = inflater.inflate(raw, filled, total - filled);
							if (count == 0 && (inflater.needsDictionary() || !inflater.needsInput() && !inflater.finished())) {
								throw new IOException("Broken PNG data");
							}

							filled += count;
						}
					}
				} else {
					in.skipNBytes(length);
				}

				in.readInt();
			}
		} catch (DataFormatException e) {
			throw new IOException("Broken PNG data", e);
		} finally {
			inflater.end();
		}

		if (filled < total) {
			throw new IOException("Truncated PNG");
		}

		if (header.color == 3) {
			if (palette == null) {
				throw new IOException("PNG without a palette");
			}

			for (int i = 0; transparency != null && i < Math.min(transparency.length, palette.length); i++) {
				palette[i] = palette[i] & 0xFFFFFF | (transparency[i] & 255) << 24;
			}
		}

		LegacyImage image = new LegacyImage(header.width, header.height);
		int offset = 0;
		for (int[] pass : passes) {
			int w = passSize(header.width, pass[0], pass[2]);
			int h = passSize(header.height, pass[1], pass[3]);
			if (w > 0 && h > 0) {
				unfilter(raw, offset, header.rowBytes(w), h, Math.max(1, header.channels() * header.depth / 8));
				for (int y = 0; y < h; y++) {
					int row = offset + y * (header.rowBytes(w) + 1) + 1;
					int target = (pass[1] + y * pass[3]) * header.width + pass[0];
					for (int x = 0; x < w; x++) {
						image.pixels[target + x * pass[2]] = pixel(header, raw, row, x, palette, transparency);
					}
				}

				offset += h * (header.rowBytes(w) + 1);
			}
		}

		return image;
	}

	private static int passSize(final int size, final int start, final int step) {
		return (size - start + step - 1) / step;
	}

	private static void unfilter(final byte[] raw, final int start, final int rowBytes, final int rows, final int bpp) throws IOException {
		for (int y = 0; y < rows; y++) {
			int row = start + y * (rowBytes + 1);
			int filter = raw[row++];
			int above = row - rowBytes - 1;
			if (filter < 0 || filter > 4) {
				throw new IOException("Broken PNG filter");
			}

			for (int i = 0; i < rowBytes && filter != 0; i++) {
				int left = i >= bpp ? raw[row + i - bpp] & 255 : 0;
				int up = y > 0 ? raw[above + i] & 255 : 0;
				int corner = y > 0 && i >= bpp ? raw[above + i - bpp] & 255 : 0;
				int guess = switch (filter) {
					case 1 -> left;
					case 2 -> up;
					case 3 -> (left + up) / 2;
					default -> paeth(left, up, corner);
				};
				raw[row + i] += (byte)guess;
			}
		}
	}

	private static int paeth(final int left, final int up, final int corner) {
		int p = left + up - corner;
		int a = Math.abs(p - left);
		int b = Math.abs(p - up);
		int c = Math.abs(p - corner);
		return a <= b && a <= c ? left : b <= c ? up : corner;
	}

	private static int pixel(final Header header, final byte[] raw, final int row, final int x, final int[] palette, final byte[] transparency) {
		int depth = header.depth;
		if (header.color == 0 || header.color == 3) {
			int value;
			int full;
			if (depth == 16) {
				value = raw[row + x * 2] & 255;
				full = value << 8 | raw[row + x * 2 + 1] & 255;
			} else {
				int bit = x * depth;
				value = (raw[row + (bit >> 3)] & 255) >> 8 - depth - (bit & 7) & (1 << depth) - 1;
				full = value;
			}

			if (header.color == 3) {
				return value < palette.length ? palette[value] : 0xFF000000;
			}

			int gray = depth < 8 ? value * 255 / ((1 << depth) - 1) : value;
			boolean clear = transparency != null && transparency.length >= 2 && ((transparency[0] & 255) << 8 | transparency[1] & 255) == full;
			return (clear ? 0 : 0xFF000000) | gray << 16 | gray << 8 | gray;
		}

		int bytes = depth / 8;
		int channels = header.channels();
		int at = row + x * channels * bytes;
		if (header.color == 4) {
			int gray = raw[at] & 255;
			return (raw[at + bytes] & 255) << 24 | gray << 16 | gray << 8 | gray;
		}

		int color = (raw[at] & 255) << 16 | (raw[at + bytes] & 255) << 8 | raw[at + 2 * bytes] & 255;
		if (header.color == 6) {
			return (raw[at + 3 * bytes] & 255) << 24 | color;
		}

		boolean clear = transparency != null && transparency.length >= 6;
		for (int i = 0; clear && i < 3; i++) {
			int wanted = (transparency[i * 2] & 255) << 8 | transparency[i * 2 + 1] & 255;
			int found = bytes == 2 ? (raw[at + i * 2] & 255) << 8 | raw[at + i * 2 + 1] & 255 : raw[at + i] & 255;
			clear = wanted == found;
		}

		return clear ? color : 0xFF000000 | color;
	}

	static byte[] write(final LegacyImage image) {
		int rowBytes = image.width * 4 + 1;
		byte[] raw = new byte[Math.multiplyExact(rowBytes, image.height)];
		int at = 0;
		int pixel = 0;
		for (int y = 0; y < image.height; y++) {
			at++;
			for (int x = 0; x < image.width; x++) {
				int argb = image.pixels[pixel++];
				raw[at++] = (byte)(argb >> 16);
				raw[at++] = (byte)(argb >> 8);
				raw[at++] = (byte)argb;
				raw[at++] = (byte)(argb >>> 24);
			}
		}

		ByteArrayOutputStream data = new ByteArrayOutputStream(raw.length + raw.length / 8192 + 64);
		Deflater deflater = new Deflater(Deflater.NO_COMPRESSION);
		deflater.setInput(raw);
		deflater.finish();
		byte[] buffer = new byte[16384];
		while (!deflater.finished()) {
			data.write(buffer, 0, deflater.deflate(buffer));
		}

		deflater.end();
		ByteArrayOutputStream out = new ByteArrayOutputStream(data.size() + 64);
		writeInt(out, (int)(SIGNATURE >>> 32));
		writeInt(out, (int)SIGNATURE);
		byte[] header = new byte[13];
		for (int i = 0; i < 4; i++) {
			header[i] = (byte)(image.width >>> 24 - i * 8);
			header[i + 4] = (byte)(image.height >>> 24 - i * 8);
		}

		header[8] = 8;
		header[9] = 6;
		chunk(out, IHDR, header);
		chunk(out, IDAT, data.toByteArray());
		chunk(out, IEND, new byte[0]);
		return out.toByteArray();
	}

	private static void chunk(final ByteArrayOutputStream out, final int type, final byte[] data) {
		writeInt(out, data.length);
		byte[] name = {(byte)(type >>> 24), (byte)(type >>> 16), (byte)(type >>> 8), (byte)type};
		CRC32 crc = new CRC32();
		crc.update(name);
		crc.update(data);
		out.writeBytes(name);
		out.writeBytes(data);
		writeInt(out, (int)crc.getValue());
	}

	private static void writeInt(final ByteArrayOutputStream out, final int value) {
		out.write(value >>> 24);
		out.write(value >>> 16);
		out.write(value >>> 8);
		out.write(value);
	}
}
