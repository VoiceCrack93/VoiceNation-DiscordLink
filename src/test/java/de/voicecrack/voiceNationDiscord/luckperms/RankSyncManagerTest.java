package de.voicecrack.voiceNationDiscord.luckperms;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RankSyncManagerTest {
    @Test
    void replacesOldRankRolesAndEnsuresVerifiedRoleIsPresent() {
        RankSyncManager.RoleChanges changes = RankSyncManager.calculateRoleChanges(
                Set.of("old-rank"),
                Set.of("old-rank", "new-rank"),
                Set.of("new-rank"),
                "verified");

        assertEquals(Set.of("new-rank", "verified"), changes.toAdd());
        assertEquals(Set.of("old-rank"), changes.toRemove());
    }

    @Test
    void neverRemovesVerifiedRoleDuringRankSynchronization() {
        RankSyncManager.RoleChanges changes = RankSyncManager.calculateRoleChanges(
                Set.of("old-rank", "verified"),
                Set.of("old-rank", "verified"),
                Set.of(),
                "verified");

        assertEquals(Set.of(), changes.toAdd());
        assertEquals(Set.of("old-rank"), changes.toRemove());
    }
}
