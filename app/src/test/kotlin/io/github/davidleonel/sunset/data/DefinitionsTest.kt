package io.github.davidleonel.sunset.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefinitionsTest {
    @After
    fun tearDown() {
        TestDefinitions.install()
    }

    private fun parse(emulators: String? = null, platforms: String? = null) = Definitions.parse(
        TestDefinitions.emulators,
        TestDefinitions.platforms,
        emulators?.let { Definitions.UserFile("/storage/emulated/0/Sunset/emulators.json", it) },
        platforms?.let { Definitions.UserFile("/storage/emulated/0/Sunset/platforms.json", it) },
    )

    @Test
    fun builtInFilesAreComplete() {
        val parsed = TestDefinitions.install()
        assertEquals(emptyList<String>(), parsed.state.problems)
        assertEquals(51, parsed.emulators.size)
        // 30 systems from the file (Banana Native among them), then Peanuts Native and Recompa.
        assertEquals(32, Platforms.all.size)
        assertEquals(listOf(PeanutsNative.PLATFORM_ID, Recompa.PLATFORM_ID), Platforms.all.takeLast(2).map { it.id })
        assertEquals(225, Platforms.byId(PeanutsNative.PLATFORM_ID)?.screenScraperId)
        assertEquals(57, Platforms.byId("psx")?.screenScraperId)
        assertEquals("psx", Platforms.byFolder("PS1")?.id)
        // Every system's emulators exist.
        Platforms.all.forEach { platform -> platform.emulators.forEach { assertNotNull("${platform.id}: $it", Emulators.byId(it)) } }
    }

    @Test
    fun readsLaunchDetails() {
        TestDefinitions.install()
        val duckStation = Emulators.byId("duckstation")!!
        assertNull(duckStation.launch.action)
        assertEquals(listOf("bootPath" to "{safuri}"), duckStation.launch.extras)
        assertEquals(listOf("resumeState" to false), duckStation.launch.boolExtras)
        val dolphin = Emulators.byId("dolphin")!!
        assertEquals("android.intent.action.MAIN", dolphin.launch.action)
        assertEquals(listOf("android.intent.category.LEANBACK_LAUNCHER"), dolphin.launch.categories)
        val aps3e = Emulators.byId("aps3e")!!
        assertEquals(listOf("game_dir" to "{path}"), aps3e.launchFor("ps3", isFolder = true).extras.toList())
        assertEquals("game_dir", aps3e.launchFor("ps3", isFolder = false).extras.single().first)
        assertEquals(listOf("iso_uri" to "{safuri}"), aps3e.launchFor("iso", isFolder = false).extras)
        assertEquals(setOf("steam", "epic", "gog", "amazon", "pcgame"), Emulators.byId("gamenative")!!.accepts)
        assertEquals(listOf("kr.co.iefriends.pcsx2.MainActivity"), Emulators.byId("armsx2play")!!.oldActivities)
        assertEquals(setOf("ps3"), Platforms.byId("ps3")!!.folderGames)
    }

    @Test
    fun aPlayersFileChangesOnlyWhatItGives() {
        val parsed = parse(
            emulators = """
                { "emulators": [
                  { "id": "duckstation", "activity": "com.github.stenzek.duckstation.OtherActivity" },
                  { "id": "mynew", "name": "My Emulator", "package": "com.example.emu", "activity": "com.example.emu.Main",
                    "launch": { "action": "android.intent.action.VIEW", "data": "{safuri}" } }
                ] }
            """.trimIndent(),
            platforms = """{ "platforms": [ { "id": "psx", "emulators": ["mynew", "duckstation"] } ] }""",
        )
        Definitions.install(parsed)
        assertEquals(emptyList<String>(), parsed.state.problems)
        assertEquals(listOf("/storage/emulated/0/Sunset/emulators.json", "/storage/emulated/0/Sunset/platforms.json"), parsed.state.userFiles)
        val duckStation = Emulators.byId("duckstation")!!
        assertEquals("com.github.stenzek.duckstation.OtherActivity", duckStation.activity)
        // What it didn't give stays.
        assertEquals("DuckStation", duckStation.name)
        assertEquals(listOf("bootPath" to "{safuri}"), duckStation.launch.extras)
        assertEquals("android.intent.action.VIEW", Emulators.byId("mynew")!!.launch.action)
        assertEquals(52, Emulators.all.size)
        val psx = Platforms.byId("psx")!!
        assertEquals(listOf("mynew", "duckstation"), psx.emulators)
        assertEquals("PlayStation", psx.name)
        assertTrue("cue" in psx.extensions)
    }

    @Test
    fun aBrokenFileIsLeftOutAndSaysWhy() {
        val parsed = parse(emulators = "{ not json")
        assertEquals(51, parsed.emulators.size)
        assertEquals(emptyList<String>(), parsed.state.userFiles)
        assertTrue(parsed.state.problems.single(), parsed.state.problems.single().startsWith("emulators.json isn't used"))
    }

    @Test
    fun wrongEntriesAreLeftOutAndSaid() {
        val parsed = parse(
            emulators = """{ "emulators": [ { "name": "No id" }, { "id": "half", "name": "Half" }, { "id": "typo", "name": "T", "package": "p", "activity": "a", "lauch": {} } ] }""",
            platforms = """{ "platforms": [ { "id": "gba", "emulators": ["retroarch64", "nothere"] } ] }""",
        )
        val problems = parsed.state.problems
        assertTrue(problems.toString(), problems.any { "without an \"id\"" in it })
        assertTrue(problems.toString(), problems.any { it.startsWith("Emulator \"half\" is left out") })
        assertTrue(problems.toString(), problems.any { it.startsWith("Emulator \"typo\" is left out") })
        assertTrue(problems.toString(), problems.any { "no emulator called \"nothere\"" in it })
        assertFalse(parsed.emulators.any { it.id == "half" || it.id == "typo" })
        assertEquals(listOf("retroarch64"), parsed.platforms.first { it.id == "gba" }.emulators)
    }

    @Test
    fun aWrongChangeKeepsTheBuiltInEntry() {
        val parsed = parse(
            emulators = """{ "emulators": [ { "id": "duckstation", "actvity": "com.example.Typo" } ] }""",
            platforms = """{ "platforms": [ { "id": "psx", "extensions": "cue" } ] }""",
        )
        val problems = parsed.state.problems
        assertTrue(problems.toString(), problems.any { it.startsWith("Emulator \"duckstation\" stays as built in") })
        assertTrue(problems.toString(), problems.any { it.startsWith("System \"psx\" stays as built in") })
        assertEquals(51, parsed.emulators.size)
        assertEquals("com.github.stenzek.duckstation.EmulationActivity", parsed.emulators.first { it.id == "duckstation" }.activity)
        assertTrue("chd" in parsed.platforms.first { it.id == "psx" }.extensions)
    }
}
