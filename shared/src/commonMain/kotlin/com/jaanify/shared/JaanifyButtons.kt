package com.jaanify.shared

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.unit.dp

/** Shared native action primitives: fixed design radius, minimum visual height, text can grow. */
@Composable
internal fun JaanifyButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = JaanifyDesign.buttonHeight),
        enabled = enabled, shape = RoundedCornerShape(JaanifyDesign.fieldRadius), content = content)
}

@Composable
internal fun JaanifyOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = JaanifyDesign.buttonHeight),
        enabled = enabled, shape = RoundedCornerShape(JaanifyDesign.fieldRadius),
        border = BorderStroke(1.dp, JaanifyDesign.stroke), content = content)
}
