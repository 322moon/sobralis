package sobralis.mobile

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin

fun MainViewController(apiUrl: String) = ComposeUIViewController {
    val state = remember(apiUrl) { AppState(SobralisApi(apiUrl)) }
    DisposableEffect(state) {
        onDispose { state.close() }
    }
    SobralisApp(state)
}

internal actual fun platformClient(configure: HttpClientConfig<*>.() -> Unit) =
    HttpClient(Darwin) { configure() }
