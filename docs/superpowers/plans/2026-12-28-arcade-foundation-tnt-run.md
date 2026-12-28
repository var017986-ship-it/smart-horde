# Arcade Foundation and TNT Run Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver a server-authoritative first arcade slice that safely escrows a solo player's wager, runs TNT Run in an isolated arena, resolves win/loss/draw exactly once, and restores the player's original Fun/Full profile.

**Architecture:** Add a dedicated arcade service with a persisted per-session state machine and a focused TNT Run mode. Reuse the existing Hub as the entry point, but keep match blocks/entities in an isolated arcade dimension. Adapt GameModeManager through narrow begin/finish hooks so the arcade inventory cannot be saved into Fun/Full; put wager eligibility and price arithmetic in a pure rules class.

**Tech Stack:** Java 25, Minecraft 26.3, Fabric API 0.170.0+26.3, Gradle/Fabric Loom 1.20.2, JUnit 5 for pure rules and persistence-state tests.

**Spec:** `docs/superpowers/specs/2026-12-28-arcade-expansion-design.md` (sections Architecture, Bets/Profile, TNT Run, Architecture Boundaries, Stages).

## Global Constraints

- Minecraft version is `26.3`; Java release is `25`; Fabric API is `0.170.0+26.3`.
- The Hub remains the player-facing entrance; the match must not mutate Hub or Fun/Full terrain.
- Server owns wager validation, inventory mutation, match result, and payout; client input is never authoritative.
- A loss consumes the active player's wager; a win returns that wager and grants the preselected prize; a draw/cancel refunds and grants no prize.
- Wager/prize item stacks must come from a server allowlist and must not accept arbitrary NBT/components.
- Arcade inventory/state must never be persisted as the player's Fun/Full profile.
- Recovery and result processing are idempotent by session ID; no duplicate wager refund or prize.
- Do not publish a release or update/restart Play2GO as part of this plan.

## Review Focus

- Duplicate start/confirm/result packet or repeated recovery must not duplicate a wager or prize; test through the session-state transition API.
- Invalid, overstacked, unlisted, or component-bearing wager stacks must be rejected without inventory mutation; test in wager-rule and reserve tests.
- Death, `/hub`, `/mode`, and disconnect at each match phase must not save the temporary arcade inventory to Fun/Full; test in profile lifecycle hooks and manual server scenarios.
- A crash between wager reservation, result persistence, profile restoration, and payout must recover deterministically; test each persisted state and restart recovery.
- TNT Run cleanup must only remove blocks/entities owned by that session and must restore the arena after win, loss, draw, or cancellation; test ownership bounds and manual arena reset.

---

## File Structure

- `src/main/java/com/smarthorde/arcade/ArcadeService.java` — session admission, start/finish routing, disconnect/death/leave handling; no arena geometry or item-price policy.
- `src/main/java/com/smarthorde/arcade/ArcadeSession.java` — serializable session ID, participant UUID, selected wager/prize, arena ID, and state.
- `src/main/java/com/smarthorde/arcade/ArcadeSessionStore.java` — world-scoped durable session records and atomic replacement/recovery; no game rules.
- `src/main/java/com/smarthorde/arcade/WagerRules.java` — allowlist, stack validation, configured prices and difficulty thresholds; no Minecraft world mutation.
- `src/main/java/com/smarthorde/arcade/ArcadeArenaManager.java` — arena allocation, session-owned blocks/entities, reset and safe player placement.
- `src/main/java/com/smarthorde/arcade/mode/ArcadeMode.java` — narrow lifecycle contract used by the service.
- `src/main/java/com/smarthorde/arcade/mode/TntRunMode.java` — floor layers, participant elimination, bots, timer and result calculation.
- `src/main/java/com/smarthorde/network/ArcadeActionPayload.java` — client request enum/arguments for menu actions; server validates every transition.
- `src/main/java/com/smarthorde/network/ArcadeStatePayload.java` — server-to-client menu/queue/match state.
- `src/client/java/com/smarthorde/client/arcade/ArcadeScreen.java` — entry/menu/status view, never decides a result or price.
- `src/main/resources/data/smarthorde/dimension/arcade.json` and `dimension_type/arcade.json` — isolated void arcade dimension (verify 26.3 schema against existing Hub files before implementation).
- `src/main/java/com/smarthorde/system/GameModeManager.java` — narrow begin/restore hooks and arcade-aware join/respawn/disconnect handling.
- `src/main/java/com/smarthorde/SmartHordeMod.java` — payload registration and service lifecycle hooks only.
- `src/main/resources/assets/smarthorde/lang/{en_us,ru_ru}.json` — arcade names, buttons, states, wager warnings and results.
- `src/test/java/com/smarthorde/arcade/` — pure rules, state transitions, codec and recovery tests.
- `build.gradle` — JUnit test dependency and `useJUnitPlatform()` only if not already present.

