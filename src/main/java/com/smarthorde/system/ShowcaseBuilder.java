package com.smarthorde.system;

import com.smarthorde.entity.JohnCenaCreeperEntity;
import com.smarthorde.entity.meme.DoppelgangerEntity;
import com.smarthorde.entity.meme.GigachadZombieEntity;
import com.smarthorde.registry.ModBlocks;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public final class ShowcaseBuilder {
	private static final String AUTO_FLAG_FILE = "smarthorde_auto_showcase.flag";

	private ShowcaseBuilder() {
	}

	public static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("smarthorde")
					.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
					.then(Commands.literal("config").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(
								player,
								com.smarthorde.network.OpenConfigPayload.fromConfig(com.smarthorde.config.ModConfig.INSTANCE)
						);
						return 1;
					}))
					.then(Commands.literal("showcase").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						buildGallery(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("live").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						spawnLiveTestSquad(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("boss").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						spawnLiveBoss(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("staff").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.BUILDER_STAFF));
						player.sendSystemMessage(Component.literal("§d[Smart Horde] Выдан Посох Древнего Строителя! ПКМ — телепорт, Shift+ПКМ — купол, R — Эндер-сундук, V — верстак."));
						return 1;
					}))
					.then(Commands.literal("weapons").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.BUILDER_STAFF));
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_CLEAVER));
						player.getInventory().add(new ItemStack(ModItems.BONE_DAGGER));
						player.getInventory().add(new ItemStack(ModItems.SCULK_SPEAR));
						player.getInventory().add(new ItemStack(ModItems.CHAMPION_HAMMER));
						player.getInventory().add(new ItemStack(ModItems.VOID_HARPOON));
						player.getInventory().add(new ItemStack(ModItems.SHADOW_BLADE));
						player.getInventory().add(new ItemStack(ModItems.POWDER_LAUNCHER));
						player.getInventory().add(new ItemStack(ModItems.GUNPOWDER_GRENADE, 32));
						player.getInventory().add(new ItemStack(ModItems.BONE_SHOTGUN));
						player.getInventory().add(new ItemStack(ModItems.MINER_BOOMERANG));
						player.getInventory().add(new ItemStack(ModItems.INFECTION_SCYTHE));
						player.getInventory().add(new ItemStack(ModItems.SEISMIC_SHIELD));
						player.getInventory().add(new ItemStack(ModItems.ABYSSAL_TENTACLE));
						player.getInventory().add(new ItemStack(ModItems.HALF_INFECTED_FLESH, 4));
						player.sendSystemMessage(Component.literal("§e[Smart Horde] Выданы все 12 оружий + гранаты + плоть полузаражённого жителя!"));
						return 1;
					}))
					.then(Commands.literal("halfvillager").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob m = ModEntities.HALF_INFECTED_VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
						if (m != null) {
							m.setPos(player.getX() + player.getLookAngle().x * 5.0, player.getY(), player.getZ() + player.getLookAngle().z * 5.0);
							player.level().addFreshEntity(m);
						}
						return 1;
					}))
					.then(Commands.literal("enderman").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						spawnBoatEndermanTest(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("shield").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						spawnShieldZombieTest(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("chest").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						BlockPos chestPos = player.blockPosition().relative(player.getDirection(), 2);
						placeItemsChest(player.level(), chestPos);
						player.sendSystemMessage(Component.literal("§a[Smart Horde] Сундук со всеми новыми предметами поставлен перед тобой!"));
						return 1;
					}))
					.then(Commands.literal("kit").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						BlockPos chestPos = player.blockPosition().relative(player.getDirection(), 2);
						placeKitChest(player.level(), chestPos);
						player.sendSystemMessage(Component.literal("§a[Smart Horde] Сундук с набором поставлен перед тобой!"));
						return 1;
					}))
					.then(Commands.literal("armor").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_HELMET));
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_CHESTPLATE));
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_LEGGINGS));
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_BOOTS));
						player.sendSystemMessage(Component.literal("§5[Smart Horde] Выдана тяжёлая обсидиановая броня! Огромная защита + сопротивление откидыванию, но замедляет."));
						return 1;
					}))
					.then(Commands.literal("tools").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_SWORD));
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_PICKAXE));
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_AXE));
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_SHOVEL));
						player.getInventory().add(new ItemStack(ModItems.OBSIDIAN_HOE));
						player.sendSystemMessage(Component.literal("§5[Smart Horde] Выдан весь набор обсидиановых инструментов!"));
						return 1;
					}))
					.then(Commands.literal("kraken").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob k = ModEntities.KRAKEN.create(player.level(), EntitySpawnReason.COMMAND);
						if (k != null) {
							k.setPos(player.getX() + player.getLookAngle().x * 16.0, player.getY() + 1.5, player.getZ() + player.getLookAngle().z * 16.0);
							player.level().addFreshEntity(k);
						}
						return 1;
					}))
					.then(Commands.literal("dungeon").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						KrakenDungeonBuilder.spawnCommandDungeon(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("finddungeon").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						KrakenDungeonBuilder.reportNearestDungeon(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("village").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						BuffVillageBuilder.spawnCommandVillage(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("findvillage").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						BuffVillageBuilder.reportNearestVillage(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("sus").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob m = ModEntities.SUS_CREEPER.create(player.level(), EntitySpawnReason.COMMAND);
						if (m != null) {
							m.setPos(player.getX() + player.getLookAngle().x * 6.0, player.getY(), player.getZ() + player.getLookAngle().z * 6.0);
							player.level().addFreshEntity(m);
						}
						return 1;
					}))
					.then(Commands.literal("bonk").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob m = ModEntities.BONK_DOGE.create(player.level(), EntitySpawnReason.COMMAND);
						if (m != null) {
							m.setPos(player.getX() + player.getLookAngle().x * 6.0, player.getY(), player.getZ() + player.getLookAngle().z * 6.0);
							player.level().addFreshEntity(m);
						}
						return 1;
					}))
					.then(Commands.literal("gigachad").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob m = ModEntities.GIGACHAD_ZOMBIE.create(player.level(), EntitySpawnReason.COMMAND);
						if (m != null) {
							m.setPos(player.getX() + player.getLookAngle().x * 7.0, player.getY(), player.getZ() + player.getLookAngle().z * 7.0);
							player.level().addFreshEntity(m);
						}
						return 1;
					}))
					.then(Commands.literal("johncena").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob m = ModEntities.JOHN_CENA_CREEPER.create(player.level(), EntitySpawnReason.COMMAND);
						if (m != null) {
							m.setPos(player.getX() + player.getLookAngle().x * 6.0, player.getY(), player.getZ() + player.getLookAngle().z * 6.0);
							player.level().addFreshEntity(m);
						}
						return 1;
					}))
					.then(Commands.literal("memes").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						List<EntityType<? extends Mob>> memes = List.of(
								ModEntities.JOHN_CENA_CREEPER,
								ModEntities.GIGACHAD_ZOMBIE,
								ModEntities.BONK_DOGE,
								ModEntities.SUS_CREEPER
						);
						for (int i = 0; i < memes.size(); i++) {
							Mob m = memes.get(i).create(player.level(), EntitySpawnReason.COMMAND);
							if (m == null) continue;
							m.setPos(player.getX() + player.getLookAngle().x * 8.0 + (i - 1.5) * 2.5, player.getY(), player.getZ() + player.getLookAngle().z * 8.0);
							player.level().addFreshEntity(m);
						}
						player.sendSystemMessage(Component.literal("§e[Smart Horde] Мемный отряд заспавнен: Джон Сина, Гигачад-Зомби, Бонк-Доге и Сас-Крипер!"));
						return 1;
					}))
					.then(Commands.literal("superchad").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						GigachadZombieEntity sc = ModEntities.GIGACHAD_ZOMBIE.create(player.level(), EntitySpawnReason.COMMAND);
						if (sc != null) {
							sc.setPos(player.getX() + player.getLookAngle().x * 8.0, player.getY(), player.getZ() + player.getLookAngle().z * 8.0);
							sc.setAscended(true);
							player.level().addFreshEntity(sc);
							sc.playAwakeningBlast(player.level());
						}
						return 1;
					}))
					.then(Commands.literal("buffvillager").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						com.smarthorde.entity.meme.BuffVillagerEntity bv = ModEntities.BUFF_VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
						if (bv != null) {
							bv.setPos(player.getX() + player.getLookAngle().x * 7.0, player.getY(), player.getZ() + player.getLookAngle().z * 7.0);
							bv.setAppeased(false);
							bv.setTarget(player);
							player.level().addFreshEntity(bv);
						}
						return 1;
					}))
					.then(Commands.literal("stalker").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob st = ModEntities.BACKROOMS_STALKER.create(player.level(), EntitySpawnReason.COMMAND);
						if (st != null) {
							st.setPos(player.getX() + player.getLookAngle().x * 16.0, player.getY(), player.getZ() + player.getLookAngle().z * 16.0);
							player.level().addFreshEntity(st);
						}
						return 1;
					}))
					.then(Commands.literal("stalkerwall").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						boolean ok = BackroomsStalkerManager.hauntWoodenWallNear(player.level(), player, 12, true);
						player.sendSystemMessage(Component.literal(ok
								? "§8[Smart Horde] Часть деревянной стены рядом изменена на камень с табличкой «hello»!"
								: "§7[Smart Horde] Рядом в радиусе 12 блоков не нашлось деревянной стены из досок."));
						return 1;
					}))
					.then(Commands.literal("doppelganger").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						DoppelgangerEntity dup = ModEntities.DOPPELGANGER.create(player.level(), EntitySpawnReason.COMMAND);
						if (dup != null) {
							dup.setMimicPlayer(player);
							dup.setPos(player.getX() + player.getLookAngle().x * 14.0, player.getY(), player.getZ() + player.getLookAngle().z * 14.0);
							player.level().addFreshEntity(dup);
						}
						return 1;
					}))
					.then(Commands.literal("merchant").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob m = ModEntities.BLACK_MERCHANT.create(player.level(), EntitySpawnReason.COMMAND);
						if (m != null) {
							m.setPos(player.getX() + player.getLookAngle().x * 5.0, player.getY(), player.getZ() + player.getLookAngle().z * 5.0);
							m.finalizeSpawn(player.level(), player.level().getCurrentDifficultyAt(m.blockPosition()), EntitySpawnReason.COMMAND, null);
							player.level().addFreshEntity(m);
						}
						return 1;
					}))
					.then(Commands.literal("obsgolem").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob g = ModEntities.OBSIDIAN_GOLEM.create(player.level(), EntitySpawnReason.COMMAND);
						if (g != null) {
							g.setPos(player.getX() + player.getLookAngle().x * 8.0, player.getY(), player.getZ() + player.getLookAngle().z * 8.0);
							player.level().addFreshEntity(g);
						}
						return 1;
					}))
					.then(Commands.literal("bomber").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						for (int i = -1; i <= 1; i += 2) {
							Mob b = ModEntities.BOMBER_ZOMBIE.create(player.level(), EntitySpawnReason.COMMAND);
							if (b != null) {
								b.setPos(player.getX() + player.getLookAngle().x * 12.0 + i * 2.0, player.getY(), player.getZ() + player.getLookAngle().z * 12.0);
								b.finalizeSpawn(player.level(), player.level().getCurrentDifficultyAt(b.blockPosition()), EntitySpawnReason.COMMAND, null);
								player.level().addFreshEntity(b);
							}
						}
						return 1;
					}))
					.then(Commands.literal("spidercavalry").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						double sx = player.getX() + player.getLookAngle().x * 10.0;
						double sz = player.getZ() + player.getLookAngle().z * 10.0;
						Mob sp1 = EntityTypes.SPIDER.create(player.level(), EntitySpawnReason.COMMAND);
						Mob cr = EntityTypes.CREEPER.create(player.level(), EntitySpawnReason.COMMAND);
						if (sp1 != null && cr != null) {
							sp1.setPos(sx - 2.0, player.getY(), sz);
							cr.setPos(sx - 2.0, player.getY() + 0.5, sz);
							player.level().addFreshEntity(sp1);
							player.level().addFreshEntity(cr);
							cr.startRiding(sp1, true, false);
						}
						Mob sp2 = EntityTypes.SPIDER.create(player.level(), EntitySpawnReason.COMMAND);
						Mob bm = ModEntities.BOMBER_ZOMBIE.create(player.level(), EntitySpawnReason.COMMAND);
						if (sp2 != null && bm != null) {
							sp2.setPos(sx + 2.0, player.getY(), sz);
							bm.setPos(sx + 2.0, player.getY() + 0.5, sz);
							bm.finalizeSpawn(player.level(), player.level().getCurrentDifficultyAt(bm.blockPosition()), EntitySpawnReason.COMMAND, null);
							player.level().addFreshEntity(sp2);
							player.level().addFreshEntity(bm);
							bm.startRiding(sp2, true, false);
						}
						return 1;
					}))
					.then(Commands.literal("mech").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob m = ModEntities.LIMB_MECH.create(player.level(), EntitySpawnReason.COMMAND);
						if (m != null) {
							m.setPos(player.getX() + player.getLookAngle().x * 6.0, player.getY(), player.getZ() + player.getLookAngle().z * 6.0);
							player.level().addFreshEntity(m);
							player.sendSystemMessage(Component.literal("§e[Smart Horde] Робот готов! ПКМ — сесть; внутри: §bM — Гигантский энергетический меч (20с, радиус 10.5 бл., 34 урона на ЛКМ!)§e, ЛКМ/R — захват и сжатие, ПКМ — пушка / бросок моба, G — бур 3×3, Пробел — прыжок (до 50 бл.), на воде — авто-катер!"));
						}
						return 1;
					}))
					.then(Commands.literal("stark").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.STARK_HELMET));
						player.getInventory().add(new ItemStack(ModItems.STARK_CHESTPLATE));
						player.getInventory().add(new ItemStack(ModItems.STARK_LEGGINGS));
						player.getInventory().add(new ItemStack(ModItems.STARK_BOOTS));
						player.sendSystemMessage(Component.literal("§c§l[Smart Horde] Выдана Броня Старка! §fПолный сет: 100 HP, полёт, подводный режим, R — двойной залп ракет, §cЛКМ — 3D Ядерная бомба!"));
						return 1;
					}))
					.then(Commands.literal("drone").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.TURRET_DRONE_ITEM));
						player.getInventory().add(new ItemStack(ModItems.LASER_DRONE_ITEM));
						player.getInventory().add(new ItemStack(ModItems.GRENADE_DRONE_ITEM));
						player.getInventory().add(new ItemStack(ModItems.SAW_DRONE_ITEM));
						player.getInventory().add(new ItemStack(ModItems.HEALER_DRONE_ITEM));
						player.getInventory().add(new ItemStack(ModItems.MINER_DRONE_ITEM));
						player.sendSystemMessage(Component.literal("§b[Smart Horde] Выданы все 6 дронов: Пулемётный, Лазерный, Гранатомётный, Дрон-Пила, Дрон-Хильщик и Дрон-Добыватель (до 50 бл.)!"));
						return 1;
					}))
					.then(Commands.literal("orbital").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.ORBITAL_SATELLITE_ITEM));
						player.getInventory().add(new ItemStack(ModItems.ORBITAL_DESIGNATOR_ITEM));
						player.sendSystemMessage(Component.literal("§b§l[Smart Horde] Выданы Орбитальный Спутник и Орбитальный Целеуказатель! §7Сначала ПКМ спутником под открытым небом — он улетит на Луну, затем ПКМ целеуказателем для КОЛОССАЛЬНОГО удара!"));
						return 1;
					}))
					.then(Commands.literal("cruiser").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.LAVA_CRUISER_ITEM));
						player.sendSystemMessage(Component.literal("§6§l[Smart Horde] Выдан Лавовый Крейсер! §7ПКМ по лаве/воде/земле — спустить, ПКМ — сесть, Ctrl — турбо-ход, ПКМ внутри — палубная пушка, таран сбивает мобов автоматически!"));
						return 1;
					}))
					.then(Commands.literal("rv").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.sendSystemMessage(Component.literal("§e[Smart Horde] Старый готовый Дом на Колёсах заменён на модульный конструктор! Используй §f/smarthorde vehiclekit§e — построй машину, катер или буровой дом сам!"));
						return 1;
					}))
					.then(Commands.literal("vehiclekit").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModBlocks.VEHICLE_SEAT_BLOCK_ITEM, 1));
						player.getInventory().add(new ItemStack(ModBlocks.TIRE_BLOCK_ITEM, 4));
						player.getInventory().add(new ItemStack(ModBlocks.PONTOON_BLOCK_ITEM, 4));
						player.getInventory().add(new ItemStack(ModBlocks.ENGINE_BLOCK_ITEM, 2));
						player.getInventory().add(new ItemStack(ModBlocks.DRILL_BLOCK_ITEM, 3));
						player.getInventory().add(new ItemStack(Items.CHEST, 2));
						player.getInventory().add(new ItemStack(Items.CRAFTING_TABLE, 1));
						player.getInventory().add(new ItemStack(Items.BED.red(), 1));
						player.getInventory().add(new ItemStack(Items.OAK_PLANKS, 32));
						player.sendSystemMessage(Component.literal("§6§l[Smart Horde] Набор конструктора транспорта выдан! §7Поставь строительные блоки (НЕ землю!), прикрепи §eШины/Понтоны/Турбо-Двигатели/Буры§7 и §eКресло Пилота с рулём§7 → ПКМ по креслу! Внутри: §eПробел§7 — Нитро, §eCtrl§7 — турбо, §eG§7 — буры."));
						return 1;
					}))
					.then(Commands.literal("turret").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.AUTO_TURRET_ITEM, 2));
						player.sendSystemMessage(Component.literal("§b§l[Smart Horde] Выданы 2 Авто-Турели! §7ПКМ по земле — поставить (радиус 32 бл., крутится на 360°!), Shift+ПКМ — забрать, Железный слиток — починить."));
						return 1;
					}))
					.then(Commands.literal("scientist").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob boss = ModEntities.ZOMBIE_SCIENTIST.create(player.level(), EntitySpawnReason.COMMAND);
						if (boss != null) {
							boss.setPos(player.getX() + player.getLookAngle().x * 10.0, player.getY(), player.getZ() + player.getLookAngle().z * 10.0);
							boss.setTarget(player);
							player.level().addFreshEntity(boss);
							player.sendSystemMessage(Component.literal("§a§l[Smart Horde] Мини-босс Зомби-Учёный (160 HP) заспавнен! §7Кидает зомби, таранит стены рывком, гарантированно дропает Блок конечностей!"));
						}
						return 1;
					}))
					.then(Commands.literal("wolf").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.CYBORG_WOLF_ITEM));
						player.sendSystemMessage(Component.literal("§b§l[Smart Horde] Выдан Волк-Киборг! §7ПКМ — призвать / оседлать (байк), Shift+ПКМ — рюкзак (27 слотов), сам бьёт врагов на 12 урона!"));
						return 1;
					}))
					.then(Commands.literal("blackhole").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.BLACK_HOLE_GRENADE_ITEM, 4));
						player.sendSystemMessage(Component.literal("§5§l[Smart Horde] Выданы 4 Гранаты «Чёрная Дыра»! §7ПКМ — бросок, 4 сек стягивает всех мобов и взрывает!"));
						return 1;
					}))
					.then(Commands.literal("trapper").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob t = ModEntities.CREEPY_TRAPPER.create(player.level(), EntitySpawnReason.COMMAND);
						if (t != null) {
							t.setPos(player.getX() + player.getLookAngle().x * 8.0, player.getY(), player.getZ() + player.getLookAngle().z * 8.0);
							t.setTarget(player);
							player.level().addFreshEntity(t);
						}
						return 1;
					}))
					.then(Commands.literal("mimic").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Vec3 look = player.getLookAngle();
						Vec3 flat = new Vec3(look.x, 0.0, look.z).normalize();
						Vec3 right = new Vec3(-flat.z, 0.0, flat.x);
						for (int i = 0; i < 2; i++) {
							var m = ModEntities.MIMIC.create(player.level(), EntitySpawnReason.COMMAND);
							if (m != null) {
								m.setDisguise(i); // 0 = Pig, 1 = Chicken
								double side = i == 0 ? -1.8 : 1.8;
								m.setPos(player.getX() + flat.x * 5.0 + right.x * side, player.getY(), player.getZ() + flat.z * 5.0 + right.z * side);
								player.level().addFreshEntity(m);
							}
						}
						return 1;
					}))
					.then(Commands.literal("winter").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Vec3 flat = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z).normalize();
						Vec3 right = new Vec3(-flat.z, 0.0, flat.x);
						var z = ModEntities.FROST_ZOMBIE.create(player.level(), EntitySpawnReason.COMMAND);
						var s = ModEntities.FROST_SPIDER.create(player.level(), EntitySpawnReason.COMMAND);
						var a = ModEntities.FROST_ARCHER.create(player.level(), EntitySpawnReason.COMMAND);
						if (z != null) { z.setPos(player.getX() + flat.x * 7.0 - right.x * 2.5, player.getY(), player.getZ() + flat.z * 7.0 - right.z * 2.5); player.level().addFreshEntity(z); }
						if (s != null) { s.setPos(player.getX() + flat.x * 7.0, player.getY(), player.getZ() + flat.z * 7.0); player.level().addFreshEntity(s); }
						if (a != null) { a.setPos(player.getX() + flat.x * 9.0 + right.x * 2.5, player.getY(), player.getZ() + flat.z * 9.0 + right.z * 2.5); player.level().addFreshEntity(a); }
						player.sendSystemMessage(Component.literal("§b[Smart Horde] Зимний отряд заспавнен: Обмороженный, Ледяной Паук и Ледяной Осколочник!"));
						return 1;
					}))
					.then(Commands.literal("tornado").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Vec3 flat = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z).normalize();
						var t = ModEntities.TORNADO.create(player.level(), EntitySpawnReason.COMMAND);
						if (t != null) {
							t.setPos(player.getX() + flat.x * 18.0, player.getY(), player.getZ() + flat.z * 18.0);
							player.level().addFreshEntity(t);
							player.sendSystemMessage(Component.literal("§7§l[Стихия] §f3D-Торнадо сформирован впереди!"));
						}
						return 1;
					}))
					.then(Commands.literal("meteor").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Vec3 flat = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z).normalize();
						Vec3 impact = player.position().add(flat.scale(18.0));
						com.smarthorde.system.DisasterManager.spawnMeteorTargeting(player.level(), impact);
						player.sendSystemMessage(Component.literal("§6§l[Стихия] §eСмотри в небо — летит 3D-Метеорит!"));
						return 1;
					}))
					.then(Commands.literal("blizzard").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						if (com.smarthorde.system.DisasterManager.isBlizzardActive()) {
							com.smarthorde.system.DisasterManager.stopBlizzard(player.level());
							player.sendSystemMessage(Component.literal("§b[Стихия] Метель остановлена."));
						} else {
							com.smarthorde.system.DisasterManager.startBlizzard(player.level(), 1800);
							player.sendSystemMessage(Component.literal("§b§l[Стихия] §fНачалась Снежная Буря на 90 сек! Берегись зимних мобов!"));
						}
						return 1;
					}))
					.then(Commands.literal("war").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						com.smarthorde.system.VillageWarManager.startWar(player.level(), player.blockPosition(), player);
						return 1;
					}))
					.then(Commands.literal("meteorgear").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.METEOR_HELMET));
						player.getInventory().add(new ItemStack(ModItems.METEOR_CHESTPLATE));
						player.getInventory().add(new ItemStack(ModItems.METEOR_LEGGINGS));
						player.getInventory().add(new ItemStack(ModItems.METEOR_BOOTS));
						player.getInventory().add(new ItemStack(ModItems.METEOR_SWORD));
						player.getInventory().add(new ItemStack(ModItems.METEOR_SHARD, 8));
						player.getInventory().add(new ItemStack(ModItems.METEOR_CORE, 2));
						player.sendSystemMessage(Component.literal("§6§l[Smart Horde] Выданы Метеоритная броня, Метеоритный клинок, 8 осколков и 2 ядра!"));
						return 1;
					}))
					.then(Commands.literal("symbiotes").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Vec3 flat = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z).normalize();
						Vec3 right = new Vec3(-flat.z, 0.0, flat.x);
						for (int v = 0; v < 5; v++) {
							var s = ModEntities.SYMBIOTE.create(player.level(), EntitySpawnReason.COMMAND);
							if (s != null) {
								s.setVariant(v);
								double off = (v - 2) * 2.1;
								s.setPos(player.getX() + flat.x * 7.0 + right.x * off, player.getY(), player.getZ() + flat.z * 7.0 + right.z * off);
								player.level().addFreshEntity(s);
							}
						}
						player.sendSystemMessage(Component.literal("§d§l[Симбиоты] §fЗаспавнены все 5 видов! §7(По одному: /smarthorde symbiote <black|red|white|green|purple> или /smarthorde bond <цвет>)"));
						return 1;
					}))
					.then(Commands.literal("symbiote")
							.then(Commands.literal("black").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 0)))
							.then(Commands.literal("red").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 1)))
							.then(Commands.literal("white").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 2)))
							.then(Commands.literal("green").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 3)))
							.then(Commands.literal("purple").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 4)))
							.then(Commands.literal("toxin").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 5)))
							.then(Commands.literal("scream").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 6)))
							.then(Commands.literal("riot").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 7)))
							.then(Commands.literal("phage").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 8)))
							.then(Commands.literal("scorn").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 9)))
							.then(Commands.literal("hybrid").executes(ctx -> spawnOneSymbiote(ctx.getSource().getPlayerOrException(), 10))))
					.then(Commands.literal("bond")
							.then(Commands.literal("black").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 0)))
							.then(Commands.literal("red").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 1)))
							.then(Commands.literal("white").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 2)))
							.then(Commands.literal("green").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 3)))
							.then(Commands.literal("purple").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 4)))
							.then(Commands.literal("toxin").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 5)))
							.then(Commands.literal("scream").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 6)))
							.then(Commands.literal("riot").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 7)))
							.then(Commands.literal("phage").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 8)))
							.then(Commands.literal("scorn").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 9)))
							.then(Commands.literal("hybrid").executes(ctx -> bondOneSymbiote(ctx.getSource().getPlayerOrException(), 10))))
					.then(Commands.literal("spores").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						for (int v = 0; v < com.smarthorde.system.SymbioteSpecies.COUNT; v++) {
							if (v == com.smarthorde.system.SymbioteSpecies.VAR_WHITE) continue;
							player.getInventory().add(new ItemStack(com.smarthorde.system.SymbioteHiveManager.getSporeItem(v), 2));
						}
						player.getInventory().add(new ItemStack(ModItems.FEAST_SERUM, 2));
						player.getInventory().add(new ItemStack(ModItems.BLOOD_SPORE, 2));
						player.getInventory().add(new ItemStack(ModItems.CYBER_CORE, 2));
						player.getInventory().add(new ItemStack(com.smarthorde.registry.ModBlocks.BIO_INCUBATOR_ITEM, 1));
						player.sendSystemMessage(Component.literal("§d[Симбиоты] §fВыданы все 10 спор, катализаторы (FEAST/Кровавая/Кибер-Ядро) и Био-Инкубатор!"));
						return 1;
					}))
					.then(Commands.literal("hivestage")
							.then(Commands.argument("stage", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 4))
									.executes(ctx -> {
										ServerPlayer player = ctx.getSource().getPlayerOrException();
										int stage = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "stage");
										com.smarthorde.system.SymbioteHiveManager.setHiveStage(player.level(), stage);
										player.sendSystemMessage(Component.literal("§5[Улей] §fСтадия установлена: §e" + stage + "/4"));
										return 1;
									})))
					.then(Commands.literal("lab")
							.then(Commands.literal("life").executes(ctx -> spawnLabCmd(ctx.getSource().getPlayerOrException(), com.smarthorde.system.SymbioteLabsBuilder.LAB_LIFE, "Life Foundation")))
							.then(Commands.literal("ravencroft").executes(ctx -> spawnLabCmd(ctx.getSource().getPlayerOrException(), com.smarthorde.system.SymbioteLabsBuilder.LAB_RAVENCROFT, "Рейвенкрофт")))
							.then(Commands.literal("feast").executes(ctx -> spawnLabCmd(ctx.getSource().getPlayerOrException(), com.smarthorde.system.SymbioteLabsBuilder.LAB_FEAST, "FEAST")))
							.then(Commands.literal("sectorx").executes(ctx -> spawnLabCmd(ctx.getSource().getPlayerOrException(), com.smarthorde.system.SymbioteLabsBuilder.LAB_SECTOR_X, "Сектор-X")))
							.then(Commands.literal("abyss").executes(ctx -> spawnLabCmd(ctx.getSource().getPlayerOrException(), com.smarthorde.system.SymbioteLabsBuilder.LAB_ABYSS, "Гнездо Живой Бездны"))))
					.then(Commands.literal("boss")
							.then(Commands.literal("hybrid").executes(ctx -> spawnSymbioteBossCmd(ctx.getSource().getPlayerOrException(), 0)))
							.then(Commands.literal("scorn").executes(ctx -> spawnSymbioteBossCmd(ctx.getSource().getPlayerOrException(), 1)))
							.then(Commands.literal("grendel").executes(ctx -> spawnSymbioteBossCmd(ctx.getSource().getPlayerOrException(), 2)))
							.then(Commands.literal("knull").executes(ctx -> spawnSymbioteBossCmd(ctx.getSource().getPlayerOrException(), 3))))
					.then(Commands.literal("abyssgear").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.NECROSWORD));
						player.getInventory().add(new ItemStack(ModItems.ABYSS_CROWN));
						player.getInventory().add(new ItemStack(ModItems.ABYSS_SEAL));
						player.getInventory().add(new ItemStack(ModItems.HYBRID_HEART));
						player.sendSystemMessage(Component.literal("§4§l[Бездна] §fВыданы Некромеч Налла, Корона Бездны, Печать Бездны и Сердце Гибрида!"));
						return 1;
					}))
					.then(Commands.literal("berserk").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						if (player.level() instanceof ServerLevel sl) {
							com.smarthorde.system.SymbiotePlayerManager.forceBerserk(sl, player, 200);
						}
						return 1;
					}))
					.then(Commands.literal("redspider").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Vec3 flat = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z).normalize();
						var sp = ModEntities.MUTATED_SPIDER.create(player.level(), EntitySpawnReason.COMMAND);
						if (sp != null) {
							sp.setOrganic(false);
							sp.setPos(player.getX() + flat.x * 5.0, player.getY(), player.getZ() + flat.z * 5.0);
							player.level().addFreshEntity(sp);
						}
						player.sendSystemMessage(Component.literal("§c§l[Красный Паук 1%] §fЗаспавнен! Пусть укусит или выбей Радиоактивную железу!"));
						return 1;
					}))
					.then(Commands.literal("organicspider").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Vec3 flat = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z).normalize();
						var sp = ModEntities.MUTATED_SPIDER.create(player.level(), EntitySpawnReason.COMMAND);
						if (sp != null) {
							sp.setOrganic(true);
							sp.setPos(player.getX() + flat.x * 5.0, player.getY(), player.getZ() + flat.z * 5.0);
							player.level().addFreshEntity(sp);
						}
						player.sendSystemMessage(Component.literal("§6§l[Органический Паук 0.1%] §fСверхредкий паук заспавнен! Даёт бесконечную органическую паутину на Z!"));
						return 1;
					}))
					.then(Commands.literal("webshooter").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.WEB_SHOOTER));
						player.getInventory().add(new ItemStack(ModItems.RADIOACTIVE_SILK, 16));
						player.getInventory().add(new ItemStack(ModItems.ANTI_VENOM_SERUM, 2));
						player.sendSystemMessage(Component.literal("§c[Smart Horde] Выданы Веб-Шутер (ПКМ — раскачка, Shift+ПКМ — притянуть/связать), Алая паутина и Сыворотка Анти-Веном!"));
						return 1;
					}))
					.then(Commands.literal("clearpowers").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						com.smarthorde.system.SymbiotePlayerManager.clearAll(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("garrison").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						VillageFortressManager.spawn25WarriorSquad(player.level(), player, player.blockPosition());
						return 1;
					}))
					.then(Commands.literal("fortify").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						VillageFortressManager.fortifyCommand(player.level(), player);
						return 1;
					}))
					.then(Commands.literal("surfer").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						com.smarthorde.entity.boss.SilverSurferEntity s = ModEntities.SILVER_SURFER.create(player.level(), EntitySpawnReason.COMMAND);
						if (s != null) {
							s.setPos(player.getX() + player.getLookAngle().x * 12.0, player.getY() + 6.0, player.getZ() + player.getLookAngle().z * 12.0);
							s.setTarget(player);
							player.level().addFreshEntity(s);
							player.sendSystemMessage(Component.literal("§f§l[Smart Horde] Серебряный Сёрфер (260 HP) явился с небес! §7После смерти гарантированно падает его летающий Глайдер!"));
						}
						return 1;
					}))
					.then(Commands.literal("board").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.SILVER_BOARD_ITEM));
						player.sendSystemMessage(Component.literal("§f[Smart Horde] Выдан Глайдер Серебряного Сёрфера! ПКМ — взлететь, WASD+взгляд — лететь в 3D, Ctrl — гиперускорение, Shift — слезть (вернётся в инвентарь!)."));
						return 1;
					}))
					.then(Commands.literal("nuke").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						ServerLevel sl = player.level();
						com.smarthorde.entity.projectile.NukeEntity nuke = ModEntities.NUKE.create(sl, EntitySpawnReason.COMMAND);
						if (nuke != null) {
							Vec3 look = player.getLookAngle().normalize();
							Vec3 spawn = player.getEyePosition().add(look.scale(1.8)).add(0.0, -0.4, 0.0);
							nuke.setPos(spawn.x, spawn.y, spawn.z);
							nuke.configure(player, look.scale(1.05).add(0.0, 0.22, 0.0));
							sl.addFreshEntity(nuke);
						}
						player.sendSystemMessage(Component.literal("§6§l[Smart Horde] Ядерная бомба запущена!"));
						return 1;
					}))
					.then(Commands.literal("spartan").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						com.smarthorde.entity.meme.SpartanVillagerEntity sp = ModEntities.SPARTAN_VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
						if (sp != null) {
							sp.setPos(player.getX() + player.getLookAngle().x * 7.0, player.getY(), player.getZ() + player.getLookAngle().z * 7.0);
							sp.finalizeSpawn(player.level(), player.level().getCurrentDifficultyAt(sp.blockPosition()), EntitySpawnReason.COMMAND, null);
							sp.setAppeased(false);
							sp.setTarget(player);
							player.level().addFreshEntity(sp);
							player.sendSystemMessage(Component.literal("§6[Smart Horde] Житель-Спартанец (100 HP, щит + копьё + булава) заспавнен!"));
						}
						return 1;
					}))
					.then(Commands.literal("butcher").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.BUTCHER_KNIFE));
						player.getInventory().add(new ItemStack(ModBlocks.LIMB_BENCH_ITEM));
						player.getInventory().add(new ItemStack(ModItems.MOB_LIMB, 60));
						player.getInventory().add(new ItemStack(ModBlocks.LIMB_BLOCK_ITEM, 6));
						player.sendSystemMessage(Component.literal("§c[Smart Horde] Выданы Нож Мясника (5 урона), Верстак Мясника, 60 конечностей и 6 Блоков Конечностей!"));
						return 1;
					}))
					.then(Commands.literal("minergear").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.MINER_HELMET));
						player.getInventory().add(new ItemStack(ModItems.FLASHLIGHT));
						player.getInventory().add(new ItemStack(ModItems.CHAIN_LAUNCHER));
						player.getInventory().add(new ItemStack(ModItems.CHAIN_TROLLEY));
						player.sendSystemMessage(Component.literal("§e[Smart Horde] Выданы: Каска шахтёра (с фонариком), Цепемёт и Каретка для цепи!"));
						return 1;
					}))
					.then(Commands.literal("magmaworm").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						Mob w = ModEntities.MAGMA_WORM.create(player.level(), EntitySpawnReason.COMMAND);
						if (w != null) {
							w.setPos(player.getX() + player.getLookAngle().x * 10.0, player.getY(), player.getZ() + player.getLookAngle().z * 10.0);
							player.level().addFreshEntity(w);
						}
						return 1;
					}))
					.then(Commands.literal("magmaarmor").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.MAGMA_SCALE, 24));
						player.getInventory().add(new ItemStack(ModItems.MAGMA_HELMET));
						player.getInventory().add(new ItemStack(ModItems.MAGMA_CHESTPLATE));
						player.getInventory().add(new ItemStack(ModItems.MAGMA_LEGGINGS));
						player.getInventory().add(new ItemStack(ModItems.MAGMA_BOOTS));
						player.sendSystemMessage(Component.literal("§6[Smart Horde] Выданы Магмовая броня и 24 чешуи магмового червя!"));
						return 1;
					}))
					.then(Commands.literal("tentacle").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayerOrException();
						player.getInventory().add(new ItemStack(ModItems.ABYSSAL_TENTACLE));
						// 3 frozen training dummies in front of you to test the whip on!
						ServerLevel lvl = player.level();
						for (int i = -1; i <= 1; i++) {
							Zombie dummy = EntityTypes.ZOMBIE.create(lvl, EntitySpawnReason.COMMAND);
							if (dummy != null) {
								Vec3 f = player.getLookAngle();
								Vec3 flat = new Vec3(f.x, 0.0, f.z).normalize();
								Vec3 right = new Vec3(-flat.z, 0.0, flat.x);
								dummy.setPos(player.getX() + flat.x * 7.0 + right.x * i * 2.5, player.getY(), player.getZ() + flat.z * 7.0 + right.z * i * 2.5);
								dummy.setNoAi(true);
								dummy.setPersistenceRequired();
								dummy.addTag("smarthorde_processed");
								dummy.setCustomName(Component.literal("\u00a77\u041c\u0430\u043d\u0435\u043a\u0435\u043d"));
								lvl.addFreshEntity(dummy);
							}
						}
						player.sendSystemMessage(Component.literal("\u00a73[Smart Horde] \u0425\u043b\u044b\u0441\u0442 \u0411\u0435\u0437\u0434\u043d\u044b \u0432\u044b\u0434\u0430\u043d, \u0432\u043f\u0435\u0440\u0435\u0434\u0438 3 \u043c\u0430\u043d\u0435\u043a\u0435\u043d\u0430. \u041f\u041a\u041c \u043f\u043e \u043c\u0430\u043d\u0435\u043a\u0435\u043d\u0443, \u043f\u043e\u043a\u0430 \u0434\u0435\u0440\u0436\u0438\u0448\u044c \u0445\u043b\u044b\u0441\u0442 \u0432 \u0440\u0443\u043a\u0435."));
						return 1;
					}))
			);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			Path worldRoot = server.getWorldPath(LevelResource.ROOT);
			Path flag = worldRoot.resolve(AUTO_FLAG_FILE);
			if (Files.exists(flag)) {
				try {
					Files.deleteIfExists(flag);
				} catch (Exception ignored) {
				}
				ServerPlayer player = handler.getPlayer();
				server.execute(() -> {
					if (player.level() instanceof ServerLevel serverLevel) {
						buildGallery(serverLevel, player);
					}
				});
			}
		});
	}

	public static void buildGallery(ServerLevel level, ServerPlayer player) {
		player.setGameMode(GameType.CREATIVE);
		BlockPos origin = new BlockPos(player.blockPosition().getX(), Math.min(130, Math.max(100, player.blockPosition().getY() + 18)), player.blockPosition().getZ());

		int length = 42;
		int halfW = 7;

		// Clear interior air and lay smooth quartz walkway + polished deepslate trim
		for (int x = -3; x <= length; x++) {
			for (int z = -halfW; z <= halfW; z++) {
				for (int y = 0; y <= 6; y++) {
					BlockPos pos = origin.offset(x, y, z);
					if (y == 0) {
						boolean isWalkway = Math.abs(z) <= 2;
						level.setBlockAndUpdate(pos, (isWalkway ? Blocks.QUARTZ_BLOCK : Blocks.POLISHED_DEEPSLATE).defaultBlockState());
					} else if (y == 6 && Math.abs(z) <= 2 && x % 4 == 0) {
						level.setBlockAndUpdate(pos, Blocks.SEA_LANTERN.defaultBlockState());
					} else if (y == 5 && (Math.abs(z) == 4) && x % 4 == 2) {
						level.setBlockAndUpdate(pos, Blocks.SEA_LANTERN.defaultBlockState());
					} else {
						level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
					}
				}
			}
		}

		// Glass front safety rail & back walls around each row of booths
		for (int x = 1; x <= length - 1; x++) {
			// Back walls
			for (int y = 1; y <= 4; y++) {
				level.setBlockAndUpdate(origin.offset(x, y, -halfW), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
				level.setBlockAndUpdate(origin.offset(x, y, halfW), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
				level.setBlockAndUpdate(origin.offset(x, y, -3), (y == 4 ? Blocks.SEA_LANTERN : Blocks.GLASS).defaultBlockState());
				level.setBlockAndUpdate(origin.offset(x, y, 3), (y == 4 ? Blocks.SEA_LANTERN : Blocks.GLASS).defaultBlockState());
			}
			if (x % 4 == 1) {
				for (int y = 1; y <= 4; y++) {
					for (int z = -halfW + 1; z <= -4; z++) {
						level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.STONE_BRICKS.defaultBlockState());
					}
					for (int z = 4; z <= halfW - 1; z++) {
						level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.STONE_BRICKS.defaultBlockState());
					}
				}
			}
		}

		// Roof strip over booths for clear viewing & sun protection
		for (int x = 1; x <= length - 1; x++) {
			for (int z = -halfW; z <= -3; z++) {
				level.setBlockAndUpdate(origin.offset(x, 5, z), Blocks.SMOOTH_STONE.defaultBlockState());
			}
			for (int z = 3; z <= halfW; z++) {
				level.setBlockAndUpdate(origin.offset(x, 5, z), Blocks.SMOOTH_STONE.defaultBlockState());
			}
		}

		// End caps so walkway feels like a clean gallery
		for (int z = -2; z <= 2; z++) {
			for (int y = 1; y <= 3; y++) {
				level.setBlockAndUpdate(origin.offset(-3, y, z), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(origin.offset(length, y, z), Blocks.GLASS.defaultBlockState());
			}
		}

		// Spawn North Row (z = -5, facing South = yaw 0)
		List<Entry> north = List.of(
				new Entry("§eДжон Сина (видимый)", ModEntities.JOHN_CENA_CREEPER, m -> {
					if (m instanceof JohnCenaCreeperEntity jc) jc.setShowcaseRevealed(true);
				}),
				new Entry("§bДжон Сина (стелс-форма)", ModEntities.JOHN_CENA_CREEPER, m -> {
					if (m instanceof JohnCenaCreeperEntity jc) jc.setShowcaseRevealed(false);
				}),
				new Entry("§aСтелс-крипер", EntityTypes.CREEPER, null),
				new Entry("§fСкелет (Арбалет)", EntityTypes.SKELETON, m -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW))),
				new Entry("§3Скелет (Трезубец)", EntityTypes.SKELETON, m -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT))),
				new Entry("§7Скелет (Железный топор)", EntityTypes.SKELETON, m -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE))),
				new Entry("§dСкелет-носитель", ModEntities.CARRIER_SKELETON, m -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW))),
				new Entry("§5§lПоследний Древний Строитель", ModEntities.ANCIENT_BUILDER, m -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.BUILDER_STAFF))),
				new Entry("§dОсколок Края Строителя", ModEntities.BUILDER_SHARD, null),
				new Entry("§aПолузаражённый житель", ModEntities.HALF_INFECTED_VILLAGER, null)
		);

		// Spawn South Row (z = +5, facing North = yaw 180)
		List<Entry> south = List.of(
				new Entry("§cМини-скелет", ModEntities.MINI_SKELETON, m -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BONE))),
				new Entry("§6Зомби-шахтёр (Кирка)", ModEntities.MINER_ZOMBIE, m -> m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE))),
				new Entry("§2Зомби-корова", ModEntities.ZOMBIE_COW, null),
				new Entry("§2Зомби-овца", ModEntities.ZOMBIE_SHEEP, null),
				new Entry("§2Зомби-свинья", ModEntities.ZOMBIE_PIG, null),
				new Entry("§2Зомби-курица + мини-зомби", ModEntities.ZOMBIE_CHICKEN, m -> {
					level.getServer().execute(() -> {
						Zombie baby = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
						if (baby != null) {
							baby.setBaby(true);
							prepDisplayMob(baby, m.getX(), m.getY() + 0.4, m.getZ(), 180.0f, null);
							level.addFreshEntity(baby);
							baby.startRiding(m, true, false);
						}
					});
				}),
				new Entry("§2Зомби-лошадь + всадник", ModEntities.ZOMBIE_HORSE, m -> {
					level.getServer().execute(() -> {
						Zombie rider = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
						if (rider != null) {
							prepDisplayMob(rider, m.getX(), m.getY() + 1.1, m.getZ(), 180.0f, null);
							level.addFreshEntity(rider);
							rider.startRiding(m, true, false);
						}
					});
				}),
				new Entry("§dФантом Строителя", ModEntities.BUILDER_CLONE, null),
				new Entry("§5Пурпурный Голем-страж", ModEntities.PURPUR_GOLEM, null)
		);

		for (int i = 0; i < north.size(); i++) {
			int bx = 3 + i * 4;
			spawnBoothMob(level, north.get(i), origin.getX() + bx + 0.5, origin.getY() + 1.0, origin.getZ() - 5.0, 0.0f);
		}
		for (int i = 0; i < south.size(); i++) {
			int bx = 3 + i * 4;
			spawnBoothMob(level, south.get(i), origin.getX() + bx + 0.5, origin.getY() + 1.0, origin.getZ() + 5.0, 180.0f);
		}

		// Place glowing Weapons & Items Chest RIGHT in front of the player at the gallery entrance!
		BlockPos chestPos = origin.offset(2, 1, 0);
		level.setBlockAndUpdate(chestPos.below(), Blocks.SEA_LANTERN.defaultBlockState());
		placeItemsChest(level, chestPos);

		// Teleport player right at gallery entrance facing the chest and down the walkway (-90 yaw = +X)
		player.teleportTo(level, origin.getX() - 0.5, origin.getY() + 1.0, origin.getZ() + 0.5, Set.of(), -90.0f, 10.0f, false);

		player.sendSystemMessage(Component.literal("§a[Smart Horde] Галерея готова (19 экспонатов, включая полузаражённого жителя)!"));
		player.sendSystemMessage(Component.literal("§6[Smart Horde] Сундук со ВСЕМИ новыми предметами стоит прямо перед тобой!"));
		player.sendSystemMessage(Component.literal("§eКоманды: §f/smarthorde chest §7| §f/smarthorde boss §7| §f/smarthorde enderman §7| §f/smarthorde shield §7| §f/smarthorde weapons"));
	}

	private static void placeItemsChest(ServerLevel level, BlockPos pos) {
		level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
		if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
			chest.setItem(0, new ItemStack(ModItems.BUILDER_STAFF));
			chest.setItem(1, new ItemStack(ModItems.VOID_HARPOON));
			chest.setItem(2, new ItemStack(ModItems.SHADOW_BLADE));
			chest.setItem(3, new ItemStack(ModItems.POWDER_LAUNCHER));
			chest.setItem(4, new ItemStack(ModItems.GUNPOWDER_GRENADE, 32));
			chest.setItem(5, new ItemStack(ModItems.BONE_SHOTGUN));
			chest.setItem(6, new ItemStack(ModItems.MINER_BOOMERANG));
			chest.setItem(7, new ItemStack(ModItems.INFECTION_SCYTHE));
			chest.setItem(8, new ItemStack(ModItems.SEISMIC_SHIELD));
			chest.setItem(9, new ItemStack(ModItems.OBSIDIAN_CLEAVER));
			chest.setItem(10, new ItemStack(ModItems.BONE_DAGGER));
			chest.setItem(11, new ItemStack(ModItems.SCULK_SPEAR));
			chest.setItem(12, new ItemStack(ModItems.CHAMPION_HAMMER));
			chest.setItem(13, new ItemStack(ModItems.HALF_INFECTED_FLESH, 16));
			chest.setItem(14, new ItemStack(Items.ARROW, 64));
			chest.setItem(15, new ItemStack(Items.BONE, 32));
			chest.setItem(16, new ItemStack(ModItems.GUNPOWDER_GRENADE, 32));
			chest.setItem(17, new ItemStack(ModItems.ABYSSAL_TENTACLE));
			chest.setItem(18, new ItemStack(ModItems.OBSIDIAN_HELMET));
			chest.setItem(19, new ItemStack(ModItems.OBSIDIAN_CHESTPLATE));
			chest.setItem(20, new ItemStack(ModItems.OBSIDIAN_LEGGINGS));
			chest.setItem(21, new ItemStack(ModItems.OBSIDIAN_BOOTS));
			chest.setItem(22, new ItemStack(ModItems.OBSIDIAN_SWORD));
			chest.setItem(23, new ItemStack(ModItems.OBSIDIAN_PICKAXE));
			chest.setItem(24, new ItemStack(ModItems.OBSIDIAN_AXE));
			chest.setItem(25, new ItemStack(ModItems.OBSIDIAN_SHOVEL));
			chest.setItem(26, new ItemStack(ModItems.OBSIDIAN_HOE));
			chest.setChanged();
		}
	}

	private static void placeKitChest(ServerLevel level, BlockPos pos) {
		level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
		if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
			chest.setItem(0, new ItemStack(ModItems.POWDER_LAUNCHER));
			chest.setItem(1, new ItemStack(ModItems.GUNPOWDER_GRENADE, 32));
			chest.setItem(2, new ItemStack(ModItems.GUNPOWDER_GRENADE, 32));
			chest.setItem(3, new ItemStack(ModItems.VOID_HARPOON));
			chest.setItem(4, new ItemStack(Items.COOKED_BEEF, 64));
			chest.setItem(5, new ItemStack(Items.DIRT, 64));
			chest.setItem(6, new ItemStack(Items.CARVED_PUMPKIN, 64));
			chest.setItem(7, new ItemStack(Items.IRON_BLOCK, 64));
			chest.setItem(8, new ItemStack(Items.VILLAGER_SPAWN_EGG, 64));
			chest.setItem(9, new ItemStack(Items.DIAMOND_HELMET));
			chest.setItem(10, new ItemStack(Items.DIAMOND_CHESTPLATE));
			chest.setItem(11, new ItemStack(Items.DIAMOND_LEGGINGS));
			chest.setItem(12, new ItemStack(Items.DIAMOND_BOOTS));
			chest.setChanged();
		}
	}

	private static void spawnBoothMob(ServerLevel level, Entry entry, double x, double y, double z, float yaw) {
		Mob mob = entry.type.create(level, EntitySpawnReason.COMMAND);
		if (mob == null) {
			return;
		}
		prepDisplayMob(mob, x, y, z, yaw, entry.label);
		level.addFreshEntity(mob);
		if (entry.customizer != null) {
			entry.customizer.accept(mob);
		}
	}

	private static void prepDisplayMob(Mob mob, double x, double y, double z, float yaw, String label) {
		mob.addTag("smarthorde_processed");
		mob.setPos(x, y, z);
		mob.setYRot(yaw);
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
		mob.setNoAi(true);
		mob.setSilent(true);
		mob.setPersistenceRequired();
		if (label != null) {
			mob.setCustomName(Component.literal(label));
			mob.setCustomNameVisible(true);
		}
	}

	private static void spawnLiveTestSquad(ServerLevel level, ServerPlayer player) {
		double px = player.getX() + player.getLookAngle().x * 12.0;
		double pz = player.getZ() + player.getLookAngle().z * 12.0;
		double py = player.getY();
		List<EntityType<? extends Mob>> squad = List.of(
				ModEntities.JOHN_CENA_CREEPER,
				ModEntities.CARRIER_SKELETON,
				ModEntities.MINER_ZOMBIE,
				ModEntities.ZOMBIE_COW,
				ModEntities.ZOMBIE_HORSE
		);
		for (int i = 0; i < squad.size(); i++) {
			Mob m = squad.get(i).create(level, EntitySpawnReason.COMMAND);
			if (m == null) continue;
			m.setPos(px + (i - 2) * 2.0, py, pz);
			m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), EntitySpawnReason.COMMAND, null);
			level.addFreshEntity(m);
		}
		player.sendSystemMessage(Component.literal("§6[Smart Horde] Живой тестовый отряд заспавнен перед тобой!"));
	}

	private static void spawnLiveBoss(ServerLevel level, ServerPlayer player) {
		double bx = player.getX() + player.getLookAngle().x * 14.0;
		double bz = player.getZ() + player.getLookAngle().z * 14.0;
		Mob boss = ModEntities.ANCIENT_BUILDER.create(level, EntitySpawnReason.COMMAND);
		if (boss != null) {
			boss.setPos(bx, player.getY(), bz);
			boss.finalizeSpawn(level, level.getCurrentDifficultyAt(boss.blockPosition()), EntitySpawnReason.COMMAND, null);
			level.addFreshEntity(boss);
			player.sendSystemMessage(Component.literal("§5§l[Smart Horde] Последний Древний Строитель явился!"));
		}
	}

	private static void spawnBoatEndermanTest(ServerLevel level, ServerPlayer player) {
		double ex = player.getX() + player.getLookAngle().x * 8.0;
		double ez = player.getZ() + player.getLookAngle().z * 8.0;
		var boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
		var enderman = EntityTypes.ENDERMAN.create(level, EntitySpawnReason.COMMAND);
		if (boat != null && enderman != null) {
			boat.setPos(ex, player.getY(), ez);
			enderman.setPos(ex, player.getY() + 0.3, ez);
			level.addFreshEntity(boat);
			level.addFreshEntity(enderman);
			enderman.startRiding(boat, true, false);
			enderman.setTarget(player);
			player.sendSystemMessage(Component.literal("§5[Smart Horde] Эндермен в лодке заспавнен! Смотри, как он поменяется с тобой местами."));
		}
	}

	private static void spawnShieldZombieTest(ServerLevel level, ServerPlayer player) {
		double zx = player.getX() + player.getLookAngle().x * 6.0;
		double zz = player.getZ() + player.getLookAngle().z * 6.0;
		Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
		if (zombie != null) {
			zombie.setPos(zx, player.getY(), zz);
			zombie.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			zombie.setTarget(player);
			level.addFreshEntity(zombie);
			player.sendSystemMessage(Component.literal("§e[Smart Horde] Про-зомби со щитом заспавнен! Бей спереди или топором, чтобы сбить блок."));
		}
	}

	private static int spawnOneSymbiote(ServerPlayer player, int variant) {
		Vec3 flat = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z);
		if (flat.lengthSqr() < 1.0E-4) flat = new Vec3(0.0, 0.0, 1.0);
		flat = flat.normalize();
		var s = ModEntities.SYMBIOTE.create(player.level(), EntitySpawnReason.COMMAND);
		if (s != null) {
			s.setVariant(variant);
			s.setPos(player.getX() + flat.x * 5.0, player.getY(), player.getZ() + flat.z * 5.0);
			player.level().addFreshEntity(s);
		}
		String name = com.smarthorde.system.SymbiotePlayerManager.variantName(variant);
		player.sendSystemMessage(Component.literal("§d§l[Симбиот] §fЗаспавнен: §e" + name + " §7(подойди или ПКМ для слияния)"));
		return 1;
	}

	private static int bondOneSymbiote(ServerPlayer player, int variant) {
		if (player.level() instanceof ServerLevel sl) {
			com.smarthorde.system.SymbiotePlayerManager.bondSymbiote(sl, player, variant);
		}
		return 1;
	}

	private static int spawnLabCmd(ServerPlayer player, int labType, String label) {
		if (player.level() instanceof ServerLevel sl) {
			Vec3 flat = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z);
			if (flat.lengthSqr() < 1.0E-4) flat = new Vec3(0.0, 0.0, 1.0);
			flat = flat.normalize();
			BlockPos origin = BlockPos.containing(player.getX() + flat.x * 16.0, player.getY(), player.getZ() + flat.z * 16.0);
			SymbioteLabsBuilder.buildLab(sl, origin, labType);
			player.sendSystemMessage(Component.literal("§d§l[Лаборатория] §fПостроен комплекс: §e" + label + " §7(" + origin.getX() + ", " + origin.getY() + ", " + origin.getZ() + ")"));
		}
		return 1;
	}

	private static int spawnSymbioteBossCmd(ServerPlayer player, int idx) {
		if (player.level() instanceof ServerLevel sl) {
			Vec3 flat = new Vec3(player.getLookAngle().x, 0.0, player.getLookAngle().z);
			if (flat.lengthSqr() < 1.0E-4) flat = new Vec3(0.0, 0.0, 1.0);
			flat = flat.normalize();
			Vec3 pos = new Vec3(player.getX() + flat.x * 9.0, player.getY(), player.getZ() + flat.z * 9.0);
			if (idx == 2) {
				EnderDragonPossessionManager.spawnGrendelDirect(sl, pos.add(0.0, 10.0, 0.0));
				player.sendSystemMessage(Component.literal("§4§l[ГРЕНДЕЛЬ] §cДревний симбиот-дракон призван в небе!"));
				return 1;
			}
			Mob boss = switch (idx) {
				case 0 -> ModEntities.HYBRID_BOSS.create(sl, EntitySpawnReason.COMMAND);
				case 1 -> ModEntities.MEGA_SCORN.create(sl, EntitySpawnReason.COMMAND);
				default -> ModEntities.KNULL.create(sl, EntitySpawnReason.COMMAND);
			};
			if (boss != null) {
				boss.setPos(pos.x, pos.y, pos.z);
				sl.addFreshEntity(boss);
				String label = idx == 0 ? "§5ГИБРИД (4-в-1)" : (idx == 1 ? "§dМЕГА-СКОРН" : "§4НАЛЛ, Бог Симбиотов");
				player.sendSystemMessage(Component.literal("§l[БОСС] §fПризван: " + label));
			}
		}
		return 1;
	}

	private record Entry(String label, EntityType<? extends Mob> type, Consumer<Mob> customizer) {
	}
}
