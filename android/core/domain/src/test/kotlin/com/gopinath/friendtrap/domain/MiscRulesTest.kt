package com.gopinath.friendtrap.domain

import com.gopinath.friendtrap.domain.model.Streak
import com.gopinath.friendtrap.domain.rules.QuizLink
import com.gopinath.friendtrap.domain.rules.ShareLinks
import com.gopinath.friendtrap.domain.rules.StreakCalculator
import com.gopinath.friendtrap.domain.rules.UsernameRules
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class MiscRulesTest {
    private val d = LocalDate.of(2026, 12, 8)

    @Test fun `streak grows on consecutive days and resets after a gap`() {
        var s = StreakCalculator.onActivity(Streak(), d)
        assertEquals(1, s.current)
        s = StreakCalculator.onActivity(s, d); assertEquals(1, s.current)
        s = StreakCalculator.onActivity(s, d.plusDays(1)); assertEquals(2, s.current)
        s = StreakCalculator.onActivity(s, d.plusDays(4)); assertEquals(1, s.current); assertEquals(2, s.best)
        assertEquals(1, StreakCalculator.visible(s, d.plusDays(5)))
        assertEquals(0, StreakCalculator.visible(s, d.plusDays(6)))
    }

    @Test fun `usernames`() {
        assertNull(UsernameRules.problem("gopi_t"))
        assertNull(UsernameRules.problem("@Gopi.T"))
        assertNotNull(UsernameRules.problem("ab"))
        assertNotNull(UsernameRules.problem("_gopi"))
        assertNotNull(UsernameRules.problem("go pi"))
        assertNotNull(UsernameRules.problem("admin"))
        assertNotNull(UsernameRules.problem("a".repeat(21)))
    }

    @Test fun `quiz links round trip`() {
        val url = ShareLinks.quizUrl("friendtrap.web.app", "abcd2345", accessKey = "K1", ref = "u1", vs = "q_u2")
        assertEquals("https://friendtrap.web.app/q/abcd2345?k=K1&ref=u1&vs=q_u2", url)
        assertEquals(QuizLink("abcd2345", "K1", "u1", "q_u2"), ShareLinks.parse(url))
        assertEquals(QuizLink("abcd2345", null, null, null), ShareLinks.parse("https://x.web.app/q/abcd2345"))
        assertNull(ShareLinks.parse("https://x.web.app/explore"))
    }

    @Test fun `share messages`() {
        assertTrue(ShareLinks.inviteMessage("U").startsWith("Think you know me? 😏"))
        assertTrue(ShareLinks.inviteMessage("U").endsWith("Take the challenge:\nU"))
        assertTrue(ShareLinks.resultMessage(90, "Gopi", "U").startsWith("I scored 90% on Gopi's FriendTrap!"))
        assertTrue(ShareLinks.resultMessage(100, "Gopi", "U").startsWith("Apparently, I'm Gopi's Ultimate BFF!"))
    }
}
