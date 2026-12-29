package com.lumio.tvremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumio.tvremote.core.DeviceTestCase
import com.lumio.tvremote.core.TestResultStatus
import com.lumio.tvremote.ui.theme.LumioBorder
import com.lumio.tvremote.ui.theme.LumioGreen
import com.lumio.tvremote.ui.theme.LumioRed
import com.lumio.tvremote.ui.theme.LumioSurface
import com.lumio.tvremote.ui.theme.LumioTextSecondary
import com.lumio.tvremote.ui.theme.LumioYellow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestModeScreen(
    testCases: List<DeviceTestCase>,
    onUpdateStatus: (id: Int, status: TestResultStatus) -> Unit,
    onCopyReport: () -> Unit,
    onShareReport: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Real-Device Test Mode", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "All checks default to NOT TESTED. Mark PASS only after verifying on your real OnePlus 12 & Lumio Vision 9.",
            style = MaterialTheme.typography.bodySmall,
            color = LumioTextSecondary,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onCopyReport, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Copy Report")
            }
            OutlinedButton(onClick = onShareReport, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Share")
            }
        }

        testCases.forEach { tc ->
            Card(
                colors = CardDefaults.cardColors(containerColor = LumioSurface),
                border = BorderStroke(1.dp, LumioBorder),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "${tc.id}. ${tc.title}",
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            tc.status.label,
                            fontWeight = FontWeight.Bold,
                            color = when (tc.status) {
                                TestResultStatus.PASS -> LumioGreen
                                TestResultStatus.FAIL -> LumioRed
                                TestResultStatus.NOT_TESTED -> LumioYellow
                            },
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Text(
                        "${tc.category} • ${tc.detail}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumioTextSecondary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TestResultStatus.entries.forEach { status ->
                            FilterChip(
                                selected = tc.status == status,
                                onClick = { onUpdateStatus(tc.id, status) },
                                label = { Text(status.label) },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}
