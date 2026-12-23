package com.xlollx.songport.ytmbridge

import android.content.pm.ProviderInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * The interface Trackhop's Google Play build relies on: every method it calls must still be served
 * after a sync from Trackhop, and nobody else gets an answer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class IpcContractTest {

    /** What Trackhop calls (its providers/...BridgeProvider.kt and data/Diagnostics.kt), plus what older versions called. */
    private val called = setOf(
        "status", "disconnect", "playlists", "playlistInfo", "tracks", "search", "stats", "create", "add", "remove",
        "rename", "delete", "visibility", "reorder",
        "amazon.status", "amazon.disconnect", "amazon.playlists", "amazon.tracks", "amazon.search", "amazon.create",
        "amazon.add", "amazon.remove", "amazon.rename", "amazon.delete", "amazon.visibility",
        "spotify.status", "spotify.disconnect", "spotify.token", "spotify.playlists", "spotify.version",
        "spotify.playlistInfo", "spotify.tracks", "spotify.search", "spotify.track", "spotify.create", "spotify.add",
        "spotify.remove", "spotify.rename", "spotify.delete", "spotify.visibility", "spotify.reorder",
        "apple.status", "apple.disconnect", "apple.tokens", "apple.renew",
        "deezer.status", "deezer.disconnect", "deezer.playlists", "deezer.playlistInfo", "deezer.version", "deezer.tracks",
        "deezer.search", "deezer.track", "deezer.create", "deezer.add", "deezer.remove", "deezer.rename", "deezer.delete",
        "soundcloud.status", "soundcloud.disconnect", "soundcloud.playlists", "soundcloud.playlistInfo", "soundcloud.version",
        "soundcloud.tracks", "soundcloud.search", "soundcloud.create", "soundcloud.add", "soundcloud.remove", "soundcloud.reorder",
        "soundcloud.rename", "soundcloud.visibility", "soundcloud.delete", "soundcloud.keepAlive",
        "anghami.status", "anghami.disconnect", "anghami.reset", "anghami.playlists", "anghami.tracks", "anghami.search",
        "anghami.create", "anghami.add", "anghami.remove", "anghami.rename", "anghami.delete",
        "qobuz.status", "qobuz.disconnect", "qobuz.reset", "qobuz.playlists", "qobuz.tracks", "qobuz.find", "qobuz.search",
        "qobuz.create", "qobuz.add", "qobuz.remove", "qobuz.rename", "qobuz.visibility", "qobuz.delete",
        "gaana.status", "gaana.disconnect", "gaana.reset", "gaana.playlists", "gaana.tracks", "gaana.search",
        "gaana.create", "gaana.add", "gaana.remove", "gaana.rename", "gaana.delete",
    )

    /**
     * The sign-in actions Trackhop starts (its providers' LOGIN_ACTION), each exported by this app's
     * manifest: read from the synced activities themselves, so a connector added in Trackhop breaks
     * this test after the sync, not Trackhop's Google Play build (Audiomack and Tunefind, 12/2026).
     */
    private val webActions: List<String> = WebLoginActivity::class.java.declaredFields
        .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.name.startsWith("ACTION_") && it.type == String::class.java }
        .map { it.isAccessible = true; it.get(null) as String }
    private val loginActions = webActions + LoginActivity.ACTION + AmazonLoginActivity.ACTION

    @Test fun everySignInActionIsExported() {
        // The constants are there to read (and include the ones this test was written for).
        assertTrue(webActions.toString(), webActions.containsAll(listOf("SPOTIFY_LOGIN", "APPLE_LOGIN", "DEEZER_LOGIN", "SOUNDCLOUD_LOGIN",
            "LIVEONE_LOGIN", "ANGHAMI_LOGIN", "QOBUZ_LOGIN", "GAANA_LOGIN").map { "com.xlollx.songport.ytmbridge.$it" }))
        val manifest = File("src/main/AndroidManifest.xml").readText()
        loginActions.forEach { a -> assertTrue("$a is declared", manifest.contains("<action android:name=\"$a\" />")) }
        // The web sign-ins share one exported activity, which declares every one of its actions.
        val web = Regex("""<activity\s+android:name="com\.xlollx\.songport\.ytmbridge\.WebLoginActivity"(.*?)</activity>""", RegexOption.DOT_MATCHES_ALL)
            .find(manifest)?.groupValues?.get(1) ?: ""
        assertTrue(web.contains("android:exported=\"true\""))
        webActions.forEach { assertTrue(it, web.contains("<action android:name=\"$it\" />")) }
    }

    /** Trackhop 2.3 starts these two: declared ahead of the sync that brings their screens. */
    @Test fun audiomackAndTunefindSignInsAreExported() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        for (a in listOf("AUDIOMACK_LOGIN", "TUNEFIND_LOGIN")) assertTrue(a, manifest.contains("<action android:name=\"com.xlollx.songport.ytmbridge.$a\" />"))
    }

    /**
     * Every service Trackhop signs in to here has its card on the Bridge's own screen, so what is kept on
     * the phone can be seen and signed out of there. Not Tunefind: Trackhop's builds that use the Bridge
     * only read its public pages, without an account.
     */
    @Test fun everySignInHasItsCard() {
        val screen = File("src/main/java/com/xlollx/songport/ytmbridge/MainActivity.kt").readText()
        for (action in webActions - "com.xlollx.songport.ytmbridge.TUNEFIND_LOGIN") {
            val service = action.substringAfterLast('.').removeSuffix("_LOGIN")
            assertTrue(service, screen.contains("WebLoginActivity.intent(ctx, WebLoginActivity.$service)"))
        }
    }

    /** The intents the shared sign-in screen builds use exactly the actions the manifest exports. */
    @Test fun signInIntentsUseTheExportedActions() {
        val ctx = RuntimeEnvironment.getApplication()
        assertEquals("com.xlollx.songport.ytmbridge.DEEZER_LOGIN", WebLoginActivity.intent(ctx, WebLoginActivity.DEEZER).action)
        assertEquals("com.xlollx.songport.ytmbridge.SOUNDCLOUD_LOGIN", WebLoginActivity.intent(ctx, WebLoginActivity.SOUNDCLOUD).action)
        assertEquals("com.xlollx.songport.ytmbridge.GAANA_LOGIN", WebLoginActivity.intent(ctx, WebLoginActivity.GAANA).action)
    }

    /** The new services answer their status in-process (not "unknown method"): what Trackhop's Play build checks. */
    @Test fun newServicesAnswerStatus() {
        val ctx = RuntimeEnvironment.getApplication()
        for (m in listOf("deezer.status", "soundcloud.status")) {
            val b = BridgeCore.call(ctx, m, null, null)
            assertNull(m, b.getString("error"))
            assertTrue(m, b.containsKey("connected"))
            assertFalse(m, b.getBoolean("connected"))
        }
    }

    /** Trackhop's background keep-alive for SoundCloud: without a session it renews nothing and opens no page. */
    @Test fun soundCloudKeepAliveAnswersWithoutASession() {
        val b = BridgeCore.call(RuntimeEnvironment.getApplication(), "soundcloud.keepAlive", null, null)
        assertNull(b.getString("error"))
        assertFalse(b.getBoolean("renewed"))
        assertTrue(b.containsKey("connected"))
        assertFalse(b.getBoolean("connected"))
    }

    @Test fun everyMethodTrackhopCallsIsServed() {
        val core = File("../bridge/src/main/java/com/xlollx/songport/ytmbridge/BridgeCore.kt").readText()
        // A branch may serve several methods ("qobuz.add", "qobuz.remove" ->).
        val served = Regex("""^\s*("[A-Za-z.]+"(?:\s*,\s*"[A-Za-z.]+")*)\s*->""", RegexOption.MULTILINE).findAll(core)
            .flatMap { b -> Regex("\"([A-Za-z.]+)\"").findAll(b.groupValues[1]).map { it.groupValues[1] } }.toSet()
        // "x.reset" (start over) is served for every service BridgeCore.resettable knows.
        val resets = called.filter { it.endsWith(".reset") && BridgeCore.resettable(it.substringBefore('.'), "") != null }
        assertEquals(emptySet<String>(), called - served - resets.toSet())
    }

    @Test fun anotherAppGetsAnErrorAndNoData() {
        val ctx = RuntimeEnvironment.getApplication()
        val provider = BridgeProvider().apply { attachInfo(ctx, ProviderInfo().apply { authority = "com.xlollx.songport.ytmbridge.provider" }) }
        val answer = provider.call("playlists", null, null)
        assertEquals("caller not allowed", answer.getString("error"))
        assertNull(answer.getString("json"))
        assertFalse(Allowed.callerOk(ctx, "com.example.other"))
        assertFalse(Allowed.callerOk(ctx, null))
        // Trackhop's package id is not enough: it must also carry a known signature.
        assertFalse(Allowed.callerOk(ctx, "com.xlollx.songport"))
        assertTrue(Allowed.callerOk(ctx, ctx.packageName))
    }
}