## Task 1: Add focused test support and wager rules

**Files:**
- Create: `src/main/java/com/smarthorde/arcade/WagerRules.java`
- Create: `src/test/java/com/smarthorde/arcade/WagerRulesTest.java`
- Modify: `build.gradle`
- Test: `src/test/java/com/smarthorde/arcade/WagerRulesTest.java`

**Interfaces:**
- Produces: `WagerRules.Decision validate(ItemStack stack, int requestedCount, ResourceLocation itemId, int prizePrice)` and `int requiredDifficulty(int wagerPrice, int prizePrice)`.
- `Decision` exposes `accepted()`, `reasonKey()`, `wagerPrice()`, and `requiredDifficulty()`; rule evaluation does not mutate the stack or inventory.

- [ ] **Step 1: Add JUnit 5 and write failing rule tests**

Add the smallest JUnit Jupiter dependency and enable the JUnit platform. Tests must assert: allowlisted plain stack accepted; count zero, count above stack count, unknown item, unlisted item, any non-empty custom components, and unavailable price rejected; a rejected decision leaves the input `ItemStack` unchanged; difficulty thresholds are 1/2/4/8 and a ratio above 8 is rejected.

- [ ] **Step 2: Run the focused test and verify failure**

Run: `./gradlew test --tests com.smarthorde.arcade.WagerRulesTest --no-daemon` (Windows: `gradlew.bat test --tests com.smarthorde.arcade.WagerRulesTest --no-daemon`).
Expected: test compilation/execution fails because `WagerRules` is not implemented.

- [ ] **Step 3: Implement `WagerRules`**

Use an immutable allowlist supplied by the server config; do not infer price from rarity. Use integer price arithmetic and ceiling division for the prize/wager ratio to avoid floating-point boundary drift. Reject stacks whose item ID or components differ from the configured plain stack form.

- [ ] **Step 4: Run the focused test and verify pass**

Run the same command.
Expected: all `WagerRulesTest` cases pass.

## Task 2: Define session state and durable store

**Files:**
- Create: `src/main/java/com/smarthorde/arcade/ArcadeSession.java`
- Create: `src/main/java/com/smarthorde/arcade/ArcadeSessionStore.java`
- Create: `src/test/java/com/smarthorde/arcade/ArcadeSessionStoreTest.java`
- Test: `src/test/java/com/smarthorde/arcade/ArcadeSessionStoreTest.java`

**Interfaces:**
- Produces: `ArcadeSessionStore.create(ArcadeSession session)`, `get(UUID sessionId)`, `update(UUID sessionId, UnaryOperator<ArcadeSession> transition)`, `unfinished()`, and `removeCompleted(UUID sessionId)`.
- `ArcadeSession.State`: `PREPARED`, `WAGER_RESERVED`, `RUNNING`, `RESULT_RECORDED`, `PROFILE_RESTORED`, `PAYOUT_COMPLETE`, `CANCELLED`.
- `ArcadeSession.Result`: `WIN`, `LOSS`, `DRAW`, `CANCELLED`.
- A session stores participant UUID, mode ID, arena ID, selected wager/prize IDs and counts, state/result, and timestamps; it does not store client-authored price or arbitrary item NBT.

- [ ] **Step 1: Write failing persistence and transition tests**

Assert round-trip of all session fields; invalid state transitions are rejected; a second result cannot replace a recorded result; repeated `PAYOUT_COMPLETE` processing remains complete; unfinished sessions are returned after reload; completed sessions can be removed only after profile/payout completion.

- [ ] **Step 2: Run the focused test and verify failure**

Run: `./gradlew test --tests com.smarthorde.arcade.ArcadeSessionStoreTest --no-daemon` (Windows: `gradlew.bat test --tests com.smarthorde.arcade.ArcadeSessionStoreTest --no-daemon`).
Expected: tests fail because the session/store contract does not yet exist.

- [ ] **Step 3: Implement state transitions and store**

