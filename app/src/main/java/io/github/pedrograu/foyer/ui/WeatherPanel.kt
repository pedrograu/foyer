package io.github.pedrograu.foyer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.github.pedrograu.foyer.WeatherSearch
import io.github.pedrograu.foyer.weather.WeatherPlace

/**
 * Where the weather is for: type a city and pick it, or go back to the place guessed from the
 * TV's internet address. Opened from Foyer settings.
 */
@Composable
internal fun WeatherPanel(
    search: WeatherSearch,
    current: WeatherPlace?,
    onQuery: (String) -> Unit,
    onChoose: (WeatherPlace?) -> Unit,
    onDismiss: () -> Unit,
) {
    Popup(alignment = Alignment.Center, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val box = remember { FocusRequester() }
        val focus = LocalFocusManager.current
        var boxFocused by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { box.requestFocus() }
        }
        Column(
            Modifier.width(420.dp).background(Palette.surface, RoundedCornerShape(16.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Weather", fontSize = 13.sp, color = Palette.muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            Text(
                when {
                    current == null -> "Finding where you are…"
                    current.fromInternet -> "Showing ${current.name}, guessed from your internet address."
                    else -> "Showing ${current.name}."
                },
                fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            )
            BasicTextField(
                value = search.query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.moveFocus(FocusDirection.Down) }),
                modifier = Modifier.fillMaxWidth().focusRequester(box).onFocusChanged { boxFocused = it.isFocused },
                decorationBox = { field ->
                    Box(
                        Modifier
                            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                            .border(2.dp, if (boxFocused) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        if (search.query.isEmpty()) Text("Type your city", fontSize = 17.sp, color = Palette.muted)
                        field()
                    }
                },
            )
            val status = when {
                search.error != null -> search.error
                search.searching && search.results.isEmpty() -> "Searching…"
                search.query.isNotBlank() && !search.searching && search.results.isEmpty() -> "No place called \"${search.query.trim()}\"."
                else -> null
            }
            status?.let { Text(it, fontSize = 14.sp, color = Palette.muted, modifier = Modifier.padding(12.dp)) }
            search.results.forEach { place ->
                PlaceRow(place.name, place.detail) { onChoose(place) }
            }
            if (current?.fromInternet == false) {
                PlaceRow("Automatic", "Guess from your internet address") { onChoose(null) }
            }
        }
    }
}

@Composable
private fun PlaceRow(title: String, detail: String?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Palette.background,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(title, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let {
                Text(it, fontSize = 12.sp, color = LocalContentColor.current.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
