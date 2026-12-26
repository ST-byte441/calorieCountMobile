package app.caloriecount.ui.common

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * The usual drag handle, for sheets with typing in them. The sheet closes when its handle is tapped, so this one
 * keeps taps to itself. Swiping down and a screen reader's close action still work.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetHandle() = BottomSheetDefaults.DragHandle(Modifier.pointerInput(Unit) { detectTapGestures { } })
