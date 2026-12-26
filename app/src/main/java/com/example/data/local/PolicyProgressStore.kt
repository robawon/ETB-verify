package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PolicyProgressSnapshot(
    val completedHabits: Set<String> = emptySet(),
    val acknowledgedPolicies: Set<String> = emptySet(),
    val bestQuizScore: Int = 0,
    val quizCompleted: Boolean = false
)

class PolicyProgressStore(context: Context) {
    private val prefs = context.getSharedPreferences("etb_policy_progress", Context.MODE_PRIVATE)

    private val _progress = MutableStateFlow(loadSnapshot())
    val progress: StateFlow<PolicyProgressSnapshot> = _progress.asStateFlow()

    private fun loadSnapshot(): PolicyProgressSnapshot {
        return PolicyProgressSnapshot(
            completedHabits = prefs.getStringSet(KEY_HABITS, emptySet())?.toSet() ?: emptySet(),
            acknowledgedPolicies = prefs.getStringSet(KEY_POLICIES, emptySet())?.toSet() ?: emptySet(),
            bestQuizScore = prefs.getInt(KEY_BEST_QUIZ_SCORE, 0),
            quizCompleted = prefs.getBoolean(KEY_QUIZ_COMPLETED, false)
        )
    }

    fun toggleHabit(habitId: String) {
        val current = _progress.value.completedHabits.toMutableSet()
        if (!current.add(habitId)) {
            current.remove(habitId)
        }
        prefs.edit().putStringSet(KEY_HABITS, current).apply()
        _progress.value = _progress.value.copy(completedHabits = current)
    }

    fun togglePolicyAcknowledged(policyId: String) {
        val current = _progress.value.acknowledgedPolicies.toMutableSet()
        if (!current.add(policyId)) {
            current.remove(policyId)
        }
        prefs.edit().putStringSet(KEY_POLICIES, current).apply()
        _progress.value = _progress.value.copy(acknowledgedPolicies = current)
    }

    fun recordQuizCompletion(score: Int) {
        val best = maxOf(_progress.value.bestQuizScore, score)
        prefs.edit()
            .putInt(KEY_BEST_QUIZ_SCORE, best)
            .putBoolean(KEY_QUIZ_COMPLETED, true)
            .apply()
        _progress.value = _progress.value.copy(
            bestQuizScore = best,
            quizCompleted = true
        )
    }

    companion object {
        private const val KEY_HABITS = "completed_habits"
        private const val KEY_POLICIES = "acknowledged_policies"
        private const val KEY_BEST_QUIZ_SCORE = "best_quiz_score"
        private const val KEY_QUIZ_COMPLETED = "quiz_completed"
    }
}
