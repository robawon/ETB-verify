package com.example.presentation.screens.policy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.PolicyProgressSnapshot
import com.example.data.local.PolicyProgressStore
import com.example.domain.model.PolicyCategory
import com.example.domain.model.PolicyCenterCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class PolicyCenterTab {
    LEARN,
    POLICY,
    QUIZ
}

data class PolicyCenterUiState(
    val selectedTab: PolicyCenterTab = PolicyCenterTab.LEARN,
    val searchQuery: String = "",
    val selectedCategory: PolicyCategory = PolicyCategory.ALL,
    val expandedStepId: String = "step_feel",
    val expandedPolicyId: String? = "pol_proc_1110",
    val progress: PolicyProgressSnapshot = PolicyProgressSnapshot(),
    val currentQuestionIndex: Int = 0,
    val selectedOptionIndex: Int? = null,
    val isAnswerSubmitted: Boolean = false,
    val currentScore: Int = 0,
    val quizFinished: Boolean = false
) {
    val readinessPercent: Int
        get() {
            val totalHabits = PolicyCenterCatalog.handlingHabits.size
            val totalPolicies = PolicyCenterCatalog.policyDirectives.size
            val totalQuestions = PolicyCenterCatalog.quizQuestions.size
            val habitPoints = progress.completedHabits.size.toFloat() / totalHabits
            val policyPoints = progress.acknowledgedPolicies.size.toFloat() / totalPolicies
            val quizPoints = if (progress.quizCompleted) {
                (progress.bestQuizScore.toFloat() / totalQuestions).coerceIn(0.4f, 1f)
            } else {
                0f
            }
            return (((habitPoints * 0.35f) + (policyPoints * 0.35f) + (quizPoints * 0.30f)) * 100f)
                .toInt()
                .coerceIn(0, 100)
        }
}

private data class LocalCenterControls(
    val selectedTab: PolicyCenterTab = PolicyCenterTab.LEARN,
    val searchQuery: String = "",
    val selectedCategory: PolicyCategory = PolicyCategory.ALL,
    val expandedStepId: String = "step_feel",
    val expandedPolicyId: String? = "pol_proc_1110",
    val currentQuestionIndex: Int = 0,
    val selectedOptionIndex: Int? = null,
    val isAnswerSubmitted: Boolean = false,
    val currentScore: Int = 0,
    val quizFinished: Boolean = false
)

class PolicyCenterViewModel(
    private val progressStore: PolicyProgressStore,
    initialTab: PolicyCenterTab = PolicyCenterTab.LEARN
) : ViewModel() {

    private val controls = MutableStateFlow(LocalCenterControls(selectedTab = initialTab))

    val uiState: StateFlow<PolicyCenterUiState> = combine(
        controls,
        progressStore.progress
    ) { ctrl, prog ->
        PolicyCenterUiState(
            selectedTab = ctrl.selectedTab,
            searchQuery = ctrl.searchQuery,
            selectedCategory = ctrl.selectedCategory,
            expandedStepId = ctrl.expandedStepId,
            expandedPolicyId = ctrl.expandedPolicyId,
            progress = prog,
            currentQuestionIndex = ctrl.currentQuestionIndex,
            selectedOptionIndex = ctrl.selectedOptionIndex,
            isAnswerSubmitted = ctrl.isAnswerSubmitted,
            currentScore = ctrl.currentScore,
            quizFinished = ctrl.quizFinished
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PolicyCenterUiState(
            selectedTab = initialTab,
            progress = progressStore.progress.value
        )
    )

    fun selectTab(tab: PolicyCenterTab) {
        controls.update { it.copy(selectedTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        controls.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(category: PolicyCategory) {
        controls.update { it.copy(selectedCategory = category) }
    }

    fun toggleLearnStep(stepId: String) {
        controls.update {
            it.copy(expandedStepId = if (it.expandedStepId == stepId) "" else stepId)
        }
    }

    fun togglePolicyExpanded(policyId: String) {
        controls.update {
            it.copy(expandedPolicyId = if (it.expandedPolicyId == policyId) null else policyId)
        }
    }

    fun toggleHabit(habitId: String) {
        progressStore.toggleHabit(habitId)
    }

    fun togglePolicyAcknowledged(policyId: String) {
        progressStore.togglePolicyAcknowledged(policyId)
    }

    fun selectQuizOption(index: Int) {
        if (controls.value.isAnswerSubmitted) return
        controls.update { it.copy(selectedOptionIndex = index) }
    }

    fun submitQuizAnswer() {
        val current = controls.value
        val selected = current.selectedOptionIndex ?: return
        if (current.isAnswerSubmitted) return
        val question = PolicyCenterCatalog.quizQuestions.getOrNull(current.currentQuestionIndex) ?: return
        val isCorrect = selected == question.correctIndex
        controls.update {
            it.copy(
                isAnswerSubmitted = true,
                currentScore = if (isCorrect) it.currentScore + 1 else it.currentScore
            )
        }
    }

    fun nextQuizQuestion() {
        val current = controls.value
        val total = PolicyCenterCatalog.quizQuestions.size
        if (current.currentQuestionIndex + 1 >= total) {
            progressStore.recordQuizCompletion(current.currentScore)
            controls.update { it.copy(quizFinished = true) }
        } else {
            controls.update {
                it.copy(
                    currentQuestionIndex = it.currentQuestionIndex + 1,
                    selectedOptionIndex = null,
                    isAnswerSubmitted = false
                )
            }
        }
    }

    fun restartQuiz() {
        controls.update {
            it.copy(
                currentQuestionIndex = 0,
                selectedOptionIndex = null,
                isAnswerSubmitted = false,
                currentScore = 0,
                quizFinished = false
            )
        }
    }

    class Factory(
        private val progressStore: PolicyProgressStore,
        private val initialTab: PolicyCenterTab = PolicyCenterTab.LEARN
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(PolicyCenterViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return requireNotNull(modelClass.cast(PolicyCenterViewModel(progressStore, initialTab)))
        }
    }
}
