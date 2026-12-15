package app.liferpg.core.design.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

internal fun Modifier.semanticsDescription(text: String): Modifier = semantics { contentDescription = text }
