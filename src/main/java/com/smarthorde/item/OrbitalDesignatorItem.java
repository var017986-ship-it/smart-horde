package com.smarthorde.item;

import com.smarthorde.system.OrbitalStrikeManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Orbital Laser Target Designator (Орбитальный Целеуказатель):
 * Aims up to 120 blocks away and calls down the COLOSSAL Orbital Beam from the Moon Satellite!
 */
public class OrbitalDesignatorItem extends Item {
	public OrbitalDesignatorItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			Vec3 eye = player.getEyePosition();
			Vec3 look = player.getLookAngle().normalize();
			Vec3 end = eye.add(look.scale(120.0));
			BlockHitResult hit = sl.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
			Vec3 targetPos;
			if (hit.getType() != HitResult.Type.MISS) {
				targetPos = hit.getLocation();
			} else {
				Vec3 far = eye.add(look.scale(70.0));
				int gy = sl.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(far.x), (int) Math.floor(far.z));
				targetPos = new Vec3(far.x, gy, far.z);
			}
			OrbitalStrikeManager.requestStrike(sl, sp, targetPos);
		}
		return InteractionResult.SUCCESS;
	}
}
