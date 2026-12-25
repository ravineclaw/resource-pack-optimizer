package dev.ravineclaw.rpo.legacy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import org.junit.jupiter.api.Test;

class LegacyPicturesTest {
	private static final TestPack VANILLA = new TestPack();

	private static void assertSame(final LegacyImage expected, final LegacyImage actual) {
		assertNotNull(actual);
		assertEquals(expected.width, actual.width);
		assertEquals(expected.height, actual.height);
		assertArrayEquals(expected.pixels, actual.pixels);
	}

	@Test
	void guiSheetIsCutIntoSprites() throws IOException {
		TestPack pack = new TestPack().image("gui/widgets", 256, 256).image("gui/icons", 512, 512);
		LegacyPlan plan = pack.plan(VANILLA, 3, 88);
		assertSame(pack.own("gui/widgets").crop(0, 66, 200, 20), pack.servedImage(plan, "gui/sprites/widget/button"));
		assertSame(pack.own("gui/icons").crop(104, 0, 18, 18), pack.servedImage(plan, "gui/sprites/hud/heart/full"));
		assertTrue(pack.servedText(plan, "textures/gui/sprites/widget/button.png.mcmeta").contains("nine_slice"));
		assertNull(plan.entry("minecraft/textures/gui/sprites/hud/heart/frozen_full.png", pack));
		assertTrue(plan.isComplete(), plan.lost()::toString);
		assertTrue(plan.picturesReadable(pack));
	}

	@Test
	void regionsThatDidNotExistYetStayVanilla() {
		TestPack pack = new TestPack().image("gui/icons", 256, 256).image("gui/widgets", 256, 256);
		LegacyPlan old = pack.plan(VANILLA, 1, 88);
		assertNull(old.entry("minecraft/textures/gui/sprites/hud/hotbar_attack_indicator_progress.png", pack));
		assertNull(old.entry("minecraft/textures/gui/sprites/hud/hotbar_offhand_left.png", pack));
		assertNotNull(pack.plan(VANILLA, 2, 88).entry("minecraft/textures/gui/sprites/hud/hotbar_offhand_left.png", pack));
	}

	@Test
	void newNameWinsOverTranslatedOne() throws IOException {
		TestPack pack = new TestPack().image("gui/widgets", 256, 256).image("gui/sprites/widget/button", 200, 20, 5).image("gui/sprites/hud/hotbar", 182, 22, 6);
		LegacyPlan plan = pack.plan(VANILLA, 15, 88);
		assertSame(pack.own("gui/sprites/widget/button"), pack.servedImage(plan, "gui/sprites/widget/button"));
		assertSame(pack.own("gui/sprites/hud/hotbar"), pack.servedImage(plan, "gui/sprites/hud/hotbar"));
		assertNull(pack.served(plan, "textures/gui/sprites/widget/button.png.mcmeta"));
		assertNotNull(plan.entry("minecraft/textures/gui/sprites/widget/button_disabled.png", pack));
	}

	@Test
	void oddSizesAreLeftAlone() {
		TestPack pack = new TestPack().image("gui/icons", 250, 250).image("gui/widgets", 256, 128).image("entity/signs/oak", 33, 17).image("items/clock", 16, 40);
		LegacyPlan plan = pack.plan(VANILLA, 1, 88);
		assertNull(plan.entry("minecraft/textures/gui/sprites/hud/heart/full.png", pack));
		assertNull(plan.entry("minecraft/textures/gui/sprites/widget/button.png", pack));
		assertNull(plan.entry("minecraft/textures/block/oak_sign.png", pack));
		assertNull(plan.entry("minecraft/textures/item/clock_00.png", pack));
	}

	@Test
	void brokenPicturesAreNotOffered() {
		TestPack pack = new TestPack().image("gui/icons", 256, 256).raw("minecraft/textures/gui/bars.png", new byte[] {1, 2, 3});
		byte[] whole = pack.files.get("minecraft/textures/gui/icons.png");
		pack.raw("minecraft/textures/gui/icons.png", Arrays.copyOf(whole, whole.length / 2));
		LegacyPlan plan = pack.plan(VANILLA, 15, 88);
		assertNull(plan.entry("minecraft/textures/gui/sprites/hud/heart/full.png", pack));
		assertNull(plan.entry("minecraft/textures/gui/sprites/boss_bar/pink_progress.png", pack));
		plan.list("minecraft/textures/gui/sprites/", pack, (path, entry) -> assertFalse(path.contains("heart"), path));
		assertFalse(plan.picturesReadable(pack));
	}

