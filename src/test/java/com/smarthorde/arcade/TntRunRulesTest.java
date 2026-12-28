package com.smarthorde.arcade;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TntRunRulesTest {
	private static final String HUMAN = "human";

	private static Set<String> alive(String... ids) {
		return new HashSet<>(List.of(ids));
	}

	@Test
	void eliminationBelowArenaLosesWhileBotsRemain() {
		assertEquals(TntRunRules.Outcome.LOSS, TntRunRules.evaluate(alive("bot1", "bot2"), HUMAN, false));
		assertEquals(ArcadeSession.Result.LOSS,
				TntRunRules.toResult(TntRunRules.evaluate(alive("bot1"), HUMAN, false)));
	}

	@Test
	void lastPlayerSurvivingWins() {
		assertEquals(TntRunRules.Outcome.WIN, TntRunRules.evaluate(alive(HUMAN), HUMAN, false));
		assertEquals(TntRunRules.Outcome.WIN, TntRunRules.evaluate(alive(HUMAN), HUMAN, true));
		assertEquals(TntRunRules.Outcome.NONE, TntRunRules.evaluate(alive(HUMAN, "bot1"), HUMAN, false));
	}

	@Test
	void simultaneousFinalEliminationIsDraw() {
		assertEquals(TntRunRules.Outcome.DRAW, TntRunRules.evaluate(alive(), HUMAN, false));
		assertEquals(ArcadeSession.Result.DRAW, TntRunRules.toResult(TntRunRules.Outcome.DRAW));
		assertNull(TntRunRules.toResult(TntRunRules.Outcome.NONE));
	}

	@Test
	void timeoutWithMultipleSurvivorsIsDraw() {
		assertEquals(TntRunRules.Outcome.DRAW, TntRunRules.evaluate(alive(HUMAN, "bot1"), HUMAN, true));
		assertEquals(TntRunRules.Outcome.DRAW, TntRunRules.evaluate(alive(HUMAN, "bot1", "bot2"), HUMAN, true));
		// Timeout when human already lost is still a loss for the human (only one bot left -> loss anyway)
		assertEquals(TntRunRules.Outcome.LOSS, TntRunRules.evaluate(alive("bot1", "bot2"), HUMAN, true));
	}

	@Test
	void collapseSchedulerDeduplicatesAndHonorsDelay() {
		TntRunRules.CollapseScheduler s = new TntRunRules.CollapseScheduler();
		long pos = ArenaOwnership.pack(10, 122, -5);
		long other = ArenaOwnership.pack(11, 122, -5);
		assertTrue(s.schedule(pos, 10));
		assertFalse(s.schedule(pos, 14)); // already queued: delay cannot be reset
		assertEquals(10, s.dueTick(pos));
		assertTrue(s.isScheduled(pos));
		assertTrue(s.schedule(other, 20));
		assertEquals(2, s.pendingCount());
		assertTrue(s.collectDue(9).isEmpty());
		assertEquals(List.of(pos), s.collectDue(10));
		assertFalse(s.isScheduled(pos));
		assertTrue(s.collectDue(10).isEmpty());
		assertTrue(s.collectDue(19).isEmpty());
		assertEquals(List.of(other), s.collectDue(20));
		assertEquals(0, s.pendingCount());
	}

	@Test
	void collapseSchedulerAllowsReschedulingAfterRemoval() {
		TntRunRules.CollapseScheduler s = new TntRunRules.CollapseScheduler();
		long pos = ArenaOwnership.pack(0, 122, 0);
		assertTrue(s.schedule(pos, 5));
		assertEquals(List.of(pos), s.collectDue(5));
		assertTrue(s.schedule(pos, 15));
		assertEquals(15, s.dueTick(pos));
	}

	@Test
	void difficultyParametersScaleBotsSizeDelayAndTime() {
		TntRunRules.Params easy = TntRunRules.params(WagerRules.Difficulty.EASY);
		TntRunRules.Params normal = TntRunRules.params(WagerRules.Difficulty.NORMAL);
		TntRunRules.Params hard = TntRunRules.params(WagerRules.Difficulty.HARD);
		TntRunRules.Params extreme = TntRunRules.params(WagerRules.Difficulty.EXTREME);
		assertTrue(easy.topRadius() > normal.topRadius() && normal.topRadius() > hard.topRadius() && hard.topRadius() > extreme.topRadius());
		assertTrue(easy.bots() < normal.bots() && normal.bots() < hard.bots() && hard.bots() < extreme.bots());
		assertTrue(easy.collapseDelayTicks() > normal.collapseDelayTicks() && normal.collapseDelayTicks() > hard.collapseDelayTicks() && hard.collapseDelayTicks() > extreme.collapseDelayTicks());
		assertTrue(easy.roundTimeTicks() > normal.roundTimeTicks() && normal.roundTimeTicks() > hard.roundTimeTicks() && hard.roundTimeTicks() > extreme.roundTimeTicks());
		for (TntRunRules.Params p : List.of(easy, normal, hard, extreme)) {
			assertEquals(3, p.floors());
			for (int f = 0; f < p.floors(); f++) {
				int r = ArcadeArenaLayout.floorRadius(p.topRadius(), f);
				assertTrue(r >= 4);
				int radiusWithMargin = r + 2;
				ArcadeArenaLayout.Bounds b = ArcadeArenaLayout.bounds(0);
				assertTrue(radiusWithMargin <= ArcadeArenaLayout.REGION_HALF);
				assertTrue(b.contains(radiusWithMargin, ArcadeArenaLayout.floorY(f), radiusWithMargin));
				assertTrue(b.contains(-radiusWithMargin, ArcadeArenaLayout.floorY(f), -radiusWithMargin));
			}
		}
	}
}
