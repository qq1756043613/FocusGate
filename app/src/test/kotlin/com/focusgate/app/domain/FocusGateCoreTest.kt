package com.focusgate.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusGateCoreTest {

    @Test
    fun purposeValidator_rejectsShortAndGibberishInputs() {
        val invalidCases = listOf(
            "",
            "   ",
            "看视频",
            "123",
            "!!!???",
            "1111",
            "aaaa",
            "哈哈哈哈",
            "121212",
            "12345",
            "qwerty",
            "asdfg",
            "随便看看"
        )
        for (input in invalidCases) {
            val res = PurposeValidator.validate(input)
            assertTrue("Expected invalid for '$input'", res is PurposeValidationResult.Invalid)
        }
    }

    @Test
    fun purposeValidator_acceptsGenuineSpecificPurposes() {
        val validCases = listOf(
            "搜索番茄炒蛋做法",
            "查看周末杭州攻略",
            "回复朋友发的小红书链接",
            "查 Kotlin Compose 动画示例"
        )
        for (input in validCases) {
            val res = PurposeValidator.validate(input)
            assertTrue("Expected valid for '$input'", res is PurposeValidationResult.Valid)
        }
    }

    @Test
    fun stateCalculator_clampsDurationAndResistsWallClockCheatInSameBoot() {
        val baseApp = ManagedApp(
            packageName = "com.xingin.xhs",
            appName = "小红书",
            maxSessionMinutes = 15,
            cooldownMinutes = 60
        )
        val t0 = ClockSnapshot(wallMs = 1_000_000L, elapsedRealtimeMs = 10_000L, bootCount = 7)
        val active = GateStateCalculator.startSession(baseApp, "搜索装修清单", durationMinutes = 90, clock = t0)

        assertEquals(AppGateState.ACTIVE, active.state)
        assertEquals(15, active.activeDurationMinutes)
        assertFalse(GateStateCalculator.canEditOrRemove(active))
        assertTrue(GateStateCalculator.shouldProtectSystemSettings(listOf(active)))

        // User moves wall clock forward by 2 hours, but monotonic elapsedRealtime only moved 1 minute
        val cheatedClock = ClockSnapshot(
            wallMs = t0.wallMs + 2 * 60 * 60_000L,
            elapsedRealtimeMs = t0.elapsedRealtimeMs + 60_000L,
            bootCount = 7
        )
        val remActive = GateStateCalculator.remainingActiveMs(active, cheatedClock)
        assertEquals(14 * 60_000L, remActive)

        // When monotonic clock passes 15 minutes, app transitions to 60 min cooldown
        val expiredClock = ClockSnapshot(
            wallMs = t0.wallMs + 15 * 60_000L,
            elapsedRealtimeMs = t0.elapsedRealtimeMs + 15 * 60_000L,
            bootCount = 7
        )
        val outcome = GateStateCalculator.reconcile(active, expiredClock)
        assertTrue(outcome.changed)
        assertEquals(AppGateState.COOLDOWN, outcome.updatedApp.state)
        assertNotNull(outcome.completedSession)
        assertEquals(SessionEndReason.TIME_UP, outcome.completedSession!!.endReason)
        assertEquals(60 * 60_000L, GateStateCalculator.remainingCooldownMs(outcome.updatedApp, expiredClock))

        // Wall-clock cheat during cooldown still cannot unlock!
        val cooldownCheatClock = ClockSnapshot(
            wallMs = expiredClock.wallMs + 5 * 60 * 60_000L,
            elapsedRealtimeMs = expiredClock.elapsedRealtimeMs + 10 * 60_000L,
            bootCount = 7
        )
        assertEquals(50 * 60_000L, GateStateCalculator.remainingCooldownMs(outcome.updatedApp, cooldownCheatClock))
    }

    @Test
    fun stateCalculator_survivesRebootAndEarlyFinish() {
        val baseApp = ManagedApp(
            packageName = "com.ss.android.ugc.aweme",
            appName = "抖音",
            maxSessionMinutes = 10,
            cooldownMinutes = 60
        )
        val t0 = ClockSnapshot(wallMs = 10_000_000L, elapsedRealtimeMs = 50_000L, bootCount = 3)
        val active = GateStateCalculator.startSession(baseApp, "查一条吉他教程", durationMinutes = 5, clock = t0)

        // Finish early at 90 seconds
        val tEarly = ClockSnapshot(wallMs = t0.wallMs + 90_000L, elapsedRealtimeMs = t0.elapsedRealtimeMs + 90_000L, bootCount = 3)
        val (cooldownApp, record) = GateStateCalculator.finishSessionEarly(active, tEarly)!!
        assertEquals(AppGateState.COOLDOWN, cooldownApp.state)
        assertEquals(SessionEndReason.EARLY_FINISH, record.endReason)
        assertEquals(90L, record.actualDurationSeconds)

        // Reboot phone 20 minutes later (bootCount increments to 4, elapsedRealtime resets to 5000ms)
        val afterReboot = ClockSnapshot(
            wallMs = tEarly.wallMs + 20 * 60_000L,
            elapsedRealtimeMs = 5_000L,
            bootCount = 4
        )
        val reanchored = GateStateCalculator.reconcile(cooldownApp, afterReboot)
        assertTrue(reanchored.changed)
        assertEquals(AppGateState.COOLDOWN, reanchored.updatedApp.state)
        assertEquals(4, reanchored.updatedApp.anchorBootCount)
        assertEquals(40 * 60_000L, GateStateCalculator.remainingCooldownMs(reanchored.updatedApp, afterReboot))

        // After remaining 40 minutes pass, returns to IDLE and becomes editable again
        val afterCooldown = ClockSnapshot(
            wallMs = afterReboot.wallMs + 40 * 60_000L,
            elapsedRealtimeMs = afterReboot.elapsedRealtimeMs + 40 * 60_000L,
            bootCount = 4
        )
        val unlocked = GateStateCalculator.reconcile(reanchored.updatedApp, afterCooldown)
        assertEquals(AppGateState.IDLE, unlocked.updatedApp.state)
        assertTrue(GateStateCalculator.canEditOrRemove(unlocked.updatedApp))
        assertFalse(GateStateCalculator.shouldProtectSystemSettings(listOf(unlocked.updatedApp)))
    }

    @Test
    fun reviewExporter_producesValidBomCsvAndMarkdown() {
        val session = UsageSessionRecord(
            id = 1L,
            packageName = "com.xingin.xhs",
            appName = "小红书",
            purpose = "查番茄炒蛋,带引号\"测试\"",
            requestedMinutes = 5,
            actualDurationSeconds = 180L,
            startWallMs = 1_700_000_000_000L,
            endWallMs = 1_700_000_180_000L,
            endReason = SessionEndReason.EARLY_FINISH
        )
        val blocked = BlockedAttemptRecord(
            id = 2L,
            packageName = "com.xingin.xhs",
            appName = "小红书",
            timestampWallMs = 1_700_001_000_000L,
            remainingCooldownMs = 45 * 60_000L,
            lastPurpose = session.purpose
        )
        val snapshot = ReviewSnapshot(
            rangeLabel = "近 7 天",
            sessions = listOf(session),
            blockedAttempts = listOf(blocked),
            summary = ReviewSummary(
                totalSessions = 1,
                totalActualSeconds = 180L,
                totalRequestedMinutes = 5,
                earlyFinishCount = 1,
                totalBlockedAttempts = 1,
                perAppBreakdown = listOf(
                    AppReviewBreakdown("com.xingin.xhs", "小红书", 1, 180L, 5, 1, 1)
                )
            )
        )

        val csv = ReviewExporter.toCsv(snapshot)
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"查番茄炒蛋,带引号\"\"测试\"\"\""))
        assertTrue(csv.contains("冷却/宵禁拦截"))

        val md = ReviewExporter.toMarkdown(snapshot, exportedAtMs = 1_700_002_000_000L)
        assertTrue(md.contains("# 念止 FocusGate"))
        assertTrue(md.contains("小红书"))
        assertTrue(md.contains("冷却/宵禁拦截 | 1 次"))
    }

    @Test
    fun groupLinkedCooldown_propagatesOnlyToSameGroupSiblings() {
        val t0 = ClockSnapshot(wallMs = 5_000_000L, elapsedRealtimeMs = 20_000L, bootCount = 2)
        val douyin = ManagedApp("com.ss.android.ugc.aweme", "抖音", groupId = "短视频", cooldownMinutes = 60)
        val xhs = ManagedApp("com.xingin.xhs", "小红书", groupId = "短视频", cooldownMinutes = 60)
        val weibo = ManagedApp("com.sina.weibo", "微博", groupId = null, cooldownMinutes = 60)

        val activeDouyin = GateStateCalculator.startSession(douyin, "查一条教程视频", 5, t0)
        val tEnd = ClockSnapshot(wallMs = t0.wallMs + 5 * 60_000L, elapsedRealtimeMs = t0.elapsedRealtimeMs + 5 * 60_000L, bootCount = 2)
        val cooledDouyin = GateStateCalculator.reconcile(activeDouyin, tEnd).updatedApp
        assertEquals(AppGateState.COOLDOWN, cooledDouyin.state)

        val linkedXhs = GateStateCalculator.applyGroupLinkedCooldown(xhs, cooledDouyin, tEnd)
        assertNotNull(linkedXhs)
        assertEquals(AppGateState.COOLDOWN, linkedXhs!!.state)
        assertEquals(60 * 60_000L, GateStateCalculator.remainingCooldownMs(linkedXhs, tEnd))

        val linkedWeibo = GateStateCalculator.applyGroupLinkedCooldown(weibo, cooledDouyin, tEnd)
        assertEquals(null, linkedWeibo)
    }

    @Test
    fun curfewSchedule_handlesMidnightWrapAndSettingsProtection() {
        val nightCurfew = CurfewConfig(enabled = true, startMinuteOfDay = 23 * 60 + 30, endMinuteOfDay = 7 * 60)
        assertTrue(GateStateCalculator.isCurfewActiveAt(nightCurfew, 23 * 60 + 30))
        assertTrue(GateStateCalculator.isCurfewActiveAt(nightCurfew, 0 * 60 + 45))
        assertTrue(GateStateCalculator.isCurfewActiveAt(nightCurfew, 6 * 60 + 59))
        assertFalse(GateStateCalculator.isCurfewActiveAt(nightCurfew, 7 * 60))
        assertFalse(GateStateCalculator.isCurfewActiveAt(nightCurfew, 18 * 60))

        val dayCurfew = CurfewConfig(enabled = true, startMinuteOfDay = 13 * 60, endMinuteOfDay = 14 * 60)
        assertTrue(GateStateCalculator.isCurfewActiveAt(dayCurfew, 13 * 60 + 15))
        assertFalse(GateStateCalculator.isCurfewActiveAt(dayCurfew, 14 * 60))

        assertTrue(GateStateCalculator.shouldProtectSystemSettings(emptyList(), curfewActiveNow = true))
        assertFalse(GateStateCalculator.shouldProtectSystemSettings(emptyList(), curfewActiveNow = false))
    }
}