	@Test
	void sheetsBeforeParticlesWereSplit() throws IOException {
		TestPack pack = new TestPack()
			.image("particle/particles", 128, 128)
			.image("painting/paintings_kristoffer_zetterstrand", 256, 256)
			.image("gui/container/inventory", 256, 256)
			.image("map/map_icons", 32, 32);
		LegacyPlan plan = pack.plan(VANILLA, 3, 88);
		assertSame(pack.own("particle/particles").crop(0, 24, 8, 8), pack.servedImage(plan, "particle/flame"));
		assertSame(pack.own("particle/particles").crop(8, 16, 8, 8), pack.servedImage(plan, "entity/fishing/fishing_hook"));
		assertSame(pack.own("painting/paintings_kristoffer_zetterstrand").crop(64, 0, 16, 16), pack.servedImage(plan, "painting/bomb"));
		assertSame(pack.own("gui/container/inventory").crop(0, 198, 18, 18), pack.servedImage(plan, "mob_effect/speed"));
		assertSame(pack.own("map/map_icons").crop(0, 0, 8, 8), pack.servedImage(plan, "map/decorations/player"));
		assertNull(plan.entry("minecraft/textures/map/decorations/white_banner.png", pack));
	}

	@Test
	void clockStripBecomesFrames() throws IOException {
		TestPack pack = new TestPack().image("items/clock", 16, 1024).image("items/compass", 32, 32);
		LegacyPlan plan = pack.plan(VANILLA, 1, 88);
		assertSame(pack.own("items/clock").crop(0, 16 * 63, 16, 16), pack.servedImage(plan, "item/clock_63"));
		assertSame(pack.own("items/compass"), pack.servedImage(plan, "item/compass_31"));
	}

	@Test
	void chestsTurnAround() throws IOException {
		TestPack pack = new TestPack().image("entity/chest/normal", 64, 64).image("entity/chest/normal_double", 128, 64);
		LegacyPlan plan = pack.plan(VANILLA, 4, 88);
		LegacyImage old = pack.own("entity/chest/normal");
		LegacyImage now = pack.servedImage(plan, "entity/chest/normal");
		assertSame(old.crop(28, 0, 14, 14).turned(LegacyImage.Turn.MIRROR_V), now.crop(14, 0, 14, 14));
		assertSame(old.crop(42, 33, 14, 10).turned(LegacyImage.Turn.ROT180), now.crop(14, 33, 14, 10));
		assertSame(pack.own("entity/chest/normal_double").crop(59, 0, 15, 14).turned(LegacyImage.Turn.MIRROR_V), pack.servedImage(plan, "entity/chest/normal_left").crop(14, 0, 15, 14));
		TestPack current = new TestPack().image("entity/chest/normal", 64, 64).image("entity/chest/normal_left", 64, 64, 2);
		LegacyPlan kept = current.plan(VANILLA, 4, 88);
		assertSame(current.own("entity/chest/normal"), current.servedImage(kept, "entity/chest/normal"));
	}

	@Test
	void bedsAndSignsBecomeBlockTextures() throws IOException {
		TestPack pack = new TestPack().image("entity/bed/silver", 64, 64).image("entity/sign", 128, 64);
		LegacyPlan plan = pack.plan(VANILLA, 3, 88);
		assertSame(pack.own("entity/bed/silver").crop(6, 6, 16, 16), pack.servedImage(plan, "block/light_gray_bed_head_up"));
		LegacyImage sign = pack.servedImage(plan, "block/oak_sign");
		assertEquals(64, sign.width);
		assertSame(pack.own("entity/sign").crop(4, 0, 48, 28), sign.crop(0, 0, 48, 28));
		assertNull(pack.plan(VANILLA, 3, 84).entry("minecraft/textures/block/oak_sign.png", pack));
		assertNotNull(pack.plan(VANILLA, 3, 84).entry("minecraft/textures/entity/signs/oak.png", pack));
	}

