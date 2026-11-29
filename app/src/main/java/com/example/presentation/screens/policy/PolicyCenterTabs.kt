package com.example.presentation.screens.policy

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Section 1: NBE Feel-Look-Tilt Method
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isAm) "በ3 ደረጃ ትክክለኛ ብር መለየት" else "NBE 3-Step Verification Method",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                TextButton(onClick = onOpenManualGuide) {
                    Text(
                        text = if (isAm) "8ቱ ምልክቶች >" else "8-Point Guide >",
                        color = EthioGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            PolicyCenterCatalog.feelLookTiltSteps.forEach { step ->
                val expanded = uiState.expandedStepId == step.id
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (expanded) SurfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(
                        1.dp,
                        if (expanded) EthioGreen else MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onToggleStep(step.id) }
                        .testTag("learn_step_${step.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (expanded) EthioGreen else EthioGoldContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${step.stepNumber}",
                                    color = if (expanded) Color.White else Color.Black,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isAm) step.badgeAm else step.badgeEn,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EthioGreen
                                )
                                Text(
                                    text = if (isAm) step.titleAm else step.titleEn,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column(modifier = Modifier.padding(top = 10.dp)) {
                                Text(
                                    text = if (isAm) step.summaryAm else step.summaryEn,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                            tint = EthioGreen,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = point,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Series 2020 Denomination Quick Reference
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isAm) "የ2013/2020 የብር ኖቶች መለያ" else "Series 2020 Denomination Briefs",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(PolicyCenterCatalog.denominationBriefs) { brief ->
                    val accent = when (brief.denom) {
                        200 -> Color(0xFFB37400)
                        100 -> Color(0xFF005B96)
                        50 -> Color(0xFFC04000)
                        else -> EthioGreen
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerHighest),
                        modifier = Modifier.width(220.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = accent, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = "${brief.denom} ETB",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = if (isAm) brief.colorNameAm else brief.colorNameEn,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (isAm) brief.frontMotifAm else brief.frontMotifEn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AccessibilityNew,
                                    contentDescription = null,
                                    tint = EthioGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isAm) brief.tactileMarkAm else brief.tactileMarkEn,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Interactive Safe Cash Handling Checklist
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isAm) "የጥሬ ገንዘብ አያያዝ ልምምድ" else "Safe Cash Handling Checklist",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Surface(color = BadgeAuthenticBg, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = "${uiState.progress.completedHabits.size}/${PolicyCenterCatalog.handlingHabits.size}",
                        color = EthioGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            PolicyCenterCatalog.handlingHabits.forEach { habit ->
                val checked = habit.id in uiState.progress.completedHabits
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (checked) BadgeAuthenticBg.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(
                        1.dp,
                        if (checked) EthioGreen else MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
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
                            colors = CheckboxDefaults.colors(checkedColor = EthioGreen)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f).padding(top = 6.dp)) {
                            Text(
                                text = if (isAm) habit.titleAm else habit.titleEn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (isAm) habit.detailAm else habit.detailEn,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // CTA to Quiz
        Button(
            onClick = onStartQuiz,
            colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("learn_to_quiz_button")
        ) {
            Icon(Icons.Default.Quiz, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isAm) "እውቀትዎን በጥያቄ ይፈትሹ" else "Test Your Awareness (6-Question Quiz)",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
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
        // 5-Step Counterfeit Encounter Protocol Banner
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF13261B),
            border = BorderStroke(1.dp, Color(0x556FDD79)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Gavel, contentDescription = null, tint = Color(0xFFFEDF10), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAm) "ሐሰተኛ ብር ሲያጋጥም የሚደረጉ 5 እርምጃዎች" else "5-Step Counterfeit Encounter Protocol",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                PolicyCenterCatalog.encounterProtocolSteps.forEach { step ->
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(0x33FEDF10)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${step.step}",
                                color = Color(0xFFFEDF10),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isAm) step.titleAm else step.titleEn,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = if (isAm) step.descAm else step.descEn,
                                color = Color(0xFFC8DCD0),
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDialPolice,
                        colors = ButtonDefaults.buttonColors(containerColor = EthioRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("policy_dial_police_button")
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isAm) "991 / 8044" else "Dial 991", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onNavigateToReport,
                        border = BorderStroke(1.dp, Color(0xFF6FDD79)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("policy_report_incident_button")
                    ) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, tint = Color(0xFF6FDD79), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isAm) "ሪፖርት አድርግ" else "Report Note", color = Color(0xFF6FDD79), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                    if (isAm) "ህግ፣ አዋጅ ወይም ጥያቄ ይፈልጉ..." else "Search proclamations, merchant duties, FAQs...",
                    fontSize = 13.sp
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Policy") },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear Search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("policy_search_input")
        )

        // Category Filter Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PolicyCategory.entries) { category ->
                val selected = uiState.selectedCategory == category
                FilterChip(
                    selected = selected,
                    onClick = { onCategorySelected(category) },
                    label = {
                        Text(
                            text = if (isAm) category.labelAm else category.labelEn,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EthioGreen,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("policy_filter_${category.name.lowercase()}")
                )
            }
        }

        if (filteredPolicies.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Policy, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isAm) "ምንም የሚዛመድ መመሪያ አልተገኘም" else "No matching directives found",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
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
    val isLaw = directive.category == PolicyCategory.LAW
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            1.dp,
            if (acknowledged) EthioGreen else MaterialTheme.colorScheme.surfaceContainerHighest
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onToggleExpand() }
            .testTag("policy_card_${directive.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isLaw) BadgeCounterfeitBg else BadgeAuthenticBg
                ) {
                    Text(
                        text = if (isAm) directive.severityLabelAm else directive.severityLabelEn,
                        color = if (isLaw) EthioRed else EthioGreen,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = directive.codeRef,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isAm) directive.titleAm else directive.titleEn,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (isAm) directive.summaryAm else directive.summaryEn,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    val bullets = if (isAm) directive.bulletsAm else directive.bulletsEn
                    bullets.forEach { bullet ->
                        Row(
                            modifier = Modifier.padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text("•", color = EthioGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = bullet,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onToggleAcknowledge,
                        border = BorderStroke(1.dp, if (acknowledged) EthioGreen else MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ack_policy_${directive.id}")
                    ) {
                        Icon(
                            imageVector = if (acknowledged) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (acknowledged) EthioGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (acknowledged) {
                                if (isAm) "ተነቧል እና ተረድቻለሁ" else "Read & Acknowledged"
                            } else {
                                if (isAm) "መመሪያውን እንደተረዱ ምልክት ያድርጉ" else "Mark Directive Understood"
                            },
                            color = if (acknowledged) EthioGreen else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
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
    val questions = PolicyCenterCatalog.quizQuestions
    if (uiState.quizFinished) {
        val total = questions.size
        val passed = uiState.currentScore >= 4
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (passed) Color(0xFF063714) else Color(0xFF3E2723),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quiz_completion_card")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color(0x33FEDF10)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (passed) Icons.Default.WorkspacePremium else Icons.Default.School,
                        contentDescription = null,
                        tint = Color(0xFFFEDF10),
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (passed) {
                        if (isAm) "የተረጋገጠ የገንዘብ ጥበቃ አጋር" else "Certified Currency Defender"
                    } else {
                        if (isAm) "ጥሩ ሙከራ — እንደገና ይለማመዱ" else "Keep Practicing NBE Guidelines"
                    },
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isAm) {
                        "ውጤትዎ: ${uiState.currentScore} ከ $total"
                    } else {
                        "Your Score: ${uiState.currentScore} / $total"
                    },
                    color = Color(0xFFFEDF10),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isAm) {
                        "ምርጥ ውጤትዎ (${uiState.progress.bestQuizScore}/$total) በመሣሪያዎ ላይ ተቀምጧል።"
                    } else {
                        "Your best score (${uiState.progress.bestQuizScore}/$total) is saved to your readiness profile."
                    },
                    color = Color(0xFFDDEEE1),
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRestartQuiz,
                        border = BorderStroke(1.dp, Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quiz_retake_button")
                    ) {
                        Text(if (isAm) "እንደገና ጀምር" else "Retake Quiz", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = onOpenScanner,
                        colors = ButtonDefaults.buttonColors(containerColor = EthioGoldContainer),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quiz_open_scanner_button")
                    ) {
                        Text(if (isAm) "ኖት ይቃኙ" else "Scan a Note", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
        return
    }

    val question = questions[uiState.currentQuestionIndex]
    val options = if (isAm) question.optionsAm else question.optionsEn

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Question Progress Header
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAm) "ጥያቄ ${uiState.currentQuestionIndex + 1} / ${questions.size}" else "Question ${uiState.currentQuestionIndex + 1} of ${questions.size}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = EthioGreen
                    )
                    Surface(color = SurfaceContainerHigh, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = question.referenceTag,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (uiState.currentQuestionIndex + 1).toFloat() / questions.size },
                    color = EthioGreen,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }

        // Question Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerHighest),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isAm) question.questionAm else question.questionEn,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    lineHeight = 21.sp
                )

                options.forEachIndexed { idx, optionText ->
                    val isSelected = uiState.selectedOptionIndex == idx
                    val isCorrectOption = idx == question.correctIndex
                    val borderColor = when {
                        uiState.isAnswerSubmitted && isCorrectOption -> EthioGreen
                        uiState.isAnswerSubmitted && isSelected && !isCorrectOption -> EthioRed
                        isSelected -> EthioGreen
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                    val bgColor = when {
                        uiState.isAnswerSubmitted && isCorrectOption -> BadgeAuthenticBg
                        uiState.isAnswerSubmitted && isSelected && !isCorrectOption -> BadgeCounterfeitBg
                        isSelected -> SurfaceContainerLow
                        else -> MaterialTheme.colorScheme.surfaceContainerLowest
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bgColor,
                        border = BorderStroke(1.5.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !uiState.isAnswerSubmitted) { onSelectOption(idx) }
                            .testTag("quiz_option_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { if (!uiState.isAnswerSubmitted) onSelectOption(idx) },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = if (uiState.isAnswerSubmitted && !isCorrectOption) EthioRed else EthioGreen
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = optionText,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = uiState.isAnswerSubmitted) {
                    val isCorrect = uiState.selectedOptionIndex == question.correctIndex
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCorrect) BadgeAuthenticBg else BadgeCounterfeitBg,
                        border = BorderStroke(1.dp, if (isCorrect) EthioGreen else EthioRed)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = if (isCorrect) Icons.Default.CheckCircle else Icons.Default.Info,
                                contentDescription = null,
                                tint = if (isCorrect) EthioGreen else EthioRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isCorrect) {
                                        if (isAm) "ትክክለኛ መልስ!" else "Correct!"
                                    } else {
                                        if (isAm) "ትክክለኛው መመሪያ:" else "Policy Explanation:"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (isCorrect) EthioGreen else EthioRed
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isAm) question.explanationAm else question.explanationEn,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (!uiState.isAnswerSubmitted) {
                    Button(
                        onClick = onSubmitAnswer,
                        enabled = uiState.selectedOptionIndex != null,
                        colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("quiz_submit_button")
                    ) {
                        Text(
                            text = if (isAm) "መልስ አረጋግጥ" else "Check Answer",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    Button(
                        onClick = onNextQuestion,
                        colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("quiz_next_button")
                    ) {
                        Text(
                            text = if (uiState.currentQuestionIndex + 1 >= questions.size) {
                                if (isAm) "ውጤት ይመልከቱ" else "Finish & See Score"
                            } else {
                                if (isAm) "ቀጣይ ጥያቄ" else "Next Question"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}
