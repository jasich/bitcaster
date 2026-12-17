package dev.projectx.arcade

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArcadeTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun phoneTargetsFitAndStaySeparate() {
        for ((w, h) in listOf(320 to 568, 360 to 640, 360 to 800, 384 to 854, 412 to 915, 480 to 960, 768 to 1024)) {
            for (wide in listOf(false, true)) {
                val safe = if (wide) Box(36f, 24f, h - 60f, w - 44f) else Box(0f, 36f, w.toFloat(), h - 68f)
                val layout = checkBounds(safe)
                assertTrue(layout.pad.w >= 150f - .01f || safe.h < 290)
                assertTrue(layout.a.w >= 64f - .01f || safe.h < 290)
                assertTrue(layout.b.w == layout.a.w)
                assertTrue(layout.select.y > layout.pad.bottom)
                assertTrue(layout.start.y > layout.b.bottom)
                assertEquals(safe.cx, layout.screen.cx, .01f)
                if (wide) assertEquals(safe.h - 32f, layout.bezel.h, .01f)
            }
        }
    }

    @Test fun faceButtonsFollowTheSystemInBothOrientations() {
        for (safe in listOf(Box(0f, 0f, 390f, 850f), Box(0f, 0f, 850f, 390f))) {
            val nes = PadLayout.fit(safe, Console.NES.aspect, buttonRise = Console.NES.buttonRise)
            val gb = PadLayout.fit(safe, Console.GAME_BOY.aspect, buttonRise = Console.GAME_BOY.buttonRise)
            assertEquals(nes.a.cy, nes.b.cy, .01f)
            assertTrue(gb.a.cy < gb.b.cy)
        }
    }

    @Test fun resizingAndSplitScreen() {
        for (w in 220..1000 step 23) for (h in 200..1024 step 31) for (aspect in listOf(4f / 3, 10f / 9)) {
            checkBounds(Box(19f, 7f, w.toFloat(), h.toFloat()), aspect)
        }
    }

    @Test fun portraitScreenHugsTheGameAndRowsAreEven() {
        val safe = Box(0f, 40f, 412f, 915f - 88f)
        for (aspect in listOf(4f / 3, 10f / 9)) {
            val l = checkBounds(safe, aspect, top = 45f)
            assertEquals(aspect, l.screen.w / l.screen.h, .01f)
            assertTrue(l.screen.w >= 380f - .01f)
            assertTrue(l.bezel.y >= 45f)
            assertEquals(28f, l.menu.y - l.pad.bottom, .01f)
            assertEquals(l.select.cx, l.pad.cx, .01f)
            assertEquals(l.menu.cx, safe.cx, .01f)
        }
    }

    @Test fun landscapeScreenFillsTheHeightAndColumnsMirror() {
        val window = Box(0f, 0f, 923f, 411f)
        val l = checkBounds(Box(52f, 52f, 923f - 52f, 411f - 52f - 24f), window = window)
        // Never wider than the picture; on this phone the columns cap it just short of 4:3.
        assertTrue(l.screen.w / l.screen.h <= 4f / 3 + .01f)
        assertTrue(l.screen.w >= 440f)
        assertEquals(14f, l.bezel.y, .01f)
        assertEquals(window.bottom - 14f, l.bezel.bottom, .01f)
        assertTrue(l.screen.h >= 340f)
        assertTrue(l.pad.w >= 150f)
        assertEquals(l.pad.cx, l.select.cx, .01f)
        assertEquals(l.menu.cx, l.start.cx, .01f)
        assertEquals(l.pad.cx - l.bezel.x, l.bezel.right - l.start.cx, .01f)
    }

    private fun checkBounds(safe: Box, aspect: Float = 4f / 3, top: Float = 0f, window: Box? = null): PadLayout {
        val layout = PadLayout.fit(safe, aspect, top, window, if (aspect == Console.GAME_BOY.aspect) Console.GAME_BOY.buttonRise else 0f)
        val targets = layout.controls + layout.screen
        for ((index, a) in targets.withIndex()) {
            // Touch targets keep 16dp from the edges. The screen may come within 8dp.
            val m = if (a === layout.screen) 7.99f else 15.99f
            // In landscape the screen may also use the window's height above and below the safe area.
            val tall = a === layout.screen && window != null && layout.wide
            assertTrue("$safe $a", a.w > 0 && a.h > 0 && a.x >= safe.x + m && a.right <= safe.right - m &&
                (if (tall) a.y >= window!!.y + 14 && a.bottom <= window.bottom - 14
                    else a.y >= safe.y + m && a.bottom <= safe.bottom - m))
            for (b in targets.drop(index + 1)) {
                assertTrue("$safe $a and $b", a.right <= b.x || b.right <= a.x || a.bottom <= b.y || b.bottom <= a.y)
            }
        }
        return layout
    }

    @Test fun fullNameAndConsoleIdentifySaves() {
        assertEquals("NES-Tetris.nes", saveKey(File("Tetris.nes")))
        assertEquals("GAME_BOY-Tetris.gb", saveKey(File("Tetris.gb")))
        assertNotEquals(saveKey(File("Tetris.gbc")), saveKey(File("Tetris.gb")))
        assertTrue(saveKey(File("水".repeat(80) + ".gb")).toByteArray().size < 240)
    }

    @Test fun migrateBothGamesOnceAndDeleteOnlyOne() {
        val root = temp.newFolder()
        val games = listOf(temp.newFile("Tetris.gb"), temp.newFile("Tetris.nes"))
        val gb = GameFiles(root, games.first())
        val nes = GameFiles(root, games.last())
        File(root, "Tetris.srm").writeText("battery")
        File(root, "Tetris.state").writeText("progress")
        gb.migrate(games)
        assertEquals("progress", nes.quick.readText())
        assertEquals("battery", gb.sram.readText())
        nes.quick.writeText("new")
        nes.migrate(games)
        gb.auto.writeText("auto")
        gb.delete()
        assertFalse(gb.auto.exists() || gb.sram.exists() || gb.quick.exists() || gb.game.exists())
        assertEquals("new", nes.quick.readText())
        assertTrue(nes.game.exists())
    }

    @Test fun zipNamesAreFlattenedAndFiltered() {
        assertEquals("One.NES", importName("Games/One.NES"))
        assertEquals("Two.gbc", importName("..\\folder\\Two.gbc"))
        assertEquals("Three.gb", importName("../../Three.gb"))
        for (invalid in listOf("folder/", "._One.nes", ".gb", "readme.txt", "game.zip", "x\u0000.gb")) {
            assertNull(importName(invalid))
        }
    }
}
