package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import com.smarthorde.system.SymbiotePlayerManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Rare Mutated Spiders (tier 1 = 1.0% Red Radioactive Spider, tier 2 = 0.1% ULTRA-RARE Organic Web Spider!):
 * - Biting a player grants permanent Spider Powers!
 * - Tier 1 (Red): Spider-Sense, wall-climbing, jump boost, no fall damage + drops Radioactive Silk & Spider Gland!
 * - Tier 2 (Organic, 0.1%): ALL Tier 1 powers + INFINITE Organic Web-Shooting (Z key, no gadget item needed!)
 */
public class MutatedSpiderEntity extends Monster {
	private static final EntityDataAccessor<Boolean> DATA_ORGANIC =
			SynchedEntityData.defineId(MutatedSpiderEntity.class, EntityDataSerializers.BOOLEAN);

	public MutatedSpiderEntity(EntityType<? extends MutatedSpiderEntity> type, Level level) {
		super(type, level);
		this.xpReward = 25;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 28.0)
				.add(Attributes.MOVEMENT_SPEED, 0.36)
				.add(Attributes.ATTACK_DAMAGE, 4.0)
				.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ORGANIC, false);
	}

	public boolean isOrganic() { return this.entityData.get(DATA_ORGANIC); }
	public void setOrganic(boolean organic) { this.entityData.set(DATA_ORGANIC, organic); }

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new LeapAtTargetGoal(this, 0.5f));
		this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.25, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level() instanceof ServerLevel sl && this.isAlive() && this.tickCount % 5 == 0) {
			sl.sendParticles(isOrganic() ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK,
					this.getX(), this.getY() + 0.4, this.getZ(), 1, 0.35, 0.25, 0.35, 0.02);
		}
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean ok = super.doHurtTarget(level, target);
		if (ok && target instanceof ServerPlayer sp) {
			SymbiotePlayerManager.grantSpiderPower(level, sp, isOrganic() ? 2 : 1);
		}
		return ok;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.spawnAtLocation(sl, new ItemStack(ModItems.RADIOACTIVE_SILK, 2 + sl.getRandom().nextInt(3)));
			this.spawnAtLocation(sl, new ItemStack(isOrganic() ? ModItems.ORGANIC_GLAND : ModItems.SPIDER_GLAND, 1));
			this.spawnAtLocation(sl, new ItemStack(Items.STRING, 1 + sl.getRandom().nextInt(2)));
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Organic", isOrganic());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setOrganic(input.getBooleanOr("Organic", false));
	}
}