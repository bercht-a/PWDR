package app.pwdr.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AvatarTest {
    @Test
    fun unknownOrMissingKeyFallsBackToCarver() {
        assertEquals(Avatar.SKIER, Avatar.of(null))
        assertEquals(Avatar.SKIER, Avatar.of("drache"))
        assertEquals(Avatar.YETI, Avatar.of("yeti"))
    }

    @Test
    fun imageNameIsStableAndSafe() {
        assertEquals("avatar-boarder-ff5a5f", Avatar.imageName("boarder", "#FF5A5F"))
        assertEquals("avatar-skier-4cc9f0", Avatar.imageName(null, "kaputt"))
    }

    @Test
    fun keysMatchTheBackendCheck() {
        // Die Liste im Server (0009_profile_avatar.sql) muss alle Figuren der App erlauben.
        val sql = File("../backend/supabase/migrations/0009_profile_avatar.sql").readText()
        Avatar.entries.forEach { assertTrue("${it.key} fehlt in 0009_profile_avatar.sql", sql.contains("'${it.key}'")) }
    }
}
