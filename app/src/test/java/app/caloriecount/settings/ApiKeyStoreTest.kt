package app.caloriecount.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.caloriecount.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser
import javax.crypto.KeyGenerator

@RunWith(AndroidJUnit4::class)
class ApiKeyStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("test_secure", Context.MODE_PRIVATE)
    private val secret = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val store = KeystoreApiKeyStore(prefs, SecretKeyProvider { secret })

    @Test
    fun roundTripsAndClears() {
        assertNull(store.get())
        store.set("sk-ant-test-123")
        assertEquals("sk-ant-test-123", store.get())
        store.clear()
        assertNull(store.get())
    }

    @Test
    fun rawPrefValueIsEncrypted() {
        store.set("sk-ant-test-123")
        val raw = prefs.getString(KeystoreApiKeyStore.PREF_KEY, null)
        assertNotNull(raw)
        assertFalse(raw!!.contains("sk-ant-test-123"))
        assertTrue(raw.contains(":"))
    }

    // Any <include> makes the rules an allowlist, so pinning the exact includes keeps the API key out.
    @Test
    fun backupRulesExcludeApiKey() {
        val allowed = listOf("database:calories.db", "file:datastore/settings.preferences_pb")
        assertEquals(
            mapOf("cloud-backup" to allowed, "device-transfer" to allowed),
            includesBySection(R.xml.data_extraction_rules, setOf("cloud-backup", "device-transfer")),
        )
        assertEquals(
            mapOf("full-backup-content" to allowed),
            includesBySection(R.xml.backup_rules, setOf("full-backup-content")),
        )
    }

    private fun includesBySection(xmlRes: Int, sections: Set<String>): Map<String, List<String>> {
        val result = mutableMapOf<String, MutableList<String>>()
        var section = ""
        context.resources.getXml(xmlRes).use { p ->
            while (p.eventType != XmlPullParser.END_DOCUMENT) {
                if (p.eventType == XmlPullParser.START_TAG) {
                    if (p.name in sections) {
                        section = p.name
                        result[section] = mutableListOf()
                    } else if (p.name == "include") {
                        result.getValue(section) +=
                            "${p.getAttributeValue(null, "domain")}:${p.getAttributeValue(null, "path")}"
                    }
                }
                p.next()
            }
        }
        return result
    }
}
