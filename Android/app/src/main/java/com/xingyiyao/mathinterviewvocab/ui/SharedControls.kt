package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.core.SubjectSummary
import kotlinx.coroutines.delay

@Composable
fun SubjectDropdown(
    subjects: List<SubjectSummary>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    allowAll: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(subjects.find { it.id == selected }?.name ?: "全部科目", modifier = Modifier.weight(1f))
            Text("▾", modifier = Modifier.padding(start = 8.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (allowAll) DropdownMenuItem(
                text = { Text("全部科目") }, onClick = { open = false; onSelect(null) },
                trailingIcon = { if (selected == null) Icon(Icons.Outlined.Check, null) },
            )
            subjects.forEach { subject ->
                DropdownMenuItem(
                    text = { Text(subject.name) },
                    onClick = { open = false; onSelect(subject.id) },
                    trailingIcon = { if (selected == subject.id) Icon(Icons.Outlined.Check, null) },
                )
            }
        }
    }
}

/**
 * 7. 开关联动：点组内开关，同组其他开关仅做涟漪式震动，状态功能不变。
 */
@Composable
fun ChoiceRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    enabled: Boolean = true,
    supporting: String? = null,
    rippleSignal: Int = 0,
    rippleDistance: Int = 0,
) {
    val shakeX = remember { Animatable(0f) }
    val pulseScale = remember { Animatable(1f) }
    LaunchedEffect(rippleSignal) {
        if (rippleSignal > 0 && rippleDistance > 0) {
            delay(rippleDistance * 28L)
            pulseScale.snapTo(0.985f)
            shakeX.animateTo(7f, tween(45))
            shakeX.animateTo(-5f, tween(45))
            shakeX.animateTo(2.5f, tween(40))
            shakeX.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 500f))
            pulseScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 450f))
        } else if (rippleSignal > 0 && rippleDistance == 0) {
            pulseScale.animateTo(1.02f, tween(70))
            pulseScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 450f))
        }
    }

    Card(
        onClick = onSelect,
        enabled = enabled,
        shape = Academic.Shape,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) Academic.Blue.copy(alpha = if (Academic.IsDark) 0.18f else 0.07f) else Academic.Surface,
        ),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) Academic.Blue else Academic.Grid),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).bounceClick(enabled).graphicsLayer {
            translationX = shakeX.value
            scaleX = pulseScale.value
            scaleY = pulseScale.value
        },
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null, enabled = enabled)
            Column(Modifier.weight(1f).padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, color = Academic.Ink, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                if (supporting != null) Text(supporting, color = Academic.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
