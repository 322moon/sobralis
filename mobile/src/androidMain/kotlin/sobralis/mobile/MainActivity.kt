package sobralis.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val model = ViewModelProvider(this)[MobileState::class.java]
        setContent {
            BackHandler(enabled = model.state.canGoBack) { model.state.back() }
            SobralisApp(model.state)
        }
    }
}

class MobileState : ViewModel() {
    internal val state = AppState(SobralisApi(BuildConfig.API_URL))

    override fun onCleared() = state.close()
}

internal actual fun platformClient(configure: HttpClientConfig<*>.() -> Unit) =
    HttpClient(OkHttp) {
        configure()
        engine { config { retryOnConnectionFailure(false) } }
    }
