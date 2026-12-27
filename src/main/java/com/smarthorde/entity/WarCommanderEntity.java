package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
import java.util.UUID;

/**
 * Undead War Commander (Скелет-Командир / Генерал Орды):
 * - 140 HP, 10 Armor, towering bone-plate armor, horned steel war-helm & tattered crimson war banner!
 * - Blows war_horn.ogg every 6s to rally all nearby undead with Strength I + Speed I!
 */
public class WarCommanderEntity extends Monster {
	private final ServerBossEvent bossBar = new ServerBossEvent(
			UUID.randomUUID(),
			Component.literal("§4§lСкелет-Командир Орды"),
			BossEvent.BossBarColor.RED,
			BossEvent.BossBarOverlay.NOTCHED_6
	);
	private int rallyCd = 80;

	public WarCommanderEntity(EntityType<? extends WarCommanderEntity> type, Level level) {
		super(type, level);
		this.xpReward = 45;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 140.0)
				.add(Attributes.ARMOR, 10.0)
				.add(Attributes.MOVEMENT_SPEED, 0.28)
				.add(Attributes.ATTACK_DAMAGE, 12.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.70)
				.add(Attributes.FOLLOW_RANGE, 48.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Villager.class, true));
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		this.bossBar.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bossBar.removePlayer(player);
	}

	@Override
	public void tick() {
		super.tick();
		this.bossBar.setProgress(Math.max(0.0f, this.getHealth() / this.getMaxHealth()));
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}
		if (--this.rallyCd <= 0) {
			this.rallyCd = 130;
			sl.playSound(null, this.blockPosition(), ModSounds.WAR_HORN, SoundSource.HOSTILE, 2.2f, 1.0f);
			sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 2.4, this.getZ(), 18, 0.9, 0.5, 0.9, 0.08);
			for (Monster ally : sl.getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(22.0), Monster::isAlive)) {
				ally.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 120, 0, false, true));
				ally.addEffect(new MobEffectInstance(MobEffects.SPEED, 120, 0, false, true));
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		this.bossBar.removeAllPlayers();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 1.2f, 0.8f);
			this.spawnAtLocation(sl, new ItemStack(ModItems.METEOR_SHARD, 2 + sl.getRandom().nextInt(2)));
			this.spawnAtLocation(sl, new ItemStack(Items.EMERALD, 6 + sl.getRandom().nextInt(7)));
			this.spawnAtLocation(sl, new ItemStack(Items.DIAMOND, 2 + sl.getRandom().nextInt(3)));
			this.spawnAtLocation(sl, new ItemStack(Items.GOLDEN_APPLE, 2));
		}
	}
}