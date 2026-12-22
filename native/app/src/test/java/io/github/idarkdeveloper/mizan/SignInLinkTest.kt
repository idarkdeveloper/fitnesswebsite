package io.github.idarkdeveloper.mizan

import io.github.idarkdeveloper.mizan.data.Cloud
import io.github.idarkdeveloper.mizan.data.HttpReply
import io.github.idarkdeveloper.mizan.data.HttpRequest
import io.github.idarkdeveloper.mizan.data.linkRefresh
import io.github.idarkdeveloper.mizan.data.linkToken
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Signing in with the email's link (the account's email carries a link, not a code). */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35])
class SignInLinkTest {
    private val link = "https://abc.supabase.co/auth/v1/verify?token=0a1b2c3d&type=magiclink&redirect_to=pulsefit%3A%2F%2Flogin"

    @Test fun readsTheTokenFromAPastedLink() {
        assertEquals("0a1b2c3d" to "magiclink", linkToken("  $link \n"))
        assertNull(linkToken("https://example.com/?token=x"))
        assertNull(linkToken("123456"))
    }

    @Test fun readsTheSessionFromAnOpenedLink() {
        assertEquals("r/1 2", linkRefresh("pulsefit://login#access_token=a&expires_in=3600&refresh_token=r%2F1%202&token_type=bearer"))
        assertNull(linkRefresh("pulsefit://login?code=abc"))
        assertNull(linkRefresh("https://evil.example/#refresh_token=x"))
    }

    @Test fun sendsTheRightRequests() = runBlocking {
        val seen = mutableListOf<HttpRequest>()
        val cloud = Cloud("https://abc.supabase.co", "anon", { r -> seen += r; HttpReply(200, """{"access_token":"A","refresh_token":"R"}""") })
        cloud.requestCode("me@example.com")
        assertTrue(seen[0].url.endsWith("/auth/v1/otp?redirect_to=pulsefit%3A%2F%2Flogin"))
        assertEquals(false, JSONObject(seen[0].body!!).getBoolean("create_user"))
        val s = cloud.verifyLink(link)
        assertEquals("R", s.refresh)
        assertTrue(seen[1].url.endsWith("/auth/v1/verify"))
        val b = JSONObject(seen[1].body!!)
        assertEquals("0a1b2c3d", b.getString("token_hash")); assertEquals("magiclink", b.getString("type"))
    }
}
