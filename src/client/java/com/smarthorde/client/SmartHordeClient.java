package com.smarthorde.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.renderer.AncientBuilderRenderer;
import com.smarthorde.client.arcade.ArcadeScreen;
import com.smarthorde.client.renderer.AutoTurretRenderer;
import com.smarthorde.client.renderer.BackroomsStalkerRenderer;
import com.smarthorde.client.renderer.BlackHoleRenderer;
import com.smarthorde.client.renderer.BlackMerchantRenderer;
import com.smarthorde.client.renderer.BomberZombieRenderer;
import com.smarthorde.client.renderer.BonkDogeRenderer;
import com.smarthorde.client.renderer.BuffVillagerRenderer;
import com.smarthorde.client.renderer.DoppelgangerRenderer;
import com.smarthorde.client.renderer.FrostArcherRenderer;
import com.smarthorde.client.renderer.FrostSpiderRenderer;
import com.smarthorde.client.renderer.FrostZombieRenderer;
import com.smarthorde.client.renderer.MeteorRenderer;
import com.smarthorde.client.renderer.MutatedSpiderRenderer;
import com.smarthorde.client.renderer.SiegeSapperRenderer;
import com.smarthorde.client.renderer.SkeletonShielderRenderer;
import com.smarthorde.client.renderer.SymbioteFxRenderer;
import com.smarthorde.client.renderer.SymbioteLimbRenderer;
import com.smarthorde.client.renderer.SymbioteMobLayer;
import com.smarthorde.client.renderer.SymbiotePlayerLayer;
import com.smarthorde.client.renderer.SymbioteRenderer;
import com.smarthorde.client.renderer.TornadoRenderer;
import com.smarthorde.client.renderer.VenomHandRenderer;
import com.smarthorde.client.renderer.WebLineRenderer;
import com.smarthorde.client.renderer.WarCommanderRenderer;
import com.smarthorde.network.BlizzardSyncPayload;
import com.smarthorde.network.ArcadeStatePayload;
import com.smarthorde.network.OpenModeMenuPayload;
import com.smarthorde.network.PlayerPowersSyncPayload;
import com.smarthorde.network.SymbioteHostSyncPayload;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.world.entity.EntityTypes;
import com.smarthorde.client.renderer.BuilderCloneRenderer;
import com.smarthorde.client.renderer.BuilderShardRenderer;
import com.smarthorde.client.renderer.CarrierSkeletonRenderer;
import com.smarthorde.client.renderer.CreepyTrapperRenderer;
import com.smarthorde.client.renderer.CustomVehicleRenderer;
import com.smarthorde.client.renderer.CyborgWolfRenderer;
import com.smarthorde.client.renderer.GigachadZombieRenderer;
import com.smarthorde.client.renderer.GrendelRenderer;
import com.smarthorde.client.renderer.HalfInfectedVillagerRenderer;
import com.smarthorde.client.renderer.HybridBossRenderer;
import com.smarthorde.client.renderer.KnullRenderer;
import com.smarthorde.client.renderer.MegaScornRenderer;
import com.smarthorde.client.renderer.JohnCenaCreeperRenderer;
import com.smarthorde.client.renderer.KrakenRenderer;
import com.smarthorde.client.renderer.LavaCruiserRenderer;
import com.smarthorde.client.renderer.LimbMechRenderer;
import com.smarthorde.client.renderer.MagmaWormRenderer;
import com.smarthorde.client.renderer.MimicRenderer;
import com.smarthorde.client.renderer.MinerZombieRenderer;
import com.smarthorde.client.renderer.MiniSkeletonRenderer;
import com.smarthorde.client.renderer.MobileBaseRenderer;
import com.smarthorde.client.renderer.NukeRenderer;
import com.smarthorde.client.renderer.ObsidianGolemRenderer;
import com.smarthorde.client.renderer.OrbitalBeamRenderer;
import com.smarthorde.client.renderer.OrbitalSatelliteRenderer;
import com.smarthorde.client.renderer.PurpurGolemRenderer;
import com.smarthorde.client.renderer.SilverBoardRenderer;
import com.smarthorde.client.renderer.SilverSurferRenderer;
import com.smarthorde.client.renderer.SpartanVillagerRenderer;
import com.smarthorde.client.renderer.SusCreeperRenderer;
import com.smarthorde.client.renderer.TentacleWhipRenderer;
import com.smarthorde.client.renderer.TurretDroneRenderer;
import com.smarthorde.client.renderer.VillagerMissileRenderer;
import com.smarthorde.client.renderer.VillageGuardRenderer;
import com.smarthorde.client.renderer.ZombieChickenRenderer;
import com.smarthorde.client.renderer.ZombieCowRenderer;
import com.smarthorde.client.renderer.ZombiePigRenderer;
import com.smarthorde.client.renderer.ZombieScientistRenderer;
import com.smarthorde.client.renderer.ZombieSheepRenderer;
import com.smarthorde.client.renderer.ZombieSmartHorseRenderer;
import com.smarthorde.client.update.SmartHordeUpdater;
import com.smarthorde.entity.LimbMechEntity;
import com.smarthorde.network.MechDrillPayload;
import com.smarthorde.network.MechJumpPayload;
import com.smarthorde.network.StaffActionPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.system.StarkArmorManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;