	@Test
	void grownMobSheetsArePadded() throws IOException {
		TestPack pack = new TestPack().image("entity/cow/cow", 64, 32).image("entity/pig/pig", 128, 64).image("entity/slime/magmacube", 64, 32).image("entity/bat", 64, 64);
		LegacyPlan plan = pack.plan(VANILLA, 15, 88);
		LegacyImage cow = pack.servedImage(plan, "entity/cow/cow_temperate");
		assertEquals(64, cow.height);
		assertSame(pack.own("entity/cow/cow"), cow.crop(0, 0, 64, 32));
		assertEquals(0, cow.pixels[64 * 40]);
		assertEquals(128, pack.servedImage(plan, "entity/pig/pig_temperate").height);
		assertEquals(64, pack.servedImage(plan, "entity/slime/magmacube").height);
		assertNull(plan.entry("minecraft/textures/entity/bat/bat.png", pack));
		assertEquals(java.util.List.of("minecraft/textures/entity/bat.png"), plan.lost());
	}

	@Test
	void bannerPatternsBecomeTransparent() throws IOException {
		LegacyImage pattern = new LegacyImage(2, 2, new int[] {0xFFFFFFFF, 0xFF000000, 0x00553322, 0xFF808080});
		TestPack pack = new TestPack().raw("minecraft/textures/entity/banner/cross.png", LegacyPng.write(pattern));
		assertArrayEquals(new int[] {0xFFEBEBEB, 0x00EBEBEB, 0, 0x80EBEBEB}, pack.servedImage(pack.plan(VANILLA, 4, 88), "entity/banner/cross").pixels);
		assertNull(pack.plan(VANILLA, 5, 88).entry("minecraft/textures/entity/banner/cross.png", pack));
	}

	@Test
	void oldHorsesFallBackToVanilla() {
		TestPack pack = new TestPack().image("entity/horse/horse_brown", 128, 128).image("entity/horse/horse_gray", 64, 64).image("entity/zombie_villager/zombie_villager", 64, 64);
		assertEquals(
			java.util.Set.of("minecraft/textures/entity/horse/horse_brown.png", "minecraft/textures/entity/zombie_villager/zombie_villager.png"),
			dropped(pack, 3)
		);
		assertEquals(java.util.Set.of(), dropped(pack, 4));
		assertEquals(java.util.Set.of("minecraft/textures/entity/zombie_villager/zombie_villager.png"), dropped(pack.image("entity/villager/farmer", 64, 64), 4));
	}

	private static java.util.Set<String> dropped(final TestPack pack, final int format) {
		LegacyPlan plan = pack.plan(VANILLA, format, 88);
		java.util.Set<String> found = new java.util.TreeSet<>(pack.names());
		found.removeIf(name -> !plan.hides(name));
		return found;
	}

	@Test
	void moonIsSplit() throws IOException {
		TestPack pack = new TestPack().image("environment/moon_phases", 128, 64).image("environment/sun", 32, 32);
		LegacyPlan plan = pack.plan(VANILLA, 64, 88);
		assertSame(pack.own("environment/moon_phases").crop(0, 32, 32, 32), pack.servedImage(plan, "environment/celestial/moon/new_moon"));
		assertSame(pack.own("environment/sun"), pack.servedImage(plan, "environment/celestial/sun"));
	}

	@Test
	void slightlyOffLargeSheetsStillWork() throws IOException {
		TestPack pack = new TestPack().image("environment/moon_phases", 1024, 508).image("entity/bed/red", 1024, 1020).image("entity/signs/oak", 1000, 500).image("gui/icons", 1500, 1500);
		LegacyPlan plan = pack.plan(VANILLA, 15, 88);
		LegacyImage moon = pack.servedImage(plan, "environment/celestial/moon/waxing_gibbous");
		assertEquals(256, moon.width);
		assertEquals(254, moon.height);
		plan.list("minecraft/", pack, (path, entry) -> {
			try {
				assertNotNull(plan.open(entry, pack));
			} catch (IOException e) {
				throw new AssertionError(path, e);
			}
		});
	}

	@Test
	void outdatedFontGridsFallBack() throws IOException {
		TestPack pack = new TestPack().image("font/ascii", 128, 128).image("font/accented", 144, 216).image("font/nonlatin_european", 128, 104);
		LegacyPlan plan = pack.plan(new TestPack().image("font/ascii", 8, 8).image("font/accented", 8, 8).image("font/nonlatin_european", 8, 8), 4, 88);
		assertSame(pack.own("font/ascii"), pack.servedImage(plan, "font/ascii"));
		assertNull(pack.served(plan, "textures/font/accented.png"));
		assertNull(pack.served(plan, "textures/font/nonlatin_european.png"));
		assertFalse(plan.isComplete());
	}

