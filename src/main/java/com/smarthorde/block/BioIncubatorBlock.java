package com.smarthorde.block;

import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.item.SymbioteSporeItem;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.system.SymbioteHiveManager;
import com.smarthorde.system.SymbiotePlayerManager;
import com.smarthorde.system.SymbioteSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Interactive Containment Bio-Incubator block (no GUI required):
 * - Holds up to 4 distinct symbiote spores per block (dimension + posLong keyed).
 * - FEAST_SERUM + Venom spore (or bonded Venom) -> synthesizes Anti-Venom (2) + drops ANTI_VENOM_SERUM.
 * - CYBER_CORE + any spore -> synthesizes Scorn (9) + spore item.
 * - BLOOD_SPORE / METEOR_CORE + Carnage (1) -> breeds Toxin (5) + spore item.
 * - Riot (7) + Lasher (3) + Phage (8) + Agony (4) in any order -> erupts Hybrid 4-in-1 (10)!
 * - Rotten Flesh / Slime Ball / Mob Limb + stored spore -> hatches a live SymbioteEntity of that species.
 * - Empty-hand Shift+RMB -> clears & refunds stored spores; empty-hand RMB -> shows status.
 */
public class BioIncubatorBlock extends Block {
	private static final int MAX_SPORES = 4;
	private static final int HYBRID_MASK =
			(1 << SymbioteSpecies.VAR_RIOT)
					| (1 << SymbioteSpecies.VAR_GREEN)
					| (1 << SymbioteSpecies.VAR_PHAGE)
					| (1 << SymbioteSpecies.VAR_PURPLE);

	private static final class IncubatorState {
		int mask = 0;

		boolean has(int variant) {
			return (mask & (1 << SymbioteSpecies.clamp(variant))) != 0;
		}

		boolean hasAny() {
			return mask != 0;
		}

		void add(int variant) {
			mask |= (1 << SymbioteSpecies.clamp(variant));
		}

		void remove(int variant) {
			mask &= ~(1 << SymbioteSpecies.clamp(variant));
		}

		void clear() {
			mask = 0;
		}

		int count() {
			return Integer.bitCount(mask);
		}

		int popFirst() {
			for (int v = 0; v <= SymbioteSpecies.VAR_HYBRID; v++) {
				if ((mask & (1 << v)) != 0) {
					mask &= ~(1 << v);
					return v;
				}
			}
			return -1;
		}

		List<Integer> listVariants() {
			List<Integer> out = new ArrayList<>(MAX_SPORES);
			for (int v = 0; v <= SymbioteSpecies.VAR_HYBRID; v++) {
				if ((mask & (1 << v)) != 0) {
					out.add(v);
				}
			}
			return out;
		}

		int hybridParts() {
			return Integer.bitCount(mask & HYBRID_MASK);
		}

		boolean isHybridReady() {
			return (mask & HYBRID_MASK) == HYBRID_MASK;
		}

		String formatContents() {
			if (mask == 0) {
				return "пусто";
			}
			StringBuilder sb = new StringBuilder();
			for (int v : listVariants()) {
				if (sb.length() > 0) sb.append(", ");
				sb.append(SymbioteSpecies.nameRu(v));
			}
			return sb.toString();
		}
	}

	private static final Map<String, IncubatorState> STATES = new ConcurrentHashMap<>();

	public BioIncubatorBlock(Properties properties) {
		super(properties);
	}

	public static void clear() {
		STATES.clear();
	}

	private static String key(ServerLevel sl, BlockPos pos) {
		return sl.dimension().identifier() + "@" + pos.asLong();
	}

	private static IncubatorState stateOf(ServerLevel sl, BlockPos pos) {
		return STATES.computeIfAbsent(key(sl, pos), k -> new IncubatorState());
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
										  Player player, InteractionHand hand, BlockHitResult hit) {
		if (stack.isEmpty()) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}

		IncubatorState st = stateOf(sl, pos);
		double cx = pos.getX() + 0.5;
		double cy = pos.getY() + 1.05;
		double cz = pos.getZ() + 0.5;

