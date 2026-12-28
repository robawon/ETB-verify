package com.example.presentation.screens.policy

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.PolicyProgressStore
import com.example.domain.model.PolicyCenterCatalog
import com.example.presentation.components.GlassCard
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.LimeProgressPill
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*

@Composable
fun PolicyCenterScreen(
    progressStore: PolicyProgressStore,
    initialTab: PolicyCenterTab = PolicyCenterTab.LEARN,
    onBackClick: () -> Unit,
    onOpenManualGuide: () -> Unit,
    onNavigateToReport: () -> Unit,
    onOpenScanner: () -> Unit
) {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val context = LocalContext.current
    val colors = ETBTheme.colors

    val viewModel: PolicyCenterViewModel = viewModel(
        factory = PolicyCenterViewModel.Factory(progressStore, initialTab)
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = if (isAm) "ትምህርትና ህግ" else "Learn & Policy",
                    // [AM-REVIEW]
                    subtitle = if (isAm) "ፈተና፣ ማረጋገጫ ዝርዝርና ህጎች" else "Quiz, checklist & rules",
                    showBack = true,
                    onBackClick = onBackClick
                )
            },
            containerColor = Color.Transparent
        ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .testTag("policy_center_content"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Readiness Header Card
            item {
                GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    containerColor = colors.heroCard,
                    showOrganicPattern = true,
                    glowTint = BrandLime,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = BrandLime
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Policy,
                                        contentDescription = null,
                                        tint = BrandInk,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) "ትምህርትና ህግ" else "LEARN & POLICY",
                                        color = BrandInk,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.heroPillBg,
                                border = BorderStroke(1.dp, HairlineDark)
                            ) {
                                Text(
                                    // [AM-REVIEW]
                                    text = "${uiState.readinessPercent}% ${if (isAm) "ተጠናቀቀ" else "Done"}",
                                    color = BrandLime,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "ትክክለኛ ብርን ይለዩ፣ ህጉን ይወቁ" else "Spot fakes & know the rules",
                            color = colors.heroText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm)
                                "ቀላል ማረጋገጫ ዝርዝር፣ ፈጣን ፈተናና የኢትዮጵያ ህግ መመሪያዎች።"
                            else
                                "Simple checklist, quick quiz, and Ethiopian rules in one place.",
                            color = colors.heroSubText,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        LimeProgressPill(
                            progress = uiState.readinessPercent / 100f,
                            height = 12.dp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) {
                                    "ልምምድ: ${uiState.progress.completedHabits.size}/${PolicyCenterCatalog.handlingHabits.size}"
                                } else {
                                    "Habits: ${uiState.progress.completedHabits.size}/${PolicyCenterCatalog.handlingHabits.size}"
                                },
                                color = colors.heroSubText,
                                fontSize = 12.sp
                            )
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) {
                                    "ህጎች: ${uiState.progress.acknowledgedPolicies.size}/${PolicyCenterCatalog.policyDirectives.size}"
                                } else {
                                    "Rules: ${uiState.progress.acknowledgedPolicies.size}/${PolicyCenterCatalog.policyDirectives.size}"
                                },
                                color = colors.heroSubText,
                                fontSize = 12.sp
                            )
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) {
                                    "ፈተና: ${uiState.progress.bestQuizScore}/${PolicyCenterCatalog.quizQuestions.size}"
                                } else {
                                    "Quiz Best: ${uiState.progress.bestQuizScore}/${PolicyCenterCatalog.quizQuestions.size}"
                                },
                                color = BrandLime,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Segmented Tab Switcher (Checklist / Rules / Quiz)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.card)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PolicyTabButton(
                        // [AM-REVIEW]
                        label = if (isAm) "ዝርዝር" else "Checklist",
                        icon = Icons.Default.School,
                        selected = uiState.selectedTab == PolicyCenterTab.LEARN,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_learn"),
                        onClick = { viewModel.selectTab(PolicyCenterTab.LEARN) }
                    )
                    PolicyTabButton(
                        // [AM-REVIEW]
                        label = if (isAm) "ህጎች" else "Rules",
                        icon = Icons.Default.Gavel,
                        selected = uiState.selectedTab == PolicyCenterTab.POLICY,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_policy"),
                        onClick = { viewModel.selectTab(PolicyCenterTab.POLICY) }
                    )
                    PolicyTabButton(
                        // [AM-REVIEW]
                        label = if (isAm) "ፈተና" else "Quiz",
                        icon = Icons.Default.Quiz,
                        selected = uiState.selectedTab == PolicyCenterTab.QUIZ,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_quiz"),
                        onClick = { viewModel.selectTab(PolicyCenterTab.QUIZ) }
                    )
                }
            }

            // Active Tab Content
            item {
                when (uiState.selectedTab) {
                    PolicyCenterTab.LEARN -> LearnAwarenessContent(
                        uiState = uiState,
                        isAm = isAm,
                        onToggleStep = viewModel::toggleLearnStep,
                        onToggleHabit = viewModel::toggleHabit,
                        onOpenManualGuide = onOpenManualGuide,
                        onStartQuiz = { viewModel.selectTab(PolicyCenterTab.QUIZ) }
                    )

                    PolicyCenterTab.POLICY -> LawsAndPolicyContent(
                        uiState = uiState,
                        isAm = isAm,
                        onSearchChange = viewModel::updateSearchQuery,
                        onCategorySelected = viewModel::selectCategory,
                        onTogglePolicyExpanded = viewModel::togglePolicyExpanded,
                        onTogglePolicyAcknowledged = viewModel::togglePolicyAcknowledged,
                        onDialPolice = {
                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:991"))
                            context.startActivity(intent)
                        },
                        onNavigateToReport = onNavigateToReport
                    )

                    PolicyCenterTab.QUIZ -> AwarenessQuizContent(
                        uiState = uiState,
                        isAm = isAm,
                        onSelectOption = viewModel::selectQuizOption,
                        onSubmitAnswer = viewModel::submitQuizAnswer,
                        onNextQuestion = viewModel::nextQuizQuestion,
                        onRestartQuiz = viewModel::restartQuiz,
                        onOpenScanner = onOpenScanner
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun PolicyTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = ETBTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrandLime else Color.Transparent,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) BrandInk else colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = if (selected) BrandInk else colors.textSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}
