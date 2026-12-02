package com.q99.tunnel.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.q99.tunnel.ui.theme.Q99Theme
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation

@Composable
fun Q99LogoMark(modifier: Modifier = Modifier, strokeColor: Color = Q99Theme.colors.accent) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = size.minDimension * 0.14f, cap = StrokeCap.Round)
        val r = size.minDimension * 0.30f
        val cx = size.width * 0.45f
        val cy = size.height * 0.45f
        drawCircle(
            color = strokeColor,
            radius = r,
            center = Offset(cx, cy),
            style = stroke
        )
        drawLine(
            color = strokeColor,
            start = Offset(cx + r * 0.55f, cy + r * 0.55f),
            end = Offset(size.width * 0.84f, size.height * 0.84f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = Q99Theme.colors.textSecondary,
        modifier = Modifier.padding(bottom = 6.dp, top = 4.dp)
    )
}

@Composable
fun Q99Card(
    modifier: Modifier = Modifier,
    padding: Dp = 14.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = Q99Theme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(12.dp))
            .padding(padding),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

@Composable
fun Q99SwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = Q99Theme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            color = c.textPrimary,
            modifier = Modifier.weight(1f).padding(end = 10.dp)
        )
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (checked) c.accent else c.track)
                .border(1.dp, if (checked) c.accent else c.border, RoundedCornerShape(11.dp))
                .padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (checked) Color.White else c.surface)
            )
        }
    }
}

@Composable
fun Q99TextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    isSecret: Boolean = false,
    minHeight: Dp = 38.dp,
    modifier: Modifier = Modifier
) {
    val c = Q99Theme.colors
    var revealed by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (label.isNotEmpty()) {
            Text(
                text = label,
                fontSize = 11.sp,
                color = c.textSecondary,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (singleLine) minHeight else 76.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.surfaceAlt)
                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = singleLine,
                visualTransformation = if (isSecret && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
                textStyle = TextStyle(color = c.textPrimary, fontSize = 12.5.sp),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.weight(1f)
            )
            if (isSecret && singleLine) {
                Text(
                    text = if (revealed) "Hide" else "Show",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.accent,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clickable { revealed = !revealed }
                )
            }
        }
    }
}

@Composable
fun <T> Q99Dropdown(
    label: String,
    items: List<T>,
    selectedItem: T,
    itemLabel: (T) -> String,
    onSelected: (T) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val c = Q99Theme.colors
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (label.isNotEmpty()) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = c.textPrimary,
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surfaceAlt)
                    .border(
                        1.dp,
                        if (expanded) c.accent else c.border,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(enabled = enabled) { expanded = true }
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = itemLabel(selectedItem),
                    fontSize = 12.5.sp,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ChevronIcon(down = !expanded, tint = c.textSecondary)
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(8.dp))
            ) {
                items.forEach { item ->
                    val isSelected = item == selectedItem
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = itemLabel(item),
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) c.accent else c.textPrimary
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelected(item)
                        },
                        modifier = Modifier.background(
                            if (isSelected) c.accentSoft else Color.Transparent
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun Q99Expander(
    title: String,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = Q99Theme.colors
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceAlt)
            .border(1.dp, c.border, RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = c.textPrimary,
                modifier = Modifier.weight(1f)
            )
            ChevronIcon(down = !expanded, tint = if (expanded) c.accent else c.textSecondary)
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                HorizontalDivider(color = c.border, thickness = 1.dp)
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun Q99Button(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val c = Q99Theme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    !enabled -> c.surfaceAlt.copy(alpha = 0.5f)
                    primary -> c.accent
                    else -> c.surfaceAlt
                }
            )
            .border(
                BorderStroke(1.dp, if (primary) c.accent else c.border),
                RoundedCornerShape(8.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> c.textSecondary
                primary -> Color.White
                else -> c.textPrimary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChevronIcon(down: Boolean, tint: Color) {
    Canvas(modifier = Modifier.size(10.dp)) {
        val path = Path()
        if (down) {
            path.moveTo(1f, size.height * 0.3f)
            path.lineTo(size.width * 0.5f, size.height * 0.72f)
            path.lineTo(size.width - 1f, size.height * 0.3f)
        } else {
            path.moveTo(1f, size.height * 0.72f)
            path.lineTo(size.width * 0.5f, size.height * 0.3f)
            path.lineTo(size.width - 1f, size.height * 0.72f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
