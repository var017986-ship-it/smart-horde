package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import com.smarthorde.system.KrakenDungeonBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Mysterious Black Merchant appearing rarely at night / fog:
 * - Trades ultra-rare mod weapons, artifacts, and Kraken Dungeon coordinates!
 * - If attacked, laughs, steals 1 random item from the player's hotbar, and vanishes!
 */
public class BlackMerchantEntity extends WanderingTrader {
	private boolean escaped = false;

	public BlackMerchantEntity(EntityType<? extends BlackMerchantEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 40.0)
				.add(Attributes.MOVEMENT_SPEED, 0.5);
	}

	@Override
	protected void updateTrades(ServerLevel level) {
		MerchantOffers offers = this.getOffers();
		offers.clear();

		offers.add(new MerchantOffer(
				new ItemCost(Items.EMERALD, 14),
				Optional.of(new ItemCost(Items.DIAMOND, 2)),
				new ItemStack(ModItems.VOID_HARPOON),
				1, 20, 0.05f
		));
		offers.add(new MerchantOffer(
				new ItemCost(Items.EMERALD, 10),
				Optional.of(new ItemCost(Items.IRON_INGOT, 8)),
				new ItemStack(ModItems.MINER_BOOMERANG),
				1, 15, 0.05f
		));
		offers.add(new MerchantOffer(
				new ItemCost(Items.EMERALD, 18),
				Optional.of(new ItemCost(Items.DIAMOND, 4)),
				new ItemStack(ModItems.SHADOW_BLADE),
				1, 25, 0.05f
		));
		offers.add(new MerchantOffer(
				new ItemCost(Items.EMERALD, 8),
				new ItemStack(ModItems.GUNPOWDER_GRENADE, 12),
				3, 10, 0.05f
		));
		offers.add(new MerchantOffer(
				new ItemCost(Items.EMERALD, 12),
				new ItemStack(ModItems.HALF_INFECTED_FLESH, 1),
				2, 15, 0.05f
		));
		offers.add(new MerchantOffer(
				new ItemCost(Items.EMERALD, 16),
				Optional.of(new ItemCost(Items.OBSIDIAN, 8)),
				new ItemStack(ModItems.OBSIDIAN_CHESTPLATE),
				1, 20, 0.05f
		));
		offers.add(new MerchantOffer(
				new ItemCost(Items.EMERALD, 20),
				new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1),
				1, 20, 0.05f
		));

		// Map note pointing to nearest Kraken Dungeon (or hint to explore deep oceans)
		ItemStack note = new ItemStack(Items.PAPER);
		int[] coords = KrakenDungeonBuilder.getNearestDungeonCoords(level, this.getX(), this.getZ());
		String label = coords != null
				? String.format("§3Координаты Логова Кракена: %d, %d, %d", coords[0], coords[1], coords[2])
				: "§3Логово Кракена — ищи в глубоком океане";
		note.set(DataComponents.CUSTOM_NAME, Component.literal(label));
		offers.add(new MerchantOffer(
				new ItemCost(Items.EMERALD, 6),
				note,
				2, 10, 0.05f
		));
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (!this.escaped && source.getEntity() instanceof ServerPlayer attacker) {
			this.escaped = true;
			// Steal 1 random non-empty item from the attacker's hotbar (slots 0..8)!
			List<Integer> nonEmpty = new ArrayList<>();
			for (int slot = 0; slot < 9; slot++) {
				if (!attacker.getInventory().getItem(slot).isEmpty()) {
					nonEmpty.add(slot);
				}
			}
			if (!nonEmpty.isEmpty()) {
				int pick = nonEmpty.get(this.getRandom().nextInt(nonEmpty.size()));
				attacker.getInventory().setItem(pick, ItemStack.EMPTY);
			}
			level.playSound(null, this.blockPosition(), SoundEvents.WITCH_CELEBRATE, SoundSource.NEUTRAL, 1.8f, 0.6f);
			level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 1.5f, 0.7f);
			level.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.0, this.getZ(), 40, 0.6, 1.0, 0.6, 0.12);
			level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 35, 0.5, 0.9, 0.5, 0.25);
			this.discard();
			return false;
		}
		return super.hurtServer(level, source, amount);
	}
}