public class SmartHordeClient implements ClientModInitializer {
	private static KeyMapping openEnderChestKey;
	private static KeyMapping openWorkbenchKey;
	private static KeyMapping mechDrillKey;
	private static KeyMapping mechSkyBarrageKey;
	private static KeyMapping symbioteWhipKey;
	private static KeyMapping organicWebKey;
	private static KeyMapping toggleSuitKey;
	private static KeyMapping arcadeRadioKey;
	private static boolean emptyRmbWasDown = false;
	private static int mechJumpHeldTicks = 0;
	private static boolean mechAttackWasDown = false;
	private static boolean qWasDown = false;

	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(ModEntities.JOHN_CENA_CREEPER, JohnCenaCreeperRenderer::new);
		EntityRendererRegistry.register(ModEntities.CARRIER_SKELETON, CarrierSkeletonRenderer::new);
		EntityRendererRegistry.register(ModEntities.MINI_SKELETON, MiniSkeletonRenderer::new);
		EntityRendererRegistry.register(ModEntities.MINER_ZOMBIE, MinerZombieRenderer::new);
		EntityRendererRegistry.register(ModEntities.BOMBER_ZOMBIE, BomberZombieRenderer::new);
		EntityRendererRegistry.register(ModEntities.ZOMBIE_COW, ZombieCowRenderer::new);
		EntityRendererRegistry.register(ModEntities.ZOMBIE_SHEEP, ZombieSheepRenderer::new);
		EntityRendererRegistry.register(ModEntities.ZOMBIE_PIG, ZombiePigRenderer::new);
		EntityRendererRegistry.register(ModEntities.ZOMBIE_CHICKEN, ZombieChickenRenderer::new);
		EntityRendererRegistry.register(ModEntities.ZOMBIE_HORSE, ZombieSmartHorseRenderer::new);

