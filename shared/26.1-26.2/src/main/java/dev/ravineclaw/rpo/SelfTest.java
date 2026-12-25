package dev.ravineclaw.rpo;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.ravineclaw.rpo.mixin.TextureAtlasAccessor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.MixinEnvironment;

public final class SelfTest {
	private static final int RELOADS = 3;
	private static final String WORLD = "rpo-selftest";
	private static final String SOUND_PACK = "file/nosounds.zip";
	private static final String TEXTURE_PACK = "file/rpo-test.zip";

	private SelfTest() {
	}

	public static void startIfRequested() {
		if (!Boolean.getBoolean("rpo.selftest")) {
			return;
		}

		if (!FabricLoader.getInstance().isModLoaded("modernfix")) {
			Configurator.setLevel("net.minecraft.server.packs.resources.ReloadableResourceManager", Level.DEBUG);
		}

		Thread thread = new Thread(SelfTest::run, "RPO self-test");
		thread.setDaemon(true);
		thread.start();
	}

	private static void run() {
		try {
			long start = System.nanoTime();
			Minecraft minecraft = waitFor(Minecraft::getInstance);
			waitUntil(minecraft, () -> GameAccess.overlay(minecraft) == null && BackgroundReload.current() == null && GameAccess.screen(minecraft) != null);
			log("startup until first screen: {} ms", (System.nanoTime() - start) / 1_000_000L);
			ReloadTimeline.log("startup reload");
			reachTitleScreen(minecraft);

			if (!RpoSettings.mixinsDisabled() && !Boolean.getBoolean("rpo.selftest.noaudit")) {
				CompletableFuture.runAsync(() -> MixinEnvironment.getCurrentEnvironment().audit(), minecraft).join();
				log("mixin audit passed");
			}

			for (int i = 0; i < RELOADS; i++) {
				reload(minecraft, "title reload " + (i + 1), false);
			}

			if (Boolean.getBoolean("rpo.selftest.world")) {
				inWorld(minecraft);
			}

			String tag = System.getProperty("rpo.selftest.tag", "run");
			if (!RpoSettings.mixinsDisabled()) {
				boolean inWorld = minecraft.level != null;
				RpoSettings.request(false);
				reload(minecraft, "turned off", inWorld);
				screenshot(minecraft, tag + "-world-off");
				Path offDir = minecraft.gameDirectory.toPath().resolve("rpo-dump").resolve(tag + "-off");
				dump(minecraft, offDir);
				log("dumped atlases with the mod turned off to {}", offDir);
				RpoSettings.request(true);
				reload(minecraft, "turned on again", inWorld);
				reload(minecraft, "reload after turning on", inWorld);
			}

			Path dumpDir = minecraft.gameDirectory.toPath().resolve("rpo-dump").resolve(tag);
			dump(minecraft, dumpDir);
			log("dumped atlases to {}", dumpDir);

			if (minecraft.level != null) {
				disconnectDuringSwitch(minecraft);
				disconnectDuringReload(minecraft);
			}

			SpriteDiskCache.flush();
			log("done");
			minecraft.execute(minecraft::stop);
		} catch (Throwable t) {
			ResourcePackOptimizer.LOGGER.error("[selftest] failed", t);
			Minecraft minecraft = Minecraft.getInstance();
			if (minecraft != null) {
				minecraft.execute(minecraft::stop);
			}
		}
	}

	private static void reachTitleScreen(final Minecraft minecraft) throws InterruptedException {
		for (int i = 0; i < 20; i++) {
			String shown = CompletableFuture.supplyAsync(() -> {
				if (GameAccess.screen(minecraft) instanceof TitleScreen) {
					return null;
				}

				String name = GameAccess.screen(minecraft) == null ? "no screen" : GameAccess.screen(minecraft).getClass().getName();
				GameAccess.setScreen(minecraft, new TitleScreen());
				return name;
			}, minecraft).join();
			if (shown == null) {
				return;
			}

			log("{} is shown instead of the title screen, skipping it", shown);
			Thread.sleep(250L);
		}

		throw new IllegalStateException("The title screen never appeared");
	}

