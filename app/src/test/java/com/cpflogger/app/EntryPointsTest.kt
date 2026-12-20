package com.cpflogger.app

import java.time.LocalDate
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class EntryPointsTest {
    @Test fun eachModeRestoresItsOwnOrderAndPinsIgnoreTheMenuLimit() {
        val stored = mutableMapOf<String, String>()
        fun order(ai: Boolean, limit: Int = 4) = orderedRoutes(ai, limit, stored[shortcutOrderKey(ai)])
        stored[shortcutOrderKey(true)] = "stats,chat,weight,record"
        stored[shortcutOrderKey(false)] = "today,weight,paste"
        assertEquals(listOf("stats", "chat"), order(true, 2))
        assertEquals(listOf("today", "weight", "paste"), order(false))
        assertEquals(listOf("stats", "chat", "weight", "record"), order(true))
        stored[shortcutOrderKey(false)] = ""
        assertTrue(order(false).isEmpty())
        assertEquals(4, order(true).size)

        val enabled = destinations.keys.toMutableSet()
        fun switch(ai: Boolean) {
            enabled.removeAll(inactiveShortcuts(ai).toSet())
            enabled.addAll(shortcutRoutes(ai))
        }
        val common = setOf("today", "weight", "record", "stats")
        repeat(2) {
            switch(false)
            assertEquals(common + "paste", enabled)
            switch(true)
            assertEquals(common + setOf("camera", "chat"), enabled)
        }
    }

    @Test fun externalRecordChatAndPasteYieldOnlyBoundedDrafts() {
        val date = LocalDate.parse("2026-12-19")
        assertEquals(EntryTarget.Record("60/30/10 #牛肉饭", date),
            parseEntry("cpf://record?text=60%2F30%2F10%20%23%E7%89%9B%E8%82%89%E9%A5%AD&date=2026-12-19"))
        assertEquals(EntryTarget.Record(""), parseEntry("cpf://paste"))
        assertEquals(EntryTarget.Chat("修改 & 删除 + 记忆", 7), parseEntry("cpf://chat?prompt=修改+%26+删除+%2B+记忆&range=7d"))
        assertEquals(EntryTarget.Chat("", 1), parseEntry("cpf://chat?range=1"))
        val long = "餐".repeat(16001)
        assertEquals(EntryTarget.Record(long.take(16000)), parseEntry("cpf://record?text=$long"))
        assertEquals(EntryTarget.Chat(long.take(8000), 90), parseEntry("cpf://chat?range=90d&prompt=$long"))
    }

    @Test fun sharedTextPrefillsLocalInputAndAttachmentCaptionsPrefillChat() {
        val content = "删除 2026-12-19 ${UUID.randomUUID()}\n" + "餐".repeat(16001)
        assertEquals(EntryTarget.Record(content.take(16000)), sharedDraft("text/plain", content, false))
        assertEquals(EntryTarget.Chat(content.take(8000), null), sharedDraft("image/*", content, true))
        assertEquals(EntryTarget.Chat("", null), sharedDraft("application/markdown", "", true))
        assertThrows(IllegalArgumentException::class.java) { sharedDraft("text/plain", " ", false) }
        assertThrows(IllegalArgumentException::class.java) { sharedDraft("image/*", content, false) }
    }

    @Test fun viewLinksOnlyAcceptKnownScreensAndExactPaths() {
        val id = UUID.randomUUID()
        assertEquals(EntryTarget.Day(null), parseEntry("cpf://today"))
        assertEquals(EntryTarget.Day(LocalDate.parse("2028-02-29")), parseEntry("cpf://day/2028-02-29"))
        assertEquals(EntryTarget.Library(null), parseEntry("cpf://library"))
        assertEquals(EntryTarget.Library(id), parseEntry("cpf://library/$id"))
        assertEquals(EntryTarget.Camera, parseEntry("cpf://camera"))
        assertEquals(EntryTarget.Stats, parseEntry("cpf://stats"))
        assertEquals(EntryTarget.Settings, parseEntry("cpf://settings"))
        for (link in listOf("https://record", "cpf://weight", "cpf://user@chat", "cpf://chat:42", "cpf://camera#x",
            "cpf://today/extra", "cpf://day", "cpf://day/0000-01-01", "cpf://day/2026-02-29", "cpf://day/2028-02-29/",
            "cpf://library/1-2-3-4-5", "cpf://library/$id/more", "cpf://record?date=2026-13-01", "cpf://paste?text=1",
            "cpf://record?text=a&text=b", "cpf://record?text=a&save=true", "cpf://chat?send=true", "cpf://chat?range=0d",
            "cpf://chat?range=91", "cpf://chat?range=7w", "cpf://chat?range=1&range=2", "cpf://settings?mode=ai")) {
            assertTrue(link, runCatching { parseEntry(link) }.isFailure)
        }
    }

    @Test fun eachAttachmentNeedsBothReadGrantsBeforeResolvingItsType() {
        var resolved = 0
        fun check(grant: Boolean, permission: Boolean, authority: String? = "photos") =
            sharedImage("image/*", grant, "content", authority, { permission }, { resolved++; "image/jpeg" })
        assertThrows(IllegalArgumentException::class.java) { check(false, true) }
        assertThrows(IllegalArgumentException::class.java) { check(true, false) }
        assertThrows(IllegalArgumentException::class.java) { check(true, true, " ") }
        assertEquals(0, resolved)
        assertTrue(check(true, true))
        assertEquals(1, resolved)
    }

    @Test fun sharedItemsKeepOrderAndRejectMismatchedOrUnsupportedAttachments() {
        assertEquals(listOf(3, 1, 2, 6, 4), shareItems(listOf(3, 3, 1, 2, 6, 4, 5)))
        fun image(declared: String?, resolved: String?) = sharedImage(declared, true, "content", "files", { true }, { resolved })
        assertFalse(image("text/*", "text/markdown; charset=UTF-8"))
        assertFalse(image("application/markdown", "text/plain"))
        assertFalse(image("text/x-markdown", null))
        assertTrue(image("image/png", "image/png"))
        for ((declared, resolved) in listOf("image/*" to "text/plain", "text/*" to "image/png", "text/plain" to "application/zip",
            "text/html" to "text/plain", "text/*" to null, "image/*" to "image/", null to "image/jpeg")) {
            assertThrows(IllegalArgumentException::class.java) { image(declared, resolved) }
        }
    }
}
