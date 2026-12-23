package com.example.presentation.screens.policy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.PolicyCategory
import com.example.domain.model.PolicyCenterCatalog
import com.example.domain.model.PolicyDirectiveItem
import com.example.ui.theme.*

@Composable
fun LearnAwarenessContent(
    uiState: PolicyCenterUiState,
    isAm: Boolean,
    onToggleStep: (String) -> Unit,
    onToggleHabit: (String) -> Unit,
    onOpenManualGuide: () -> Unit,
    onStartQuiz: () -> Unit
) {
    val colors = ETBTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // Section 1: 3-Step Feel-Look-Tilt Method
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) "በ3 ደረጃ ብር መፈተሽ" else "3-Step Check Method",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                TextButton(
                    onClick = onOpenManualGuide,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "8ቱ ምልክቶች >" else "8-Point Guide >",
                        color = colors.accentFg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            PolicyCenterCatalog.feelLookTiltSteps.forEach { step ->
                val expanded = uiState.expandedStepId == step.id
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (expanded) colors.genuineBg else colors.card,
                    border = BorderStroke(
                        if (expanded) 1.5.dp else 1.dp,
                        if (expanded) colors.genuineBorder else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onToggleStep(step.id) }
                        .testTag("learn_step_${step.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (expanded) colors.genuineSolid else BrandLime),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${step.stepNumber}",
                                    color = if (expanded) BrandWhite else BrandInk,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isAm) step.badgeAm else step.badgeEn,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.genuineFg
                                )
                                Text(
                                    text = if (isAm) step.titleAm else step.titleEn,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = colors.textPrimary
                                )
                            }
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = colors.textSecondary
                            )
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                Text(
                                    text = if (isAm) step.summaryAm else step.summaryEn,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                val points = if (isAm) step.checkPointsAm else step.checkPointsEn
                                points.forEach { point ->
                                    Row(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = colors.genuineFg,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = point,
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Quick Note Guide
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                // [AM-REVIEW]
                text = if (isAm) "የብር ኖቶች ፈጣን መለያ" else "Quick Note Reference",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(PolicyCenterCatalog.denominationBriefs) { brief ->
                    val accent = when (brief.denom) {
                        200 -> if (colors.isDark) Color(0xFFF5B84B) else Color(0xFF9A5F00)
                        100 -> if (colors.isDark) Color(0xFF7CB9FF) else Color(0xFF005B96)
                        50 -> if (colors.isDark) Color(0xFFFF9B6A) else Color(0xFFB53B00)
                        else -> colors.genuineFg
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.width(230.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = BrandLime,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${brief.denom} ETB",
                                        color = BrandInk,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = if (isAm) brief.colorNameAm else brief.colorNameEn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (isAm) brief.frontMotifAm else brief.frontMotifEn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Default.AccessibilityNew,
                                    contentDescription = null,
                                    tint = colors.genuineFg,
                                    modifier = Modifier.padding(top = 1.dp).size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isAm) brief.tactileMarkAm else brief.tactileMarkEn,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Safe Cash Handling Checklist
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) "የጥሬ ገንዘብ አያያዝ ዝርዝር" else "Safe Cash Checklist",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Surface(
                    color = colors.genuineBg,
                    border = BorderStroke(1.dp, colors.genuineBorder),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "${uiState.progress.completedHabits.size}/${PolicyCenterCatalog.handlingHabits.size}",
                        color = colors.genuineFg,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            PolicyCenterCatalog.handlingHabits.forEach { habit ->
                val checked = habit.id in uiState.progress.completedHabits
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (checked) colors.genuineBg else colors.card,
                    border = BorderStroke(
                        1.dp,
                        if (checked) colors.genuineBorder else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onToggleHabit(habit.id) }
                        .testTag("habit_item_${habit.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleHabit(habit.id) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = BrandLime,
                                checkmarkColor = BrandInk,
                                uncheckedColor = colors.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 8.dp)
                        ) {
                            Text(
                                text = if (isAm) habit.titleAm else habit.titleEn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (isAm) habit.detailAm else habit.detailEn,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }

        // CTA to Quiz
        Button(
            onClick = onStartQuiz,
            colors = ButtonDefaults.buttonColors(
                containerColor = BrandLime,
                contentColor = BrandInk
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("learn_to_quiz_button")
        ) {
            Icon(Icons.Default.Quiz, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                // [AM-REVIEW]
                text = if (isAm) "እውቀትዎን በፈተና ይፈትሹ" else "Take the 6-Question Quiz",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
fun LawsAndPolicyContent(
    uiState: PolicyCenterUiState,
    isAm: Boolean,
    onSearchChange: (String) -> Unit,
    onCategorySelected: (PolicyCategory) -> Unit,
    onTogglePolicyExpanded: (String) -> Unit,
    onTogglePolicyAcknowledged: (String) -> Unit,
    onDialPolice: () -> Unit,
    onNavigateToReport: () -> Unit
) {
    val colors = ETBTheme.colors

    val filteredPolicies = PolicyCenterCatalog.policyDirectives.filter { item ->
        val matchesCat = uiState.selectedCategory == PolicyCategory.ALL || item.category == uiState.selectedCategory
        val q = uiState.searchQuery.trim().lowercase()
        val matchesQuery = q.isEmpty() ||
            item.titleEn.lowercase().contains(q) ||
            item.titleAm.lowercase().contains(q) ||
            item.summaryEn.lowercase().contains(q) ||
            item.summaryAm.lowercase().contains(q) ||
            item.codeRef.lowercase().contains(q)
        matchesCat && matchesQuery
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 5-Step Counterfeit Encounter Protocol Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.heroCard,
            border = BorderStroke(1.dp, colors.heroBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Gavel,
                        contentDescription = null,
                        tint = BrandLime,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ሀሰተኛ ብር ሲያጋጥም 5 እርምጃዎች" else "If You Find a Fake Note (5 Steps)",
                        color = colors.heroText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                PolicyCenterCatalog.encounterProtocolSteps.forEach { step ->
                    Row(
                        modifier = Modifier.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(BrandLime),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${step.step}",
                                color = BrandInk,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isAm) step.titleAm else step.titleEn,
                                color = colors.heroText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = if (isAm) step.descAm else step.descEn,
                                color = colors.heroSubText,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDialPolice,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SuspectRedBright,
                            contentColor = BrandWhite
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("policy_dial_police_button")
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isAm) "991 ይደውሉ" else "Call 991", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onNavigateToReport,
                        border = BorderStroke(1.dp, BrandLime),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("policy_report_incident_button")
                    ) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, tint = BrandLime, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "ሪፖርት" else "Report Note",
                            color = BrandLime,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Search policies
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) "ህግ ወይም ጥያቄ ይፈልጉ..." else "Search rules, duties, FAQs...",
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search rules", tint = colors.textSecondary) },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = colors.textSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.card,
                unfocusedContainerColor = colors.card,
                focusedBorderColor = colors.textPrimary,
                unfocusedBorderColor = colors.border,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("policy_search_input")
        )

        // Category Filter Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PolicyCategory.entries) { category ->
                val selected = uiState.selectedCategory == category
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (selected) BrandLime else colors.card,
                    border = BorderStroke(1.dp, if (selected) BrandLime else colors.border),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onCategorySelected(category) }
                        .testTag("policy_filter_${category.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isAm) category.labelAm else category.labelEn,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) BrandInk else colors.textPrimary
                        )
                    }
                }
            }
        }

        if (filteredPolicies.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Policy, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ምንም የሚዛመድ ህግ አልተገኘም" else "No matching rules found",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = colors.textPrimary
                    )
                }
            }
        } else {
            filteredPolicies.forEach { directive ->
                PolicyDirectiveCard(
                    directive = directive,
                    expanded = uiState.expandedPolicyId == directive.id,
                    acknowledged = directive.id in uiState.progress.acknowledgedPolicies,
                    isAm = isAm,
                    onToggleExpand = { onTogglePolicyExpanded(directive.id) },
                    onToggleAcknowledge = { onTogglePolicyAcknowledged(directive.id) }
                )
            }
        }
    }
}