	private static void inWorld(final Minecraft minecraft) throws Exception {
		long start = System.nanoTime();
		CompletableFuture.runAsync(() -> {
			minecraft.options.pauseOnLostFocus = false;
			if (minecraft.getLevelSource().levelExists(WORLD)) {
				minecraft.createWorldOpenFlows().openWorld(WORLD, () -> GameAccess.setScreen(minecraft, new TitleScreen()));
			} else {
				LevelSettings settings = new LevelSettings(WORLD, GameType.SPECTATOR, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT);
				minecraft.createWorldOpenFlows()
					.createFreshLevel(WORLD, settings, SelectWorldScreen.TEST_OPTIONS, WorldPresets::createNormalWorldDimensions, new TitleScreen());
			}
		}, minecraft).join();
		waitUntil(minecraft, () -> minecraft.level != null && minecraft.player != null && GameAccess.screen(minecraft) == null && GameAccess.overlay(minecraft) == null && BackgroundReload.current() == null);
		command(minecraft, "weather clear 1000000");
		command(minecraft, "time set noon");
		command(minecraft, "gamerule spawn_mobs false");
		command(minecraft, "kill @e[type=!player]");
		Thread.sleep(500L);
		waitForChunks(minecraft, 180_000L);
		log("world open with all chunks built: {} ms ({} sections)", (System.nanoTime() - start) / 1_000_000L, sections(minecraft));

		SoundInstance record = CompletableFuture.supplyAsync(() -> {
			SoundInstance instance = SimpleSoundInstance.forMusic(SoundEvents.MUSIC_DISC_CAT.value());
			minecraft.getSoundManager().play(instance);
			return instance;
		}, minecraft).join();
		long soundDeadline = System.currentTimeMillis() + 3_000L;
		while (!CompletableFuture.supplyAsync(() -> minecraft.getSoundManager().isActive(record), minecraft).join() && System.currentTimeMillis() < soundDeadline) {
			Thread.sleep(10L);
		}

		boolean playing = CompletableFuture.supplyAsync(() -> minecraft.getSoundManager().isActive(record), minecraft).join();
		for (int i = 0; i < 2; i++) {
			reload(minecraft, "world reload " + (i + 1), true);
		}

		if (playing) {
			log(
				"record still playing after two unchanged reloads: {} (expected true, sounds kept: {})",
				CompletableFuture.supplyAsync(() -> minecraft.getSoundManager().isActive(record), minecraft).join(),
				ReloadChanges.isUnchanged("sounds")
			);
		} else {
			log("record didn't start (no sound device), skipping the sound check");
		}

		CompletableFuture.runAsync(() -> minecraft.getSoundManager().stop(record), minecraft).join();

		togglePack(minecraft, SOUND_PACK);
		togglePack(minecraft, TEXTURE_PACK);
		checkSpriteFinders(minecraft);
		folderProbe(minecraft);
		checkSpriteFinders(minecraft);
		chunkProbe(minecraft);
		olderPackProbe(minecraft);

		int mipmaps = minecraft.options.mipmapLevels().get();
		setMipmaps(minecraft, mipmaps == 4 ? 2 : 4);
		reload(minecraft, "world mipmap change", true, System.getProperty("rpo.selftest.tag", "run") + "-world-mip-switch", ChunkSwitch::active);
		setMipmaps(minecraft, mipmaps);
		reload(minecraft, "world mipmap restore", true);
		setMipmaps(minecraft, mipmaps == 4 ? 2 : 4);
		reload(minecraft, "world mipmap change without pictures", true);
		setMipmaps(minecraft, mipmaps);
		reload(minecraft, "world mipmap restore without pictures", true);

		moveDuringHandoff(minecraft, mipmaps);
		interruptSwitches(minecraft, mipmaps);
		reload(minecraft, "world final reload", true);
		screenshot(minecraft, System.getProperty("rpo.selftest.tag", "run") + "-world");
	}

