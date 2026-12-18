package sobralis.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sobralis.mobile.resources.Res
import sobralis.mobile.resources.ic_profile
import sobralis.mobile.resources.ic_refresh

@Composable
internal fun FeedScreen(state: AppState) {
    var editingCity by remember { mutableStateOf(false) }
    var showingAccount by remember { mutableStateOf(false) }
    var cityDraft by remember { mutableStateOf("") }
    val feed = state.feed
    val meetings = feed.data.orEmpty()

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Brand()
            if (state.session == null) {
                TextButton(onClick = { state.signIn() }) { Text("Войти") }
            } else {
                RoundIconButton(
                    Res.drawable.ic_profile, "Мой аккаунт", { showingAccount = true },
                    surface = Peach, foreground = YellowInk,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Heading("Куда пойдём?", 29) }
            RoundIconButton(
                Res.drawable.ic_refresh, "Обновить ленту", { state.refreshFeed() },
                enabled = !feed.loading,
            )
        }
        Surface(color = Color.White, shape = Rounded, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
            Row(
                Modifier.clickable { cityDraft = state.city; editingCity = true }.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.city.ifBlank { "Все города" }, Modifier.weight(1f))
                Text("⌄", color = Primary)
            }
        }

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (feed.error != null) {
                item { ErrorBox(feed.error) { state.refreshFeed(loadMore = meetings.isNotEmpty()) } }
            }
            if (feed.loading && meetings.isEmpty()) item { Loading("Загружаем встречи…") }
            if (feed.data?.isEmpty() == true && feed.error == null && !feed.loading) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Cover(CoverScene.SKATING, Modifier.size(110.dp, 86.dp).clip(Rounded))
                            Cover(CoverScene.PHOTO, Modifier.size(110.dp, 86.dp).clip(Rounded))
                        }
                        Heading("Пока нет встреч", 23)
                        Text(
                            if (state.city.isBlank()) "Можешь собрать компанию первым." else "В этом городе пока нет ближайших встреч.",
                            color = Muted, textAlign = TextAlign.Center,
                        )
                        if (state.city.isNotBlank()) TextButton(onClick = { state.selectCity("") }) { Text("Сбросить фильтр") }
                    }
                }
            }
            items(meetings, key = Meeting::id) { meeting ->
                MeetingCard(meeting) { state.openMeeting(meeting.id) }
            }
            if (feed.loading && meetings.isNotEmpty()) item { Loading("Загружаем встречи…") }
            if (state.hasMore && feed.error == null && !feed.loading) {
                item {
                    TextButton(onClick = { state.refreshFeed(loadMore = true) }, modifier = Modifier.fillMaxWidth()) { Text("Показать ещё") }
                }
            }
        }
        ActionButton(
            if (state.session == null) "Войти и создать встречу" else "＋  Создать встречу", state::openCreate,
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
    }

    if (editingCity) {
        AlertDialog(
            onDismissRequest = { editingCity = false },
            title = { Text("Город") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldInput("Название города", cityDraft, { cityDraft = it.take(100) }, placeholder = "Например, Санкт-Петербург")
                    TextButton(onClick = { cityDraft = "Санкт-Петербург" }) { Text("Санкт-Петербург") }
                    TextButton(onClick = { cityDraft = "Москва" }) { Text("Москва") }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingCity = false; state.selectCity(cityDraft) }) { Text("Показать встречи") }
            },
            dismissButton = {
                TextButton(onClick = { editingCity = false; state.selectCity("") }) { Text("Все города") }
            },
        )
    }

    if (showingAccount) {
        state.session?.user?.let { user ->
            AlertDialog(
                onDismissRequest = { showingAccount = false },
                title = { Text("Мой аккаунт") },
                text = { Column { Text(user.name, fontWeight = FontWeight.Bold); Text(user.email, color = Muted) } },
                confirmButton = {
                    TextButton(onClick = { showingAccount = false; state.signOut() }) { Text("Выйти из аккаунта", color = RedInk) }
                },
                dismissButton = { TextButton(onClick = { showingAccount = false }) { Text("Закрыть") } },
            )
        }
    }
}