	@Test
	void turnsMatchTheirNames() {
		LegacyImage image = new LegacyImage(2, 1, new int[] {1, 2});
		assertArrayEquals(new int[] {1, 2}, image.turned(LegacyImage.Turn.ROT90).pixels);
		assertArrayEquals(new int[] {2, 1}, image.turned(LegacyImage.Turn.ROT270).pixels);
		assertArrayEquals(new int[] {2, 1}, image.turned(LegacyImage.Turn.ROT180).pixels);
		assertArrayEquals(new int[] {2, 1}, image.turned(LegacyImage.Turn.MIRROR_H).pixels);
		assertArrayEquals(new int[] {1, 2}, image.turned(LegacyImage.Turn.MIRROR_V).pixels);
	}

	private static byte[] encode(final BufferedImage image, final boolean interlaced) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
		try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
			writer.setOutput(stream);
			ImageWriteParam param = writer.getDefaultWriteParam();
			if (interlaced) {
				param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
			}

			writer.write(null, new IIOImage(image, null, null), param);
		}

		writer.dispose();
		return out.toByteArray();
	}

	@Test
	void readsEveryKindOfPng() throws IOException {
		for (boolean interlaced : new boolean[] {false, true}) {
			BufferedImage color = new BufferedImage(13, 9, BufferedImage.TYPE_INT_ARGB);
			BufferedImage plain = new BufferedImage(13, 9, BufferedImage.TYPE_INT_RGB);
			for (int i = 0; i < 13 * 9; i++) {
				color.setRGB(i % 13, i / 13, i * 0x01234567);
				plain.setRGB(i % 13, i / 13, i * 0x00234567);
			}

			for (BufferedImage image : new BufferedImage[] {color, plain}) {
				LegacyImage read = LegacyPng.read(new ByteArrayInputStream(encode(image, interlaced)));
				assertArrayEquals(image.getRGB(0, 0, 13, 9, null, 0, 13), read.pixels);
			}

			for (int bits : new int[] {1, 2, 4, 8}) {
				int count = 1 << bits;
				byte[] r = new byte[count];
				byte[] a = new byte[count];
				for (int i = 0; i < count; i++) {
					r[i] = (byte)(i * 13);
					a[i] = (byte)(i == 0 ? 0 : 255);
				}

				BufferedImage indexed = new BufferedImage(13, 9, bits == 8 ? BufferedImage.TYPE_BYTE_INDEXED : BufferedImage.TYPE_BYTE_BINARY, new IndexColorModel(bits, count, r, r, r, a));
				for (int i = 0; i < 13 * 9; i++) {
					indexed.getRaster().setSample(i % 13, i / 13, 0, i % count);
				}

				LegacyImage read = LegacyPng.read(new ByteArrayInputStream(encode(indexed, interlaced)));
				assertArrayEquals(indexed.getRGB(0, 0, 13, 9, null, 0, 13), read.pixels);
			}

			BufferedImage gray = new BufferedImage(13, 9, BufferedImage.TYPE_BYTE_GRAY);
			gray.getRaster().setSample(3, 2, 0, 100);
			assertEquals(0xFF646464, LegacyPng.read(new ByteArrayInputStream(encode(gray, interlaced))).pixels[2 * 13 + 3]);
			BufferedImage deep = new BufferedImage(13, 9, BufferedImage.TYPE_USHORT_GRAY);
			deep.getRaster().setSample(3, 2, 0, 0x6432);
			assertEquals(0xFF646464, LegacyPng.read(new ByteArrayInputStream(encode(deep, interlaced))).pixels[2 * 13 + 3]);
		}
	}

	@Test
	void writtenPngIsReadByOthers() throws IOException {
		LegacyImage image = TestPack.picture(300, 200, 3);
		image.pixels[5] = 0x00123456;
		byte[] bytes = LegacyPng.write(image);
		BufferedImage read = ImageIO.read(new ByteArrayInputStream(bytes));
		assertArrayEquals(image.pixels, read.getRGB(0, 0, 300, 200, null, 0, 300));
		assertSame(image, LegacyPng.read(new ByteArrayInputStream(bytes)));
		assertThrows(IOException.class, () -> LegacyPng.read(new ByteArrayInputStream(new byte[40])));
	}
}
