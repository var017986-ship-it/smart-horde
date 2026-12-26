package com.smarthorde.entity.boss;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Obsidian Mega-Golem (Anti-speedrun Iron Golem avenger!):
 * - Grabs players in its colossal arms & throws them!
 * - Uses our VOID HARPOON grappling hook to zip straight up to elevated players!
 * - Underwater anti-hide (NO cage!): fires a colossal 3D Iron Ship Anchor & forged iron chain
 *   that yanks the player straight down to the seabed anchor for 5 full seconds!
 * - Drops a guaranteed Void Harpoon on death!
 */
public class ObsidianGolemEntity extends IronGolem {
	private static final EntityDataAccessor<Boolean> DATA_VENGEFUL =
			SynchedEntityData.defineId(ObsidianGolemEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_ANCHOR_ACTIVE =
			SynchedEntityData.defineId(ObsidianGolemEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_ANCHOR_TARGET_ID =
			SynchedEntityData.defineId(ObsidianGolemEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<BlockPos> DATA_ANCHOR_POS =
			SynchedEntityData.defineId(ObsidianGolemEntity.class, EntityDataSerializers.BLOCK_POS);

	private record SavedBlock(BlockPos pos, BlockState state) {}

	private int grappleCd = 90;
	private int grabCd = 110;
	private int anchorCd = 20; // Fires almost immediately once the player enters water!
	private int anchorActiveTicks = 0;
	private BlockPos anchorBlockPos = null;
	private UUID anchoredPlayerId = null;
	private final List<SavedBlock> savedAnchorBlocks = new ArrayList<>();

	public ObsidianGolemEntity(EntityType<? extends ObsidianGolemEntity> type, Level level) {
		super(type, level);
		this.xpReward = 180;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_VENGEFUL, false);
		builder.define(DATA_ANCHOR_ACTIVE, false);
		builder.define(DATA_ANCHOR_TARGET_ID, -1);
		builder.define(DATA_ANCHOR_POS, BlockPos.ZERO);
	}

	public boolean isVengeful() {
		return this.entityData.get(DATA_VENGEFUL);
	}

	public void setVengeful(boolean vengeful) {
		this.entityData.set(DATA_VENGEFUL, vengeful);
	}

	public boolean isAnchorActive() {
		return this.entityData.get(DATA_ANCHOR_ACTIVE);
	}

	public int getAnchorTargetId() {
		return this.entityData.get(DATA_ANCHOR_TARGET_ID);
	}

	public BlockPos getAnchorPos() {
		return this.entityData.get(DATA_ANCHOR_POS);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() instanceof Player p && !p.isCreative() && !p.isSpectator()) {
			setVengeful(true);
			this.setTarget(p);
		}
		return super.hurtServer(level, source, amount);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return IronGolem.createAttributes()
				.add(Attributes.MAX_HEALTH, 280.0)
				.add(Attributes.MOVEMENT_SPEED, 0.29)
				.add(Attributes.ATTACK_DAMAGE, 18.0)
				.add(Attributes.ARMOR, 14.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.STEP_HEIGHT, 1.25)
				.add(Attributes.FOLLOW_RANGE, 48.0);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi()) {
			return;
		}
		if (this.grappleCd > 0) this.grappleCd--;
		if (this.grabCd > 0) this.grabCd--;
		if (this.anchorCd > 0) this.anchorCd--;
		if (this.anchorActiveTicks > 0) {
			tickAnchorChain(level);
		}

		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive() || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			if (!isVengeful()) {
				return; // Peaceful when spawned directly until provoked!
			}
			Player nearest = level.getNearestPlayer(this, 44.0);
			if (nearest != null && !nearest.isCreative() && !nearest.isSpectator()) {
				target = nearest;
				this.setTarget(nearest);
			} else {
				return;
			}
		}

		double dist = this.distanceTo(target);
		double dy = target.getY() - this.getY();

		// 1. UNDERWATER SIGNATURE ATTACK: Real 3D Iron Ship Anchor & forged chain drag (NO cage!)
		boolean targetInWater = target.isInWater() || target.isUnderWater();
		if (targetInWater && dist < 38.0 && this.anchorActiveTicks <= 0 && this.anchorCd <= 0 && target instanceof ServerPlayer sp) {
			this.anchorCd = 135; // 6.75s cooldown between anchors
			launchAnchorDrag(level, sp);
			return;
		}

