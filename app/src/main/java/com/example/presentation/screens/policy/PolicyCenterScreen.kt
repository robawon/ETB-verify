package com.example.presentation.screens.policy

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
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

    val viewModel: PolicyCenterViewModel = viewModel(
        factory = PolicyCenterViewModel.Factory(progressStore, initialTab)
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopShieldBar(
                title = if (isAm) "የትምህርትና ፖሊሲ ማዕከል" else "Learn & Policy Center",
                subtitle = if (isAm) "የNBE መመሪያዎችና የህግ ግንዛቤ" else "NBE Directives & Public Awareness",
                showBack = true,
                onBackClick = onBackClick
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF004D1A), Color(0xFF078930), Color(0xFF04240C))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0x33FFFFFF)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Policy,
                                        contentDescription = null,
                                        tint = Color(0xFFFEDF10),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (isAm) "ብሔራዊ የግንዛቤ ማዕከል" else "NATIONAL AWARENESS HUB",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0x33FEDF10),
                                border = BorderStroke(1.dp, Color(0x66FEDF10))
                            ) {
                                Text(
                                    text = "${uiState.readinessPercent}% ${if (isAm) "ዝግጁነት" else "Ready"}",
                                    color = Color(0xFFFEDF10),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = if (isAm) "የኢትዮጵያ ብር ትምህርት፣ ህግ እና ደህንነት" else "Currency Defense, Law & Public Policy",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isAm)
                                "ኖቶችን በእጅ የመፈተሽ ዘዴዎችን፣ የNBE መመሪያዎችን እና በአዋጅ ቁጥር 1110/2019 መሰረት ያለብዎትን ህጋዊ ግዴታ ይወቁ።"
                            else
                                "Master Feel-Look-Tilt authentication, Ethiopian Federal Law (Proc. 1110/2019), and safe counterfeit encounter protocols.",
                            color = Color(0xFFE0F2E9),
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        LinearProgressIndicator(
                            progress = { uiState.readinessPercent / 100f },
                            color = Color(0xFFFEDF10),
                            trackColor = Color(0x33FFFFFF),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isAm) {
                                    "ልምምድ: ${uiState.progress.completedHabits.size}/${PolicyCenterCatalog.handlingHabits.size}"
                                } else {
                                    "Habits: ${uiState.progress.completedHabits.size}/${PolicyCenterCatalog.handlingHabits.size}"
                                },
                                color = Color(0xFFC8E6C9),
                                fontSize = 11.sp
                            )
                            Text(
                                text = if (isAm) {
                                    "መመሪያ: ${uiState.progress.acknowledgedPolicies.size}/${PolicyCenterCatalog.policyDirectives.size}"
                                } else {
                                    "Policies: ${uiState.progress.acknowledgedPolicies.size}/${PolicyCenterCatalog.policyDirectives.size}"
                                },
                                color = Color(0xFFC8E6C9),
                                fontSize = 11.sp
                            )
                            Text(
                                text = if (isAm) {
                                    "ጥያቄ: ${uiState.progress.bestQuizScore}/${PolicyCenterCatalog.quizQuestions.size}"
                                } else {
                                    "Quiz Best: ${uiState.progress.bestQuizScore}/${PolicyCenterCatalog.quizQuestions.size}"
                                },
                                color = Color(0xFFFEDF10),
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // Segmented Tab Switcher (Learn / Laws & Policy / Quiz)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PolicyTabButton(
                        label = if (isAm) "ይማሩ" else "Learn",
                        icon = Icons.Default.School,
                        selected = uiState.selectedTab == PolicyCenterTab.LEARN,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_learn"),
                        onClick = { viewModel.selectTab(PolicyCenterTab.LEARN) }
                    )
                    PolicyTabButton(
                        label = if (isAm) "ህግና ፖሊሲ" else "Policy & Law",
                        icon = Icons.Default.Gavel,
                        selected = uiState.selectedTab == PolicyCenterTab.POLICY,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tab_policy"),
                        onClick = { viewModel.selectTab(PolicyCenterTab.POLICY) }
                    )
                    PolicyTabButton(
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

@Composable
private fun PolicyTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) EthioGreen else Color.Transparent,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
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
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}
