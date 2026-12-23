package io.github.nexalloy.common

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class UpdateCheckerTest {

    @Test
    fun `parseSha256Digest validates prefix length and hex chars`() {
        val hex = "bffc017bb2d4f66470257c89203e941a1898ffecf5c79656475adb1aac1c710d"
        assertEquals(hex, parseSha256Digest("sha256:$hex"))
        assertEquals(hex, parseSha256Digest("SHA256:${hex.uppercase()}"))
        assertNull(parseSha256Digest("sha512:$hex"))
        assertNull(parseSha256Digest("sha256:1234"))
        assertNull(parseSha256Digest("sha256:${"z".repeat(64)}"))
        assertNull(parseSha256Digest(null))
        assertNull(parseSha256Digest(""))
    }

    @Test
    fun `selectReleaseApkAsset prefers signed ForkAlloy release over debug or non-https`() {
        val digest = "a".repeat(64)
        val assets = JsonParser.parseString(
            """
            [
              {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt", "size": 10},
              {"name": "ForkAlloy-2.0.242-debug.apk", "browser_download_url": "https://example.com/debug.apk", "size": 100},
              {"name": "ForkAlloy-2.0.242.apk", "browser_download_url": "http://insecure.example.com/a.apk", "size": 200},
              {"name": "other.apk", "browser_download_url": "https://example.com/other.apk", "size": 300},
              {"name": "ForkAlloy-2.0.242.apk", "browser_download_url": "https://github.com/HiwaYoshihiro/ForkAlloy/releases/download/2.0.242/ForkAlloy-2.0.242.apk", "size": 91953927, "digest": "sha256:$digest"}
            ]
            """.trimIndent(),
        ).asJsonArray
        val selected = selectReleaseApkAsset(assets)
        assertNotNull(selected)
        assertEquals("ForkAlloy-2.0.242.apk", selected!!.fileName)
        assertEquals(91953927L, selected.sizeBytes)
        assertEquals(digest, selected.sha256)
    }

    @Test
    fun `parseReleaseInfoJson extracts apk asset metadata`() {
        val json = """
            {
              "tag_name": "2.0.242",
              "body_html": "<p>Fixes</p>",
              "html_url": "https://github.com/HiwaYoshihiro/ForkAlloy/releases/tag/2.0.242",
              "assets": [
                {
                  "name": "ForkAlloy-2.0.242.apk",
                  "browser_download_url": "https://github.com/HiwaYoshihiro/ForkAlloy/releases/download/2.0.242/ForkAlloy-2.0.242.apk",
                  "size": 123456
                }
              ]
            }
        """.trimIndent()
        val info = parseReleaseInfoJson(json)
        assertEquals("2.0.242", info.tagName)
        assertEquals("<p>Fixes</p>", info.releaseNoteHtml)
        assertEquals("ForkAlloy-2.0.242.apk", info.apkAsset?.fileName)
        assertEquals(123456L, info.apkAsset?.sizeBytes)
        assertNull(info.apkAsset?.sha256)
    }

    @Test
    fun `sanitizeApkFileName prevents path traversal and invalid extensions`() {
        assertEquals("evil.apk", sanitizeApkFileName("../../evil.apk", "2.0.242"))
        assertEquals("ForkAlloy-2.0.242.apk", sanitizeApkFileName("ForkAlloy-2.0.242.apk", "2.0.242"))
        assertEquals("ForkAlloy-2.0.242.apk", sanitizeApkFileName("not-an-apk.txt", "2.0.242"))
        assertEquals("ForkAlloy-2.0.242.apk", sanitizeApkFileName(null, "2.0.242"))
        assertEquals("ForkAlloy-v2_0_242.apk", sanitizeApkFileName(null, "v2/0/242"))
    }

    @Test
    fun `computeSha256Hex matches known digest`(@TempDir tempDir: Path) {
        val file = File(tempDir.toFile(), "hello.bin")
        file.writeText("abc", Charsets.UTF_8)
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            computeSha256Hex(file),
        )
    }

    @Test
    fun `formatByteSize formats units cleanly`() {
        assertEquals("", formatByteSize(-1L))
        assertEquals("512 B", formatByteSize(512L))
        assertEquals("2 KB", formatByteSize(2048L))
        assertEquals("1.5 MB", formatByteSize(1536L * 1024L))
    }

    @Test
    fun `VersionInfo parses dot and dash release tags`() {
        assertEquals(VersionInfo(242, "2.0.242"), VersionInfo.fromTagName("2.0.242"))
        assertEquals(VersionInfo(242, "2.0.242"), VersionInfo.fromTagName("242-2.0.242"))
    }
}
