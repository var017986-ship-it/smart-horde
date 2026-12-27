package com.smarthorde.system;

import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;

public final class AllyHelper {
	private AllyHelper() {
	}

	public static boolean isSymbioteThreat(Entity entity) {
		if (entity instanceof com.smarthorde.entity.SymbioteEntity) return true;
		return entity instanceof net.minecraft.world.entity.LivingEntity le
				&& SymbioteHostManager.getHostVariant(le) >= 0;
	}

	public static boolean isVillageDefender(Entity entity) {
		if (isSymbioteThreat(entity)) return false; // Possessed traitor is NO longer a village defender!
		return entity instanceof VillageGuardEntity
				|| entity instanceof SpartanVillagerEntity
				|| entity instanceof BuffVillagerEntity;
	}

	public static boolean isPeacefulVillageDefender(Entity entity) {
		if (isSymbioteThreat(entity)) return false;
		if (entity instanceof VillageGuardEntity vg) return vg.isAppeased();
		if (entity instanceof SpartanVillagerEntity sv) return sv.isAppeased();
		if (entity instanceof BuffVillagerEntity bv) return bv.isAppeased();
		return false;
	}

	public static boolean isVillageFaction(Entity entity) {
		if (isSymbioteThreat(entity)) return false; // Possessed villager/guard/golem turns against the village!
		return isVillageDefender(entity) || entity instanceof Villager || entity instanceof IronGolem;
	}

	public static boolean isHostileToVillage(Entity e) {
		if (e == null || !e.isAlive()) return false;
		if (e instanceof com.smarthorde.entity.TurretDroneEntity) return false;
		if (isSymbioteThreat(e)) return true; // Wild symbiotes + ANY possessed villager/guard/spartan/golem/animal!
		return e instanceof Enemy && !isVillageDefender(e);
	}

	public static boolean isHostileAlly(Entity a, Entity b) {
		if (a == null || b == null || a == b) {
			return false;
		}
		// Symbiote-possessed traitors & wild symbiotes are ALWAYS enemies to non-infected village defenders/mobs!
		boolean symA = isSymbioteThreat(a);
		boolean symB = isSymbioteThreat(b);
		if (symA != symB) {
			return false;
		}
		// Village defenders are ONLY allies with each other, Villagers, and Iron Golems!
		// They MUST fight zombies, creepers, skeletons, endermen, spiders, witches, and symbiote traitors!
		if (isVillageDefender(a) || isVillageDefender(b)) {
			return isVillageFaction(a) && isVillageFaction(b);
		}
		return a instanceof Enemy && b instanceof Enemy;
	}

	public static boolean isInfectableFarmAnimal(Entity entity) {
		return entity instanceof Cow
				|| entity instanceof Sheep
				|| entity instanceof Pig
				|| entity instanceof Chicken
				|| entity instanceof Horse;
	}
}