Store records beneath the world `data` directory in a Smart Horde-owned file. Write to a sibling temporary file, flush/close, then replace the active file. Reject duplicate IDs and illegal transitions. Use a versioned JSON schema with Gson consistent with existing project patterns; malformed records must be logged and retained for diagnosis, not silently discarded.

- [ ] **Step 4: Run persistence tests**

Run the same command.
Expected: round-trip, illegal transition, duplicate result and unfinished-recovery cases pass.

## Task 3: Isolated arena ownership and arcade dimension

**Files:**
- Create: `src/main/resources/data/smarthorde/dimension/arcade.json`
- Create: `src/main/resources/data/smarthorde/dimension_type/arcade.json`
- Create: `src/main/java/com/smarthorde/arcade/ArcadeArenaManager.java`
- Create: `src/test/java/com/smarthorde/arcade/ArcadeArenaBoundsTest.java`
- Modify: `src/main/java/com/smarthorde/system/GameModeManager.java`
- Test: `src/test/java/com/smarthorde/arcade/ArcadeArenaBoundsTest.java`

**Interfaces:**
- Produces: `ArcadeArenaManager.reserve(UUID sessionId, ArcadeMode.Id mode)`, `arena(UUID arenaId)`, `markBlock(UUID sessionId, BlockPos pos)`, `markEntity(UUID sessionId, UUID entityId)`, and `release(UUID sessionId)`.
- `GameModeManager` adds `isArcade(Level)`; existing Fun/Full/Hub classification remains unchanged for all current dimensions.
- `ArcadeMode.Id` initially contains `TNT_RUN` only; later mode IDs can be added by their own plans.

- [ ] **Step 1: Test dimension classification and arena ownership**