		// Boss & minions
		EntityRendererRegistry.register(ModEntities.ANCIENT_BUILDER, AncientBuilderRenderer::new);
		EntityRendererRegistry.register(ModEntities.BUILDER_SHARD, BuilderShardRenderer::new);
		EntityRendererRegistry.register(ModEntities.BUILDER_CLONE, BuilderCloneRenderer::new);
		EntityRendererRegistry.register(ModEntities.PURPUR_GOLEM, PurpurGolemRenderer::new);
		EntityRendererRegistry.register(ModEntities.HALF_INFECTED_VILLAGER, HalfInfectedVillagerRenderer::new);
		EntityRendererRegistry.register(ModEntities.GRENADE_PROJECTILE, ThrownItemRenderer::new);
		EntityRendererRegistry.register(ModEntities.BOOMERANG_PROJECTILE, ctx -> new ThrownItemRenderer<>(ctx, 1.35f, false));
		EntityRendererRegistry.register(ModEntities.KRAKEN, KrakenRenderer::new);
		EntityRendererRegistry.register(ModEntities.GIGACHAD_ZOMBIE, GigachadZombieRenderer::new);
		EntityRendererRegistry.register(ModEntities.BONK_DOGE, BonkDogeRenderer::new);
		EntityRendererRegistry.register(ModEntities.SUS_CREEPER, SusCreeperRenderer::new);
		EntityRendererRegistry.register(ModEntities.BUFF_VILLAGER, BuffVillagerRenderer::new);
		EntityRendererRegistry.register(ModEntities.BACKROOMS_STALKER, BackroomsStalkerRenderer::new);
		EntityRendererRegistry.register(ModEntities.DOPPELGANGER, DoppelgangerRenderer::new);
		EntityRendererRegistry.register(ModEntities.BLACK_MERCHANT, BlackMerchantRenderer::new);
		EntityRendererRegistry.register(ModEntities.TENTACLE_WHIP, TentacleWhipRenderer::new);
		EntityRendererRegistry.register(ModEntities.VILLAGER_MISSILE, VillagerMissileRenderer::new);
		EntityRendererRegistry.register(ModEntities.OBSIDIAN_GOLEM, ObsidianGolemRenderer::new);
		EntityRendererRegistry.register(ModEntities.LIMB_MECH, LimbMechRenderer::new);
		EntityRendererRegistry.register(ModEntities.MAGMA_WORM, MagmaWormRenderer::new);
		EntityRendererRegistry.register(ModEntities.NUKE, NukeRenderer::new);
		EntityRendererRegistry.register(ModEntities.SPARTAN_VILLAGER, SpartanVillagerRenderer::new);
		EntityRendererRegistry.register(ModEntities.VILLAGE_GUARD, VillageGuardRenderer::new);
		EntityRendererRegistry.register(ModEntities.TURRET_DRONE, TurretDroneRenderer::new);
		EntityRendererRegistry.register(ModEntities.SILVER_SURFER, SilverSurferRenderer::new);
		EntityRendererRegistry.register(ModEntities.SILVER_BOARD, SilverBoardRenderer::new);
		EntityRendererRegistry.register(ModEntities.ORBITAL_SATELLITE, OrbitalSatelliteRenderer::new);
		EntityRendererRegistry.register(ModEntities.ORBITAL_BEAM, OrbitalBeamRenderer::new);
		EntityRendererRegistry.register(ModEntities.LAVA_CRUISER, LavaCruiserRenderer::new);
		EntityRendererRegistry.register(ModEntities.CYBORG_WOLF, CyborgWolfRenderer::new);
		EntityRendererRegistry.register(ModEntities.BLACK_HOLE, BlackHoleRenderer::new);
		EntityRendererRegistry.register(ModEntities.MOBILE_BASE, MobileBaseRenderer::new);
		EntityRendererRegistry.register(ModEntities.CREEPY_TRAPPER, CreepyTrapperRenderer::new);
		EntityRendererRegistry.register(ModEntities.CUSTOM_VEHICLE, CustomVehicleRenderer::new);
		EntityRendererRegistry.register(ModEntities.AUTO_TURRET, AutoTurretRenderer::new);
		EntityRendererRegistry.register(ModEntities.ZOMBIE_SCIENTIST, ZombieScientistRenderer::new);
		EntityRendererRegistry.register(ModEntities.MIMIC, MimicRenderer::new);
		EntityRendererRegistry.register(ModEntities.FROST_ZOMBIE, FrostZombieRenderer::new);
		EntityRendererRegistry.register(ModEntities.FROST_SPIDER, FrostSpiderRenderer::new);
		EntityRendererRegistry.register(ModEntities.FROST_ARCHER, FrostArcherRenderer::new);
		EntityRendererRegistry.register(ModEntities.TORNADO, TornadoRenderer::new);
		EntityRendererRegistry.register(ModEntities.METEOR, MeteorRenderer::new);
		EntityRendererRegistry.register(ModEntities.WAR_COMMANDER, WarCommanderRenderer::new);
		EntityRendererRegistry.register(ModEntities.SIEGE_SAPPER, SiegeSapperRenderer::new);
		EntityRendererRegistry.register(ModEntities.SKELETON_SHIELDER, SkeletonShielderRenderer::new);
		EntityRendererRegistry.register(ModEntities.SYMBIOTE, SymbioteRenderer::new);
		EntityRendererRegistry.register(ModEntities.MUTATED_SPIDER, MutatedSpiderRenderer::new);
		EntityRendererRegistry.register(ModEntities.VENOM_HAND, VenomHandRenderer::new);
		EntityRendererRegistry.register(ModEntities.WEB_LINE, WebLineRenderer::new);
		EntityRendererRegistry.register(ModEntities.SYMBIOTE_FX, SymbioteFxRenderer::new);
		EntityRendererRegistry.register(ModEntities.SYMBIOTE_LIMB, SymbioteLimbRenderer::new);
		EntityRendererRegistry.register(ModEntities.HYBRID_BOSS, HybridBossRenderer::new);
		EntityRendererRegistry.register(ModEntities.MEGA_SCORN, MegaScornRenderer::new);
		EntityRendererRegistry.register(ModEntities.GRENDEL, GrendelRenderer::new);
		EntityRendererRegistry.register(ModEntities.KNULL, KnullRenderer::new);

