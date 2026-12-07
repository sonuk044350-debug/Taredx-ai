package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.*
import com.example.ui.components.LiveTradingChart
import com.example.ui.theme.*
import com.example.ui.viewmodel.TradexViewModel
import java.util.Locale

@Composable
fun MarketsTerminalScreen(
    viewModel: TradexViewModel,
    modifier: Modifier = Modifier
) {
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedInstrument by viewModel.selectedInstrument.collectAsStateWithLifecycle()
    val selectedTimeframe by viewModel.selectedTimeframe.collectAsStateWithLifecycle()
    val marketState by viewModel.marketState.collectAsStateWithLifecycle()
    val boardroomState by viewModel.boardroomState.collectAsStateWithLifecycle()
    val alertsState by viewModel.priceAlerts.collectAsStateWithLifecycle()

    var alertTargetText by remember { mutableStateOf("") }
    var alertCondition by remember { mutableStateOf("ABOVE") }
    var alertNote by remember { mutableStateOf("") }

    // Position Size & Risk Calculator Tool state
    var accountBalanceText by remember { mutableStateOf("10000") }
    var riskPercentText by remember { mutableStateOf("1.0") }

    val snapshot = (marketState as? UiState.Success)?.data

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianDeep),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "GLOBAL MARKETS & QUANT TOOLS",
                        style = MaterialTheme.typography.titleLarge,
                        color = ChampagneGold
                    )
                    Text(
                        text = "Live Feeds • SMC / ICT Zones • Risk Calculator • Alerts",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(
                    onClick = { viewModel.refreshMarketData() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh market", tint = ElectricCyan)
                }
            }
        }

        // Category Tabs
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MarketCategory.entries.forEach { cat ->
                    val active = cat == selectedCategory
                    FilterChip(
                        selected = active,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(cat.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                            selectedLabelColor = ElectricCyan,
                            containerColor = ObsidianSurface,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = active,
                            borderColor = ObsidianBorder,
                            selectedBorderColor = ElectricCyan
                        )
                    )
                }
            }
        }

        // Instruments in selected category
        item {
            val instruments = GlobalMarkets.instruments.filter { it.category == selectedCategory }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                instruments.forEach { inst ->
                    val active = inst.displaySymbol == selectedInstrument.displaySymbol
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) ChampagneGold.copy(alpha = 0.2f) else ObsidianSurface,
                        border = BorderStroke(1.dp, if (active) ChampagneGold else ObsidianBorder),
                        modifier = Modifier
                            .clickable { viewModel.selectInstrument(inst) }
                            .minimumInteractiveComponentSize()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = inst.displaySymbol,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) ChampagneGold else TextPrimary
                            )
                            Text(
                                text = inst.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }

        // Timeframes
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Timeframe.entries.forEach { tf ->
                    val active = tf == selectedTimeframe
                    FilterChip(
                        selected = active,
                        onClick = { viewModel.selectTimeframe(tf) },
                        label = { Text(tf.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ObsidianElevated,
                            selectedLabelColor = ChampagneGold
                        )
                    )
                }
            }
        }

        // Live Chart or Loading/Error
        item {
            when (val st = marketState) {
                is UiState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ElectricCyan)
                        }
                    }
                }
                is UiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = BearishContainer,
                        border = BorderStroke(1.dp, BearishCrimson),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(st.message, color = BearishCrimson, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { viewModel.refreshMarketData() }) {
                                Text("Retry Live Feed")
                            }
                        }
                    }
                }
                is UiState.Success -> {
                    LiveTradingChart(
                        snapshot = st.data,
                        masterDecision = boardroomState.masterDecision?.takeIf { it.symbol == st.data.instrument.displaySymbol }
                    )
                }
            }
        }

        // SMC / ICT / Quant / Risk Metrics Grid
        if (snapshot != null) {
            item {
                val m = snapshot.metrics
                val d = snapshot.instrument.decimals.coerceIn(2, 5)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "SMC • ICT • QUANTITATIVE TELEMETRY",
                            style = MaterialTheme.typography.titleSmall,
                            color = ChampagneGold
                        )
                        MetricRow("Market Structure (SMC)", m.marketStructure, ElectricCyan)
                        MetricRow("Liquidity Sweep (ICT)", m.liquiditySweep, ChampagneGold)
                        MetricRow("Premium / Discount", m.premiumDiscountZone, TextPrimary)
                        MetricRow("FVG / Order Blocks", "${m.fvgs.size} FVGs  •  ${m.orderBlocks.size} OBs", BullishEmerald)
                        MetricRow("RSI(14) / Z-Score(20)", "${fmt(m.rsi14, 1)}  •  ${fmt(m.zScore20, 2)}σ", ElectricCyan)
                        MetricRow("ATR(14) / Volume POC", "${fmt(m.atr14, d)}  •  ${fmt(m.volumeProfilePoc, d)}", TextPrimary)
                        MetricRow(
                            "Quant Bullish Probability",
                            "${m.bullishProbabilityScore}%",
                            if (m.bullishProbabilityScore >= 55) BullishEmerald else if (m.bullishProbabilityScore <= 45) BearishCrimson else WaitAmber
                        )
                    }
                }
            }

            // Position Size & Risk Calculator Tool
            item {
                val bal = accountBalanceText.toDoubleOrNull() ?: 10000.0
                val riskPct = (riskPercentText.toDoubleOrNull() ?: 1.0).coerceIn(0.1, 20.0)
                val riskUsd = bal * (riskPct / 100.0)
                val stopDistance = snapshot.metrics.atr14.takeIf { it > 0 }?.times(1.3) ?: (snapshot.currentPrice * 0.01)
                val units = if (stopDistance > 0) riskUsd / stopDistance else 0.0

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "POSITION SIZE & RISK SHIELD CALCULATOR",
                            style = MaterialTheme.typography.titleSmall,
                            color = ElectricCyan
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = accountBalanceText,
                                onValueChange = { accountBalanceText = it },
                                label = { Text("Capital ($)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = riskPercentText,
                                onValueChange = { riskPercentText = it },
                                label = { Text("Risk (%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "Max Risk: $${fmt(riskUsd, 2)}  •  ATR Stop Dist: ${fmt(stopDistance, snapshot.instrument.decimals)}  •  Suggested Size: ${fmt(units, 4)} units",
                            style = MaterialTheme.typography.labelMedium,
                            color = BullishEmerald
                        )
                    }
                }
            }
        }

        // Live Price Alerts Creator + List
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "LIVE PRICE ALERTS (${selectedInstrument.displaySymbol})",
                        style = MaterialTheme.typography.titleSmall,
                        color = ChampagneGold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = alertTargetText,
                            onValueChange = { alertTargetText = it },
                            label = { Text("Target Price") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("alert_target_input")
                        )
                        FilterChip(
                            selected = alertCondition == "ABOVE",
                            onClick = { alertCondition = "ABOVE" },
                            label = { Text("ABOVE") }
                        )
                        FilterChip(
                            selected = alertCondition == "BELOW",
                            onClick = { alertCondition = "BELOW" },
                            label = { Text("BELOW") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = alertNote,
                            onValueChange = { alertNote = it },
                            label = { Text("Optional note (e.g. BSL Sweep)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val price = alertTargetText.toDoubleOrNull()
                                if (price != null && price > 0) {
                                    viewModel.createPriceAlert(selectedInstrument.displaySymbol, price, alertCondition, alertNote)
                                    alertTargetText = ""
                                    alertNote = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianDeep),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("create_alert_button")
                        ) {
                            Icon(Icons.Rounded.AddAlert, contentDescription = "Arm price alert")
                        }
                    }
                }
            }
        }

        val alerts = (alertsState as? UiState.Success)?.data ?: emptyList()
        items(alerts, key = { it.id }) { alert ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ObsidianElevated,
                border = BorderStroke(1.dp, if (alert.triggered) BullishEmerald else ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${alert.symbol} ${alert.condition} ${alert.targetPrice}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (alert.triggered) BullishEmerald else TextPrimary
                        )
                        Text(
                            text = if (alert.triggered) "TRIGGERED" else "ARMED • ${alert.note.orEmpty().ifBlank { "Live watch" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (alert.triggered) BullishEmerald else TextSecondary
                        )
                    }
                    IconButton(
                        onClick = { viewModel.deleteAlert(alert.id) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete alert", tint = BearishCrimson)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = valueColor, fontWeight = FontWeight.SemiBold)
    }
}

private fun fmt(v: Double, dec: Int): String = String.format(Locale.US, "%.${dec.coerceIn(1, 5)}f", v)