	private static void checkSpriteFinders(final Minecraft minecraft) {
		CompletableFuture.runAsync(() -> {
			minecraft.getAtlasManager().forEach((id, atlas) -> {
				try {
					Method finder = atlas.getClass().getMethod("spriteFinder");
					checkSpriteFinder("Fabric", id, atlas, finder.invoke(atlas));
				} catch (NoSuchMethodException e) {
					return;
				} catch (ReflectiveOperationException | RuntimeException e) {
					ResourcePackOptimizer.LOGGER.error("[selftest] Fabric sprite finder of {} failed", id, e);
				}
			});

			try {
				Class<?> cache = Class.forName("net.caffeinemc.mods.sodium.client.render.texture.SpriteFinderCache");
				checkSpriteFinder("Sodium", AtlasIds.BLOCKS, minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS), cache.getMethod("forBlockAtlas").invoke(null));
				checkSpriteFinder("Sodium", AtlasIds.ITEMS, minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.ITEMS), cache.getMethod("forItemAtlas").invoke(null));
			} catch (ClassNotFoundException e) {
				return;
			} catch (ReflectiveOperationException | RuntimeException e) {
				ResourcePackOptimizer.LOGGER.error("[selftest] Sodium sprite finder failed", e);
			}
		}, minecraft).join();
	}

	private static void checkSpriteFinder(final String mod, final Identifier id, final TextureAtlas atlas, final Object finder) throws ReflectiveOperationException {
		Method find = finder.getClass().getMethod("find", float.class, float.class);
		find.setAccessible(true);
		int checked = 0;
		int wrong = 0;
		for (TextureAtlasSprite sprite : ((TextureAtlasAccessor)atlas).rpo$getTexturesByName().values()) {
			checked++;
			if (find.invoke(finder, (sprite.getU0() + sprite.getU1()) / 2.0F, (sprite.getV0() + sprite.getV1()) / 2.0F) != sprite) {
				wrong++;
			}
		}

		log("{} sprite finder of {}: {} sprites checked, {} wrong", mod, id, checked, wrong);
	}

	private static void togglePack(final Minecraft minecraft, final String packId) throws InterruptedException {
		PackRepository repository = minecraft.getResourcePackRepository();
		List<String> selected = CompletableFuture.supplyAsync(() -> new ArrayList<>(repository.getSelectedIds()), minecraft).join();
		if (!selected.contains(packId)) {
			log("pack {} is not selected, skipping its toggle test", packId);
			return;
		}

		List<String> without = new ArrayList<>(selected);
		without.remove(packId);
		CompletableFuture.runAsync(() -> repository.setSelected(without), minecraft).join();
		reload(
			minecraft,
			"world without " + packId,
			true,
			packId.equals(TEXTURE_PACK) ? System.getProperty("rpo.selftest.tag", "run") + "-world-swapped" : null,
			() -> ChunkSwitch.offered() && !ChunkSwitch.active() && ChunkSwitch.shown()
		);
		CompletableFuture.runAsync(() -> repository.setSelected(selected), minecraft).join();
		reload(minecraft, "world with " + packId, true);
	}

	private static void folderProbe(final Minecraft minecraft) throws Exception {
		List<String> selected = CompletableFuture.supplyAsync(() -> new ArrayList<>(minecraft.getResourcePackRepository().getSelectedIds()), minecraft).join();
		Path folder = null;
		for (String id : selected) {
			Path candidate = minecraft.getResourcePackDirectory().resolve(id.substring(id.indexOf('/') + 1));
			if (id.startsWith("file/") && Files.isDirectory(candidate)) {
				folder = candidate;
				break;
			}
		}

		if (folder == null) {
			log("no folder pack selected, skipping folder probe");
			return;
		}

		Path probe = folder.resolve("assets/minecraft/textures/block/rpo_selftest_probe.png");
		Files.createDirectories(probe.getParent());
		try (NativeImage image = new NativeImage(16, 16, false)) {
			image.fillRect(0, 0, 16, 16, 0xFF00FF00);
			image.writeToFile(probe);
		}

		try {
			reload(minecraft, "world folder probe added", true);
			log("folder probe added: block atlas rebuilt = {} (expected true)", !ReloadChanges.isUnchanged(ReloadChanges.BLOCK_ATLAS));
		} finally {
			Files.deleteIfExists(probe);
		}

		reload(minecraft, "world folder probe removed", true);
		log("folder probe removed: block atlas rebuilt = {} (expected true)", !ReloadChanges.isUnchanged(ReloadChanges.BLOCK_ATLAS));
		reload(minecraft, "world folder probe unchanged", true);
		log("folder probe unchanged: block atlas rebuilt = {} (expected false)", !ReloadChanges.isUnchanged(ReloadChanges.BLOCK_ATLAS));
	}

	private static void olderPackProbe(final Minecraft minecraft) throws Exception {
		String id = "file/rpo-older.zip";
		Path file = minecraft.getResourcePackDirectory().resolve("rpo-older.zip");
		int size = spriteSize(minecraft, "block/stone");
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
			zip.putNextEntry(new ZipEntry("pack.mcmeta"));
			zip.write("{\"pack\":{\"description\":\"\",\"pack_format\":3}}".getBytes(StandardCharsets.UTF_8));
			zip.putNextEntry(new ZipEntry("assets/minecraft/textures/blocks/stone.png"));
			zip.write(image(size * 2, 0xFF40FF40, 0xFF40FF40));
		}

		PackRepository repository = minecraft.getResourcePackRepository();
		List<String> selected = CompletableFuture.supplyAsync(() -> {
			repository.reload();
			List<String> before = new ArrayList<>(repository.getSelectedIds());
			before.remove(id);
			List<String> after = new ArrayList<>(before);
			after.add(id);
			repository.setSelected(after);
			return before;
		}, minecraft).join();
		reload(minecraft, "older pack added", true);
		int shown = spriteSize(minecraft, "block/stone");
		boolean compatible = false;
		for (int i = 0; i < 200 && !compatible; i++) {
			compatible = CompletableFuture.supplyAsync(() -> repository.getPack(id) != null && ((TranslatedPack)(Object)repository.getPack(id)).rpo$isTranslated(), minecraft).join();
			Thread.sleep(20L);
		}

		CompletableFuture.runAsync(() -> repository.setSelected(selected), minecraft).join();
		reload(minecraft, "older pack removed", true);
		int restored = spriteSize(minecraft, "block/stone");
		log(
			"OLDER PACK {}: stone was {} px, {} with the pack (expected {}), {} without it, listed as compatible {}",
			shown == size * 2 && restored == size && compatible ? "OK" : "WRONG",
			size,
			shown,
			size * 2,
			restored,
			compatible
		);
	}

	private static void chunkProbe(final Minecraft minecraft) throws Exception {
		Path pack = minecraft.getResourcePackDirectory().resolve("rpo-probe");
		Files.createDirectories(pack);
		Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"\",\"pack_format\":34,\"supported_formats\":[34,999],\"min_format\":34,\"max_format\":999}}");
		PackRepository repository = minecraft.getResourcePackRepository();
		List<String> selected = CompletableFuture.supplyAsync(() -> {
			repository.reload();
			List<String> before = new ArrayList<>(repository.getSelectedIds());
			List<String> after = new ArrayList<>(before);
			after.remove("file/rpo-probe");
			after.add("file/rpo-probe");
			repository.setSelected(after);
			return before;
		}, minecraft).join();
		reload(minecraft, "empty probe pack added", true);
		log("CHUNKS {}: empty pack kept {} (expected true)", ReloadChanges.wereChunksKept() ? "OK" : "WRONG", ReloadChanges.wereChunksKept());
		Path textures = pack.resolve("assets/minecraft/textures");
		probe(minecraft, "item texture", textures.resolve("item/rpo_selftest_item.png"), image(0xFF2060FF, 0xFF2060FF), true);
		int size = spriteSize(minecraft, "block/stone");
		Path stone = textures.resolve("block/stone.png");
		probe(minecraft, "recolored stone", stone, image(size, 0xFFFF40C0, 0xFFFF40C0), true);
		probe(minecraft, "stone with a hole", stone, image(size, 0xFFFF40C0, 0x00000000), false);
		probe(minecraft, "larger stone", stone, image(size * 2, 0xFF40FF40, 0xFF40FF40), false);
		Path model = pack.resolve("assets/minecraft/models/block/stone.json");
		byte[] json = "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"all\":\"minecraft:block/dirt\"}}".getBytes(StandardCharsets.UTF_8);
		probe(minecraft, "stone model", model, json, false);
		Path itemModel = pack.resolve("assets/minecraft/models/item/rpo_selftest_item.json");
		probe(minecraft, "item model", itemModel, "{\"parent\":\"minecraft:item/generated\"}".getBytes(StandardCharsets.UTF_8), true);
		CompletableFuture.runAsync(() -> repository.setSelected(selected), minecraft).join();
		reload(minecraft, "probe pack removed", true);
	}

	private static void probe(final Minecraft minecraft, final String label, final Path file, final byte[] content, final boolean keep) throws Exception {
		byte[] original = Files.exists(file) ? Files.readAllBytes(file) : null;
		Files.createDirectories(file.getParent());
		Files.write(file, content);
		try {
			probeReload(minecraft, label + " added", keep);
		} finally {
			if (original != null) {
				Files.write(file, original);
			} else {
				Files.deleteIfExists(file);
			}
		}

		probeReload(minecraft, label + " removed", keep);
	}

	private static void probeReload(final Minecraft minecraft, final String label, final boolean keep) throws Exception {
		String shot = System.getProperty("rpo.selftest.tag", "run") + "-probe-" + label.replace(' ', '-');
		reload(minecraft, label, true, keep ? null : shot + "-switch", () -> ChunkSwitch.active() && ChunkSwitch.shown());
		boolean kept = ReloadChanges.wereChunksKept();
		CompletableFuture.supplyAsync(() -> screenshotNow(minecraft, shot), minecraft).join().join();
		CompletableFuture.runAsync(() -> GameAccess.rebuildChunks(minecraft), minecraft).join();
		waitForChunks(minecraft, 60_000L);
		Thread.sleep(2_500L);
		CompletableFuture.supplyAsync(() -> screenshotNow(minecraft, shot + "-rebuilt"), minecraft).join().join();
		log(
			"CHUNKS {}: {} kept {} (expected {}), differs from a full rebuild in {}% of pixels (expected < 1)",
			kept == keep ? "OK" : "WRONG",
			label,
			kept,
			keep,
			differingPercent(minecraft, shot, shot + "-rebuilt")
		);
	}

	private static int spriteSize(final Minecraft minecraft, final String name) {
		return CompletableFuture.supplyAsync(
			() -> minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(Identifier.withDefaultNamespace(name)).contents().width(), minecraft
		).join();
	}

	private static byte[] image(final int color, final int corner) throws Exception {
		return image(16, color, corner);
	}

	private static byte[] image(final int size, final int color, final int corner) throws Exception {
		Path file = Files.createTempFile("rpo-selftest", ".png");
		try (NativeImage image = new NativeImage(size, size, false)) {
			image.fillRect(0, 0, size, size, color);
			image.fillRect(0, 0, size / 4, size / 4, corner);
			image.writeToFile(file);
			return Files.readAllBytes(file);
		} finally {
			Files.deleteIfExists(file);
		}
	}

	private static void disconnectDuringReload(final Minecraft minecraft) throws InterruptedException {
		CompletableFuture.runAsync(() -> {
			minecraft.reloadResourcePacks();
			try {
				Thread.sleep(1_000L);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}

			minecraft.disconnectWithSavingScreen();
		}, minecraft).join();
		waitUntil(minecraft, () -> minecraft.level == null);
		long start = System.nanoTime();
		boolean done = false;
		while (!done && System.nanoTime() - start < 30_000_000_000L) {
			done = CompletableFuture.supplyAsync(() -> GameAccess.overlay(minecraft) == null && BackgroundReload.current() == null, minecraft).join();
			Thread.sleep(20L);
		}

		log("DISCONNECT {}: the reload that was running while disconnecting finished: {}", done ? "OK" : "WRONG", done);
		if (done) {
			reload(minecraft, "reload after disconnecting", false);
		}
	}

	private static void command(final Minecraft minecraft, final String command) {
		MinecraftServer server = minecraft.getSingleplayerServer();
		if (server != null) {
			server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command));
		}
	}

	private static void interruptSwitches(final Minecraft minecraft, final int mipmaps) throws Exception {
		int other = mipmaps == 4 ? 2 : 4;
		duringSwitch(minecraft, "second reload", other, () -> {
			minecraft.options.mipmapLevels().set(mipmaps);
			minecraft.updateMaxMipLevel(mipmaps);
			minecraft.reloadResourcePacks();
		});
		duringSwitch(minecraft, "same reload again", other, minecraft::reloadResourcePacks);
		duringSwitch(minecraft, "F3+A", mipmaps, () -> GameAccess.rebuildChunks(minecraft));
		int distance = minecraft.options.renderDistance().get();
		duringSwitch(minecraft, "smaller render distance", other, () -> minecraft.options.renderDistance().set(distance - 2));
		duringSwitch(minecraft, "old render distance", mipmaps, () -> minecraft.options.renderDistance().set(distance));
		List<BlockPos> changed = new ArrayList<>();
		duringSwitch(minecraft, "blocks placed", other, () -> {
			Vec3 eye = minecraft.player.getEyePosition();
			Vec3 look = minecraft.player.getLookAngle();
			Vec3 side = new Vec3(-look.z, 0.0, look.x);
			for (int i = -9; i <= 9; i++) {
				BlockPos pos = BlockPos.containing(eye.add(look.scale(i % 3 == 0 ? 5.0 : 7.0)).add(side.scale(i / 3)));
				if (minecraft.level.getBlockState(pos).isAir()) {
					minecraft.level.setBlock(pos, (i % 3 != 0 ? Blocks.STONE : i % 2 == 0 ? Blocks.TINTED_GLASS : Blocks.ICE).defaultBlockState(), 3);
					changed.add(pos);
				}
			}
		});
		duringSwitch(minecraft, "a few steps", mipmaps, () -> {
			Vec3 position = minecraft.player.position();
			double height = position.y + 0.5;
			while (height < position.y + 40.0
				&& !minecraft.level.getBlockState(BlockPos.containing(position.x + 2.5, height + minecraft.player.getEyeHeight(), position.z - 1.5)).isAir()) {
				height++;
			}

			minecraft.player.setPos(position.x + 2.5, height, position.z - 1.5);
		});
		duringSwitch(minecraft, "blocks removed", other, () -> {
			for (BlockPos pos : changed) {
				minecraft.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			}
		});
		log("{} blocks changed during a switch", changed.size());
		duringSwitch(minecraft, "turned off", mipmaps, () -> {
			RpoSettings.request(false);
			minecraft.reloadResourcePacks();
		});
		RpoSettings.request(true);
		setMipmaps(minecraft, mipmaps);
		reload(minecraft, "turned on after a switch", true);
	}

	private static boolean whileSwitching(final Minecraft minecraft, final int mipmaps, final Runnable action) throws InterruptedException {
		setMipmaps(minecraft, mipmaps);
		CompletableFuture.runAsync(minecraft::reloadResourcePacks, minecraft).join();
		long start = System.nanoTime();
		boolean ran = false;
		while (!ran && System.nanoTime() - start < 5_000_000_000L) {
			ran = CompletableFuture.supplyAsync(() -> {
				if (!ChunkSwitch.active()) {
					return false;
				}

				action.run();
				return true;
			}, minecraft).join();
		}

		if (!ran) {
			CompletableFuture.runAsync(action, minecraft).join();
		}

		return ran;
	}

	private static void duringSwitch(final Minecraft minecraft, final String label, final int mipmaps, final Runnable action) throws Exception {
		String handoff = ChunkSwitch.lastResult();
		boolean ran = whileSwitching(minecraft, mipmaps, action);
		waitUntil(minecraft, () -> GameAccess.overlay(minecraft) == null && BackgroundReload.current() == null);
		long deadline = System.currentTimeMillis() + 10_000L;
		while (ChunkSwitch.busy() && System.currentTimeMillis() < deadline) {
			Thread.sleep(5L);
		}

		boolean finished = !ChunkSwitch.busy();
		waitForChunks(minecraft, 60_000L);
		Thread.sleep(1_500L);
		String shot = System.getProperty("rpo.selftest.tag", "run") + "-during-" + label.replace(' ', '-').replace('+', '-');
		CompletableFuture.supplyAsync(() -> screenshotNow(minecraft, shot), minecraft).join().join();
		CompletableFuture.runAsync(() -> GameAccess.rebuildChunks(minecraft), minecraft).join();
		waitForChunks(minecraft, 60_000L);
		Thread.sleep(2_000L);
		CompletableFuture.supplyAsync(() -> screenshotNow(minecraft, shot + "-rebuilt"), minecraft).join().join();
		String differing = differingPercent(minecraft, shot, shot + "-rebuilt");
		String still = "";
		boolean same = isSame(differing);
		if (!same) {
			CompletableFuture.runAsync(() -> GameAccess.rebuildChunks(minecraft), minecraft).join();
			waitForChunks(minecraft, 60_000L);
			Thread.sleep(2_000L);
			CompletableFuture.supplyAsync(() -> screenshotNow(minecraft, shot + "-again"), minecraft).join().join();
			still = differingPercent(minecraft, shot + "-rebuilt", shot + "-again");
			same = Double.parseDouble(differing) <= 2.0 * Double.parseDouble(still);
			still = ", two full rebuilds differ in " + still + "%";
		}

		String result = ChunkSwitch.lastResult();
		log(
			"SWITCH {}: {} during a switch: ran during it {}, finished {}, differs from a full rebuild in {}% of pixels (expected < 1{}), chunk handoff {}",
			finished && same ? "OK" : "WRONG",
			label,
			ran,
			finished,
			differing,
			still,
			result != null && !result.equals(handoff) ? result : "none"
		);
	}

	private static void disconnectDuringSwitch(final Minecraft minecraft) throws InterruptedException {
		int mipmaps = minecraft.options.mipmapLevels().get();
		boolean ran = whileSwitching(minecraft, mipmaps == 4 ? 2 : 4, minecraft::disconnectWithSavingScreen);
		waitUntil(minecraft, () -> minecraft.level == null && GameAccess.overlay(minecraft) == null && BackgroundReload.current() == null);
		Thread.sleep(200L);
		log("SWITCH {}: disconnecting during a switch: ran during it {}", ChunkSwitch.busy() ? "WRONG" : "OK", ran);
		setMipmaps(minecraft, mipmaps);
		reload(minecraft, "reload after disconnecting during a switch", false);
		CompletableFuture.runAsync(() -> minecraft.createWorldOpenFlows().openWorld(WORLD, () -> GameAccess.setScreen(minecraft, new TitleScreen())), minecraft).join();
		waitUntil(minecraft, () -> minecraft.level != null && minecraft.player != null && GameAccess.screen(minecraft) == null && GameAccess.overlay(minecraft) == null);
		waitForChunks(minecraft, 60_000L);
	}

	private static void moveDuringHandoff(final Minecraft minecraft, final int mipmaps) throws InterruptedException {
		Vec3 home = CompletableFuture.supplyAsync(() -> minecraft.player != null ? minecraft.player.position() : null, minecraft).join();
		if (home == null) {
			return;
		}

		String handoff = ChunkSwitch.lastResult();
		setMipmaps(minecraft, mipmaps == 4 ? 2 : 4);
		CompletableFuture.runAsync(minecraft::reloadResourcePacks, minecraft).join();
		long start = System.nanoTime();
		boolean moved = false;
		while (!moved && System.nanoTime() - start < 10_000_000_000L) {
			moved = CompletableFuture.supplyAsync(() -> {
				if (!ChunkSwitch.active() || minecraft.player == null) {
					return false;
				}

				minecraft.player.setPos(home.x + 160.0, home.y, home.z + 160.0);
				return true;
			}, minecraft).join();
			if (!moved) {
				Thread.sleep(1L);
			}
		}

		waitUntil(minecraft, () -> GameAccess.overlay(minecraft) == null && BackgroundReload.current() == null);
		waitForChunks(minecraft, 60_000L);
		long deadline = System.currentTimeMillis() + 10_000L;
		while (ChunkSwitch.busy() && System.currentTimeMillis() < deadline) {
			Thread.sleep(5L);
		}

		String result = ChunkSwitch.lastResult();
		log("world moved 160 blocks during the chunk handoff: moved = {}, chunk handoff {}", moved, result != null && !result.equals(handoff) ? result : "none");
		CompletableFuture.runAsync(() -> {
			if (minecraft.player != null) {
				minecraft.player.setPos(home.x, home.y, home.z);
			}
		}, minecraft).join();
		Thread.sleep(1_000L);
		waitForChunks(minecraft, 60_000L);
		setMipmaps(minecraft, mipmaps);
		reload(minecraft, "world mipmap restore after moving", true);
	}

	private static void setMipmaps(final Minecraft minecraft, final int levels) {
		CompletableFuture.runAsync(() -> {
			minecraft.options.mipmapLevels().set(levels);
			minecraft.updateMaxMipLevel(levels);
		}, minecraft).join();
	}

	private static void screenshot(final Minecraft minecraft, final String name) throws InterruptedException {
		if (minecraft.level == null) {
			return;
		}

		Thread.sleep(1000L);
		CompletableFuture.supplyAsync(() -> screenshotNow(minecraft, name), minecraft).join().join();
	}

	private static CompletableFuture<Void> screenshotNow(final Minecraft minecraft, final String name) {
		Path file = minecraft.gameDirectory.toPath().resolve("rpo-dump").resolve(name + ".png");
		CompletableFuture<Void> written = new CompletableFuture<>();
		Screenshot.takeScreenshot(GameAccess.mainRenderTarget(minecraft), image -> {
			try (image) {
				Files.createDirectories(file.getParent());
				image.writeToFile(file);
				log("screenshot {}", file);
			} catch (Exception e) {
				ResourcePackOptimizer.LOGGER.error("[selftest] screenshot failed", e);
			} finally {
				written.complete(null);
			}
		});
		return written;
	}

	private static void dump(final Minecraft minecraft, final Path directory) {
		CompletableFuture<Void> written = new CompletableFuture<>();
		CompletableFuture.runAsync(() -> {
			minecraft.getTextureManager().dumpAllSheets(directory);
			RenderSystem.queueFencedTask(() -> written.complete(null));
		}, minecraft).join();
		written.join();
	}

	private static void reload(final Minecraft minecraft, final String label, final boolean waitForChunks) throws InterruptedException {
		reload(minecraft, label, waitForChunks, null, ChunkSwitch::active);
	}

	private static void reload(
		final Minecraft minecraft, final String label, final boolean waitForChunks, final @Nullable String shot, final BooleanSupplier state
	) throws InterruptedException {
		String before = shot != null ? shot + "-before" : null;
		if (before != null && minecraft.level != null) {
			CompletableFuture.supplyAsync(() -> screenshotNow(minecraft, before), minecraft).join().join();
		}

		CompletableFuture.runAsync(() -> {
			ReloadTimeline.resetFrames();
			ChunkSwitch.watch();
		}, minecraft).join();
		String handoff = ChunkSwitch.lastResult();
		long start = System.nanoTime();
		boolean blocking = CompletableFuture.supplyAsync(() -> {
			minecraft.reloadResourcePacks();
			return GameAccess.overlay(minecraft) != null;
		}, minecraft).join();
		if (blocking) {
			log("{}: reload shows a blocking overlay", label);
		}

		CompletableFuture<Void> shotWritten = null;
		while (shot != null) {
			shotWritten = CompletableFuture.supplyAsync(() -> state.getAsBoolean() ? screenshotNow(minecraft, shot) : null, minecraft).join();
			boolean finished = CompletableFuture.supplyAsync(
				() -> GameAccess.overlay(minecraft) == null && BackgroundReload.current() == null && !ChunkSwitch.busy(), minecraft
			).join();
			if (shotWritten != null || finished || System.nanoTime() - start > 10_000_000_000L) {
				break;
			}

			Thread.sleep(1L);
		}

		if (shot != null) {
			log("{}: screenshot {} taken: {}", label, shot, shotWritten != null);
		}

		waitUntil(minecraft, () -> GameAccess.overlay(minecraft) == null && BackgroundReload.current() == null);
		long overlay = (System.nanoTime() - start) / 1_000_000L;
		if (shotWritten != null) {
			shotWritten.join();
		}

		long frame = ReloadTimeline.longestFrameMillis();
		ReloadTimeline.log(label);
		if (!waitForChunks) {
			log("{}: until overlay gone {} ms, longest frame {} ms", label, overlay, frame);
			return;
		}

		waitForChunks(minecraft, 60_000L);
		log("{}: until overlay gone {} ms, until all chunks built {} ms, longest frame {} ms", label, overlay, (System.nanoTime() - start) / 1_000_000L, frame);
		long deadline = System.currentTimeMillis() + 10_000L;
		while ((ChunkSwitch.busy() || !ChunkSwitch.filled()) && System.currentTimeMillis() < deadline) {
			Thread.sleep(5L);
		}

		String result = ChunkSwitch.lastResult();
		if (result != null && !result.equals(handoff)) {
			log("{}: chunk handoff {}", label, result);
		}

		String gaps = ChunkSwitch.gaps();
		if (gaps != null) {
			log("{}: {}", label, gaps);
		}

		if (shotWritten != null) {
			String after = shot + "-after";
			CompletableFuture.supplyAsync(() -> screenshotNow(minecraft, after), minecraft).join().join();
			String changed = differingPercent(minecraft, shot, before);
			log(
				"SHOT {}: {} {} differs from the frame before the reload in {}% (expected < 1) and from the rebuilt frame in {}% of pixels",
				isSame(changed) ? "OK" : "WRONG",
				label,
				shot,
				changed,
				differingPercent(minecraft, shot, after)
			);
		}
	}

	private static boolean isSame(final String percent) {
		try {
			return Double.parseDouble(percent) < 1.0;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	private static String differingPercent(final Minecraft minecraft, final String first, final String second) {
		Path directory = minecraft.gameDirectory.toPath().resolve("rpo-dump");
		try (NativeImage a = NativeImage.read(Files.readAllBytes(directory.resolve(first + ".png")));
			NativeImage b = NativeImage.read(Files.readAllBytes(directory.resolve(second + ".png")))) {
			if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
				return "100 (size differs)";
			}

			long differing = 0;
			int top = a.getHeight() / 20;
			for (int y = top; y < a.getHeight(); y++) {
				for (int x = 0; x < a.getWidth(); x++) {
					int p = a.getPixel(x, y);
					int q = b.getPixel(x, y);
					int delta = Math.abs((p & 0xFF) - (q & 0xFF)) + Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF)) + Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF));
					if (delta > 30) {
						differing++;
					}
				}
			}

			return String.format(Locale.ROOT, "%.3f", differing * 100.0 / ((long)a.getWidth() * (a.getHeight() - top)));
		} catch (Exception e) {
			return "unknown (" + e + ")";
		}
	}

	private static void waitForChunks(final Minecraft minecraft, final long timeoutMillis) throws InterruptedException {
		long deadline = System.currentTimeMillis() + timeoutMillis;
		int quietChecks = 0;
		while (quietChecks < 5 && System.currentTimeMillis() < deadline) {
			boolean done = CompletableFuture.supplyAsync(
				() -> GameAccess.renderedSections(minecraft) > 0 && minecraft.levelRenderer.hasRenderedAllSections(), minecraft
			).join();
			quietChecks = done ? quietChecks + 1 : 0;
			Thread.sleep(done ? 2L : 5L);
		}
	}

	private static int sections(final Minecraft minecraft) {
		return CompletableFuture.supplyAsync(() -> GameAccess.renderedSections(minecraft), minecraft).join();
	}

	private static void log(final String message, final Object... args) {
		ResourcePackOptimizer.LOGGER.info("[selftest] " + message, args);
	}

	private static <T> T waitFor(final Supplier<T> supplier) throws InterruptedException {
		T value;
		while ((value = supplier.get()) == null) {
			Thread.sleep(10L);
		}

		return value;
	}

	private static String reloadState(final Object overlay) {
		try {
			Field reload = LoadingOverlay.class.getDeclaredField("reload");
			reload.setAccessible(true);
			Object instance = reload.get(overlay);
			Class<?> type = instance.getClass();
			while (type != SimpleReloadInstance.class) {
				type = type.getSuperclass();
			}

			StringBuilder out = new StringBuilder(instance.getClass().getSimpleName());
			for (String name : List.of("listenerCount", "preparingListeners", "allPreparations", "allDone", "startedTasks", "finishedTasks", "startedReloads", "finishedReloads")) {
				Field field = type.getDeclaredField(name);
				field.setAccessible(true);
				out.append(", ").append(name).append(" ").append(field.get(instance));
			}

			return out.toString();
		} catch (ReflectiveOperationException | RuntimeException e) {
			return e.toString();
		}
	}

	private static void waitUntil(final Minecraft minecraft, final Supplier<Boolean> condition) throws InterruptedException {
		long start = System.nanoTime();
		long nextReport = start + 20_000_000_000L;
		while (true) {
			try {
				if (CompletableFuture.supplyAsync(condition, minecraft).get(5L, TimeUnit.SECONDS)) {
					return;
				}
			} catch (TimeoutException e) {
				log("a main thread task didn't run within 5 s, {} tasks waiting, sending it again", minecraft.getPendingTasksCount());
			} catch (ExecutionException e) {
				throw new IllegalStateException(e.getCause());
			}

			if (System.nanoTime() > nextReport) {
				nextReport = System.nanoTime() + 20_000_000_000L;
				LoadingOverlay background = BackgroundReload.current();
				log(
					"still waiting after {} s: overlay {}, background reload {}, screen {}, {} tasks waiting, unfinished: {}",
					(System.nanoTime() - start) / 1_000_000_000L,
					GameAccess.overlay(minecraft),
					background,
					GameAccess.screen(minecraft),
					minecraft.getPendingTasksCount(),
					ReloadTimeline.unfinished()
				);
				log("reload state: {}", reloadState(background != null ? background : GameAccess.overlay(minecraft)));
				if (System.nanoTime() - start > 90_000_000_000L) {
					throw new IllegalStateException("Gave up waiting");
				}
			}

			Thread.sleep(5L);
		}
	}
}