		ClientPlayNetworking.registerGlobalReceiver(PlayerPowersSyncPayload.TYPE, (payload, ctx) ->
				ctx.client().execute(() -> ClientPowersState.update(payload.entityId(), payload.symbioteVariant(), payload.spiderPower(), payload.berserk(), payload.suitActive()))
		);
		ClientPlayNetworking.registerGlobalReceiver(SymbioteHostSyncPayload.TYPE, (payload, ctx) ->
				ctx.client().execute(() -> ClientPowersState.updateHost(payload.entityId(), payload.variant()))
		);
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientPowersState.clear());

		LivingEntityRenderLayerRegistrationCallback.EVENT.register((entityType, renderer, helper, context) -> {
			if (entityType == EntityTypes.PLAYER) {
				@SuppressWarnings("unchecked")
				var parent = (net.minecraft.client.renderer.entity.RenderLayerParent<net.minecraft.client.renderer.entity.state.AvatarRenderState, net.minecraft.client.model.EntityModel<net.minecraft.client.renderer.entity.state.AvatarRenderState>>) renderer;
				helper.register(new SymbiotePlayerLayer(parent));
			} else if (entityType != ModEntities.SYMBIOTE) {
				// Attach universal living liquid-slime Symbiote shell + scaled 3D tentacles to EVERY mob in Minecraft!
				@SuppressWarnings({"unchecked", "rawtypes"})
				var mobLayer = new SymbioteMobLayer((net.minecraft.client.renderer.entity.RenderLayerParent) renderer);
				helper.register(mobLayer);
			}
		});

		ClientPlayNetworking.registerGlobalReceiver(BlizzardSyncPayload.TYPE, (payload, ctx) ->
				ctx.client().execute(() -> DisasterClient.setBlizzardState(payload.active(), payload.windX(), payload.windZ(), payload.intensity()))
		);
		ClientPlayNetworking.registerGlobalReceiver(OpenModeMenuPayload.TYPE, (payload, ctx) ->
				ctx.client().execute(() -> ctx.client().gui.setScreen(new ModeSelectScreen(payload.currentMode(), payload.firstJoin())))
		);
		ClientPlayNetworking.registerGlobalReceiver(com.smarthorde.network.OpenConfigPayload.TYPE, (payload, ctx) ->
				ctx.client().execute(() -> ctx.client().gui.setScreen(new SmartHordeConfigScreen(payload)))
		);
		ClientPlayNetworking.registerGlobalReceiver(com.smarthorde.network.OpenDuelSetupPayload.TYPE, (payload, ctx) ->
				ctx.client().execute(() -> ctx.client().gui.setScreen(new com.smarthorde.client.arcade.DuelSetupScreen()))
		);
		ClientPlayNetworking.registerGlobalReceiver(com.smarthorde.network.OpenSiegeShopPayload.TYPE, (payload, ctx) ->
				ctx.client().execute(() -> {
					var client = ctx.client();
					if (client.gui.screen() instanceof com.smarthorde.client.arcade.SiegeShopScreen shop) {
						shop.update(payload);
					} else {
						client.gui.setScreen(new com.smarthorde.client.arcade.SiegeShopScreen(payload));
					}
				})
		);
		ClientPlayNetworking.registerGlobalReceiver(com.smarthorde.network.ArcadeMusicPayload.TYPE, (payload, ctx) ->
				ctx.client().execute(() -> com.smarthorde.client.arcade.ArcadeRadioClient.onContextTrack(payload.trackId()))
		);
		ClientPlayNetworking.registerGlobalReceiver(ArcadeStatePayload.TYPE, (payload, ctx) ->
				ctx.client().execute(() -> {
					var client = ctx.client();
					String view = payload.view() == null ? "" : payload.view();
					// Auto-close modal GUI when TNT Run starts/runs so controls are NEVER blocked!
					if ("waiting".equals(view) || "running".equals(view)) {
						if (client.gui.screen() instanceof ArcadeScreen) {
							client.gui.setScreen(null);
						}
						com.smarthorde.client.arcade.ArcadeRadioClient.onContextTrack("tnt");
						if (client.player != null) {
							if ("waiting".equals(view)) {
								Component txt = payload.countdownSeconds() < 0
										? Component.translatable("arcade.waiting.building")
										: Component.translatable("arcade.waiting.countdown", payload.countdownSeconds());
								client.player.sendOverlayMessage(Component.literal("§e§l[TNT Run] §f").append(txt));
							} else {
								client.player.sendOverlayMessage(Component.literal("§c§l[TNT Run] §f")
										.append(Component.translatable("arcade.running.time_left", payload.timeLeftSeconds()))
										.append(Component.literal(" §8| §d♪ [N]")));
							}
						}
						return;
					}
					if ("result".equals(view)) {
						com.smarthorde.client.arcade.ArcadeRadioClient.onContextTrack("plaza");
					}
					if ("reject".equals(view)) {
						if (client.gui.screen() instanceof ArcadeScreen screen) {
							screen.update(payload);
						} else if (client.player != null && payload.messageKey() != null && !payload.messageKey().isBlank()) {
							client.player.sendSystemMessage(Component.translatable(payload.messageKey()));
						}
						return;
					}
					if (client.gui.screen() instanceof ArcadeScreen screen) {
						screen.update(payload);
					} else {
						client.gui.setScreen(new ArcadeScreen(payload));
					}
				})
		);

		SmartHordeUpdater.init();
		InventoryDroneSlotOverlay.init();
		SmartHordeItemTooltips.init();

		// Staff portable Ender Chest (R) & Workbench (V) hotkeys
		KeyMapping.Category category = KeyMapping.Category.register(SmartHordeMod.id("controls"));
		openEnderChestKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.smarthorde.ender_chest",
				InputConstants.KEY_R,
				category
		));
		openWorkbenchKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.smarthorde.crafting",
				InputConstants.KEY_V,
				category
		));
		mechDrillKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.smarthorde.mech_drill",
				InputConstants.KEY_G,
				category
		));
		mechSkyBarrageKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.smarthorde.mech_barrage",
				InputConstants.KEY_M,
				category
		));
		symbioteWhipKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.smarthorde.symbiote_whip",
				InputConstants.KEY_X,
				category
		));
		organicWebKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.smarthorde.organic_web",
				InputConstants.KEY_Z,
				category
		));
		toggleSuitKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.smarthorde.toggle_suit",
				InputConstants.KEY_K,
				category
		));
		arcadeRadioKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.smarthorde.arcade_radio",
				InputConstants.KEY_N,
				category
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			MimicHorrorClient.tick(client);
			DisasterClient.tick(client);
			if (client.player == null) {
				com.smarthorde.client.arcade.ArcadeRadioClient.stopAll();
				return;
			}
			while (arcadeRadioKey.consumeClick()) {
				if (client.gui.screen() == null) {
					client.gui.setScreen(new com.smarthorde.client.arcade.ArcadeRadioScreen());
				}
			}
			boolean ridingMech = client.player.getVehicle() instanceof LimbMechEntity;
			boolean ridingRv = client.player.getVehicle() instanceof com.smarthorde.entity.MobileBaseEntity;
			boolean ridingCustom = client.player.getVehicle() instanceof com.smarthorde.entity.CustomVehicleEntity;
			boolean wearingStark = StarkArmorManager.isWearingFullStark(client.player);
			boolean holdingStaff = !ridingMech && !ridingRv && !ridingCustom && (client.player.getMainHandItem().is(ModItems.BUILDER_STAFF)
					|| client.player.getOffhandItem().is(ModItems.BUILDER_STAFF));
			while (openEnderChestKey.consumeClick()) {
				if (ridingRv) {
					ClientPlayNetworking.send(new MechDrillPayload(10)); // R = RV Ender Chest
				} else if (ridingMech) {
					ClientPlayNetworking.send(new MechDrillPayload(3)); // R = GIANT HAND CRUSH (moved off LMB!)
				} else if (holdingStaff) {
					ClientPlayNetworking.send(new StaffActionPayload(StaffActionPayload.ACTION_ENDER_CHEST));
				} else if (wearingStark) {
					ClientPlayNetworking.send(new MechDrillPayload(5)); // R = STARK TWIN HOMING MISSILES!
				}
			}
			while (openWorkbenchKey.consumeClick()) {
				if (ridingRv) {
					ClientPlayNetworking.send(new MechDrillPayload(9)); // V = RV Crafting Table
				} else if (holdingStaff) {
					ClientPlayNetworking.send(new StaffActionPayload(StaffActionPayload.ACTION_WORKBENCH));
				}
			}
			if (ridingMech && client.options.keyUse.isDown()) {
				ClientPlayNetworking.send(new MechDrillPayload(2)); // RMB = CHEST TURBINE CANNON (or throw grabbed mob!)
			} else if (client.player.getVehicle() instanceof com.smarthorde.entity.LavaCruiserEntity && client.gui.screen() == null && client.options.keyUse.isDown()) {
				ClientPlayNetworking.send(new MechDrillPayload(7)); // RMB = LAVA CRUISER DECK CANNON!
			}
			// LMB: Mech = GRAB & CRUSH (restored!) | Full Stark Armor = 3D Nuclear Bomb!
			boolean lmbDown = client.gui.screen() == null && client.options.keyAttack.isDown();
			if (lmbDown && !mechAttackWasDown) {
				if (ridingMech) {
					ClientPlayNetworking.send(new MechDrillPayload(3)); // LMB = MECH GRAB & CRUSH!
				} else if (wearingStark) {
					ClientPlayNetworking.send(new MechDrillPayload(6)); // LMB = STARK 3D NUCLEAR BOMB!
				}
			}
			mechAttackWasDown = lmbDown;
			while (mechSkyBarrageKey.consumeClick()) {
				if (ridingRv) {
					ClientPlayNetworking.send(new MechDrillPayload(11)); // M = RV Bed / Rest
				} else if (ridingMech) {
					ClientPlayNetworking.send(new MechDrillPayload(4)); // M = GIANT ENERGY SWORD (20s active, huge 10.5-blk reach, 34 DMG!)
				}
			}
			while (symbioteWhipKey.consumeClick()) {
				ClientPlayNetworking.send(new MechDrillPayload(client.options.keyShift.isDown() ? 18 : 14)); // X = Ability/Crush | Shift+X = Spin & Hurl!
			}
			while (organicWebKey.consumeClick()) {
				ClientPlayNetworking.send(new MechDrillPayload(15)); // Z = Organic Spider Web Shoot (0.1% Spider)!
			}
			while (toggleSuitKey.consumeClick()) {
				if (client.options.keyShift.isDown()) {
					ClientPlayNetworking.send(new MechDrillPayload(17)); // Shift+K = Eject Symbiote entity!
				} else {
					ClientPlayNetworking.send(new MechDrillPayload(16)); // K = Toggle Symbiote Suit ON/OFF!
				}
			}
			// Empty-hand RMB: active Symbiote suit -> signature ability; else Organic Spider (tier 2) -> 3D Web Swing / Shift+RMB Pin!
			boolean hasSymSuit = ClientPowersState.getSymbiote(client.player.getId()) >= 0
					&& ClientPowersState.isSuitActive(client.player.getId());
			boolean hasOrgWeb = ClientPowersState.getSpider(client.player.getId()) >= 2;
			boolean rmbEmpty = client.gui.screen() == null
					&& client.options.keyUse.isDown()
					&& client.player.getVehicle() == null
					&& client.player.getMainHandItem().isEmpty()
					&& (hasSymSuit || hasOrgWeb);
			if (rmbEmpty && !emptyRmbWasDown) {
				if (hasSymSuit) {
					ClientPlayNetworking.send(new MechDrillPayload(client.options.keyShift.isDown() ? 18 : 14));
				} else {
					ClientPlayNetworking.send(new MechDrillPayload(15)); // Empty-hand RMB = Organic Web (Shift+RMB = Hard Pin!)
				}
			}
			emptyRmbWasDown = rmbEmpty;
			qWasDown = false;
			if ((ridingRv || ridingCustom) && mechDrillKey.consumeClick()) {
				ClientPlayNetworking.send(new MechDrillPayload(8)); // G = toggle Drill!
			} else if (mechDrillKey.isDown() && ridingMech) {
				ClientPlayNetworking.send(new MechDrillPayload(1));
			}

			// Riding Cyborg Wolf: pressing Space performs a crisp robotic leap!
			if (client.player.getVehicle() instanceof com.smarthorde.entity.CyborgWolfEntity && client.gui.screen() == null && client.options.keyJump.isDown()) {
				ClientPlayNetworking.send(new MechDrillPayload(12));
			}
			// Riding Custom Vehicle: pressing Space triggers Nitro Burst (requires Engine Block)!
			if (client.player.getVehicle() instanceof com.smarthorde.entity.CustomVehicleEntity && client.gui.screen() == null && client.options.keyJump.isDown()) {
				ClientPlayNetworking.send(new MechDrillPayload(13));
			}

			// Mech Jump: quick Space tap = 2-block hop; hold Space = charges rocket jump up to 50 blocks!
			if (client.player.getVehicle() instanceof LimbMechEntity mech && mech.getFirstPassenger() == client.player) {
				boolean jumpDown = client.options.keyJump.isDown();
				if (jumpDown) {
					if (mech.onGround() || mech.isInWater() || mechJumpHeldTicks > 0) {
						mechJumpHeldTicks++;
						if (mechJumpHeldTicks > 6) {
							float charge = Mth.clamp((mechJumpHeldTicks - 6) / 34.0f, 0.0f, 1.0f);
							int blocks = Math.round(Mth.lerp(charge, 2.0f, 50.0f));
							int bars = Math.round(charge * 10.0f);
							String bar = "§6" + "█".repeat(bars) + "§8" + "░".repeat(10 - bars);
							client.player.sendOverlayMessage(Component.literal("§eПрыжок: " + bar + " §f" + blocks + " / 50 бл."));
						}
					}
				} else if (mechJumpHeldTicks > 0) {
					int percent = mechJumpHeldTicks <= 6
							? 0
							: Math.round(Mth.clamp((mechJumpHeldTicks - 6) / 34.0f, 0.0f, 1.0f) * 100.0f);
					mechJumpHeldTicks = 0;
					ClientPlayNetworking.send(new MechJumpPayload(percent));
				}
			} else {
				mechJumpHeldTicks = 0;
			}
		});
	}
}
