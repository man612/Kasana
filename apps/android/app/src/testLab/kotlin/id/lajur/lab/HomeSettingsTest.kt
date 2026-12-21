package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class HomeSettingsTest {
    @Test fun lostLayoutReplyRequiresReadbackAndCannotIncludeAccountOrPeriod() {
        var stored = "{}"
        var writes = 0
        val server = ServerHomeSettings(BookTransport { method, path, body ->
            assertEquals("/user/settings", path)
            if (method == "PATCH") {
                writes++
                val patch = requireNotNull(body)
                assertEquals(2, patch.length())
                assertEquals("""{"widgets":["flow","plans","recent"]}""", patch.remove("mobileReview").toString())
                stored = patch.toString()
                assertEquals("""{"dashboard":{"mobileWidgets":["plans","flow"]}}""", stored)
                throw IOException("lost")
            }
            assertEquals("GET", method)
            """{"response":$stored}"""
        })
        val display = HomeDisplay(account = "not-for-upload", plansFirst = true, recent = false)
        val expected = HomeDisplay().widgets()
        assertEquals(display.copy(account = null), server.save(display, expected))
        assertEquals(1, writes)
        assertThrows(BookRequestFailure::class.java) { server.save(HomeDisplay(), expected) }
        assertEquals(1, writes)
    }

    @Test fun unknownOrMixedWidgetsCannotReplaceValidSettings() {
        for (invalid in listOf("""["flow","flow"]""", """["recent","plans"]""", """["account"]""", "null", "42")) {
            val server = ServerHomeSettings(BookTransport { method, _, _ ->
                assertEquals("GET", method)
                """{"response":{"dashboard":{"mobileWidgets":$invalid}}}"""
            })
            assertThrows(Exception::class.java) { server.save(HomeDisplay(), emptyList()) }
        }
    }

    @Test fun uncommittedWidgetPatchNeverConfirmsFromTheWriteResponse() {
        val server = ServerHomeSettings(BookTransport { _, _, _ -> """{"response":{}}""" })
        assertThrows(IllegalStateException::class.java) {
            server.save(HomeDisplay(flow = false), HomeDisplay().widgets())
        }
    }
}
