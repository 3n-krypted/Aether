package dev.aether.app

import dev.aether.app.ui.AetherEngineLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AetherEngineLinksTest {

    @Test
    fun linksAndPrompt_matchCanonicalAetherEngineContract() {
        assertEquals("https://github.com/3n-krypted/Aether-Engine", AetherEngineLinks.REPO_URL)
        assertEquals("git clone https://github.com/3n-krypted/Aether-Engine.git", AetherEngineLinks.CLONE_COMMAND)
        assertTrue(AetherEngineLinks.AI_STARTER_PROMPT.contains(AetherEngineLinks.REPO_URL))
        assertTrue(AetherEngineLinks.AI_STARTER_PROMPT.contains("AGENTS.md"))
        assertTrue(AetherEngineLinks.AI_STARTER_PROMPT.contains("docs/AETHER_WIDGETS.md"))
    }
}