		// 2. VOID HARPOON GRAPPLING HOOK when player climbs high or runs far!
		if (this.grappleCd <= 0 && this.anchorActiveTicks <= 0 && (dy > 2.4 || dist > 9.5) && dist < 42.0) {
			this.grappleCd = 85;
			Vec3 start = this.getEyePosition();
			Vec3 end = target.getEyePosition();
			Vec3 dir = end.subtract(start);
			double len = dir.length();
			for (double d = 0.8; d < len; d += 0.9) {
				Vec3 pt = start.add(dir.scale(d / len));
				level.sendParticles(ParticleTypes.CRIT, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
				level.sendParticles(ParticleTypes.PORTAL, pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0.02);
			}
			Vec3 pull = dir.normalize().scale(Math.min(2.1, len * 0.25));
			this.setDeltaMovement(pull.x, Math.max(0.65, pull.y + 0.45), pull.z);
			level.playSound(null, this.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 1.8f, 0.6f);
			level.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_STEP, SoundSource.HOSTILE, 1.8f, 0.55f);
		}

		// 3. ARM GRAB & FLING
		if (this.grabCd <= 0 && this.anchorActiveTicks <= 0 && dist <= 4.5 && target instanceof ServerPlayer sp) {
			this.grabCd = 110;
			Vec3 fling = sp.position().subtract(this.position()).normalize().scale(1.85);
			Vec3 v = new Vec3(fling.x, 1.15, fling.z);
			sp.setDeltaMovement(v);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), v));
			sp.hurtServer(level, level.damageSources().mobAttack(this), 10.0f);
			level.playSound(null, this.blockPosition(), SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 2.2f, 0.55f);
			level.sendParticles(ParticleTypes.EXPLOSION, sp.getX(), sp.getY() + 1.0, sp.getZ(), 1, 0.3, 0.3, 0.3, 0.0);
		}
	}

	private void launchAnchorDrag(ServerLevel level, ServerPlayer sp) {
		restoreAnchorBlocks(level);

		// Locate seabed directly underneath the player
		BlockPos seabed = sp.blockPosition();
		while (seabed.getY() > level.getMinY() + 4 && (level.getBlockState(seabed).isAir()
				|| !level.getFluidState(seabed).isEmpty())) {
			seabed = seabed.below();
		}
		BlockPos crown = seabed.above();

		// Build a heavy physical ship anchor base on the ocean floor (auto-restored on release!)
		placeAnchorBlock(level, seabed, Blocks.OBSIDIAN.defaultBlockState());
		placeAnchorBlock(level, crown, Blocks.IRON_BLOCK.defaultBlockState());
		placeAnchorBlock(level, crown.west(), Blocks.ANVIL.defaultBlockState());
		placeAnchorBlock(level, crown.east(), Blocks.ANVIL.defaultBlockState());
		placeAnchorBlock(level, crown.west().above(), Blocks.IRON_BARS.defaultBlockState());
		placeAnchorBlock(level, crown.east().above(), Blocks.IRON_BARS.defaultBlockState());
		placeAnchorBlock(level, crown.above(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
		placeAnchorBlock(level, crown.above(2), Blocks.IRON_BLOCK.defaultBlockState());

		this.anchorBlockPos = crown.above(2);
		this.anchoredPlayerId = sp.getUUID();
		this.anchorActiveTicks = 100; // 5 full seconds heavy anchor drag!

		// Sync to client so ObsidianGolemRenderer draws the full 3D iron chain & colossal anchor!
		this.entityData.set(DATA_ANCHOR_POS, crown);
		this.entityData.set(DATA_ANCHOR_TARGET_ID, sp.getId());
		this.entityData.set(DATA_ANCHOR_ACTIVE, true);

		// Yank player straight DOWN onto the seabed anchor!
		Vec3 yank = new Vec3(0.0, -1.75, 0.0);
		sp.setDeltaMovement(yank);
		sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), yank));
		sp.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 105, 2));
		sp.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 105, 1));
		sp.hurtServer(level, level.damageSources().mobAttack(this), 6.0f);

		level.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 2.0f, 0.5f);
		level.playSound(null, sp.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.HOSTILE, 2.2f, 0.6f);
		level.playSound(null, crown, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 2.4f, 0.5f);
		level.sendParticles(ParticleTypes.SPLASH, sp.getX(), sp.getY() + 0.6, sp.getZ(), 40, 1.0, 0.7, 1.0, 0.16);
		level.sendParticles(ParticleTypes.BUBBLE, crown.getX() + 0.5, crown.getY() + 1.5, crown.getZ() + 0.5, 50, 1.3, 2.0, 1.3, 0.1);
	}

	private void placeAnchorBlock(ServerLevel level, BlockPos pos, BlockState newState) {
		BlockState old = level.getBlockState(pos);
		if (old.getDestroySpeed(level, pos) >= 0.0f) {
			this.savedAnchorBlocks.add(new SavedBlock(pos.immutable(), old));
			level.setBlock(pos, newState, 3);
		}
	}

	private void restoreAnchorBlocks(ServerLevel level) {
		for (int i = this.savedAnchorBlocks.size() - 1; i >= 0; i--) {
			SavedBlock sb = this.savedAnchorBlocks.get(i);
			level.setBlock(sb.pos(), sb.state(), 3);
		}
		this.savedAnchorBlocks.clear();
	}

	private void releaseAnchor(ServerLevel level) {
		this.anchorActiveTicks = 0;
		this.anchoredPlayerId = null;
		this.anchorBlockPos = null;
		this.entityData.set(DATA_ANCHOR_ACTIVE, false);
		this.entityData.set(DATA_ANCHOR_TARGET_ID, -1);
		restoreAnchorBlocks(level);
	}

	private void tickAnchorChain(ServerLevel level) {
		this.anchorActiveTicks--;
		if (this.anchoredPlayerId == null || this.anchorBlockPos == null) {
			releaseAnchor(level);
			return;
		}
		ServerPlayer sp = level.getServer().getPlayerList().getPlayer(this.anchoredPlayerId);
		if (sp == null || !sp.isAlive() || sp.isCreative() || (!sp.isInWater() && this.anchorActiveTicks < 82)) {
			releaseAnchor(level);
			return;
		}
		Vec3 a = Vec3.atCenterOf(this.anchorBlockPos);
		Vec3 b = sp.position().add(0.0, 0.5, 0.0);
		double len = b.subtract(a).length();
		if (len > 24.0 || this.anchorActiveTicks <= 0) {
			releaseAnchor(level);
			return;
		}

		if (this.anchorActiveTicks % 3 == 0) {
			level.sendParticles(ParticleTypes.BUBBLE, a.x, a.y, a.z, 6, 0.45, 0.8, 0.45, 0.06);
			level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, b.x, b.y, b.z, 2, 0.25, 0.25, 0.25, 0.01);
		}
		if (this.anchorActiveTicks % 18 == 0) {
			level.playSound(null, sp.blockPosition(), SoundEvents.CHAIN_STEP, SoundSource.HOSTILE, 1.4f, 0.65f);
		}

		Vec3 cur = sp.getDeltaMovement();
		Vec3 pull = a.subtract(sp.position()).normalize();
		Vec3 drag = new Vec3(cur.x * 0.76 + pull.x * 0.12, Math.min(cur.y, -0.16), cur.z * 0.76 + pull.z * 0.12);
		sp.setDeltaMovement(drag);
		sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), drag));
	}

	@Override
	public void die(DamageSource source) {
		if (this.level() instanceof ServerLevel level) {
			releaseAnchor(level);
		}
		super.die(source);
		if (this.level() instanceof ServerLevel level) {
			this.spawnAtLocation(level, new ItemStack(ModItems.VOID_HARPOON));
			this.spawnAtLocation(level, new ItemStack(Items.OBSIDIAN, 6));
			this.spawnAtLocation(level, new ItemStack(Items.CRYING_OBSIDIAN, 2));
		}
	}
}