		// 1. FEAST Serum + Venom spore (or bonded Venom) -> Anti-Venom (2)
		if (stack.is(ModItems.FEAST_SERUM)) {
			boolean hadVenomSpore = st.has(SymbioteSpecies.VAR_BLACK);
			boolean playerIsVenom = SymbiotePlayerManager.getSymbiote(sl, sp) == SymbioteSpecies.VAR_BLACK;
			if (!hadVenomSpore && !playerIsVenom) {
				sp.sendOverlayMessage(Component.literal(
						"§e[Био-Инкубатор] §7Для §fАнти-Венома §7нужна спора §8Венома §7внутри или связь с Веномом!"
				));
				return InteractionResult.SUCCESS;
			}
			if (!sp.isCreative()) {
				stack.shrink(1);
			}
			if (hadVenomSpore) {
				st.remove(SymbioteSpecies.VAR_BLACK);
				spawnSymbiote(sl, SymbioteSpecies.VAR_WHITE, cx, cy, cz);
				giveOrDrop(sl, pos, sp, new ItemStack(ModItems.ANTI_VENOM_SERUM, 1));
				sp.sendOverlayMessage(Component.literal(
						"§f§l[Био-Инкубатор] §eСинтезирован §fАнти-Веном §e+ сыворотка очищения!"
				));
			} else {
				SymbiotePlayerManager.bondSymbiote(sl, sp, SymbioteSpecies.VAR_WHITE);
				giveOrDrop(sl, pos, sp, new ItemStack(ModItems.ANTI_VENOM_SERUM, 1));
				sp.sendOverlayMessage(Component.literal(
						"§f§l[Био-Инкубатор] §eТвой Веном переродился в §fАнти-Венома§e!"
				));
			}
			sl.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.8f, 1.45f);
			sl.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1.3f, 1.25f);
			sl.sendParticles(ParticleTypes.END_ROD, cx, cy + 0.3, cz, 40, 0.5, 1.2, 0.5, 0.14);
			sl.sendParticles(new DustParticleOptions(0xFFF6FFFF, 2.2f), cx, cy + 0.2, cz, 30, 0.6, 0.6, 0.6, 0.12);
			sl.sendParticles(new DustParticleOptions(0xFFFFEA8A, 1.8f), cx, cy + 0.4, cz, 22, 0.5, 0.9, 0.5, 0.10);
			return InteractionResult.SUCCESS;
		}

		// 2. Cyber Core + ANY spore -> Scorn (9)
		if (stack.is(ModItems.CYBER_CORE)) {
			if (!st.hasAny()) {
				sp.sendOverlayMessage(Component.literal(
						"§b[Био-Инкубатор] §7Сначала положи любую спору симбиота, затем §bКибер-Ядро§7!"
				));
				return InteractionResult.SUCCESS;
			}
			if (!sp.isCreative()) {
				stack.shrink(1);
			}
			st.clear();
			spawnSymbiote(sl, SymbioteSpecies.VAR_SCORN, cx, cy, cz);
			giveSporeReward(sl, pos, sp, SymbioteSpecies.VAR_SCORN);
			sl.playSound(null, pos, SoundEvents.CONDUIT_ACTIVATE, SoundSource.BLOCKS, 1.6f, 1.2f);
			sl.playSound(null, pos, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.BLOCKS, 1.1f, 1.45f);
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, cx, cy + 0.3, cz, 36, 0.65, 0.65, 0.65, 0.22);
			sl.sendParticles(new DustParticleOptions(0xFF8A3CFF, 1.9f), cx, cy + 0.25, cz, 24, 0.55, 0.55, 0.55, 0.12);
			sl.sendParticles(new DustParticleOptions(0xFF00E5FF, 1.8f), cx, cy + 0.25, cz, 24, 0.55, 0.55, 0.55, 0.12);
			sp.sendOverlayMessage(Component.literal(
					"§b§l[Био-Инкубатор] §dСинтезирован §bСкорн §d(кибер-симбиот)!"
			));
			return InteractionResult.SUCCESS;
		}

		// 3. Blood Spore / Meteor Core + Carnage (1) -> Toxin (5)
		if (stack.is(ModItems.BLOOD_SPORE) || stack.is(ModItems.METEOR_CORE)) {
			if (!st.has(SymbioteSpecies.VAR_RED)) {
				sp.sendOverlayMessage(Component.literal(
						"§c[Био-Инкубатор] §7Для выведения §4Токсина §7внутри нужна спора §cКарнажа§7!"
				));
				return InteractionResult.SUCCESS;
			}
			if (!sp.isCreative()) {
				stack.shrink(1);
			}
			st.remove(SymbioteSpecies.VAR_RED);
			spawnSymbiote(sl, SymbioteSpecies.VAR_TOXIN, cx, cy, cz);
			giveSporeReward(sl, pos, sp, SymbioteSpecies.VAR_TOXIN);
			sl.playSound(null, pos, SoundEvents.WARDEN_ROAR, SoundSource.BLOCKS, 1.45f, 1.05f);
			sl.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1.35f, 0.85f);
			sl.sendParticles(ParticleTypes.FLAME, cx, cy + 0.25, cz, 22, 0.5, 0.5, 0.5, 0.12);
			sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_TOXIN), 2.1f),
					cx, cy + 0.35, cz, 32, 0.6, 0.7, 0.6, 0.14);
			sp.sendOverlayMessage(Component.literal(
					"§c§l[Био-Инкубатор] §aВыведен §cТоксин §a— сильнейший из симбиотов!"
			));
			return InteractionResult.SUCCESS;
		}

		// 4. Feeding a Symbiote Spore into the incubator (up to 4; Riot+Lasher+Phage+Agony -> Hybrid!)
		if (stack.getItem() instanceof SymbioteSporeItem spore) {
			int v = spore.getVariant();
			if (st.has(v)) {
				sp.sendOverlayMessage(Component.literal(
						"§e[Био-Инкубатор] §7Спора §f" + SymbioteSpecies.nameRu(v)
								+ " §7уже загружена! (" + st.count() + "/" + MAX_SPORES + ": " + st.formatContents() + ")"
				));
				return InteractionResult.SUCCESS;
			}
			if (st.count() >= MAX_SPORES) {
				sp.sendOverlayMessage(Component.literal(
						"§c[Био-Инкубатор] §7Заполнено (" + MAX_SPORES + "/" + MAX_SPORES
								+ ")! Shift+ПКМ пустой рукой — вернуть споры."
				));
				return InteractionResult.SUCCESS;
			}
			st.add(v);
			if (!sp.isCreative()) {
				stack.shrink(1);
			}
			sl.playSound(null, pos, SoundEvents.SLIME_BLOCK_PLACE, SoundSource.BLOCKS, 1.25f, 0.78f + v * 0.04f);
			sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(v), 1.65f),
					cx, cy, cz, 18, 0.4, 0.3, 0.4, 0.08);

			if (st.isHybridReady()) {
				st.clear();
				spawnSymbiote(sl, SymbioteSpecies.VAR_HYBRID, cx, cy, cz);
				giveSporeReward(sl, pos, sp, SymbioteSpecies.VAR_HYBRID);
				sl.playSound(null, pos, SoundEvents.WITHER_SPAWN, SoundSource.BLOCKS, 1.35f, 1.1f);
				sl.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.6f, 0.85f);
				sl.sendParticles(ParticleTypes.EXPLOSION, cx, cy + 0.4, cz, 3, 0.4, 0.3, 0.4, 0.08);
				sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_RIOT), 1.9f), cx, cy + 0.3, cz, 14, 0.6, 0.6, 0.6, 0.14);
				sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_GREEN), 1.9f), cx, cy + 0.3, cz, 14, 0.6, 0.6, 0.6, 0.14);
				sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_PHAGE), 1.9f), cx, cy + 0.3, cz, 14, 0.6, 0.6, 0.6, 0.14);
				sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_PURPLE), 1.9f), cx, cy + 0.3, cz, 14, 0.6, 0.6, 0.6, 0.14);
				sp.sendOverlayMessage(Component.literal(
						"§5§l[Био-Инкубатор] §eГИБРИД 4-в-1 §aВЫРВАЛСЯ НА СВОБОДУ!"
				));
			} else {
				String hybridInfo = st.hybridParts() > 0 && st.hybridParts() == st.count()
						? " §7| Гибрид: §d" + st.hybridParts() + "/4"
						: "";
				sp.sendOverlayMessage(Component.literal(
						"§a[Био-Инкубатор] §fЗагружено (" + st.count() + "/" + MAX_SPORES + "): §e"
								+ st.formatContents() + hybridInfo
				));
			}
			return InteractionResult.SUCCESS;
		}

		// 5. Bio-mass catalyst (Rotten Flesh / Slime Ball / Mob Limb) -> hatch stored spore
		if (stack.is(Items.ROTTEN_FLESH) || stack.is(Items.SLIME_BALL) || stack.is(ModItems.MOB_LIMB)) {
			if (!st.hasAny()) {
				sp.sendOverlayMessage(Component.literal(
						"§7[Био-Инкубатор] Пусто! Положи спору симбиота, затем плоть, слизь или конечность."
				));
				return InteractionResult.SUCCESS;
			}
			int hatchVar = st.popFirst();
			if (!sp.isCreative()) {
				stack.shrink(1);
			}
			spawnSymbiote(sl, hatchVar, cx, cy, cz);
			sl.playSound(null, pos, SoundEvents.SLIME_SQUISH, SoundSource.BLOCKS, 1.6f, 0.55f);
			sl.playSound(null, pos, SoundEvents.WARDEN_ROAR, SoundSource.BLOCKS, 0.9f, 1.25f);
			sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(hatchVar), 1.9f),
					cx, cy + 0.35, cz, 26, 0.55, 0.55, 0.55, 0.14);
			sp.sendOverlayMessage(Component.literal(
					"§a[Био-Инкубатор] §fВылупился §e" + SymbioteSpecies.nameRu(hatchVar)
							+ "§f! (осталось: " + st.count() + "/" + MAX_SPORES + ")"
			));
			return InteractionResult.SUCCESS;
		}

		return InteractionResult.PASS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		IncubatorState st = stateOf(sl, pos);

		if (player.isCrouching()) {
			if (!st.hasAny()) {
				sp.sendOverlayMessage(Component.literal("§7[Био-Инкубатор] Внутри уже пусто."));
				sendRecipes(sp);
				return InteractionResult.SUCCESS;
			}
			List<Integer> refund = st.listVariants();
			st.clear();
			int returned = 0;
			for (int v : refund) {
				Item item = SymbioteHiveManager.getSporeItem(v);
				if (item != null) {
					giveOrDrop(sl, pos, sp, new ItemStack(item, 1));
					returned++;
				}
			}
			sl.playSound(null, pos, SoundEvents.SLIME_BLOCK_PLACE, SoundSource.BLOCKS, 1.0f, 1.35f);
			sp.sendOverlayMessage(Component.literal(
					"§e[Био-Инкубатор] §fОчищено, возвращено спор: §a" + returned
			));
			return InteractionResult.SUCCESS;
		}

		if (st.hasAny()) {
			String hybridInfo = st.hybridParts() > 0 ? " §7| Гибрид: §d" + st.hybridParts() + "/4" : "";
			sp.sendOverlayMessage(Component.literal(
					"§b[Био-Инкубатор] §f(" + st.count() + "/" + MAX_SPORES + "): §e"
							+ st.formatContents() + hybridInfo + " §7| Shift+ПКМ — вернуть"
			));
		} else {
			sp.sendOverlayMessage(Component.literal(
					"§b[Био-Инкубатор] §7Пусто (0/" + MAX_SPORES + ") — положи споры симбиотов!"
			));
		}
		sendRecipes(sp);
		return InteractionResult.SUCCESS;
	}

	private static void sendRecipes(ServerPlayer sp) {
		sp.sendSystemMessage(Component.literal("§b[Био-Инкубатор] §7Рецепты синтеза:"));
		sp.sendSystemMessage(Component.literal("§7• §fЛюбая спора + Плоть/Слизь/Конечность §7→ вылупить живого симбиота"));
		sp.sendSystemMessage(Component.literal("§7• §8Веном §7+ §fСыворотка FEAST §7→ §fАнти-Веном"));
		sp.sendSystemMessage(Component.literal("§7• §cКарнаж §7+ §4Кровавая спора/Ядро метеорита §7→ §aТоксин"));
		sp.sendSystemMessage(Component.literal("§7• §eЛюбая спора §7+ §bКибер-Ядро §7→ §bСкорн"));
		sp.sendSystemMessage(Component.literal("§7• §7Бунт + Лэшер + Фэйдж + Агония §7→ §5Гибрид 4-в-1"));
	}

	private static void spawnSymbiote(ServerLevel sl, int variant, double x, double y, double z) {
		SymbioteEntity spawned = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.EVENT);
		if (spawned != null) {
			spawned.setVariant(SymbioteSpecies.clamp(variant));
			spawned.setPos(x, y, z);
			spawned.setDeltaMovement(0.0, 0.25, 0.0);
			sl.addFreshEntity(spawned);
		}
	}

	private static void giveSporeReward(ServerLevel sl, BlockPos pos, ServerPlayer sp, int variant) {
		Item item = SymbioteHiveManager.getSporeItem(variant);
		if (item != null) {
			giveOrDrop(sl, pos, sp, new ItemStack(item, 1));
		}
	}

	private static void giveOrDrop(ServerLevel sl, BlockPos pos, ServerPlayer sp, ItemStack stack) {
		if (!sp.getInventory().add(stack)) {
			Block.popResource(sl, pos.above(), stack);
		}
	}
}
