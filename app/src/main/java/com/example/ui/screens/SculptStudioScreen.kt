package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.MessageSender
import com.example.model.RefinementStyle
import com.example.model.SculptMessage
import com.example.model.TargetAiPlatform
import com.example.ui.components.FirebasePreviewNoticeBanner
import com.example.ui.components.MasterPromptBlueprintCard
import com.example.ui.components.copyPromptToClipboard
import com.example.ui.components.platformIcon
import com.example.ui.components.sharePromptText
import com.example.ui.viewmodel.SculptUiState

@Composable
fun SculptStudioScreen(
    uiState: SculptUiState,
    onSwitchPlatform: (TargetAiPlatform) -> Unit,
    onUpdateInput: (String) -> Unit,
    onSendMessage: (String?) -> Unit,
    onForgePrompt: () -> Unit,
    onToggleRefinement: (RefinementStyle) -> Unit,
    onAdaptPlatform: (TargetAiPlatform) -> Unit,
    onSaveToVault: () -> Unit,
    onContinueSculpting: () -> Unit,
    onNewSession: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progressFraction,
        label = "sculpt_progress"
    )

    LaunchedEffect(uiState.messages.size, uiState.forgedResult != null) {
        val targetIndex = if (uiState.forgedResult != null) {
            uiState.messages.size
        } else {
            (uiState.messages.size - 1).coerceAtLeast(0)
        }
        if (targetIndex >= 0) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            // Studio Header + Progress + Instrument Switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (uiState.selectedPlatform == TargetAiPlatform.AI_STUDIO) {
                                "APP ARCHITECT BENCH"
                            } else {
                                "SCULPTING BENCH"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${uiState.selectedPlatform.displayName} Studio",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    IconButton(
                        onClick = onNewSession,
                        modifier = Modifier.testTag("new_session_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_new_session),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Target AI quick switcher strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TargetAiPlatform.entries.forEach { platform ->
                        val selected = platform == uiState.selectedPlatform
                        FilterChip(
                            selected = selected,
                            onClick = { onSwitchPlatform(platform) },
                            modifier = Modifier.testTag("studio_platform_${platform.id}"),
                            label = { Text(platform.displayName) },
                            leadingIcon = {
                                Icon(
                                    imageVector = platformIcon(platform),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = platform.accentColor.copy(alpha = 0.22f),
                                selectedLeadingIconColor = platform.accentColor,
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                }

                // Sculpting phase meter
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val phaseText = buildPhaseLabel(uiState)
                        Text(
                            text = phaseText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = uiState.selectedPlatform.signatureStyle,
                            style = MaterialTheme.typography.labelSmall,
                            color = uiState.selectedPlatform.accentColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = uiState.selectedPlatform.accentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Conversation + Forged Blueprint Thread
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!uiState.isLiveAiEnabled) {
                    item {
                        FirebasePreviewNoticeBanner()
                    }
                }

                items(uiState.messages, key = { it.id }) { message ->
                    val isLatestMessage = message.id == uiState.messages.lastOrNull()?.id
                    SculptMessageBubble(
                        message = message,
                        accentColor = uiState.selectedPlatform.accentColor,
                        isLatestMessage = isLatestMessage,
                        showSuggestions = isLatestMessage &&
                            uiState.forgedResult == null &&
                            !uiState.isThinking,
                        onChipSelected = { chipText -> onSendMessage(chipText) }
                    )
                }

                if (uiState.isThinking || uiState.isForging) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (uiState.isForging) {
                                    "Forging ${uiState.selectedPlatform.displayName} master prompt…"
                                } else {
                                    "Artisan is preparing the next question & insights…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                val forged = uiState.forgedResult
                if (forged != null) {
                    item(key = "forged_blueprint") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            MasterPromptBlueprintCard(
                                result = forged,
                                isSaved = uiState.savedPromptId != null,
                                activeRefinements = uiState.activeRefinements,
                                onCopy = {
                                    copyPromptToClipboard(context, forged.title, forged.craftedPrompt)
                                    onShowMessage("Master prompt copied to clipboard")
                                },
                                onShare = {
                                    sharePromptText(context, forged.title, forged.craftedPrompt)
                                },
                                onSave = onSaveToVault,
                                onAdaptPlatform = onAdaptPlatform,
                                onToggleRefinement = onToggleRefinement
                            )

                            OutlinedButton(
                                onClick = onContinueSculpting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("continue_sculpting_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EditNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Add More Nuance in Conversation")
                            }
                        }
                    }
                }

                if (uiState.errorMessage != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = uiState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Composer + Forge CTA
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(visible = uiState.canForge && uiState.forgedResult == null) {
                        val totalSteps = uiState.selectedPlatform.totalInterviewSteps
                        val readyForFullForge = uiState.userTurnCount >= totalSteps - 1
                        Button(
                            onClick = onForgePrompt,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("forge_master_prompt_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    uiState.selectedPlatform == TargetAiPlatform.AI_STUDIO && uiState.userTurnCount >= totalSteps ->
                                        "Forge Google AI Studio App Prompt"
                                    uiState.selectedPlatform == TargetAiPlatform.AI_STUDIO ->
                                        "Forge Now (${uiState.userTurnCount}/$totalSteps answered · or keep sculpting)"
                                    readyForFullForge ->
                                        "Forge ${uiState.selectedPlatform.displayName} Master Prompt"
                                    else ->
                                        "Forge Now (or answer above for deeper craft)"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.inputText,
                            onValueChange = onUpdateInput,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_chat_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.hint_chat_reply),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )

                        Surface(
                            onClick = { onSendMessage(null) },
                            enabled = uiState.inputText.isNotBlank() && !uiState.isThinking && !uiState.isForging,
                            shape = CircleShape,
                            color = if (uiState.inputText.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("studio_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send response",
                                    tint = if (uiState.inputText.isNotBlank()) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildPhaseLabel(uiState: SculptUiState): String {
    if (uiState.forgedResult != null) return "Masterpiece Forged"
    if (uiState.selectedPlatform == TargetAiPlatform.AI_STUDIO) {
        return when (uiState.userTurnCount) {
            0 -> "Step 1 of 5 · App Vision & Problem"
            1 -> "Step 2 of 5 · Hero Flows & Screens"
            2 -> "Step 3 of 5 · Visual Vibe & UX"
            3 -> "Step 4 of 5 · Data, AI & Features"
            4 -> "Step 5 of 5 · Polish & Guardrails"
            else -> "Ready to Forge App Blueprint"
        }
    }
    return when (uiState.userTurnCount) {
        0 -> "Step 1 of 3 · Core Vision"
        1 -> "Step 2 of 3 · Audience & Voice"
        2 -> "Step 3 of 3 · Format & Constraints"
        else -> "Ready to Forge Master Prompt"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SculptMessageBubble(
    message: SculptMessage,
    accentColor: Color,
    isLatestMessage: Boolean,
    showSuggestions: Boolean,
    onChipSelected: (String) -> Unit
) {
    val isArtisan = message.sender == MessageSender.ARTISAN
    val hasQuestionInsights = !message.questionWhy.isNullOrBlank() || !message.expectedResult.isNullOrBlank()
    var insightsExpanded by rememberSaveable(message.id) { mutableStateOf(isLatestMessage) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isArtisan) Alignment.Start else Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(if (isArtisan) 0.96f else 0.86f),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isArtisan) 6.dp else 18.dp,
                bottomEnd = if (isArtisan) 18.dp else 6.dp
            ),
            color = if (isArtisan) {
                MaterialTheme.colorScheme.surfaceContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
            border = if (isArtisan) {
                BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
            } else null
        ) {
            Column(
                modifier = Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isArtisan && message.stageTag != null) {
                    Text(
                        text = message.stageTag.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isArtisan) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )

                // Question Explanation & Expected Result Panel (especially for Google AI Studio)
                if (isArtisan && hasQuestionInsights) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .testTag("question_insight_card"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { insightsExpanded = !insightsExpanded }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "WHY THIS MATTERS & EXPECTED RESULT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor
                                )
                                Icon(
                                    imageVector = if (insightsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (insightsExpanded) "Collapse question insights" else "Expand question insights",
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            AnimatedVisibility(visible = insightsExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    if (!message.questionWhy.isNullOrBlank()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Lightbulb,
                                                contentDescription = "Why this question is asked",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .size(16.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "Why I'm asking",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = message.questionWhy,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    if (!message.expectedResult.isNullOrBlank()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.TrackChanges,
                                                contentDescription = "Expected result",
                                                tint = accentColor,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .size(16.dp)
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "Expected result in your app",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = message.expectedResult,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isArtisan && showSuggestions && message.suggestionChips.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                message.suggestionChips.forEachIndexed { index, suggestion ->
                    AssistChip(
                        onClick = { onChipSelected(suggestion) },
                        modifier = Modifier.testTag("suggestion_chip_$index"),
                        label = {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    )
                }
            }
        }
    }
}
