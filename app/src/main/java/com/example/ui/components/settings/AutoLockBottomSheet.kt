package com.example.ui.components.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoLockBottomSheet(
    selectedSeconds: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState()
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("autolock_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(id = R.string.autolock_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            val options = listOf(
                30 to R.string.autolock_30_sec,
                60 to R.string.autolock_1_min,
                120 to R.string.autolock_2_min,
                300 to R.string.autolock_5_min,
                600 to R.string.autolock_10_min,
                900 to R.string.autolock_15_min,
                1800 to R.string.autolock_30_min,
                0 to R.string.autolock_never
            )

            options.forEach { (secs, labelRes) ->
                val label = stringResource(id = labelRes)
                val isSelected = selectedSeconds == secs
                RadioOptionRow(
                    label = label,
                    selected = isSelected,
                    onClick = {
                        onSelect(secs)
                    },
                    modifier = Modifier.testTag("autolock_option_$secs")
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
