package sobralis.mobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.random.Random

internal sealed interface Screen {
    data object Auth : Screen
    data object Feed : Screen
    data object Create : Screen
    data class Detail(val id: String) : Screen
    data class Applications(val id: String) : Screen
}

internal data class Remote<T>(val data: T? = null, val loading: Boolean = false, val error: String? = null)

internal data class DetailData(val meeting: Meeting, val application: Application?)

internal enum class Field {
    NAME, EMAIL, PASSWORD, TITLE, DESCRIPTION, CITY, PLACE, PRIVATE_ADDRESS, DATE, TIME, LATITUDE, LONGITUDE,
}

internal data class AuthForm(
    val registering: Boolean = false,
    val name: String = "",
    val email: String = "",
    val password: String = "",
) {
    fun errors(): Map<Field, String> = buildMap {
        if (email.trim().length > 254 || !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(email.trim())) {
            put(Field.EMAIL, "Укажи корректную электронную почту.")
        }
        if (registering && name.trim().length !in 2..80) put(Field.NAME, "Имя должно содержать от 2 до 80 символов.")
        if (password.isEmpty() || (registering && password.length < 8)) {
            put(Field.PASSWORD, if (registering) "Укажи пароль от 8 символов." else "Введи пароль.")
        } else if (password.encodeToByteArray().size > 72) {
            put(Field.PASSWORD, "Пароль должен занимать не больше 72 байт.")
        }
    }
}

internal data class EventForm(
    val title: String = "",
    val description: String = "",
    val city: String = "",
    val place: String = "",
    val privateAddress: String = "",
    val date: String = "",
    val time: String = "",
    val latitude: String = "",
    val longitude: String = "",
    val coordinates: Boolean = false,
    val capacity: Int = 6,
) {
    private val zone get() = TimeZone.currentSystemDefault()
    private fun localTime() = runCatching { LocalDateTime.parse("${date.trim()}T${time.trim()}") }.getOrNull()
    private fun coordinate(value: String) = value.trim().replace(',', '.').toDoubleOrNull()
    private val hasPoint get() = coordinates && (latitude.isNotBlank() || longitude.isNotBlank())

    fun errors(): Map<Field, String> = buildMap {
        if (title.trim().length !in 3..120) put(Field.TITLE, "Название должно содержать от 3 до 120 символов.")
        if (description.trim().length !in 1..5000) put(Field.DESCRIPTION, "Добавь описание до 5000 символов.")
        if (city.trim().length !in 1..100) put(Field.CITY, "Укажи город до 100 символов.")
        if (place.isBlank() && !hasPoint) put(Field.PLACE, "Укажи публичное место или его координаты.")
        if (place.trim().length > 300) put(Field.PLACE, "Публичное место должно быть до 300 символов.")
        if (privateAddress.trim().length > 500) put(Field.PRIVATE_ADDRESS, "Точный адрес должен быть до 500 символов.")
        if (hasPoint) {
            if (coordinate(latitude)?.let { it in -90.0..90.0 } != true) put(Field.LATITUDE, "Укажи широту от −90 до 90.")
            if (coordinate(longitude)?.let { it in -180.0..180.0 } != true) put(Field.LONGITUDE, "Укажи долготу от −180 до 180.")
        }
        val local = localTime()
        val instant = local?.toInstant(zone)
        when {
            local == null -> put(Field.DATE, "Укажи дату и время в формате ГГГГ-ММ-ДД и ЧЧ:ММ.")
            instant == null || instant.toLocalDateTime(zone) != local -> put(Field.DATE, "Такого местного времени нет. Укажи другое.")
            instant <= Clock.System.now() -> put(Field.DATE, "Укажи дату и время в будущем.")
        }
    }

    fun input() = EventInput(
        title.trim(), description.trim(), city.trim(), place.trim().ifEmpty { null },
        privateAddress.trim().ifEmpty { null }, requireNotNull(localTime()).toInstant(zone).toString(),
        capacity, if (hasPoint) coordinate(latitude) else null, if (hasPoint) coordinate(longitude) else null,
    )
}

internal fun Meeting.isOpen() = status == "ACTIVE" && Instant.parse(startsAt) > Clock.System.now()

