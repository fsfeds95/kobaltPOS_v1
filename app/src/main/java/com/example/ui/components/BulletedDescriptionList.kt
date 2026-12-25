package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalKobaltColors
import com.example.util.DescriptionListUtils

@Composable
fun BulletedDescriptionList(
    rawDescription: String?,
    modifier: Modifier = Modifier,
    maxItems: Int? = null,
    maxLinesPerItem: Int = Int.MAX_VALUE,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    bulletColor: Color = LocalKobaltColors.current.cyanHighlight,
    bulletSize: Dp = 6.dp,
    bulletTopOffset: Dp = 7.dp,
    itemSpacing: Dp = 6.dp,
) {
    val allItems = remember(rawDescription) {
        DescriptionListUtils.parseDescriptionLines(rawDescription)
    }
    if (allItems.isEmpty()) return

    val visibleItems = remember(allItems, maxItems) {
        if (maxItems != null && maxItems > 0) allItems.take(maxItems) else allItems
    }
    val remainingCount = (allItems.size - visibleItems.size).coerceAtLeast(0)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(itemSpacing),
    ) {
        visibleItems.forEach { itemText ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = bulletTopOffset)
                        .size(bulletSize)
                        .clip(CircleShape)
                        .background(bulletColor),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = itemText,
                    style = textStyle,
                    color = textColor,
                    maxLines = maxLinesPerItem,
                    overflow = if (maxLinesPerItem < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (remainingCount > 0) {
            Text(
                text = "+$remainingCount más",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = bulletColor,
                modifier = Modifier.padding(start = bulletSize + 8.dp),
            )
        }
    }
}
