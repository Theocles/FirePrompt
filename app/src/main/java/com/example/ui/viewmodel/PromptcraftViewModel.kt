package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiRepository
import com.example.data.firebase.FirestoreVaultRepository
import com.example.model.CraftStarter
import com.example.model.MessageSender
import com.example.model.RefinementStyle
import com.example.model.SavedPromptItem
import com.example.model.SculptMessage
import com.example.model.SculptedPromptResult
import com.example.model.TargetAiPlatform
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "PromptcraftViewModel"

data class SculptUiState(
    val selectedPlatform: TargetAiPlatform = TargetAiPlatform.CHATGPT,
    val messages: List<SculptMessage> = emptyList(),
    val inputText: String = "",
    val isThinking: Boolean = false,
    val isForging: Boolean = false,
    val forgedResult: SculptedPromptResult? = null,
    val activeRefinements: List<RefinementStyle> = emptyList(),
    val savedPromptId: String? = null,
    val isLiveAiEnabled: Boolean = true,
    val errorMessage: String? = null
) {
    val userTurnCount: Int
        get() = messages.count { it.sender == MessageSender.USER }

    val canForge: Boolean
        get() = userTurnCount >= 1 && !isThinking && !isForging

    val progressFraction: Float
        get() {
            if (forgedResult != null) return 1f
            val totalSteps = selectedPlatform.totalInterviewSteps.coerceAtLeast(1)
            val baseProgress = 0.14f
            val stepProgress = (userTurnCount.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
            return (baseProgress + stepProgress * (0.95f - baseProgress)).coerceIn(0.14f, 0.95f)
        }
}

private sealed interface VaultStreamState {
    data object Loading : VaultStreamState
    data class Loaded(val prompts: List<SavedPromptItem>) : VaultStreamState
    data class Error(val message: String) : VaultStreamState
}

data class VaultUiState(
    val isLoading: Boolean = true,
    val allPrompts: List<SavedPromptItem> = emptyList(),
    val filteredPrompts: List<SavedPromptItem> = emptyList(),
    val searchQuery: String = "",
    val selectedPlatformFilter: TargetAiPlatform? = null,
    val favoritesOnly: Boolean = false,
    val errorMessage: String? = null
)

class PromptcraftViewModel(
    private val aiRepository: AiRepository,
    private val vaultRepository: FirestoreVaultRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _isDarkTheme = MutableStateFlow(true)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _homeSelectedPlatform = MutableStateFlow(TargetAiPlatform.CHATGPT)
    val homeSelectedPlatform: StateFlow<TargetAiPlatform> = _homeSelectedPlatform.asStateFlow()

    private val _sculptState = MutableStateFlow(
        SculptUiState(isLiveAiEnabled = aiRepository.isLiveAiEnabled)
    )
    val sculptState: StateFlow<SculptUiState> = _sculptState.asStateFlow()

    private val _vaultSearchQuery = MutableStateFlow("")
    private val _vaultPlatformFilter = MutableStateFlow<TargetAiPlatform?>(null)
    private val _vaultFavoritesOnly = MutableStateFlow(false)

    private val vaultStream: StateFlow<VaultStreamState> = vaultRepository
        .observePrompts(currentUserId)
        .map<List<SavedPromptItem>, VaultStreamState> { VaultStreamState.Loaded(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing Cloud Prompt Vault", rootError)
            emit(VaultStreamState.Error(rootError.localizedMessage ?: "Failed to sync Prompt Vault."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = VaultStreamState.Loading
        )

    val vaultState: StateFlow<VaultUiState> = combine(
        vaultStream,
        _vaultSearchQuery,
        _vaultPlatformFilter,
        _vaultFavoritesOnly
    ) { stream, query, platform, favOnly ->
        when (stream) {
            is VaultStreamState.Loading -> VaultUiState(
                isLoading = true,
                searchQuery = query,
                selectedPlatformFilter = platform,
                favoritesOnly = favOnly
            )
            is VaultStreamState.Error -> VaultUiState(
                isLoading = false,
                searchQuery = query,
                selectedPlatformFilter = platform,
                favoritesOnly = favOnly,
                errorMessage = stream.message
            )
            is VaultStreamState.Loaded -> {
                val prompts = stream.prompts
                val filtered = prompts.filter { item ->
                    val matchesPlatform = platform == null || item.targetPlatform == platform
                    val matchesFav = !favOnly || item.isFavorite
                    val matchesQuery = query.isBlank() ||
                        item.title.contains(query, ignoreCase = true) ||
                        item.goalSummary.contains(query, ignoreCase = true) ||
                        item.craftedPrompt.contains(query, ignoreCase = true) ||
                        item.targetPlatform.displayName.contains(query, ignoreCase = true)
                    matchesPlatform && matchesFav && matchesQuery
                }
                VaultUiState(
                    isLoading = false,
                    allPrompts = prompts,
                    filteredPrompts = filtered,
                    searchQuery = query,
                    selectedPlatformFilter = platform,
                    favoritesOnly = favOnly,
                    errorMessage = null
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = VaultUiState()
    )

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    init {
        startNewSession(TargetAiPlatform.CHATGPT, initialGoal = null)
    }

    fun toggleTheme() {
        _isDarkTheme.update { !it }
    }

    fun selectHomePlatform(platform: TargetAiPlatform) {
        _homeSelectedPlatform.value = platform
    }

    fun startNewSession(platform: TargetAiPlatform, initialGoal: String? = null) {
        _homeSelectedPlatform.value = platform
        val cleanGoal = initialGoal?.trim().orEmpty()
        val seedMessages = if (cleanGoal.isNotEmpty()) {
            listOf(
                SculptMessage(
                    id = UUID.randomUUID().toString(),
                    sender = MessageSender.USER,
                    text = cleanGoal
                )
            )
        } else {
            emptyList()
        }

        _sculptState.value = SculptUiState(
            selectedPlatform = platform,
            messages = seedMessages,
            isThinking = true,
            isLiveAiEnabled = aiRepository.isLiveAiEnabled
        )

        viewModelScope.launch {
            try {
                val opening = aiRepository.generateOpeningMessage(
                    platform = platform,
                    initialGoal = cleanGoal.ifBlank { null }
                )
                _sculptState.update { state ->
                    state.copy(
                        messages = state.messages + opening,
                        isThinking = false,
                        errorMessage = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Opening generation timed out", e)
                _sculptState.update {
                    it.copy(
                        isThinking = false,
                        errorMessage = "Gemini timed out while starting your session. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start studio session", e)
                _sculptState.update {
                    it.copy(
                        isThinking = false,
                        errorMessage = e.localizedMessage ?: "Unable to start studio session."
                    )
                }
            }
        }
    }

    fun startFromStarter(starter: CraftStarter) {
        startNewSession(
            platform = starter.suggestedPlatform,
            initialGoal = starter.initialGoal
        )
    }

    fun switchSessionPlatform(newPlatform: TargetAiPlatform) {
        val current = _sculptState.value
        if (current.selectedPlatform == newPlatform) return

        val existingForged = current.forgedResult
        if (existingForged != null) {
            adaptForgedPrompt(newPlatform)
        } else {
            _sculptState.update { it.copy(selectedPlatform = newPlatform) }
            if (current.userTurnCount == 0) {
                startNewSession(newPlatform, initialGoal = null)
            } else {
                _snackbarEvents.tryEmit("Switched instrument to ${newPlatform.displayName}")
            }
        }
    }

    fun updateInputText(text: String) {
        _sculptState.update { it.copy(inputText = text) }
    }

    fun sendUserMessage(overrideText: String? = null) {
        val current = _sculptState.value
        val textToSend = (overrideText ?: current.inputText).trim()
        if (textToSend.isEmpty() || current.isThinking || current.isForging) return

        val userMsg = SculptMessage(
            id = UUID.randomUUID().toString(),
            sender = MessageSender.USER,
            text = textToSend
        )
        val updatedMessages = current.messages + userMsg
        val newUserTurns = updatedMessages.count { it.sender == MessageSender.USER }

        _sculptState.update {
            it.copy(
                messages = updatedMessages,
                inputText = if (overrideText == null) "" else it.inputText,
                isThinking = true,
                forgedResult = null,
                savedPromptId = null,
                errorMessage = null
            )
        }

        viewModelScope.launch {
            try {
                val reply = aiRepository.generateFollowUpMessage(
                    platform = current.selectedPlatform,
                    conversation = updatedMessages,
                    userTurnCount = newUserTurns
                )
                _sculptState.update { state ->
                    state.copy(
                        messages = state.messages + reply,
                        isThinking = false,
                        errorMessage = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Follow-up generation timed out", e)
                _sculptState.update {
                    it.copy(
                        isThinking = false,
                        errorMessage = "Gemini timed out while crafting a follow-up. Tap send or Forge Now to retry."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Follow-up generation failed", e)
                _sculptState.update {
                    it.copy(
                        isThinking = false,
                        errorMessage = e.localizedMessage ?: "Failed to generate follow-up."
                    )
                }
            }
        }
    }

    fun forgeMasterPrompt() {
        val current = _sculptState.value
        if (!current.canForge) return

        _sculptState.update {
            it.copy(isForging = true, errorMessage = null)
        }

        viewModelScope.launch {
            try {
                val result = aiRepository.forgeMasterPrompt(
                    platform = current.selectedPlatform,
                    conversation = current.messages,
                    refinements = current.activeRefinements
                )
                _sculptState.update {
                    it.copy(
                        isForging = false,
                        forgedResult = result,
                        savedPromptId = null,
                        errorMessage = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Forge generation timed out", e)
                _sculptState.update {
                    it.copy(
                        isForging = false,
                        errorMessage = "Forging timed out. Please tap Forge Master Prompt to try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Forge generation failed", e)
                _sculptState.update {
                    it.copy(
                        isForging = false,
                        errorMessage = e.localizedMessage ?: "Could not forge master prompt."
                    )
                }
            }
        }
    }

    fun toggleRefinement(style: RefinementStyle) {
        val current = _sculptState.value
        val updatedRefinements = if (style in current.activeRefinements) {
            current.activeRefinements - style
        } else {
            current.activeRefinements + style
        }

        _sculptState.update {
            it.copy(activeRefinements = updatedRefinements, isForging = true, errorMessage = null)
        }

        viewModelScope.launch {
            try {
                val result = aiRepository.forgeMasterPrompt(
                    platform = current.selectedPlatform,
                    conversation = current.messages,
                    refinements = updatedRefinements
                )
                _sculptState.update {
                    it.copy(
                        isForging = false,
                        forgedResult = result,
                        savedPromptId = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Refinement timed out", e)
                _sculptState.update {
                    it.copy(
                        isForging = false,
                        errorMessage = "Refinement timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Refinement failed", e)
                _sculptState.update {
                    it.copy(
                        isForging = false,
                        errorMessage = e.localizedMessage ?: "Could not refine prompt."
                    )
                }
            }
        }
    }

    fun adaptForgedPrompt(newPlatform: TargetAiPlatform) {
        val current = _sculptState.value
        val existing = current.forgedResult ?: return
        if (existing.targetPlatform == newPlatform) return

        _sculptState.update {
            it.copy(selectedPlatform = newPlatform, isForging = true, errorMessage = null)
        }

        viewModelScope.launch {
            try {
                val adapted = aiRepository.adaptPromptToPlatform(
                    existingResult = existing,
                    newPlatform = newPlatform,
                    conversation = current.messages
                )
                _sculptState.update {
                    it.copy(
                        isForging = false,
                        forgedResult = adapted,
                        savedPromptId = null
                    )
                }
                _snackbarEvents.tryEmit("Adapted blueprint for ${newPlatform.displayName}")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Cross-AI adaptation timed out", e)
                _sculptState.update {
                    it.copy(
                        isForging = false,
                        errorMessage = "Adaptation timed out. Please tap ${newPlatform.displayName} again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cross-AI adaptation failed", e)
                _sculptState.update {
                    it.copy(
                        isForging = false,
                        errorMessage = e.localizedMessage ?: "Adaptation failed."
                    )
                }
            }
        }
    }

    fun dismissBlueprintToContinueSculpting() {
        _sculptState.update { it.copy(forgedResult = null) }
    }

    fun saveForgedPromptToVault() {
        val forged = _sculptState.value.forgedResult ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existingId = _sculptState.value.savedPromptId.orEmpty()
            val item = SavedPromptItem(
                id = existingId,
                title = forged.title,
                targetPlatform = forged.targetPlatform,
                goalSummary = forged.goalSummary,
                craftedPrompt = forged.craftedPrompt,
                artisanNotes = forged.artisanNotes,
                techniquesUsed = forged.techniquesUsed,
                createdAt = now,
                updatedAt = now
            )
            val result = vaultRepository.savePrompt(currentUserId, item)
            result.onSuccess { docId ->
                _sculptState.update { it.copy(savedPromptId = docId) }
                _snackbarEvents.tryEmit("Archived to your Cloud Prompt Vault")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not save prompt to Vault.")
            }
        }
    }

    fun remixSavedPromptInStudio(item: SavedPromptItem) {
        _sculptState.value = SculptUiState(
            selectedPlatform = item.targetPlatform,
            messages = listOf(
                SculptMessage(
                    id = UUID.randomUUID().toString(),
                    sender = MessageSender.USER,
                    text = item.goalSummary
                ),
                SculptMessage(
                    id = UUID.randomUUID().toString(),
                    sender = MessageSender.ARTISAN,
                    stageTag = "Remixing Vault Piece",
                    text = "Loaded \"${item.title}\" onto the ${item.targetPlatform.displayName} bench. Adapt it for another AI, apply craft refinements, or add new instructions below.",
                    suggestionChips = listOf(
                        "Make it punchier and more direct",
                        "Add a self-critique step before the final output"
                    )
                )
            ),
            forgedResult = SculptedPromptResult(
                title = item.title,
                targetPlatform = item.targetPlatform,
                craftedPrompt = item.craftedPrompt,
                artisanNotes = item.artisanNotes,
                techniquesUsed = item.techniquesUsed,
                goalSummary = item.goalSummary,
                isPreviewSample = !aiRepository.isLiveAiEnabled
            ),
            savedPromptId = item.id,
            isLiveAiEnabled = aiRepository.isLiveAiEnabled
        )
    }

    fun updateVaultSearch(query: String) {
        _vaultSearchQuery.value = query
    }

    fun selectVaultPlatformFilter(platform: TargetAiPlatform?) {
        _vaultPlatformFilter.value = platform
    }

    fun toggleVaultFavoritesFilter() {
        _vaultFavoritesOnly.update { !it }
    }

    fun toggleFavoritePrompt(item: SavedPromptItem) {
        viewModelScope.launch {
            val result = vaultRepository.toggleFavorite(
                userId = currentUserId,
                promptId = item.id,
                currentlyFavorite = item.isFavorite
            )
            result.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not update favorite.")
            }
        }
    }

    fun deleteSavedPrompt(id: String) {
        viewModelScope.launch {
            val result = vaultRepository.deletePrompt(currentUserId, id)
            result.onSuccess {
                _snackbarEvents.tryEmit("Removed from Cloud Vault")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not delete prompt.")
            }
        }
    }

    fun notifyMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }
}