@Composable
private fun PolicyDirectiveCard(
    directive: PolicyDirectiveItem,
    expanded: Boolean,
    acknowledged: Boolean,
    isAm: Boolean,
    onToggleExpand: () -> Unit,
    onToggleAcknowledge: () -> Unit
) {
    val colors = ETBTheme.colors
    val isLaw = directive.category == PolicyCategory.LAW

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        border = BorderStroke(
            if (acknowledged) 1.5.dp else 1.dp,
            if (acknowledged) colors.genuineBorder else colors.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onToggleExpand() }
            .testTag("policy_card_${directive.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isLaw) colors.suspectBg else colors.genuineBg,
                    border = BorderStroke(1.dp, if (isLaw) colors.suspectBorder else colors.genuineBorder)
                ) {
                    Text(
                        text = if (isAm) directive.severityLabelAm else directive.severityLabelEn,
                        color = if (isLaw) colors.suspectFg else colors.genuineFg,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = directive.codeRef,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isAm) directive.titleAm else directive.titleEn,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (isAm) directive.summaryAm else directive.summaryEn,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.textSecondary
            )

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    val bullets = if (isAm) directive.bulletsAm else directive.bulletsEn
                    bullets.forEach { bullet ->
                        Row(
                            modifier = Modifier.padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text("•", color = colors.genuineFg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = bullet,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = colors.textPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = onToggleAcknowledge,
                        border = BorderStroke(
                            1.dp,
                            if (acknowledged) colors.genuineBorder else colors.border
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ack_policy_${directive.id}")
                    ) {
                        Icon(
                            imageVector = if (acknowledged) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (acknowledged) colors.genuineFg else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (acknowledged) {
                                // [AM-REVIEW]
                                if (isAm) "ተነቧል እና ተረድቻለሁ" else "Read & Understood"
                            } else {
                                if (isAm) "እንደተረዱ ምልክት ያድርጉ" else "Mark as Read"
                            },
                            color = if (acknowledged) colors.genuineFg else colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AwarenessQuizContent(
    uiState: PolicyCenterUiState,
    isAm: Boolean,
    onSelectOption: (Int) -> Unit,
    onSubmitAnswer: () -> Unit,
    onNextQuestion: () -> Unit,
    onRestartQuiz: () -> Unit,
    onOpenScanner: () -> Unit
) {
    val colors = ETBTheme.colors
    val questions = PolicyCenterCatalog.quizQuestions

    if (uiState.quizFinished) {
        val total = questions.size
        val passed = uiState.currentScore >= 4
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.heroCard,
            border = BorderStroke(1.dp, colors.heroBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quiz_completion_card")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(BrandLime),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (passed) Icons.Default.WorkspacePremium else Icons.Default.School,
                        contentDescription = null,
                        tint = BrandInk,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    // [AM-REVIEW]
                    text = if (passed) {
                        if (isAm) "በጣም ጥሩ ውጤት!" else "Great Job!"
                    } else {
                        if (isAm) "ጥሩ ሙከራ — እንደገና ይሞክሩ" else "Good Try — Practice Again"
                    },
                    color = colors.heroText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) {
                        "ውጤትዎ: ${uiState.currentScore} ከ $total"
                    } else {
                        "Your Score: ${uiState.currentScore} / $total"
                    },
                    color = BrandLime,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    // [AM-REVIEW]
                    text = if (isAm) {
                        "ምርጥ ውጤትዎ (${uiState.progress.bestQuizScore}/$total) በስልክዎ ላይ ተቀምጧል።"
                    } else {
                        "Your best score (${uiState.progress.bestQuizScore}/$total) is saved on your phone."
                    },
                    color = colors.heroSubText,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRestartQuiz,
                        border = BorderStroke(1.dp, colors.heroSubText),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("quiz_retake_button")
                    ) {
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "እንደገና ጀምር" else "Try Again",
                            color = colors.heroText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    Button(
                        onClick = onOpenScanner,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandLime,
                            contentColor = BrandInk
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("quiz_open_scanner_button")
                    ) {
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "ብር ይፈትሹ" else "Scan a Note",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
        return
    }

    val question = questions[uiState.currentQuestionIndex]
    val options = if (isAm) question.optionsAm else question.optionsEn

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Question Progress Header
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ጥያቄ ${uiState.currentQuestionIndex + 1} ከ ${questions.size}" else "Question ${uiState.currentQuestionIndex + 1} of ${questions.size}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = colors.textPrimary
                    )
                    Surface(
                        color = colors.cardSubtle,
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = question.referenceTag,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (uiState.currentQuestionIndex + 1).toFloat() / questions.size },
                    color = BrandLime,
                    trackColor = colors.cardSubtle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }

        // Question Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isAm) question.questionAm else question.questionEn,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    color = colors.textPrimary
                )

                Spacer(modifier = Modifier.height(2.dp))

                options.forEachIndexed { idx, optionText ->
                    val isSelected = uiState.selectedOptionIndex == idx
                    val isCorrectOption = idx == question.correctIndex
                    val borderColor = when {
                        uiState.isAnswerSubmitted && isCorrectOption -> colors.genuineBorder
                        uiState.isAnswerSubmitted && isSelected && !isCorrectOption -> colors.suspectBorder
                        isSelected -> BrandLime
                        else -> colors.border
                    }
                    val bgColor = when {
                        uiState.isAnswerSubmitted && isCorrectOption -> colors.genuineBg
                        uiState.isAnswerSubmitted && isSelected && !isCorrectOption -> colors.suspectBg
                        isSelected -> colors.cardSubtle
                        else -> colors.card
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        border = BorderStroke(1.5.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !uiState.isAnswerSubmitted) { onSelectOption(idx) }
                            .testTag("quiz_option_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { if (!uiState.isAnswerSubmitted) onSelectOption(idx) },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = when {
                                        uiState.isAnswerSubmitted && isCorrectOption -> colors.genuineFg
                                        uiState.isAnswerSubmitted && !isCorrectOption -> colors.suspectFg
                                        else -> if (colors.isDark) BrandLime else BrandInk
                                    },
                                    unselectedColor = colors.textSecondary
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = optionText,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = uiState.isAnswerSubmitted) {
                    val isCorrect = uiState.selectedOptionIndex == question.correctIndex
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCorrect) colors.genuineBg else colors.suspectBg,
                        border = BorderStroke(1.dp, if (isCorrect) colors.genuineBorder else colors.suspectBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = if (isCorrect) Icons.Default.CheckCircle else Icons.Default.Info,
                                contentDescription = null,
                                tint = if (isCorrect) colors.genuineFg else colors.suspectFg,
                                modifier = Modifier.padding(top = 1.dp).size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isCorrect) {
                                        if (isAm) "ትክክለኛ መልስ!" else "Correct!"
                                    } else {
                                        if (isAm) "ማብራሪያ:" else "Why:"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (isCorrect) colors.genuineFg else colors.suspectFg
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = if (isAm) question.explanationAm else question.explanationEn,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (!uiState.isAnswerSubmitted) {
                    Button(
                        onClick = onSubmitAnswer,
                        enabled = uiState.selectedOptionIndex != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandLime,
                            contentColor = BrandInk,
                            disabledContainerColor = colors.cardSubtle,
                            disabledContentColor = colors.textSecondary
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("quiz_submit_button")
                    ) {
                        Text(
                            // [AM-REVIEW]
                            text = if (isAm) "መልስ አረጋግጥ" else "Check Answer",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    Button(
                        onClick = onNextQuestion,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandLime,
                            contentColor = BrandInk
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("quiz_next_button")
                    ) {
                        Text(
                            // [AM-REVIEW]
                            text = if (uiState.currentQuestionIndex + 1 >= questions.size) {
                                if (isAm) "ውጤት ይመልከቱ" else "See Score"
                            } else {
                                if (isAm) "ቀጣይ ጥያቄ" else "Next Question"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}
