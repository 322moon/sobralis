package sobralis.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun AuthScreen(state: AppState) {
    val form = state.auth
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        Cover(CoverScene.SKATING, Modifier.fillMaxWidth().height(if (form.registering) 172.dp else 216.dp))
        Column(
            Modifier.offset(y = (-18).dp).clip(RoundedCornerShape(topStart = 25.dp, topEnd = 25.dp))
                .background(Paper).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Brand()
            Heading(if (form.registering) "Давай знакомиться" else "С кем пойдём?", 32)
            Text(if (form.registering) "Создай аккаунт, чтобы собирать встречи." else "Находи встречи или собирай своих.", color = Muted)
            Row(
                Modifier.fillMaxWidth().clip(Rounded).background(Gray).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for ((register, label) in listOf(false to "Вход", true to "Регистрация")) {
                    ActionButton(
                        label, { state.setRegistration(register) }, Modifier.weight(1f),
                        enabled = !state.busy, surface = if (register == form.registering) Color.White else Gray, textColor = Ink,
                    )
                }
            }
            if (form.registering) {
                FieldInput(
                    "Имя", form.name, { state.updateAuth(Field.NAME, state.auth.copy(name = it)) },
                    enabled = !state.busy, placeholder = "Как тебя зовут?", error = state.fieldErrors[Field.NAME],
                )
            }
            FieldInput(
                "Электронная почта", form.email, { state.updateAuth(Field.EMAIL, state.auth.copy(email = it)) },
                enabled = !state.busy, placeholder = "alex@example.com", error = state.fieldErrors[Field.EMAIL],
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            FieldInput(
                "Пароль", form.password, { state.updateAuth(Field.PASSWORD, state.auth.copy(password = it)) },
                enabled = !state.busy, placeholder = if (form.registering) "От 8 символов" else "Введи пароль",
                error = state.fieldErrors[Field.PASSWORD], keyboard = KeyboardOptions(keyboardType = KeyboardType.Password), password = true,
            )
            ErrorBox(state.actionError)
            if (form.registering && state.uncertain) {
                Text("Аккаунт мог уже сохраниться. Попробуй войти с той же почтой и паролем.", color = Muted)
            }
            ActionButton(
                if (state.busy) "Подождите…" else if (form.registering) "Создать аккаунт" else "Войти",
                { focus.clearFocus(); state.submitAuth() }, enabled = !state.busy,
            )
            TextButton(onClick = state::browse, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Посмотреть встречи без входа")
            }
        }
    }
}

@Composable
internal fun CreateScreen(state: AppState) {
    val form = state.draft
    val errors = state.fieldErrors
    val focus = LocalFocusManager.current
    val enabled = !state.busy

    Column(Modifier.fillMaxSize().imePadding()) {
        Header("Новая встреча", state::back, enabled = enabled)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            FieldInput(
                "Название", form.title, { state.updateDraft(Field.TITLE, state.draft.copy(title = it)) },
                enabled = enabled, placeholder = "Вечер настолок", error = errors[Field.TITLE],
            )
            FieldInput(
                "Описание", form.description, { state.updateDraft(Field.DESCRIPTION, state.draft.copy(description = it)) },
                enabled = enabled, placeholder = "Расскажи, что вы будете делать", error = errors[Field.DESCRIPTION], multiline = true,
            )
            FieldInput(
                "Город", form.city, { state.updateDraft(Field.CITY, state.draft.copy(city = it)) },
                enabled = enabled, placeholder = "Санкт-Петербург", error = errors[Field.CITY],
            )
            FieldInput(
                "Место для всех", form.place, { state.updateDraft(Field.PLACE, state.draft.copy(place = it)) },
                enabled = enabled, placeholder = "Например, м. Петроградская", error = errors[Field.PLACE],
            )
            TextButton(onClick = { state.updateDraft(form = state.draft.copy(coordinates = !form.coordinates)) }, enabled = enabled) {
                Text(if (form.coordinates) "Скрыть координаты" else "Указать координаты публичного места")
            }
            if (form.coordinates) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldInput(
                        "Широта", form.latitude, { state.updateDraft(Field.LATITUDE, state.draft.copy(latitude = it)) },
                        Modifier.weight(1f), enabled, "55.75", errors[Field.LATITUDE],
                    )
                    FieldInput(
                        "Долгота", form.longitude, { state.updateDraft(Field.LONGITUDE, state.draft.copy(longitude = it)) },
                        Modifier.weight(1f), enabled, "37.62", errors[Field.LONGITUDE],
                    )
                }
            }
            FieldInput(
                "Точный адрес · необязательно", form.privateAddress,
                { state.updateDraft(Field.PRIVATE_ADDRESS, state.draft.copy(privateAddress = it)) },
                enabled = enabled, placeholder = "Улица, дом, квартира", error = errors[Field.PRIVATE_ADDRESS],
            )
            Text("Виден участнику после одобрения заявки", color = Muted, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldInput(
                    "Дата", form.date, { state.updateDraft(Field.DATE, state.draft.copy(date = it)) },
                    Modifier.weight(1f), enabled, "ГГГГ-ММ-ДД",
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                FieldInput(
                    "Время · местное", form.time, { state.updateDraft(Field.TIME, state.draft.copy(time = it)) },
                    Modifier.weight(1f), enabled, "ЧЧ:ММ",
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
            }
            errors[Field.DATE]?.let { Text(it, color = RedInk, fontSize = 13.sp) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Сколько гостей?", fontWeight = FontWeight.Bold)
                    Text("От 1 до 100, без тебя", color = Muted, fontSize = 13.sp)
                }
                Surface(color = Color.White, shape = Rounded) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { state.updateDraft(form = state.draft.copy(capacity = form.capacity - 1)) },
                            enabled = enabled && form.capacity > 1, modifier = Modifier.width(45.dp),
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("−", fontSize = 22.sp) }
                        Text(form.capacity.toString(), modifier = Modifier.width(29.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                        TextButton(
                            onClick = { state.updateDraft(form = state.draft.copy(capacity = form.capacity + 1)) },
                            enabled = enabled && form.capacity < 100, modifier = Modifier.width(45.dp),
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("+", fontSize = 22.sp) }
                    }
                }
            }
            ErrorBox(state.actionError)
            if (state.uncertain) {
                Text("Встреча могла сохраниться. Для безопасного повтора оставь поля без изменений.", color = Muted)
            }
            ActionButton(
                if (state.busy) "Создаём встречу…" else if (state.uncertain) "Повторить отправку" else "Создать встречу",
                { focus.clearFocus(); state.submitEvent() }, enabled = enabled,
            )
        }
    }
}
