package com.smarthorde.system;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnderDragonPossessionRulesTest {
	@Test
	void triggersAtOrBelowThreshold() {
		assertFalse(EnderDragonPossessionManager.shouldTriggerPossession(320.0f, 320.0f, 50.0f));
		assertFalse(EnderDragonPossessionManager.shouldTriggerPossession(200.0f, 320.0f, 20.0f));
		assertTrue(EnderDragonPossessionManager.shouldTriggerPossession(112.0f, 320.0f, 0.0f));
		assertTrue(EnderDragonPossessionManager.shouldTriggerPossession(125.0f, 320.0f, 15.0f));
	}

	@Test
	void lethalBurstCannotSkipPossession() {
		assertTrue(EnderDragonPossessionManager.shouldTriggerPossession(180.0f, 320.0f, 999.0f));
		assertTrue(EnderDragonPossessionManager.shouldTriggerPossession(1.0f, 200.0f, 32.0f));
		assertFalse(EnderDragonPossessionManager.shouldTriggerPossession(10.0f, 0.0f, 10.0f));
	}

	@Test
	void scalesDragonHealthProportionally() {
		assertEquals(320.0f, EnderDragonPossessionManager.computeScaledDragonHealth(200.0f, 200.0f, 320.0f), 0.01f);
		assertEquals(240.0f, EnderDragonPossessionManager.computeScaledDragonHealth(150.0f, 200.0f, 320.0f), 0.01f);
		assertEquals(16.0f, EnderDragonPossessionManager.computeScaledDragonHealth(0.0f, 200.0f, 320.0f), 0.01f);
	}

	@Test
	void dimensionOwnershipGuardIsolatesEndFromOtherLevels() {
		assertTrue(EnderDragonPossessionManager.isEventOwnedByDimension("minecraft:the_end", "minecraft:the_end"));
		assertFalse(EnderDragonPossessionManager.isEventOwnedByDimension("minecraft:the_end", "minecraft:overworld"));
		assertFalse(EnderDragonPossessionManager.isEventOwnedByDimension("minecraft:the_end", "smarthorde:hub"));
		assertFalse(EnderDragonPossessionManager.isEventOwnedByDimension(null, "minecraft:the_end"));
	}
}
