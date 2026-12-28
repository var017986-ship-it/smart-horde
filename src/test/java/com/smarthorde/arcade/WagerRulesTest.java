package com.smarthorde.arcade;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WagerRulesTest {
	private static WagerRules rules() {
		Map<String, WagerRules.CatalogEntry> entries = new LinkedHashMap<>();
		entries.put("minecraft:emerald", new WagerRules.CatalogEntry("minecraft:emerald", 8, 16));
		entries.put("minecraft:diamond", new WagerRules.CatalogEntry("minecraft:diamond", 20, 4));
		entries.put("minecraft:iron_ingot", new WagerRules.CatalogEntry("minecraft:iron_ingot", 3, 32));
		return new WagerRules(entries);
	}

	@Test
	void allowlistedPlainStackAccepted() {
		WagerRules.WagerStack stack = new WagerRules.WagerStack("minecraft:emerald", 5, false);
		WagerRules.Decision d = rules().validate(stack, 2, "minecraft:emerald", 1);
		assertTrue(d.accepted(), d.reasonKey());
		assertEquals(16, d.wagerPrice());
		assertEquals(8, d.prizePrice());
		assertEquals(WagerRules.Difficulty.EASY, d.requiredDifficulty());
		assertTrue(d.satisfiesDifficulty(WagerRules.Difficulty.EASY));
	}

	@Test
	void zeroAndNegativeCountRejected() {
		WagerRules r = rules();
		WagerRules.WagerStack stack = new WagerRules.WagerStack("minecraft:emerald", 5, false);
		assertFalse(r.validate(stack, 0, "minecraft:emerald", 1).accepted());
		assertFalse(r.validate(stack, -1, "minecraft:emerald", 1).accepted());
		assertEquals(WagerRules.REASON_COUNT_INVALID, r.validate(stack, 0, "minecraft:emerald", 1).reasonKey());
	}

	@Test
	void countAboveStackCountRejected() {
		WagerRules r = rules();
		WagerRules.WagerStack stack = new WagerRules.WagerStack("minecraft:emerald", 1, false);
		WagerRules.Decision d = r.validate(stack, 2, "minecraft:emerald", 1);
		assertFalse(d.accepted());
		assertEquals(WagerRules.REASON_COUNT_INVALID, d.reasonKey());
	}

	@Test
	void countAboveConfiguredLimitRejected() {
		WagerRules r = rules();
		WagerRules.WagerStack stack = new WagerRules.WagerStack("minecraft:diamond", 20, false);
		WagerRules.Decision d = r.validate(stack, 5, "minecraft:emerald", 1);
		assertFalse(d.accepted());
		assertEquals(WagerRules.REASON_COUNT_TOO_LARGE, d.reasonKey());
	}

	@Test
	void unknownAndUnlistedItemsRejected() {
		WagerRules r = rules();
		assertFalse(r.validate(null, 1, "minecraft:emerald", 1).accepted());
		assertFalse(r.validate(new WagerRules.WagerStack("", 1, false), 1, "minecraft:emerald", 1).accepted());
		WagerRules.WagerStack unlisted = new WagerRules.WagerStack("minecraft:bedrock", 1, false);
		WagerRules.Decision d = r.validate(unlisted, 1, "minecraft:emerald", 1);
		assertFalse(d.accepted());
		assertEquals(WagerRules.REASON_ITEM_NOT_ALLOWED, d.reasonKey());
	}

	@Test
	void customDataRejectedWithoutMutation() {
		WagerRules r = rules();
		WagerRules.WagerStack custom = new WagerRules.WagerStack("minecraft:emerald", 4, true);
		String before = custom.toString();
		WagerRules.Decision d = r.validate(custom, 2, "minecraft:emerald", 1);
		assertFalse(d.accepted());
		assertEquals(WagerRules.REASON_CUSTOM_DATA, d.reasonKey());
		assertEquals(before, custom.toString());
		assertEquals(4, custom.count());
		assertTrue(custom.hasCustomData());
	}

	@Test
	void unlistedOrZeroPrizeRejected() {
		WagerRules r = rules();
		WagerRules.WagerStack stack = new WagerRules.WagerStack("minecraft:emerald", 8, false);
		assertFalse(r.validate(stack, 1, "minecraft:bedrock", 1).accepted());
		assertFalse(r.validate(stack, 1, "minecraft:diamond", 0).accepted());
		assertFalse(r.validate(stack, 1, "minecraft:diamond", 5).accepted());
		assertEquals(WagerRules.REASON_PRIZE_INVALID, r.validate(stack, 1, "minecraft:diamond", 5).reasonKey());
	}

	@Test
	void difficultyThresholds() {
		assertEquals(WagerRules.Difficulty.EASY, WagerRules.requiredDifficulty(10, 9));
		assertEquals(WagerRules.Difficulty.EASY, WagerRules.requiredDifficulty(10, 10));
		assertEquals(WagerRules.Difficulty.NORMAL, WagerRules.requiredDifficulty(10, 11));
		assertEquals(WagerRules.Difficulty.NORMAL, WagerRules.requiredDifficulty(10, 20));
		assertEquals(WagerRules.Difficulty.HARD, WagerRules.requiredDifficulty(10, 21));
		assertEquals(WagerRules.Difficulty.HARD, WagerRules.requiredDifficulty(10, 40));
		assertEquals(WagerRules.Difficulty.EXTREME, WagerRules.requiredDifficulty(10, 41));
		assertEquals(WagerRules.Difficulty.EXTREME, WagerRules.requiredDifficulty(10, 80));
		assertNull(WagerRules.requiredDifficulty(10, 81));
	}

	@Test
	void ratioAboveEightRejected() {
		WagerRules r = new WagerRules(Map.of(
				"a", new WagerRules.CatalogEntry("a", 1, 64),
				"b", new WagerRules.CatalogEntry("b", 10, 64)
		));
		WagerRules.WagerStack oneA = new WagerRules.WagerStack("a", 1, false);
		// 1 * a (1) vs 1 * b (10): ratio 10 > 8 => rejected
		WagerRules.Decision rejected = r.validate(oneA, 1, "b", 1);
		assertFalse(rejected.accepted());
		assertEquals(WagerRules.REASON_RATIO_TOO_HIGH, rejected.reasonKey());
		// 2 * a (2) vs 1 * b (10): ratio 5 => EXTREME, accepted
		WagerRules.WagerStack twoA = new WagerRules.WagerStack("a", 2, false);
		WagerRules.Decision accepted = r.validate(twoA, 2, "b", 1);
		assertTrue(accepted.accepted());
		assertEquals(WagerRules.Difficulty.EXTREME, accepted.requiredDifficulty());
	}

	@Test
	void chosenDifficultyMustSatisfyRequirement() {
		WagerRules r = rules();
		WagerRules.WagerStack stack = new WagerRules.WagerStack("minecraft:emerald", 16, false);
		// wager 8 emeralds = 64, prize 4 diamonds = 80 -> ceil(80/64)=2 -> NORMAL
		WagerRules.Decision d = r.validate(stack, 8, "minecraft:diamond", 4);
		assertTrue(d.accepted());
		assertEquals(WagerRules.Difficulty.NORMAL, d.requiredDifficulty());
		assertFalse(d.satisfiesDifficulty(WagerRules.Difficulty.EASY));
		assertTrue(d.satisfiesDifficulty(WagerRules.Difficulty.NORMAL));
		assertTrue(d.satisfiesDifficulty(WagerRules.Difficulty.HARD));
		assertEquals(WagerRules.REASON_DIFFICULTY_TOO_LOW,
				r.validateForDifficulty(stack, 8, "minecraft:diamond", 4, WagerRules.Difficulty.EASY).reasonKey());
	}

	@Test
	void ratioExactBoundariesUseCeilingDivision() {
		// prize 30, wager 15 => exactly 2 => NORMAL
		assertEquals(WagerRules.Difficulty.NORMAL, WagerRules.requiredDifficulty(15, 30));
		// prize 31, wager 15 => ceil 2.07 = 3 => HARD
		assertEquals(WagerRules.Difficulty.HARD, WagerRules.requiredDifficulty(15, 31));
		// prize 80, wager 15 => ceil 5.33 = 6 => EXTREME
		assertEquals(WagerRules.Difficulty.EXTREME, WagerRules.requiredDifficulty(15, 80));
		// prize 120, wager 15 => exactly 8 => EXTREME
		assertEquals(WagerRules.Difficulty.EXTREME, WagerRules.requiredDifficulty(15, 120));
		assertNull(WagerRules.requiredDifficulty(15, 121));
	}
}