internal fun dateLabel(value: String): String {
    val date = Instant.parse(value).toLocalDateTime(TimeZone.currentSystemDefault())
    val months = listOf("янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")
    return "${date.dayOfMonth} ${months[date.monthNumber - 1]} · ${date.hour.toString().padStart(2, '0')}:${date.minute.toString().padStart(2, '0')}"
}

internal class AppState(private val api: SobralisApi) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var query: Job? = null
    private var afterAuth: Screen = Screen.Feed
    private var page = 0
    private val creationKeys = mutableMapOf<EventInput, String>()
    private var submittedCreate: EventInput? = null

    var screen: Screen by mutableStateOf(Screen.Auth)
        private set
    var session: Session? by mutableStateOf(null)
        private set
    var city by mutableStateOf("")
        private set
    var auth by mutableStateOf(AuthForm())
        private set
    var draft by mutableStateOf(EventForm())
        private set
    var fieldErrors: Map<Field, String> by mutableStateOf(emptyMap())
        private set
    var busy by mutableStateOf(false)
        private set
    var actionError: String? by mutableStateOf(null)
        private set
    var uncertain by mutableStateOf(false)
        private set
    var info: String? by mutableStateOf(null)
        private set
    var feed by mutableStateOf(Remote<List<Meeting>>())
        private set
    var detail by mutableStateOf(Remote<DetailData>())
        private set
    var applications by mutableStateOf(Remote<Pair<Meeting, List<Application>>>())
        private set
    var hasMore by mutableStateOf(false)
        private set

    val canGoBack get() = busy || screen != Screen.Feed

    fun close() {
        scope.cancel()
        api.close()
    }

    fun back() {
        if (busy) return
        when (val current = screen) {
            is Screen.Applications -> go(Screen.Detail(current.id))
            Screen.Auth -> browse()
            Screen.Feed -> Unit
            else -> go(Screen.Feed)
        }
    }

    fun browse() = go(afterAuth.takeIf { it is Screen.Detail } ?: Screen.Feed)

    fun signIn(destination: Screen = Screen.Feed) {
        afterAuth = destination
        go(Screen.Auth)
    }

    fun signOut() {
        if (busy) return
        session = null
        auth = AuthForm()
        draft = EventForm()
        creationKeys.clear()
        submittedCreate = null
        signIn()
    }

    fun openCreate() {
        if (busy) return
        draft = EventForm(city = city)
        creationKeys.clear()
        submittedCreate = null
        if (session == null) signIn(Screen.Create) else go(Screen.Create)
    }

    fun openMeeting(id: String) = go(Screen.Detail(id))

    fun openApplications(id: String) = go(Screen.Applications(id))

    fun selectCity(value: String) {
        city = value.trim()
        refreshFeed()
    }

    private fun go(destination: Screen) {
        query?.cancel()
        query = null
        fieldErrors = emptyMap()
        actionError = null
        uncertain = false
        info = null
        detail = Remote()
        applications = Remote()
        if (destination == Screen.Auth) auth = AuthForm()
        screen = destination
        when (destination) {
            Screen.Feed -> refreshFeed()
            is Screen.Detail -> refreshDetail(destination.id)
            is Screen.Applications -> refreshApplications(destination.id)
            else -> Unit
        }
    }

    fun updateAuth(field: Field, form: AuthForm) {
        auth = form
        fieldErrors = fieldErrors - field
    }

    fun setRegistration(registering: Boolean) {
        if (busy || auth.registering == registering) return
        auth = auth.copy(registering = registering)
        fieldErrors = emptyMap()
        actionError = null
        uncertain = false
    }

    fun submitAuth() {
        if (busy) return
        val form = auth
        fieldErrors = form.errors()
        if (fieldErrors.isNotEmpty()) return
        action {
            session = api.authenticate(form.email, form.password, form.name.takeIf { form.registering })
            auth = AuthForm()
            go(afterAuth)
        }
    }

    fun updateDraft(field: Field? = null, form: EventForm) {
        draft = form
        if (field != null) {
            fieldErrors = fieldErrors - field
            if (field == Field.TIME) fieldErrors = fieldErrors - Field.DATE
            if (field == Field.LATITUDE || field == Field.LONGITUDE) fieldErrors = fieldErrors - Field.PLACE
        }
        if (!form.coordinates) fieldErrors = fieldErrors - Field.LATITUDE - Field.LONGITUDE
    }

    fun submitEvent() {
        val account = session ?: return
        if (busy) return
        val form = draft
        // A replay of an unchanged request must remain eligible, even if its start time has passed.
        val previous = submittedCreate
        val possibleReplay = if (uncertain && previous != null) runCatching { form.input() }.getOrNull() == previous else false
        fieldErrors = if (possibleReplay) emptyMap() else form.errors()
        if (fieldErrors.isNotEmpty()) return
        val input = form.input()
        val key = creationKeys.getOrPut(input) { Random.nextBytes(16).joinToString("") { it.toUByte().toString(16).padStart(2, '0') } }
        submittedCreate = input
        action {
            val result = api.create(input, key, account)
            creationKeys.clear()
            submittedCreate = null
            go(Screen.Detail(result.id))
            info = "Встреча создана."
        }
    }

    fun refreshFeed(loadMore: Boolean = false) {
        if (loadMore && (feed.loading || !hasMore)) return
        val next = if (loadMore) page + 1 else 0
        val previous = if (loadMore) feed.data.orEmpty() else emptyList()
        val filter = city
        launchQuery {
            feed = Remote(previous.takeIf { loadMore }, loading = true)
            try {
                val result = api.feed(filter, next)
                page = next
                hasMore = result.size == SobralisApi.PageSize && next < 10_000
                feed = Remote((previous + result).distinctBy(Meeting::id))
            } catch (error: RequestFailure) {
                feed = Remote(previous.takeIf { loadMore }, error = error.message)
            }
        }
    }

    fun refreshDetail(id: String) {
        launchQuery { loadDetail(id) }
    }

    private suspend fun loadDetail(id: String) {
        val account = session
        val prior = detail.data
        detail = Remote(prior, loading = true)
        try {
            val meeting = api.meeting(id, account)
            val application = if (account != null && account.user.id != meeting.organizerId) api.myApplication(id, account) else null
            detail = Remote(DetailData(meeting, application))
        } catch (error: RequestFailure) {
            detail = Remote(prior, error = error.message)
        }
    }

    fun refreshApplications(id: String) {
        launchQuery { loadApplications(id) }
    }

    private suspend fun loadApplications(id: String) {
        val account = session ?: return
        val prior = applications.data
        applications = Remote(prior, loading = true)
        try {
            val meeting = api.meeting(id, account)
            applications = Remote(meeting to api.applications(id, account))
        } catch (error: RequestFailure) {
            applications = Remote(prior, error = error.message)
        }
    }

    fun apply(id: String) {
        val account = session ?: return
        val current = detail.data ?: return
        if (detail.loading || detail.error != null || current.application != null || !current.meeting.isOpen()) return
        action(reconcile = { loadDetail(id) }) {
            val application = api.apply(id, account)
            detail = Remote(current.copy(application = application))
            info = "Заявка отправлена."
        }
    }

    fun decide(id: String, applicationId: String, decision: ApplicationStatus) {
        val account = session ?: return
        val (meeting, items) = applications.data ?: return
        if (applications.loading || applications.error != null || !meeting.isOpen()) return
        if (items.none { it.id == applicationId && it.status == ApplicationStatus.PENDING }) return
        action(reconcile = { loadApplications(id) }) {
            val updated = api.decide(id, applicationId, decision, account)
            applications = Remote(meeting to items.map { if (it.id == updated.id) updated else it })
            info = if (decision == ApplicationStatus.APPROVED) "Заявка одобрена." else "Заявка отклонена."
        }
    }

    private fun launchQuery(block: suspend () -> Unit) {
        query?.cancel()
        query = scope.launch { block() }
    }

    private fun action(reconcile: (suspend () -> Unit)? = null, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        actionError = null
        uncertain = false
        info = null
        scope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: RequestFailure) {
                actionError = error.message
                uncertain = error.uncertain
                reconcile?.invoke()
            } finally {
                busy = false
            }
        }
    }
}
