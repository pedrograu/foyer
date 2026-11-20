@file:OptIn(ExperimentalTvMaterial3Api::class)

package io.github.pedrograu.tvhome.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import io.github.pedrograu.tvhome.Poster
import io.github.pedrograu.tvhome.SearchState

/**
 * Search: a text box (the TV's keyboard opens on it) and matching movies and shows as a
 * poster grid, updated as you type. "Done" on the keyboard moves down to the results.
 */
@Composable
internal fun SearchScreen(
    search: SearchState,
    onQuery: (String) -> Unit,
    onOpen: (Poster) -> Unit,
    onLongPress: (Poster) -> Unit,
    requester: (String) -> FocusRequester,
) {
    val box = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    var boxFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { box.requestFocus() }
    }
    Column(Modifier.fillMaxSize().padding(top = 16.dp)) {
        BasicTextField(
            value = search.query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 20.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.moveFocus(FocusDirection.Down) }),
            modifier = Modifier
                .padding(horizontal = MARGIN)
                .fillMaxWidth(0.6f)
                .focusRequester(box)
                .onFocusChanged { boxFocused = it.isFocused },
            decorationBox = { field ->
                Box(
                    Modifier
                        .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                        .border(2.dp, if (boxFocused) Color.White else Color.Transparent, RoundedCornerShape(12.dp))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                ) {
                    if (search.query.isEmpty()) Text("Search movies and shows", fontSize = 20.sp, color = Palette.muted)
                    field()
                }
            },
        )
        Spacer(Modifier.height(16.dp))
        val status = when {
            search.error != null -> search.error
            search.searching && search.results.isEmpty() -> "Searching…"
            search.query.isNotBlank() && !search.searching && search.results.isEmpty() -> "Nothing found for \"${search.query}\"."
            else -> null
        }
        status?.let { Text(it, fontSize = 15.sp, color = Palette.muted, modifier = Modifier.padding(start = MARGIN, bottom = 8.dp)) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            contentPadding = PaddingValues(start = MARGIN, end = MARGIN, top = 4.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(search.results, key = { it.item.ratingKey }) { poster ->
                PosterCard(poster, onOpen, onLongPress, Modifier.focusRequester(requester("poster:" + poster.item.ratingKey)))
            }
        }
    }
}
