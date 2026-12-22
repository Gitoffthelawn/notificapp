package dev.gaferneira.notificapp.features.databrowser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.GroupedRowPosition
import dev.gaferneira.notificapp.core.designsystem.component.groupedRowBackground
import dev.gaferneira.notificapp.core.designsystem.component.groupedRowBorder
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.app.AppIcon
import dev.gaferneira.notificapp.core.ui.text.rememberRowTime
import dev.gaferneira.notificapp.domain.model.DataRecord
import dev.gaferneira.notificapp.domain.model.DataRecordField
import dev.gaferneira.notificapp.domain.model.prominentField
import java.util.Locale

/**
 * One captured record, compact: app icon | rule name and time / the prominent value (first currency or
 * number, else the first field) emphasised / the remaining values as label and value pairs. Records of the
 * same day are drawn as one grouped card: [position] picks the corners and the shared edges become an inset
 * hairline divider. Each value is its own text node so it stays findable by its exact text. Tapping opens
 * the source notification.
 */
@Composable
internal fun DataRecordRow(
    record: DataRecord,
    position: GroupedRowPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    val locale = LocalConfiguration.current.locales[0]
    val prominent = record.prominentField()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .groupedRowBackground(position)
            .clickable(role = Role.Button, onClick = onClick)
            .groupedRowBorder(position)
            .heightIn(min = tokens.sizes.minTouchTarget + tokens.spacing.xl)
            .padding(horizontal = tokens.spacing.cardPadding, vertical = tokens.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        AppIcon(packageName = record.packageName, appName = record.appName, size = tokens.sizes.iconBadge)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
            RecordHeader(record = record)
            prominent?.let { ProminentValue(field = it, locale = locale) }
            OtherValues(fields = record.fields.filter { it !== prominent }, locale = locale)
        }
    }
}

@Composable
private fun RecordHeader(record: DataRecord) {
    val tokens = NotificappTheme.tokens
    Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = record.ruleName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = rememberRowTime(record.createdAt),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.textMuted,
            maxLines = 1,
        )
    }
}

/** The headline value of a record: its label small and muted, the value larger and bold. */
@Composable
private fun ProminentValue(field: DataRecordField, locale: Locale) {
    val tokens = NotificappTheme.tokens
    val emptyValue = stringResource(R.string.data_row_value_empty)
    Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.Bottom) {
        Text(
            text = field.name,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(
            text = remember(field, locale) { formatDataValue(field, locale) } ?: emptyValue,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/** The other values as "Label value" pairs that wrap, so a record with many fields stays a few lines tall. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OtherValues(fields: List<DataRecordField>, locale: Locale) {
    if (fields.isEmpty()) return
    val tokens = NotificappTheme.tokens
    val emptyValue = stringResource(R.string.data_row_value_empty)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs),
    ) {
        fields.forEach { field ->
            Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                Text(
                    text = field.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = remember(field, locale) { formatDataValue(field, locale) } ?: emptyValue,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}
