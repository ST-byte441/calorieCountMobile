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

    @Test
    fun backupRulesExcludeApiKey() {
        val p = context.resources.getXml(R.xml.data_extraction_rules)
        var found = false
        while (p.eventType != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && p.name == "exclude" &&
                p.getAttributeValue(null, "domain") == "sharedpref" &&
                p.getAttributeValue(null, "path") == "secure_prefs.xml"
            ) found = true
            p.next()
        }
        assertTrue(found)
    }
}
