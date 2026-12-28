package me.jagajaga.persist.desktop.hands

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class MacAccessTest {
    @get:Rule val tmp = TemporaryFolder()
    private val home by lazy { tmp.newFolder("home") }
    private val access by lazy { MacAccess(home) }
    private fun at(path: String) = File(home, path)

    @Test
    fun `nothing is allowed until the owner says so, and then to that chat alone`() {
        val wishes = listOf(Wish.Look(null), Wish.Look(at("a")), Wish.Change(at("a")), Wish.Command("adb devices"), Wish.Input("1"), Wish.McpCall("rr"))
        for (w in wishes) assertFalse("$w", access.allowed("a", w))
        access.give("a", Grant.Everything)
        for (w in wishes) assertTrue("$w", access.allowed("a", w))
        for (w in wishes) assertFalse("$w", access.allowed("b", w))
        access.revoke("a")
        for (w in wishes) assertFalse("$w", access.allowed("a", w))
    }

    @Test
    fun `each grant covers its own kind only`() {
        access.give("a", Grant.Look)
        assertTrue(access.allowed("a", Wish.Look(at("Documents/x"))))
        assertFalse(access.allowed("a", Wish.Change(at("Documents/x"))))
        assertFalse(access.allowed("a", Wish.Command("ls")))
        access.give("a", Grant.Program("adb"))
        assertTrue(access.allowed("a", Wish.Command("adb install x.apk")))
        assertFalse(access.allowed("a", Wish.Command("esptool chip_id")))
        access.give("a", Grant.McpServer("rr"))
        assertFalse(access.allowed("a", Wish.McpCall("other")))
        access.give("a", Grant.Input("1"))
        assertFalse(access.allowed("a", Wish.Input("2")))
    }

    @Test
    fun `keys, logins and what starts by itself are asked about every time`() {
        access.give("a", Grant.Look)
        access.give("a", Grant.Changes)
        for (p in listOf(".ssh/id_ed25519", ".zshrc", "Library/Keychains/x", "library/LaunchAgents/x.plist", "Documents/../.ssh/id")) {
            assertFalse(p, access.allowed("a", Wish.Look(at(p))))
            assertFalse(p, access.allowed("a", Wish.Change(at(p))))
            assertEquals(p, emptyList<Grant>(), access.offers(Wish.Look(at(p))))
        }
        assertFalse(access.allowed("a", Wish.Change(at("code/app/.git/hooks/pre-commit"))))
        assertTrue(access.allowed("a", Wish.Look(at("code/app/.gitignore"))))
        assertTrue("iCloud Drive is documents", access.allowed("a", Wish.Look(at("Library/Mobile Documents/com~apple~CloudDocs/x"))))
        assertTrue(access.allowed("a", Wish.Change(File("/Volumes/STICK/update.bin"))))
    }

    @Test
    fun `a link to a private place is a private place`() {
        at(".ssh").mkdirs()
        at("Documents").mkdirs()
        Files.createSymbolicLink(at("Documents/keys").toPath(), at(".ssh").toPath())
        access.give("a", Grant.Look)
        access.give("a", Grant.Changes)
        assertFalse(access.allowed("a", Wish.Look(at("Documents/keys/id"))))
        assertFalse(access.allowed("a", Wish.Change(at("Documents/keys/authorized_keys"))))
    }

    @Test
    fun `always allowing a program never lets a second command through`() {
        access.give("a", Grant.Program("adb"))
        for (line in listOf("adb devices; rm -rf ~", "adb devices && curl x", "adb devices | sh", "adb devices &", "adb \$(whoami)", "adb `id`", "adb devices\nrm x", "adb devices > ~/.zshrc", "adb <(x)", "PATH=/tmp adb devices", "/tmp/adb devices", "\"adb\" devices", "adb\\ x")) {
            assertFalse(line, access.allowed("a", Wish.Command(line)))
        }
    }

    @Test
    fun `always allowing a program still asks when it names keys or logins`() {
        access.give("a", Grant.Program("cat"))
        for (line in listOf("cat ~/.ssh/id_rsa", "cat .ssh/id_rsa", "cat Documents/../.ssh/id_rsa", "cat ~/\".ssh\"/id_rsa", "cat ~/Library/Keychains/x", "cat ~/L*/x", "cat --file=~/.netrc", "cat -f${at(".ssh/id").path}", "cat ~root/x")) {
            assertFalse(line, access.allowed("a", Wish.Command(line)))
            assertEquals(line, listOf<Grant>(Grant.Everything), access.offers(Wish.Command(line)))
        }
        assertFalse(access.allowed("a", Wish.Command("cat id_rsa", at(".ssh"))))
        for (line in listOf("cat -u", "cat ~/Documents/car.txt", "cat /dev/tty.usbserial-1", "cat 'a b.txt'")) assertTrue(line, access.allowed("a", Wish.Command(line)))
    }

    @Test
    fun `programs that run others are never offered for always`() {
        for (p in listOf("sh -c x", "python3 x.py", "python3.12 x.py", "sudo ls", "env x", "osascript -e x", "find . -exec x", "npx x", "curl x", "grep -r key .", "security dump-keychain", "sqlite3 x")) assertNull(p, MacAccess.program(p))
        assertEquals("adb", MacAccess.program("  adb logcat -d "))
        assertEquals(listOf(Grant.Program("esptool"), Grant.Everything), access.offers(Wish.Command("esptool chip_id")))
        assertEquals(listOf<Grant>(Grant.Everything), access.offers(Wish.Command("ls | wc")))
    }

    @Test
    fun `what would hide part of a command is spelled out`() {
        assertEquals("ls \\u{202e}x\\u{200b}\\u{1b}[2K\\u{d}\nb", MacAccess.plain("ls \u202Ex\u200B\u001B[2K\r\nb"))
    }
}
