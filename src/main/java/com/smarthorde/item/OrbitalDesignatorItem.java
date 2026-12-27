package com.smarthorde.item;

import com.smarthorde.system.OrbitalStrikeManager;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Orbital Laser Target Designator (Орбитальный Целеуказатель):
 * Aims up to 120 blocks away with a live glowing target-zone preview ring while held,
 * and calls down the 5x COLOSSAL Orbital Beam from the Moon Satellite!
 */
public class OrbitalDesignatorItem extends Item {
	private static final DustParticleOptions PREVIEW_READY = new DustParticleOptions(0xFF28F0FF, 1.85f);
	private static final DustParticleOptions PREVIEW_CD = new DustParticleOptions(0xFFFFB020, 1.75f);
	private static final DustParticleOptions PREVIEW_NO_SAT = new DustParticleOptions(0xFFFF2438, 1.75f);

	public OrbitalDesignatorItem(Properties props) {
		super(props);
	}

	private static Vec3 raycastTarget(ServerLevel sl, ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle().normalize();
		Vec3 end = eye.add(look.scale(120.0));
		BlockHitResult hit = sl.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
		if (hit.getType() != HitResult.Type.MISS) {
			return hit.getLocation();
		}
		Vec3 far = eye.add(look.scale(70.0));
		int gy = sl.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(far.x), (int) Math.floor(far.z));
		return new Vec3(far.x, gy, far.z);
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
		if (!com.smarthorde.system.GameModeManager.isFullMode(level)) return;
		if (!(entity instanceof ServerPlayer sp)) return;
		if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND) return;
		if (level.getGameTime() % 4 != 0) return;

		Vec3 target = raycastTarget(level, sp);
		boolean hasSat = OrbitalStrikeManager.hasActiveSatellite(level);
		long leftCd = OrbitalStrikeManager.getRemainingCooldownTicks(level, sp);
		DustParticleOptions color = !hasSat ? PREVIEW_NO_SAT : (leftCd > 0L ? PREVIEW_CD : PREVIEW_READY);

		double spin = level.getGameTime() * 0.08;
		// Central laser pillar marker
		level.sendParticles(sp, ParticleTypes.END_ROD, true, false, target.x, target.y + 1.4, target.z, 2, 0.12, 1.0, 0.12, 0.01);
		// Inner 6-block core ring
		for (int i = 0; i < 8; i++) {
			double a = -spin + (Math.PI * 2.0 * i) / 8.0;
			level.sendParticles(sp, color, true, false, target.x + Math.cos(a) * 6.0, target.y + 0.5, target.z + Math.sin(a) * 6.0, 1, 0, 0, 0, 0);
		}
		// Outer 24-block crater strike-zone ring
		for (int i = 0; i < 20; i++) {
			double a = spin + (Math.PI * 2.0 * i) / 20.0;
			level.sendParticles(sp, color, true, false, target.x + Math.cos(a) * 24.0, target.y + 0.6, target.z + Math.sin(a) * 24.0, 1, 0, 0, 0, 0);
		}
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			if (!com.smarthorde.system.GameModeManager.isFullMode(sl)) {
				sp.sendOverlayMessage(net.minecraft.network.chat.Component.literal("§c[Орбиталка] Доступна только в режиме «С дополнениями»!"));
				return InteractionResult.FAIL;
			}
			OrbitalStrikeManager.requestStrike(sl, sp, raycastTarget(sl, sp));
		}
		return InteractionResult.SUCCESS;
	}
}