Add tests for Hub/Fun/Full classification unchanged, arcade dimension classified separately, arena bounds non-overlapping for allocated IDs, and release of one session never deleting another session's owned blocks/entities.

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew test --tests com.smarthorde.arcade.ArcadeArenaBoundsTest --no-daemon` (Windows: `gradlew.bat test --tests com.smarthorde.arcade.ArcadeArenaBoundsTest --no-daemon`).
Expected: missing arcade classification/arena manager causes failure.

- [ ] **Step 3: Implement arcade dimension and manager**

Match the JSON schema conventions of existing `hub.json` and `hub` dimension type. Allocate deterministic, session-owned regions with a safe separation margin; build only on server tick in bounded batches. Mark every created block/entity with the owning arena/session; release cannot perform broad coordinate wipes.

- [ ] **Step 4: Run focused tests and verify resources**

Run the same command and `gradlew.bat processResources --no-daemon`.
Expected: tests pass and both arcade dimension JSON resources are copied to processed resources without schema/JSON errors.

## Task 4: Profile handoff and wager escrow hooks

**Files:**
- Create: `src/main/java/com/smarthorde/arcade/ArcadeService.java`
- Modify: `src/main/java/com/smarthorde/system/GameModeManager.java`
- Modify: `src/main/java/com/smarthorde/SmartHordeMod.java`
- Create: `src/test/java/com/smarthorde/arcade/ArcadeSessionLifecycleTest.java`
- Test: `src/test/java/com/smarthorde/arcade/ArcadeSessionLifecycleTest.java`

**Interfaces:**
- `ArcadeService.prepare(ServerPlayer player, ArcadeMode.Id mode, ResourceLocation wagerId, int wagerCount, ResourceLocation prizeId, int prizeCount)` returns a session ID or a localized rejection result.
- `ArcadeService.confirm(ServerPlayer player, UUID sessionId)` atomically validates/reserves wager and starts the prepared session.
- `ArcadeService.finish(UUID sessionId, ArcadeSession.Result result)` is idempotent and runs restore before payout.
- `GameModeManager.beginArcade(ServerPlayer player, UUID sessionId)` captures the outgoing Fun/Full profile and moves the player only after durable snapshot/reservation success; `restoreFromArcade(ServerPlayer player, UUID sessionId)` restores exactly once.

- [ ] **Step 1: Write lifecycle tests around a profile/escrow adapter**

Assert: prepare does not remove items; confirmation removes exactly the requested wager once; rejected confirmation does not mutate inventory; win returns wager plus prize; loss consumes wager; draw/cancel refunds and gives no prize; finish repeated twice gives no duplicate; profile restore occurs before prize delivery.

- [ ] **Step 2: Run focused tests and verify failure**

Run: `./gradlew test --tests com.smarthorde.arcade.ArcadeSessionLifecycleTest --no-daemon` (Windows: `gradlew.bat test --tests com.smarthorde.arcade.ArcadeSessionLifecycleTest --no-daemon`).
Expected: lifecycle tests fail before service/adapter implementation.

- [ ] **Step 3: Add narrow GameModeManager handoff hooks**

Refactor only the minimum private profile snapshot/load operations needed to expose the two hooks. Do not change `/hub` or `/mode` behavior outside active arcade sessions. Persist the session stage before clearing/moving the live player. On restore, validate destination mode and safe position, restore inventory/XP/health/food/effects and existing mod powers, then permit payout.

- [ ] **Step 4: Implement server-side escrow and idempotent finish**

Use a session ID and store transitions as the authority. Revalidate the selected stack on confirm, remove exactly the selected count, and record reservation before starting. For a win, restore profile then add the wager and prize through a durable pending-payout record; for loss, restore without wager; for draw/cancel, restore with wager. Never trust price/count from client payload.

- [ ] **Step 5: Run lifecycle tests and compile**

Run the focused test and `gradlew.bat build --no-daemon`.
Expected: all lifecycle tests pass and the mod compiles.

## Task 5: Server-authoritative arcade menu and entry point

**Files:**
- Create: `src/main/java/com/smarthorde/network/ArcadeActionPayload.java`
- Create: `src/main/java/com/smarthorde/network/ArcadeStatePayload.java`
- Create: `src/client/java/com/smarthorde/client/arcade/ArcadeScreen.java`
- Modify: `src/main/java/com/smarthorde/SmartHordeMod.java`
- Modify: `src/main/java/com/smarthorde/system/HubWorldBuilder.java`
- Modify: `src/main/java/com/smarthorde/system/GameModeManager.java`
- Modify: `src/client/java/com/smarthorde/client/SmartHordeClient.java`
- Modify: `src/main/resources/assets/smarthorde/lang/en_us.json`
- Modify: `src/main/resources/assets/smarthorde/lang/ru_ru.json`
- Test: manual client/server protocol checks

**Interfaces:**
- `ArcadeActionPayload.Action`: `OPEN_MENU`, `PREPARE_SOLO`, `CONFIRM`, `CANCEL`, `LEAVE`.
- Payload carries only action, mode enum ordinal/ID, session UUID when applicable, selected item ID and count; every field is validated server-side.
- `ArcadeStatePayload` carries display-only session state, allowlisted options, rejection reason and countdown.

- [ ] **Step 1: Add payload codecs and registration**

Register clientbound/serverbound types in `SmartHordeMod` using the existing `PayloadTypeRegistry` pattern. Cap string lengths and reject invalid enum/item IDs before dispatch. Add tests for codec round-trip and malformed values.

- [ ] **Step 2: Add client screen using server-provided options**

Create a screen that displays TNT Run, wager/prize choice, required difficulty, consequences, confirm/cancel and server status. It must not create ItemStacks or calculate prices. Send only `ArcadeActionPayload` requests.

- [ ] **Step 3: Add protected portal/menu entry to the existing Hub**

Extend `HubWorldBuilder` without wiping or relocating existing Hub structure: reserve a clearly marked path/portal-selection point for the first arcade entrance and show a hologram. The larger ~200-block circular plaza is a separate build task after this foundation; do not make `ensureBuilt` rewrite the whole world as part of this task. Route portal use to the same server menu. `/arcade` may open the menu from Fun/Full, but it must use the same server validation.

- [ ] **Step 4: Add RU/EN strings and run client/server smoke checks**

Add localized labels, wager warning, difficulty, queue, spectator, win/loss/draw and rejection messages. Run `gradlew.bat build --no-daemon`; manually verify an unprivileged player can open the menu, cannot forge a price/result, and OP-only diagnostics remain protected.

## Task 6: TNT Run mode and arena cleanup

**Files:**
- Create: `src/main/java/com/smarthorde/arcade/mode/ArcadeMode.java`
- Create: `src/main/java/com/smarthorde/arcade/mode/TntRunMode.java`
- Modify: `src/main/java/com/smarthorde/arcade/ArcadeService.java`
- Modify: `src/main/java/com/smarthorde/arcade/ArcadeArenaManager.java`
- Create: `src/test/java/com/smarthorde/arcade/TntRunRulesTest.java`
- Test: `src/test/java/com/smarthorde/arcade/TntRunRulesTest.java`

**Interfaces:**
- `ArcadeMode`: `Id id()`, `void prepare(ArcadeSession session)`, `void start(ArcadeSession session)`, `void tick(ArcadeSession session)`, `Optional<ArcadeSession.Result> result(ArcadeSession session)`, `void cleanup(ArcadeSession session)`.
- `TntRunMode` default geometry: 3 floors; middle floor 31x31; 10-tick per-player tile collapse delay; 180-second round limit; lower floors shrink by 4 blocks per side. Values are config defaults, not hardcoded client authority.
- TNT Run initial solo implementation uses the player plus 3 server-side bots; additional difficulty and PvP group queue are follow-up tasks, not silently claimed complete by this first slice.

- [ ] **Step 1: Add pure TNT Run rule tests**

Test elimination below the arena, last-player win, simultaneous final elimination as draw, 180-second timeout as draw, per-player tile de-duplication, collapse delay, and idempotent cleanup ownership.

- [ ] **Step 2: Run focused test to verify failure**

Run: `./gradlew test --tests com.smarthorde.arcade.TntRunRulesTest --no-daemon` (Windows: `gradlew.bat test --tests com.smarthorde.arcade.TntRunRulesTest --no-daemon`).
Expected: tests fail because mode contract/rules are absent.

- [ ] **Step 3: Implement mode contract and TNT Run state**

Implement server-tick state only. Floor removal is scheduled per player tile with a unique session ID; a tile cannot be queued or removed twice. No TNT entity or explosion is created. At timeout, multiple survivors produce draw/refund; one survivor produces win.

- [ ] **Step 4: Add bots and spectators for the solo slice**

Spawn 3 visibly modeled, session-owned bots with bounded navigation on existing floor tiles. Bots cannot fly, teleport, break arbitrary blocks or leave the arena bounds. Spectators are placed in adventure/spectator-safe stands and cannot attack, place, break, pick up or trigger arena mechanisms.

- [ ] **Step 5: Implement reset and terminal state routing**

On win/loss/draw/cancel, stop mode ticks, remove only session-owned bots, reset only the session-owned floor, restore the player's profile and resolve the escrow exactly once. Re-entry is refused until reset/restore finishes.

- [ ] **Step 6: Run tests and build**

Run the focused TNT Run test and `gradlew.bat build --no-daemon`.
Expected: tests pass and compile succeeds.

## Task 7: End-to-end verification and first-slice handoff

**Files:**
- Modify: `src/test/java/com/smarthorde/arcade/ArcadeSessionLifecycleTest.java`
- Modify: `src/test/java/com/smarthorde/arcade/TntRunRulesTest.java`
- Create: `docs/superpowers/plans/arcade-foundation-test-matrix.md` only if test output needs a persistent operator checklist; otherwise no extra file.

- [ ] **Step 1: Add crash-point recovery tests**

Simulate reload after `WAGER_RESERVED`, `RUNNING`, `RESULT_RECORDED`, `PROFILE_RESTORED`, and before/after payout acknowledgement. Assert each scenario restores the correct inventory and produces no duplicate refund/prize.

- [ ] **Step 2: Run all arcade unit tests**

Run: `gradlew.bat test --no-daemon`.
Expected: all arcade tests pass.

- [ ] **Step 3: Build the mod**

Run: `gradlew.bat build --no-daemon`.
Expected: Gradle exits 0 and produces the versioned jar.

- [ ] **Step 4: Manual single-player and dedicated-server matrix**

Verify from both Fun and Full: open menu, cancel before start, confirm stake, win, lose, draw, die, run `/hub`, run `/mode`, disconnect before/after start, fill inventory before payout, stop/restart server during each durable stage. Confirm Hub/world blocks remain untouched, no arcade inventory enters Fun/Full, and repeated reconnect cannot duplicate prizes.

- [ ] **Step 5: Stop at first-slice boundary**

Do not implement the remaining full circular ~200-block plaza, group invitations/PvP spectator assignment, extra AI difficulty levels, pig race, siege economy/bosses, ModMenu/config UI, broad tooltip coverage, audio, spider wall, passenger seats, or mobile-base migration in this plan. Each is a separate testable plan against the approved spec.

## Subsequent independent plans

Create separate plans after this slice is reviewed: (1) circular Hub plaza, group invites, PvP queue and spectator flow; (2) pig race; (3) AI duel; (4) co-op Arena Siege/shop/bosses; (5) config and ModMenu; (6) tooltip coverage; (7) sticky spider wall; (8) two-seat glider and mech gunner; (9) mobile-base compatibility/removal; (10) original symbiote audio.
