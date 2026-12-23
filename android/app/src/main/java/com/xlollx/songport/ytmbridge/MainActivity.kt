package com.xlollx.songport.ytmbridge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.concurrent.thread
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.xlollx.songport.ytmbridge.app.BuildConfig
import com.xlollx.songport.ytmbridge.app.R
import com.xlollx.songport.ytmbridge.ui.BridgeTheme
import com.xlollx.songport.ytmbridge.ui.HeroHeader
import com.xlollx.songport.ytmbridge.R as BridgeR

/** Status screen: what this app is, the warning, connect / disconnect, back to Trackhop. */
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) { super.attachBaseContext(AppLocale.wrap(newBase)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UpdateCheck.ensureScheduled(applicationContext)
        openRelease(intent)
        setContent {
            BridgeTheme {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRelease(intent)
    }

    /** The update notification: opens the release page, but only this Bridge's own (anyone can start this screen). */
    private fun openRelease(i: Intent?) {
        val u = i?.getStringExtra(EXTRA_OPEN_RELEASE) ?: return
        i.removeExtra(EXTRA_OPEN_RELEASE)
        if (Updates.isReleaseUrl(u)) runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
    }

    companion object {
        const val EXTRA_OPEN_RELEASE = "openRelease"
    }
}

/** The languages offered, as in Trackhop; "" is the system language. */
private val LANGUAGES = listOf("", "en", "it", "fr", "de", "es", "pt-BR", "pl", "ru", "tr", "zh", "ja", "ko")

@Composable
private fun Screen() {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { version++; onPauseOrDispose { } }
    val login = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { version++ }
    val connected = remember(version) { Session.isConnected(ctx) }
    val account = remember(version) { Session.account(ctx) }
    var showDisclaimer by remember { mutableStateOf(false) }
    var updateChecked by remember { mutableIntStateOf(0) }
    val update = remember(version, updateChecked) { UpdateCheck.current(ctx) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val askNotifications = {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            UpdateCheck.markAskedPermission(ctx)
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // The first update found is the one moment to ask for notifications unprompted; never again after.
    LaunchedEffect(update) {
        if (update is UpdateDecision.Available && UpdateCheck.enabled(ctx) && !UpdateCheck.askedPermission(ctx)) askNotifications()
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HeroHeader(stringResource(R.string.app_name), stringResource(R.string.version, BuildConfig.VERSION_NAME))
        UpdateBanner(update)
        Text(stringResource(R.string.intro), style = MaterialTheme.typography.bodyLarge)

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.warning_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                Text(stringResource(R.string.warning_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                TextButton(onClick = { showDisclaimer = true }) { Text(stringResource(R.string.disclaimer_review)) }
            }
        }
        if (showDisclaimer) AlertDialog(
            onDismissRequest = { showDisclaimer = false },
            title = { Text(stringResource(BridgeR.string.bridge_disclaimer_title)) },
            text = { Text(stringResource(BridgeR.string.bridge_disclaimer_body), modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { Disclaimer.accept(ctx); showDisclaimer = false }) { Text(stringResource(BridgeR.string.bridge_disclaimer_accept)) } },
        )

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.ytm_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    if (connected) stringResource(R.string.status_connected, account ?: "YouTube Music") else stringResource(R.string.status_disconnected),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.privacy_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (connected) {
                        OutlinedButton(onClick = { Session.clear(ctx); version++ }) { Text(stringResource(R.string.disconnect)) }
                    } else {
                        Button(onClick = { login.launch(Intent(ctx, LoginActivity::class.java)) }) { Text(stringResource(R.string.connect)) }
                    }
                }
                // Google's abuse page seen recently: only the user can pass its captcha.
                if (remember(version) { YtmClient.Verification.pending(ctx) }) {
                    Text(stringResource(R.string.verify_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { login.launch(Intent(ctx, VerifyActivity::class.java)) }) { Text(stringResource(BridgeR.string.bridge_verify_google)) }
                }
            }
        }

        WebServiceCard(
            title = stringResource(R.string.spotify_title), intro = stringResource(R.string.spotify_intro),
            connectLabel = stringResource(R.string.spotify_connect), session = SpotifyBridge.session,
            loginIntent = WebLoginActivity.intent(ctx, WebLoginActivity.SPOTIFY), version = version, onChanged = { version++ },
        )
        WebServiceCard(
            title = stringResource(R.string.apple_title), intro = stringResource(R.string.apple_intro),
            connectLabel = stringResource(R.string.apple_connect), session = AppleBridge.session,
            loginIntent = WebLoginActivity.intent(ctx, WebLoginActivity.APPLE), version = version, onChanged = { version++ },
        )
        WebServiceCard(
            title = stringResource(R.string.deezer_title), intro = stringResource(R.string.deezer_intro),
            connectLabel = stringResource(R.string.deezer_connect), session = DeezerBridge.session,
            loginIntent = WebLoginActivity.intent(ctx, WebLoginActivity.DEEZER), version = version, onChanged = { version++ },
            onSignOut = { DeezerWebClient.forget() },
        )
        WebServiceCard(
            title = stringResource(R.string.soundcloud_title), intro = stringResource(R.string.soundcloud_intro),
            connectLabel = stringResource(R.string.soundcloud_connect), session = SoundCloudBridge.session,
            loginIntent = WebLoginActivity.intent(ctx, WebLoginActivity.SOUNDCLOUD), version = version, onChanged = { version++ },
        )

        WebServiceCard(
            title = stringResource(R.string.liveone_title), intro = stringResource(R.string.liveone_intro),
            connectLabel = stringResource(R.string.liveone_connect), session = LiveOneBridge.session,
            loginIntent = WebLoginActivity.intent(ctx, WebLoginActivity.LIVEONE), version = version, onChanged = { version++ },
        )
        WebServiceCard(
            title = stringResource(R.string.anghami_title), intro = stringResource(R.string.anghami_intro),
            connectLabel = stringResource(R.string.anghami_connect), session = AnghamiBridge.session,
            loginIntent = WebLoginActivity.intent(ctx, WebLoginActivity.ANGHAMI), version = version, onChanged = { version++ },
        )
        WebServiceCard(
            title = stringResource(R.string.qobuz_title), intro = stringResource(R.string.qobuz_intro),
            connectLabel = stringResource(R.string.qobuz_connect), session = QobuzBridge.session,
            loginIntent = WebLoginActivity.intent(ctx, WebLoginActivity.QOBUZ), version = version, onChanged = { version++ },
        )

        WebServiceCard(
            title = stringResource(R.string.gaana_title), intro = stringResource(R.string.gaana_intro),
            connectLabel = stringResource(R.string.gaana_connect), session = GaanaBridge.session,
            loginIntent = WebLoginActivity.intent(ctx, WebLoginActivity.GAANA), version = version, onChanged = { version++ },
            // As Trackhop's own sign-out: the lists kept of this account go too. Off the main thread: a list being read holds them.
            onSignOut = { thread { BridgeCore.call(ctx.applicationContext, "gaana.disconnect", null, null) } },
        )
        WebServiceCard(
            title = stringResource(R.string.audiomack_title), intro = stringResource(R.string.audiomack_intro),
            connectLabel = stringResource(R.string.audiomack_connect), session = AudiomackBridge.session,
            loginIntent = WebLoginActivity.intent(ctx, WebLoginActivity.AUDIOMACK), version = version, onChanged = { version++ },
            // As Trackhop's own sign-out: the lists kept of this account go too. Off the main thread: a list being read holds them.
            onSignOut = { thread { BridgeCore.call(ctx.applicationContext, "audiomack.disconnect", null, null) } },
        )

        AmazonCard(version, onChanged = { version++ })

        UpdatesCard(onChecked = { updateChecked++ }, onEnabled = askNotifications)

        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                // Trackhop keeps the package id it had as Songport.
                val open = ctx.packageManager.getLaunchIntentForPackage("com.xlollx.songport")
                if (open != null) ctx.startActivity(open)
                else ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/xlollx/Trackhop")))
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.open_trackhop)) }
        TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/xlollx/Trackhop-Bridge"))) }) {
            Text(stringResource(R.string.source_code))
        }
        // Optional and unlocks nothing: Ko-fi or GitHub Sponsors, chosen in a small dialog.
        var supportOpen by remember { mutableStateOf(false) }
        TextButton(onClick = { supportOpen = true }) { Text("☕ " + stringResource(R.string.support_row)) }
        if (supportOpen) AlertDialog(
            onDismissRequest = { supportOpen = false },
            title = { Text(stringResource(R.string.support_row)) },
            text = {
                Column {
                    Text(stringResource(R.string.support_choose_body), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        Triple("☕ Ko-fi", R.string.support_kofi_desc, "https://ko-fi.com/xlollx"),
                        Triple("♥ GitHub Sponsors", R.string.support_sponsors_desc, "https://github.com/sponsors/xlollx"),
                    ).forEach { (name, desc, url) ->
                        TextButton(onClick = { supportOpen = false; ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(name, style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { supportOpen = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
        var langOpen by remember { mutableStateOf(false) }
        TextButton(onClick = { langOpen = true }) {
            Text(stringResource(R.string.language) + ": " + AppLocale.label(ctx, AppLocale.current(ctx)))
        }
        if (langOpen) AlertDialog(
            onDismissRequest = { langOpen = false },
            title = { Text(stringResource(R.string.language)) },
            text = {
                Column {
                    LANGUAGES.forEach { tag ->
                        TextButton(onClick = { langOpen = false; (ctx as? android.app.Activity)?.let { AppLocale.set(it, tag) } }, modifier = Modifier.fillMaxWidth()) {
                            Text(AppLocale.label(ctx, tag))
                        }
                    }
                }
            },
            confirmButton = {},
        )
    }
}

/** A web-session service (Spotify, Apple Music, Deezer, SoundCloud): status, sign in, sign out. */
@Composable
private fun WebServiceCard(
    title: String, intro: String, connectLabel: String, session: WebSession, loginIntent: Intent,
    version: Int, onChanged: () -> Unit, onSignOut: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val login = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onChanged() }
    val connected = remember(version) { session.isConnected(ctx) }
    val account = remember(version) { session.account(ctx) }
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(intro, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (connected) stringResource(R.string.status_connected, account ?: title) else stringResource(R.string.status_disconnected),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (connected) OutlinedButton(onClick = { session.clear(ctx); onSignOut(); onChanged() }) { Text(stringResource(R.string.disconnect)) }
                else Button(onClick = { login.launch(loginIntent) }) { Text(connectLabel) }
            }
        }
    }
}

/** Amazon Music, experimental: sign-in, a connection test and the traffic capture used to finish the connector. */
@Composable
private fun AmazonCard(version: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val login = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onChanged() }
    val connected = remember(version) { AmazonSession.isConnected(ctx) }
    val account = remember(version) { AmazonSession.account(ctx) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(BridgeR.string.bridge_amazon_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.amazon_intro), style = MaterialTheme.typography.bodyMedium)
            Text(
                when { !connected -> stringResource(R.string.status_disconnected); account != null -> stringResource(R.string.status_connected, account); else -> stringResource(R.string.status_connected_plain) },
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (connected) {
                    OutlinedButton(onClick = { AmazonSession.clear(ctx); testResult = null; onChanged() }) { Text(stringResource(R.string.disconnect)) }
                    Button(enabled = !testing, onClick = {
                        testing = true
                        testResult = ctx.getString(R.string.amazon_test_running)
                        val app = ctx.applicationContext
                        thread {
                            val text = try {
                                // A test always starts afresh: no cached credentials or configuration.
                                AmazonBridge.forget()
                                AmazonClient.forgetConfig()
                                val client = AmazonClient(app)
                                val found = client.searchTracks("Daft Punk")
                                val who = client.accountName() ?: AmazonSession.account(app)
                                if (who != null) app.getString(R.string.amazon_test_ok, who, found.size)
                                else app.getString(R.string.amazon_test_ok_noname, found.size)
                            } catch (e: Exception) {
                                app.getString(R.string.amazon_test_fail, e.message ?: e.javaClass.simpleName)
                            }
                            testResult = text
                            testing = false
                        }
                    }) { Text(stringResource(R.string.amazon_test)) }
                } else {
                    Button(onClick = { login.launch(Intent(ctx, AmazonLoginActivity::class.java)) }) { Text(stringResource(R.string.amazon_connect)) }
                }
            }
            testResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (connected) {
                TextButton(onClick = { ctx.startActivity(Intent(ctx, AmazonCaptureActivity::class.java)) }) { Text(stringResource(BridgeR.string.bridge_amazon_capture)) }
            }
        }
    }
}

