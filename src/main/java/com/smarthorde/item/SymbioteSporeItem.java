package com.smarthorde.item;

import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.registry.ModEntities;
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
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Collectible colored Symbiote Spore / Particle item for species 0..10.
 * - RMB on ground: releases a live free SymbioteEntity of this variant.
 * - Shift+RMB in air (except Anti-Venom): bonds directly to the player.
 * - Place into Bio-Incubator for hatching, cloning, or synthesis (Anti-Venom / Toxin / Scorn / Hybrid 4-in-1).
 */
public class SymbioteSporeItem extends Item {
	private final int variant;

	public SymbioteSporeItem(Properties properties, int variant) {
		super(properties);
		this.variant = SymbioteSpecies.clamp(variant);
	}

	public int getVariant() {
		return this.variant;
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		if (!(ctx.getLevel() instanceof ServerLevel sl)) {
			return InteractionResult.SUCCESS;
		}
		if (!com.smarthorde.system.GameModeManager.isFullMode(sl)) {
			if (ctx.getPlayer() instanceof ServerPlayer sp) {
				sp.sendOverlayMessage(Component.literal("§c[Симбиоты] Доступны только в режиме «С дополнениями»!"));
			}
			return InteractionResult.FAIL;
		}
		Player player = ctx.getPlayer();
		BlockPos place = ctx.getClickedPos().relative(ctx.getClickedFace());
		double x = place.getX() + 0.5;
		double y = place.getY() + 0.05;
		double z = place.getZ() + 0.5;

		SymbioteEntity spawned = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.EVENT);
		if (spawned == null) {
			return InteractionResult.FAIL;
		}
		spawned.setVariant(this.variant);
		spawned.setPos(x, y, z);
		sl.addFreshEntity(spawned);

		DustParticleOptions dust = new DustParticleOptions(SymbioteSpecies.colorHex(this.variant), 1.5f);
		sl.sendParticles(dust, x, y + 0.45, z, 22, 0.45, 0.35, 0.45, 0.12);
		sl.sendParticles(ParticleTypes.GLOW, x, y + 0.45, z, 6, 0.25, 0.25, 0.25, 0.05);
		sl.playSound(null, place, SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.35f, 0.72f);
		sl.playSound(null, place, SoundEvents.SLIME_BLOCK_PLACE, SoundSource.BLOCKS, 1.1f, 0.85f);

		if (player != null && !player.isCreative()) {
			ctx.getItemInHand().shrink(1);
		}
		if (player instanceof ServerPlayer sp) {
			sp.sendOverlayMessage(Component.literal(
					"§d[СПОРА] §fВыпущен: §e" + SymbioteSpecies.nameRu(this.variant) + "§7!"
			));
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			if (!com.smarthorde.system.GameModeManager.isFullMode(sl)) {
				sp.sendOverlayMessage(Component.literal("§c[Симбиоты] Доступны только в режиме «С дополнениями»!"));
				return InteractionResult.FAIL;
			}
			if (player.isCrouching() && this.variant != SymbioteSpecies.VAR_WHITE) {
				SymbiotePlayerManager.bondSymbiote(sl, sp, this.variant);
				if (!sp.isCreative()) {
					stack.shrink(1);
				}
			} else if (player.isCrouching()) {
				sp.sendOverlayMessage(Component.literal(
						"§f[Анти-Веном] §7Синтезируется только через §eСыворотку FEAST §7+ §8Веном §7(в руке или Био-Инкубаторе)!"
				));
			} else {
				sp.sendOverlayMessage(Component.literal(
						"§7ПКМ по земле — выпустить | Shift+ПКМ — слиться | Положи в Био-Инкубатор!"
				));
			}
		}
		return InteractionResult.SUCCESS;
	}
}