@Composable
private fun MeetingCard(meeting: Meeting, open: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable(onClick = open), shape = RoundedCornerShape(20.dp), color = Color.White) {
        Column {
            Box {
                Cover(meeting.cover(), Modifier.fillMaxWidth().height(145.dp))
                Box(Modifier.padding(12.dp)) { Badge(dateLabel(meeting.startsAt), if (meeting.cover() == CoverScene.GAMES) Yellow else Lilac) }
            }
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Heading(meeting.title, 22)
                Text("${meeting.place} · гостей до ${meeting.capacity}", color = Muted, fontSize = 14.sp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailScreen(state: AppState, id: String) {
    val result = state.detail
    val data = result.data
    val busy = state.busy || result.loading
    if (data == null) {
        Column(Modifier.fillMaxSize()) {
            Header("Встреча", state::back)
            Column(Modifier.padding(horizontal = 20.dp)) {
                if (result.loading) Loading()
                ErrorBox(result.error) { state.refreshDetail(id) }
            }
        }
        return
    }

    val meeting = data.meeting
    val organizer = state.session?.user?.id == meeting.organizerId
    val status = data.application?.status
    val open = meeting.isOpen()
    val cancelled = meeting.status == "CANCELLED"
    val canWrite = !busy && result.error == null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box {
            Cover(meeting.cover(), Modifier.fillMaxWidth().height(218.dp))
            Row(
                Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ActionButton("‹ Назад", state::back, Modifier.widthIn(min = 88.dp), !state.busy, Color.White, Ink)
                RoundIconButton(
                    Res.drawable.ic_refresh, "Обновить встречу", { state.refreshDetail(id) },
                    enabled = !busy, surface = Color.White, foreground = Ink,
                )
            }
        }
        Column(
            Modifier.offset(y = (-16).dp).clip(RoundedCornerShape(topStart = 25.dp, topEnd = 25.dp))
                .background(Paper).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Heading(meeting.title)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Badge(dateLabel(meeting.startsAt))
                Badge("Гостей до ${meeting.capacity}", Yellow, YellowInk)
            }
            Heading("Место встречи", 19)
            Text(if (meeting.place == meeting.city) meeting.city else "${meeting.city} · ${meeting.place}")
            if (meeting.privateAddress != null && result.error == null && !result.loading && (organizer || (!cancelled && status == ApplicationStatus.APPROVED))) {
                Badge(meeting.privateAddress, Green, GreenInk)
            } else if (!organizer && !cancelled && status != ApplicationStatus.APPROVED) {
                Badge("Точный адрес после одобрения", Gray, Muted)
            }
            Heading("О встрече", 19)
            Text(meeting.description)
            when {
                cancelled -> Badge("Встреча отменена", Red, RedInk)
                organizer -> Badge("Ты организатор")
                status != null -> StatusBadge(status)
                !open -> Badge("Встреча уже началась", Gray, Muted)
                else -> Badge("Участие по заявке")
            }
            if (busy) Loading(if (state.busy) "Отправляем заявку…" else "Обновляем встречу…")
            ErrorBox(result.error) { state.refreshDetail(id) }
            ErrorBox(state.actionError)
            state.info?.let { Text(it, color = GreenInk) }
            when {
                organizer -> ActionButton("Посмотреть заявки", { state.openApplications(id) }, enabled = !busy)
                open && status == null && state.session == null ->
                    ActionButton("Войти и подать заявку", { state.signIn(Screen.Detail(id)) }, enabled = canWrite)
                open && status == null ->
                    ActionButton("Подать заявку", { state.apply(id) }, enabled = canWrite)
                status == ApplicationStatus.PENDING ->
                    RoundIconButton(
                        Res.drawable.ic_refresh, "Обновить статус", { state.refreshDetail(id) },
                        modifier = Modifier.align(Alignment.CenterHorizontally), enabled = !busy,
                    )
                else -> ActionButton("Вернуться в ленту", state::back, enabled = !state.busy)
            }
        }
    }
}

private data class Confirmation(val application: Application, val status: ApplicationStatus)

@Composable
internal fun ApplicationsScreen(state: AppState, id: String) {
    var selected by remember { mutableStateOf<Confirmation?>(null) }
    val result = state.applications
    val busy = state.busy || result.loading
    val data = result.data

    Column(Modifier.fillMaxSize()) {
        Header("Заявки", state::back, { state.refreshApplications(id) }, !state.busy, busy)
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (busy) item { Loading(if (state.busy) "Отправляем решение…" else "Загружаем заявки…") }
            if (result.error != null) item { ErrorBox(result.error) { state.refreshApplications(id) } }
            if (state.actionError != null) item { ErrorBox(state.actionError) }
            state.info?.let { info -> item { Text(info, color = GreenInk) } }
            if (data != null) {
                val (meeting, applications) = data
                val pending = applications.filter { it.status == ApplicationStatus.PENDING }
                val processed = applications.filter { it.status != ApplicationStatus.PENDING }
                item {
                    Surface(color = Color.White, shape = Rounded) {
                        Row(
                            Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Cover(meeting.cover(), Modifier.size(82.dp, 70.dp).clip(Rounded))
                            Column(Modifier.weight(1f)) {
                                Text(meeting.title, fontWeight = FontWeight.Bold)
                                Text(dateLabel(meeting.startsAt), color = Muted)
                                Text("Гостей до ${meeting.capacity}", color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
                item { Heading("Ждут решения · ${pending.size}", 21) }
                if (pending.isEmpty()) item { Text("Пока нет заявок, которые ждут решения.", color = Muted) }
                items(pending, key = Application::id) { application ->
                    ApplicationCard(application) {
                        if (meeting.isOpen()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val enabled = !busy && result.error == null
                                ActionButton(
                                    "Отклонить", { selected = Confirmation(application, ApplicationStatus.REJECTED) },
                                    Modifier.weight(1f), enabled, Gray, Ink,
                                )
                                ActionButton(
                                    "Одобрить", { selected = Confirmation(application, ApplicationStatus.APPROVED) },
                                    Modifier.weight(1f), enabled,
                                )
                            }
                        }
                    }
                }
                item { Heading("Решения", 21) }
                if (processed.isEmpty()) item { Text("Здесь появятся обработанные заявки.", color = Muted) }
                items(processed, key = Application::id) { ApplicationCard(it) {} }
            }
        }
    }

    selected?.let { request ->
        val approve = request.status == ApplicationStatus.APPROVED
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(if (approve) "Одобрить заявку?" else "Отклонить заявку?") },
            text = {
                Text(if (approve) "Гость займёт одно место. Изменить решение нельзя." else "Гость больше не сможет подать заявку на эту встречу.")
            },
            confirmButton = {
                TextButton(onClick = { selected = null; state.decide(id, request.application.id, request.status) }) {
                    Text(if (approve) "Да, одобрить" else "Да, отклонить")
                }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Назад") } },
        )
    }
}

@Composable
private fun ApplicationCard(application: Application, actions: @Composable ColumnScope.() -> Unit) {
    Surface(color = Color.White, shape = Rounded) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("ID ${application.userId.take(6).uppercase()}", fontWeight = FontWeight.Bold)
                    Text(dateLabel(application.createdAt), fontSize = 13.sp, color = Muted)
                }
                StatusBadge(application.status)
            }
            actions()
        }
    }
}