/** A newer Bridge on GitHub: its version and a download button, or why Trackhop must be updated first. */
@Composable
private fun UpdateBanner(update: UpdateDecision) {
    val ctx = LocalContext.current
    when (update) {
        UpdateDecision.None -> Unit
        is UpdateDecision.Available -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.update_available, update.release.name),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.release.htmlUrl))) }) {
                    Text(stringResource(R.string.update_download))
                }
            }
        }
        is UpdateDecision.NeedsTrackhop -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.update_available, update.release.name), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    update.minTrackhopName?.let { stringResource(R.string.update_needs_trackhop, it) } ?: stringResource(R.string.update_needs_newer_trackhop),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/** The update check's switch, what it does in one line, and a manual check. */
@Composable
private fun UpdatesCard(onChecked: () -> Unit, onEnabled: () -> Unit) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(UpdateCheck.enabled(ctx)) }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.update_check_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.update_check_summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = enabled, onCheckedChange = { on ->
                    enabled = on
                    UpdateCheck.setEnabled(ctx, on)
                    if (on) onEnabled()
                })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !checking, onClick = {
                    checking = true
                    result = ctx.getString(R.string.update_checking)
                    val app = ctx.applicationContext
                    val upToDate = ctx.getString(R.string.update_up_to_date)
                    val failed = ctx.getString(R.string.update_check_failed)
                    thread {
                        // A manual check only updates the screen; the notification is for the daily one.
                        result = when (UpdateCheck.run(app, notify = false)) {
                            null -> failed
                            UpdateDecision.None -> upToDate
                            else -> null
                        }
                        checking = false
                        onChecked()
                    }
                }) { Text(stringResource(R.string.update_check_now)) }
                result?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
