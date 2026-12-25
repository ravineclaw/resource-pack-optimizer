package dev.ravineclaw.rpo.legacy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class LegacyTextsTest {
	private static TestPack vanilla() {
		return new TestPack()
			.models("item/generated", "item/handheld", "block/cube_all", "block/block", "item/stick", "item/bow", "item/bow_pulling_0", "item/bow_pulling_1", "item/bow_pulling_2")
			.models("block/stone", "block/white_wool", "block/oak_slab", "block/oak_slab_top", "item/melon_slice", "item/shield", "block/cube")
			.text("items/stick.json", "{'model':{'type':'minecraft:model','model':'minecraft:item/stick'}}")
			.text("items/white_wool.json", "{'model':{'type':'minecraft:model','model':'minecraft:block/white_wool'}}")
			.text("items/leather_boots.json", "{'model':{'type':'minecraft:model','model':'minecraft:item/leather_boots','tints':[{'type':'minecraft:dye','default':-1}]}}")
			.text("items/shield.json", "{'model':{'type':'minecraft:special','base':'minecraft:item/shield','model':{'type':'minecraft:shield'}}}")
			.text(
				"items/bow.json",
				"{'model':{'type':'minecraft:condition','property':'minecraft:using_item','on_false':{'type':'minecraft:model','model':'minecraft:item/bow'},'on_true':{'type':'minecraft:range_dispatch','property':'minecraft:use_duration','scale':0.05,'fallback':{'type':'minecraft:model','model':'minecraft:item/bow_pulling_0'},'entries':[{'threshold':0.65,'model':{'type':'minecraft:model','model':'minecraft:item/bow_pulling_1'}},{'threshold':0.9,'model':{'type':'minecraft:model','model':'minecraft:item/bow_pulling_2'}}]}}}"
			)
			.text("blockstates/stone.json", "{'variants':{'':{'model':'minecraft:block/stone'}}}")
			.text("blockstates/oak_slab.json", "{'variants':{'type=bottom':{'model':'minecraft:block/oak_slab'},'type=top':{'model':'minecraft:block/oak_slab_top'}}}")
			.text("blockstates/furnace.json", "{'variants':{'facing=north,lit=false':{'model':'minecraft:block/stone'}}}")
			.text("models/item/leather_boots.json", "{}");
	}

	@Test
	void flattenedTexturesMoveWithTheirAnimation() throws IOException {
		TestPack pack = new TestPack()
			.image("blocks/fire_layer_0", 16, 32)
			.text("textures/blocks/fire_layer_0.png.mcmeta", "{'animation':{}}")
			.image("blocks/stone", 16, 16)
			.image("items/apple_golden", 16, 16)
			.image("blocks/water_still", 16, 512);
		TestPack vanilla = vanilla().image("block/fire_0", 1, 1).image("block/stone", 1, 1).image("item/golden_apple", 1, 1).image("block/water_still", 1, 1);
		LegacyPlan plan = pack.plan(vanilla, 3, 88);
		assertArrayEquals(pack.own("blocks/fire_layer_0").pixels, pack.servedImage(plan, "block/fire_0").pixels);
		assertEquals("{'animation':{}}", pack.servedText(plan, "textures/block/fire_0.png.mcmeta"));
		assertNotNull(pack.servedImage(plan, "block/stone"));
		assertNotNull(pack.servedImage(plan, "item/golden_apple"));
		assertNull(pack.served(plan, "textures/block/water_still.png"));
		assertEquals(List.of("minecraft/textures/blocks/water_still.png"), plan.lost());
	}

	@Test
	void bothNamesKeepTheNewFile() throws IOException {
		TestPack pack = new TestPack()
			.image("blocks/grass_top", 16, 16, 1)
			.image("block/grass_block_top", 16, 16, 2)
			.image("entity/elytra", 64, 32, 3)
			.image("entity/equipment/wings/elytra", 64, 32, 4);
		LegacyPlan plan = pack.plan(vanilla(), 3, 88);
		assertArrayEquals(pack.own("block/grass_block_top").pixels, pack.servedImage(plan, "block/grass_block_top").pixels);
		assertArrayEquals(pack.own("entity/equipment/wings/elytra").pixels, pack.servedImage(plan, "entity/equipment/wings/elytra").pixels);
	}

	@Test
	void namesThatChangedMeaningSwapTogether() throws IOException {
		TestPack pack = new TestPack()
			.text("models/item/melon.json", "{'parent':'item/generated','textures':{'layer0':'items/melon'}}")
			.text("models/item/melon_block.json", "{'parent':'block/cube_all','textures':{'all':'blocks/melon_side'}}");
		LegacyPlan plan = pack.plan(vanilla(), 3, 34);
		assertEquals("{'parent':'item/generated','textures':{'layer0':'item/melon_slice'}}", pack.servedText(plan, "models/item/melon_slice.json"));
		assertEquals("{'parent':'block/cube_all','textures':{'all':'block/melon_side'}}", pack.servedText(plan, "models/item/melon.json"));
	}

	@Test
	void upperCaseNamesAreLowered() throws IOException {
		TestPack pack = new TestPack().text("lang/en_US.lang", "#comment\ngui.done=Finished\nitem.appleGold.name=Shiny %1$s 5%%\nbroken").image("blocks/Stone", 16, 16);
		LegacyPlan plan = pack.plan(vanilla(), 2, 88);
		assertEquals("{'gui.done':'Finished','item.minecraft.golden_apple':'Shiny %1$s 5%%'}", pack.servedText(plan, "lang/en_us.json"));
		assertNotNull(pack.servedImage(plan, "block/stone"));
	}

	@Test
	void blockStatesUseNewKeys() throws IOException {
		TestPack pack = new TestPack()
			.text("blockstates/stone.json", "{'variants':{'normal':[{'model':'stone'},{'model':'stone','y':90}]}}")
			.text("blockstates/oak_slab.json", "{'variants':{'half=bottom':{'model':'half_slab_oak'},'half=top':{'model':'upper_slab_oak'}}}")
			.text("blockstates/furnace.json", "{'variants':{'facing=north':{'model':'furnace'}}}");
		LegacyPlan plan = pack.plan(vanilla(), 3, 88);
		assertEquals("{'variants':{'':[{'model':'block/stone'},{'model':'block/stone','y':90}]}}", pack.servedText(plan, "blockstates/stone.json"));
		assertEquals("{'variants':{'type=bottom':{'model':'block/oak_slab'},'type=top':{'model':'block/oak_slab_top'}}}", pack.servedText(plan, "blockstates/oak_slab.json"));
		assertNull(pack.served(plan, "blockstates/furnace.json"));
		assertEquals(List.of("minecraft/blockstates/furnace.json"), plan.lost());
	}

	@Test
	void brokenJsonStaysAsItIs() throws IOException {
		TestPack pack = new TestPack()
			.text("models/item/stick.json", "{'parent': oops")
			.text("models/block/stone.json", "[]")
			.text("blockstates/stone.json", "")
			.text("sounds.json", "{{{")
			.text("lang/en_us.lang", "a=b")
			.raw("minecraft/models/item/bow.json", "[".repeat(100000).getBytes(StandardCharsets.UTF_8));
		LegacyPlan plan = pack.plan(vanilla(), 1, 88);
		assertArrayEquals(pack.files.get("minecraft/models/item/stick.json"), pack.served(plan, "models/item/stick.json"));
		assertArrayEquals(pack.files.get("minecraft/models/block/stone.json"), pack.served(plan, "models/block/stone.json"));
		assertFalse(plan.isComplete());
		assertTrue(plan.lost().contains("minecraft/models/item/bow.json"));
	}

	@Test
	void customModelDataBecomesAnItemDefinition() throws IOException {
		TestPack pack = new TestPack()
			.text(
				"models/item/stick.json",
				"{'parent':'item/handheld','textures':{'layer0':'item/stick'},'overrides':[{'predicate':{'custom_model_data':1},'model':'item/wand'},{'predicate':{'custom_model_data':5},'model':'item/staff'}]}"
			)
			.text("models/item/wand.json", "{'parent':'item/handheld'}")
			.text("models/item/staff.json", "{'parent':'item/handheld'}");
		LegacyPlan plan = pack.plan(vanilla(), 34, 88);
		assertEquals(
			JsonParser.parseString(
				"{'model':{'type':'minecraft:range_dispatch','property':'minecraft:custom_model_data','entries':[{'threshold':1.0,'model':{'type':'minecraft:model','model':'minecraft:item/wand'}},{'threshold':5.0,'model':{'type':'minecraft:model','model':'minecraft:item/staff'}}],'fallback':{'type':'minecraft:model','model':'minecraft:item/stick'}}}"
			),
			JsonParser.parseString(pack.servedText(plan, "items/stick.json"))
		);
		assertTrue(plan.isComplete(), plan.lost()::toString);
		assertNull(pack.plan(vanilla(), 34, 42).entry("minecraft/items/stick.json", pack));
	}

	@Test
	void overridesSurviveARemovedParent() throws IOException {
		TestPack pack = new TestPack()
			.text("models/item/stick.json", "{'parent':'item/template_gone','overrides':[{'predicate':{'custom_model_data':3},'model':'item/wand'}]}")
			.models("item/wand");
		LegacyPlan plan = pack.plan(vanilla(), 15, 88);
		assertNull(pack.served(plan, "models/item/stick.json"));
		String definition = pack.servedText(plan, "items/stick.json");
		assertTrue(definition.contains("'model':'minecraft:item/wand'") && definition.contains("'fallback':{'type':'minecraft:model','model':'minecraft:item/stick'}"), definition);
	}

	@Test
	void bowOverridesKeepPulling() throws IOException {
		String usual = "{'predicate':{'pulling':1},'model':'item/bow_pulling_0'},{'predicate':{'pulling':1,'pull':0.65},'model':'item/bow_pulling_1'},{'predicate':{'pulling':1,'pull':0.9},'model':'item/bow_pulling_2'}";
		TestPack plain = new TestPack().text("models/item/bow.json", "{'parent':'item/generated','overrides':[" + usual + "]}");
		assertNull(plain.plan(vanilla(), 34, 88).entry("minecraft/items/bow.json", plain));
		TestPack custom = new TestPack()
			.text(
				"models/item/bow.json",
				"{'parent':'item/generated','overrides':[" + usual + ",{'predicate':{'custom_model_data':7},'model':'item/long'},{'predicate':{'custom_model_data':7,'pulling':1},'model':'item/long_pull'}]}"
			)
			.models("item/long", "item/long_pull");
		String definition = custom.servedText(custom.plan(vanilla(), 34, 88), "items/bow.json");
		assertTrue(
			definition.contains(
				"'threshold':7.0,'model':{'type':'minecraft:condition','property':'minecraft:using_item','on_true':{'type':'minecraft:model','model':'minecraft:item/long_pull'},'on_false':{'type':'minecraft:model','model':'minecraft:item/long'}}"
			),
			definition
		);
		assertTrue(definition.contains("'fallback':{'type':'minecraft:condition'"), definition);
	}

	@Test
	void itemModelsOfBlocksAreUsedAgain() throws IOException {
		TestPack pack = new TestPack()
			.text("models/item/white_wool.json", "{'parent':'block/cube_all','textures':{'all':'block/stone'}}")
			.text("models/item/leather_boots.json", "{'parent':'item/generated','overrides':[{'predicate':{'damage':0.5},'model':'item/worn'}]}")
			.models("item/worn");
		LegacyPlan plan = pack.plan(vanilla(), 34, 88);
		assertEquals("{'model':{'type':'minecraft:model','model':'minecraft:item/white_wool'}}", pack.servedText(plan, "items/white_wool.json"));
		String boots = pack.servedText(plan, "items/leather_boots.json");
		assertTrue(boots.contains("'property':'minecraft:damage'"), boots);
		assertEquals(3, boots.split("minecraft:dye").length, boots);
	}

	@Test
	void unknownOverridesAreReported() throws IOException {
		TestPack pack = new TestPack()
			.text("models/item/stick.json", "{'parent':'item/handheld','overrides':[{'predicate':{'mymod:thing':1},'model':'item/wand'}]}")
			.text("models/item/shield.json", "{'parent':'builtin/entity','overrides':[{'predicate':{'custom_model_data':1},'model':'item/missing'}]}")
			.models("item/wand");
		LegacyPlan plan = pack.plan(vanilla(), 34, 88);
		assertNull(pack.served(plan, "items/stick.json"));
		assertNull(pack.served(plan, "items/shield.json"));
		assertFalse(pack.servedText(plan, "models/item/shield.json").contains("builtin/entity"));
		assertTrue(plan.lost().contains("minecraft/models/item/stick.json"));
		assertTrue(plan.lost().contains("minecraft/models/item/shield.json"));
	}

	@Test
	void missingParentFallsBackToVanilla() throws IOException {
		TestPack pack = new TestPack().text("models/block/stone.json", "{'parent':'block/removed_long_ago'}").text("blockstates/stone.json", "{'variants':{'':{'model':'block/nowhere'}}}");
		LegacyPlan plan = pack.plan(vanilla(), 4, 88);
		assertNull(pack.served(plan, "models/block/stone.json"));
		assertNull(pack.served(plan, "blockstates/stone.json"));
		assertFalse(plan.isComplete());
	}

	@Test
	void modelsThatStillWorkAreKept() {
		TestPack pack = new TestPack()
			.text("models/item/shield.json", "{'parent':'builtin/entity','display':{}}")
			.text("models/block/stone.json", "{'parent':'block/removed_long_ago','elements':[]}");
		LegacyPlan plan = pack.plan(vanilla(), 61, 88);
		assertTrue(plan.isEmpty());
		assertTrue(plan.isComplete(), plan.lost()::toString);
	}

	@Test
	void texturesOutsideTheUsualFoldersReachTheAtlas() throws IOException {
		TestPack pack = new TestPack()
			.image("custom/gem", 16, 16)
			.text("models/item/stick.json", "{'parent':'item/generated','textures':{'layer0':'custom/gem','layer1':'item/stick'}}")
			.image("item/stick", 16, 16);
		LegacyPlan plan = pack.plan(vanilla(), 9, 88);
		assertEquals("{'sources':[{'type':'minecraft:single','resource':'minecraft:custom/gem'}]}", pack.servedText(plan, "atlases/blocks.json"));
		assertEquals(
			"{'sources':[{'type':'minecraft:single','resource':'minecraft:custom/gem','sprite':'minecraft:item/legacy/minecraft/custom/gem'}]}",
			pack.servedText(plan, "atlases/items.json")
		);
		assertTrue(pack.servedText(plan, "models/item/stick.json").contains("'layer0':'minecraft:item/legacy/minecraft/custom/gem'"));
	}

	@Test
	void generatedSpritesFollowTheirItemModels() throws IOException {
		String palette = "{'type':'paletted_permutations','textures':['fancy/stick_frost'],'palette_key':'a','permutations':{'gold':'b'}}";
		TestPack pack = new TestPack()
			.text("atlases/blocks.json", "{'sources':[" + palette + ",{'type':'directory','source':'block/extra','prefix':'extra/'},{'type':'single','resource':'unused'}]}")
			.image("block/extra/one", 16, 16)
			.text("models/item/stick.json", "{'parent':'item/generated','textures':{'layer0':'item/stick','layer1':'mine:gem'},'overrides':[{'predicate':{'custom_model_data':1},'model':'item/frost'}]}")
			.text("models/item/frost.json", "{'parent':'item/stick','textures':{'layer1':'fancy/stick_frost_gold'}}")
			.text("models/item/other.json", "{'parent':'item/generated','textures':{'layer0':'item/stick','layer1':'extra/one'}}")
			.text("models/item/plain.json", "{'parent':'item/generated','textures':{'layer0':'block/stone'}}");
		LegacyPlan plan = pack.plan(vanilla().image("block/stone", 1, 1), 15, 88);
		String items = pack.servedText(plan, "atlases/items.json");
		assertFalse(items.contains("unused"), items);
		assertTrue(items.contains("'source':'block/extra'") && items.contains("fancy/stick_frost"), items);
		assertNull(plan.entry("minecraft/models/item/plain.json", pack));
	}

	@Test
	void faultyTextureMetadataNoLongerRejectsThePack() throws IOException {
		TestPack pack = new TestPack()
			.text("textures/misc/shadow.png.mcmeta", "{'texture':[{'clamp':true}],'villager':{}}")
			.text("textures/environment/rain.png.mcmeta", "{'texture':")
			.text("textures/misc/vignette.png.mcmeta", "{'texture':{'blur':true}}")
			.text("textures/block/fire_0.png.mcmeta", "{'animation':");
		LegacyPlan plan = pack.plan(vanilla(), 34, 88);
		assertEquals("{'villager':{}}", pack.servedText(plan, "textures/misc/shadow.png.mcmeta"));
		assertEquals("{}", pack.servedText(plan, "textures/environment/rain.png.mcmeta"));
		assertNull(plan.entry("minecraft/textures/misc/vignette.png.mcmeta", pack));
		assertNull(plan.entry("minecraft/textures/block/fire_0.png.mcmeta", pack));
		assertTrue(pack.plan(vanilla(), 46, 88).isEmpty());
	}

	@Test
	void armorMovesToEquipment() throws IOException {
		TestPack pack = new TestPack()
			.image("models/armor/diamond_layer_1", 64, 32)
			.image("models/armor/diamond_layer_2", 64, 32)
			.image("entity/horse/armor/horse_armor_diamond", 64, 64)
			.text("models/equipment/ruby.json", "{'layers':{}}")
			.image("trims/models/armor/coast_leggings", 64, 32);
		LegacyPlan plan = pack.plan(vanilla(), 34, 88);
		assertNotNull(pack.servedImage(plan, "entity/equipment/humanoid/diamond"));
		assertNotNull(pack.servedImage(plan, "entity/equipment/humanoid_leggings/diamond"));
		assertNotNull(pack.servedImage(plan, "entity/equipment/horse_body/diamond"));
		assertNotNull(pack.servedImage(plan, "trims/entity/humanoid_leggings/coast"));
		assertEquals("{'layers':{}}", pack.servedText(plan, "equipment/ruby.json"));
	}

	@Test
	void fontsAndSoundsFollow() throws IOException {
		TestPack pack = new TestPack()
			.text("font/default.json", "{'providers':[{'type':'legacy_unicode','sizes':'x','template':'y'},{'type':'bitmap','file':'minecraft:font/ascii.png'}]}")
			.text("sounds.json", "{'entity.zombie_pigman.hurt':{'sounds':['mob/zombiepig/zpighurt1',{'name':'custom/oink'}]},'my.event':{'sounds':[]}}")
			.raw("minecraft/sounds/mob/zombiepig/zpighurt1.ogg", new byte[] {1})
			.raw("minecraft/sounds/mob/wolf/bark1.ogg", new byte[] {2})
			.raw("minecraft/sounds/custom/oink.ogg", new byte[] {3});
		LegacyPlan plan = pack.plan(vanilla(), 5, 88);
		assertEquals("{'providers':[{'type':'bitmap','file':'minecraft:font/ascii.png'}]}", pack.servedText(plan, "font/default.json"));
		assertEquals(
			"{'my.event':{'sounds':[]},'entity.zombified_piglin.hurt':{'sounds':['mob/zombified_piglin/zpighurt1',{'name':'custom/oink'}]}}",
			pack.servedText(plan, "sounds.json")
		);
		assertArrayEquals(new byte[] {1}, pack.served(plan, "sounds/mob/zombified_piglin/zpighurt1.ogg"));
		assertArrayEquals(new byte[] {2}, pack.served(plan, "sounds/mob/wolf/classic/bark1.ogg"));
	}

	@Test
	void newerGamesGetTheirOwnRules() throws IOException {
		TestPack pack = new TestPack()
			.text("models/block/stone.json", "{'elements':[{'shade':false},{'shade':true}]}")
			.text("atlases/items.json", "{'sources':[{'type':'paletted_permutations','textures':[],'palette_key':'trims/color_palettes/trim_palette','permutations':{'gold':'trims/color_palettes/gold'}}]}");
		LegacyPlan plan = pack.plan(vanilla(), 88, 97);
		assertEquals("{'elements':[{'shade_direction_override':'up'},{}]}", pack.servedText(plan, "models/block/stone.json"));
		String atlas = pack.servedText(plan, "atlases/items.json");
		assertTrue(atlas.contains("'palette_key':'trim_base'") && atlas.contains("'gold':'trim/gold'"), atlas);
		assertTrue(pack.plan(vanilla(), 75, 88).entry("minecraft/models/block/stone.json", pack) == null);
	}

	@Test
	void modernContentStaysUntouched() {
		TestPack pack = new TestPack()
			.image("block/stone", 16, 16)
			.image("gui/sprites/hud/hotbar", 182, 22)
			.text("models/block/stone.json", "{'parent':'block/cube_all','textures':{'all':'block/stone'}}")
			.text("items/stick.json", "{'model':{'type':'model','model':'item/stick'}}")
			.text("blockstates/stone.json", "{'variants':{'':{'model':'block/stone'}}}");
		assertTrue(pack.plan(vanilla(), 75, 88).isEmpty());
		assertFalse(LegacyPlan.applies(88, 88));
		assertFalse(LegacyPlan.applies(97, 88));
		assertTrue(LegacyPlan.applies(75, 88));
	}

	@Test
	void shadersKeepTheWarning() {
		TestPack pack = new TestPack().image("block/chain", 16, 16).text("shaders/core/terrain.fsh", "void main");
		assertEquals(List.of("minecraft/shaders/core/terrain.fsh"), pack.plan(vanilla().image("block/iron_chain", 1, 1), 64, 88).lost());
	}

	@Test
	void sameInputGivesTheSameOutput() throws IOException {
		TestPack pack = new TestPack()
			.image("gui/icons", 256, 256)
			.image("custom/a", 16, 16)
			.image("custom/b", 16, 16)
			.text("models/item/stick.json", "{'parent':'item/generated','textures':{'layer1':'custom/b','layer0':'custom/a'}}");
		LegacyPlan one = pack.plan(vanilla(), 3, 88);
		LegacyPlan two = pack.plan(vanilla(), 3, 88);
		assertEquals(one.id(), two.id());
		List<String> paths = new java.util.ArrayList<>();
		one.list("minecraft/", pack, (path, entry) -> paths.add(path.substring(10)));
		assertFalse(paths.isEmpty());
		for (String path : paths) {
			assertArrayEquals(pack.served(one, path), pack.served(two, path), path);
		}
	}

	@Test
	void everyFormatPairBuilds() {
		TestPack pack = new TestPack().image("gui/icons", 256, 256).image("blocks/stone", 16, 16).text("models/item/stick.json", "{'parent':'item/handheld'}");
		for (int game : new int[] {34, 42, 46, 55, 63, 64, 69, 75, 84, 88, 97, 104}) {
			for (int from = 1; from < game; from++) {
				pack.plan(vanilla(), from, game);
			}
		}
	}
}
