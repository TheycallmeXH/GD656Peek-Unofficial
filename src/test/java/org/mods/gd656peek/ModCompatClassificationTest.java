package org.mods.gd656peek;

import org.junit.jupiter.api.Test;
import org.mods.gd656peek.compat.parcool.ParCoolCompat;

import static org.junit.jupiter.api.Assertions.*;

class ModCompatClassificationTest {

    @Test
    void parcoolActionNamesClassifyAccurately() {
        assertEquals(ParCoolCompat.ActionCategory.CRAWL, ParCoolCompat.classifyActionSimpleName("Crawl"));
        assertEquals(ParCoolCompat.ActionCategory.FAST_RUN, ParCoolCompat.classifyActionSimpleName("FastRun"));

        String[] blockingActions = {
            "Slide", "Dive", "Roll", "Dodge", "HorizontalWallRun", "VerticalWallRun",
            "WallSlide", "ClingToCliff", "ClimbUp", "ClimbPoles", "HangDown",
            "Vault", "CatLeap", "Flipping", "SkyDive", "FastSwim", "BreakfallReady"
        };
        for (String name : blockingActions) {
            assertEquals(
                ParCoolCompat.ActionCategory.BLOCKING_PARKOUR,
                ParCoolCompat.classifyActionSimpleName(name),
                "Expected BLOCKING_PARKOUR for " + name
            );
        }
        assertEquals(ParCoolCompat.ActionCategory.NONE, ParCoolCompat.classifyActionSimpleName("ChargeJump"));
    }

    @Test
    void landProneIsSeparatedFromWaterSwimmingAndParcoolSlide() {
        PeekRestrictions.Rules defaultRules = ServerConfig.Snapshot.defaults().toRules();

        // 1. TaCZ / 1-block land prone -> PRONE & ALLOWED
        PeekRestrictions.PlayerStateSnapshot landProne = new PeekRestrictions.PlayerStateSnapshot(
            false, false, false, true, false, false, true, false, false, false,
            true, false, ParCoolCompat.Snapshot.EMPTY
        );
        assertEquals(PeekRestrictions.PeekPosture.PRONE, PeekRestrictions.resolvePosture(landProne));
        assertEquals(PeekRestrictions.AccessDecision.ALLOWED, PeekRestrictions.evaluate(landProne, defaultRules));

        // 2. ParCool Crawl -> PRONE & ALLOWED
        PeekRestrictions.PlayerStateSnapshot parcoolCrawl = new PeekRestrictions.PlayerStateSnapshot(
            false, false, false, true, false, false, true, false, false, false,
            false, false, new ParCoolCompat.Snapshot(true, false, false)
        );
        assertEquals(PeekRestrictions.PeekPosture.PRONE, PeekRestrictions.resolvePosture(parcoolCrawl));
        assertEquals(PeekRestrictions.AccessDecision.ALLOWED, PeekRestrictions.evaluate(parcoolCrawl, defaultRules));

        // 3. Water swimming -> BLOCKED by default
        PeekRestrictions.PlayerStateSnapshot waterSwim = new PeekRestrictions.PlayerStateSnapshot(
            false, true, true, true, false, false, false, false, false, false,
            false, false, ParCoolCompat.Snapshot.EMPTY
        );
        assertEquals(PeekRestrictions.AccessDecision.BLOCKED, PeekRestrictions.evaluate(waterSwim, defaultRules));

        // 4. ParCool Slide (also sets swimPose=true on land!) -> BLOCKED under AUTO_PAUSE, NOT mistaken for prone!
        PeekRestrictions.PlayerStateSnapshot parcoolSlide = new PeekRestrictions.PlayerStateSnapshot(
            false, false, false, true, false, false, true, false, false, false,
            false, false, new ParCoolCompat.Snapshot(false, false, true)
        );
        assertFalse(parcoolSlide.isLandProne(), "Slide must NOT be treated as land prone");
        assertEquals(PeekRestrictions.AccessDecision.BLOCKED, PeekRestrictions.evaluate(parcoolSlide, defaultRules));

        // 5. Same ParCool Slide under VISUAL_ONLY -> returns VISUAL_ONLY
        PeekRestrictions.Rules visualOnlyRules = new PeekRestrictions.Rules(
            true, true, false,
            PeekRestrictions.SprintPeekBehavior.CANCEL_SPRINT,
            ParCoolCompat.ParCoolActionBehavior.VISUAL_ONLY,
            true, false, false
        );
        assertEquals(PeekRestrictions.AccessDecision.VISUAL_ONLY, PeekRestrictions.evaluate(parcoolSlide, visualOnlyRules));
    }

    @Test
    void sprintAndFlyingRulesBehaveProperly() {
        PeekRestrictions.Rules blockSprintRules = new PeekRestrictions.Rules(
            true, true, false,
            PeekRestrictions.SprintPeekBehavior.BLOCK_PEEK,
            ParCoolCompat.ParCoolActionBehavior.AUTO_PAUSE,
            true, false, false
        );

        // ParCool FastRun counts as effective sprint
        PeekRestrictions.PlayerStateSnapshot fastRun = new PeekRestrictions.PlayerStateSnapshot(
            false, false, false, false, false, false, true, false, false, false,
            false, false, new ParCoolCompat.Snapshot(false, true, false)
        );
        assertTrue(fastRun.isSprintingEffective());
        assertEquals(PeekRestrictions.AccessDecision.BLOCKED, PeekRestrictions.evaluate(fastRun, blockSprintRules));

        // Flying (Elytra or Gliders) blocked by default
        PeekRestrictions.PlayerStateSnapshot gliding = new PeekRestrictions.PlayerStateSnapshot(
            false, false, false, false, false, false, false, false, true, false,
            false, false, ParCoolCompat.Snapshot.EMPTY
        );
        assertEquals(PeekRestrictions.AccessDecision.BLOCKED, PeekRestrictions.evaluate(gliding, blockSprintRules));
    }
}
