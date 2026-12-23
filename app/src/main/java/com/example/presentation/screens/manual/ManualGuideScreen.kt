package com.example.presentation.screens.manual

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.SecurityFeaturesCatalog
import com.example.presentation.components.GlowingAppBackground
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*

@Composable
fun ManualGuideScreen(
    onBackClick: () -> Unit,
    onReportIncident: () -> Unit,
    onOpenPolicyCenter: () -> Unit = {}
) {
    val langManager = LocalAppLanguage.current
    val isAm = langManager.isAmharic()
    val colors = ETBTheme.colors

    var selectedDenom by remember { mutableIntStateOf(200) }
    var isFrontView by remember { mutableStateOf(true) }
    var selectedFeatureId by remember { mutableIntStateOf(1) }

    GlowingAppBackground {
        Scaffold(
            topBar = {
                TopShieldBar(
                    title = if (isAm) "እንዴት እንደሚፈተሽ" else "How to Check",
                    // [AM-REVIEW]
                    subtitle = if (isAm) "የብር ኖት መለያ መመሪያ" else "Spot real 100 & 200 ETB notes",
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
                .testTag("manual_guide_content"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Banknote Reference Poster Banner
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.heroCard,
                    border = BorderStroke(1.dp, colors.heroBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Verified,
                                    contentDescription = null,
                                    tint = BrandLime,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "የብር መለያ ማጣቀሻ" else "Banknote Reference",
                                    color = colors.heroText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                color = BrandLime,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "ኦፊሴላዊ" else "Official",
                                    color = BrandInk,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(14.dp))
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.nbe_poster),
                                contentDescription = "Banknote reference poster",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            // Denomination Selector Tabs
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "የብር ኖቱን ይምረጡ" else "Select Note",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(200, 100).forEach { denom ->
                            val isSelected = selectedDenom == denom
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) BrandLime else colors.card,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) BrandLime else colors.border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { selectedDenom = denom }
                                    .testTag("guide_denom_$denom")
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "$denom",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = if (isSelected) BrandInk else colors.textPrimary
                                    )
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) "ብር" else "ETB",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) BrandInk.copy(alpha = 0.78f) else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Banknote Specimen with pin markers
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = colors.genuineBg,
                                border = BorderStroke(1.dp, colors.genuineBorder),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    // [AM-REVIEW]
                                    text = if (isAm) "$selectedDenom ብር ኖት" else "$selectedDenom ETB NOTE",
                                    color = colors.genuineFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardSubtle)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isFrontView) BrandLime else Color.Transparent,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { isFrontView = true }
                                ) {
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) "የፊት" else "Front",
                                        fontWeight = if (isFrontView) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = if (isFrontView) BrandInk else colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (!isFrontView) BrandLime else Color.Transparent,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { isFrontView = false }
                                ) {
                                    Text(
                                        // [AM-REVIEW]
                                        text = if (isAm) "የኋላ" else "Back",
                                        fontWeight = if (!isFrontView) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = if (!isFrontView) BrandInk else colors.textSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                        ) {
                            val img = when {
                                selectedDenom == 100 && isFrontView -> R.drawable.etb_100_front
                                selectedDenom == 100 && !isFrontView -> R.drawable.etb_100_back
                                selectedDenom == 200 && isFrontView -> R.drawable.etb_200_front
                                else -> R.drawable.etb_200_back
                            }

                            Image(
                                painter = painterResource(id = img),
                                contentDescription = "$selectedDenom ETB specimen",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.Center)
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                listOf(1, 2, 3, 4).forEach { num ->
                                    val pinSelected = selectedFeatureId == num
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(if (pinSelected) BrandLime else BrandInk.copy(alpha = 0.85f))
                                            .border(
                                                1.5.dp,
                                                if (pinSelected) BrandInk else BrandWhite.copy(alpha = 0.8f),
                                                CircleShape
                                            )
                                            .clickable { selectedFeatureId = num },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$num",
                                            color = if (pinSelected) BrandInk else BrandWhite,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 8 Security Points Detailed Cards
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "የደህንነት ምልክቶች (8 ነጥቦች)" else "What to Look For (8 Checks)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "መመሪያ" else "Guide",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary
                    )
                }
            }

            items(SecurityFeaturesCatalog.features) { feat ->
                val isSelected = selectedFeatureId == feat.id
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) colors.genuineBg else colors.card,
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) colors.genuineBorder else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { selectedFeatureId = feat.id }
                        .testTag("feature_card_${feat.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) colors.genuineSolid else BrandLime),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = feat.number,
                                color = if (isSelected) BrandWhite else BrandInk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isAm) feat.titleAm else feat.titleEn,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = colors.cardSubtle,
                                    border = BorderStroke(1.dp, colors.border),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = feat.badge,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = if (isAm) feat.descAm else feat.descEn,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = colors.textSecondary
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.TouchApp,
                                    contentDescription = null,
                                    tint = colors.genuineFg,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = feat.actionTag,
                                    color = colors.genuineFg,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Spot the Fake comparison section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        // [AM-REVIEW]
                        text = if (isAm) "ትክክለኛ vs ሀሰተኛ" else "Real vs Fake",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )

                    SecurityFeaturesCatalog.spotChecks.forEach { check ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (isAm) check.titleAm else check.titleEn,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                // Genuine row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.genuineBg)
                                        .border(1.dp, colors.genuineBorder, RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = colors.genuineFg,
                                        modifier = Modifier.padding(top = 1.dp).size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = if (isAm) "ትክክለኛ" else "Genuine",
                                            color = colors.genuineFg,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = if (isAm) check.genuineAm else check.genuineEn,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            color = colors.textPrimary
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Suspect row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.suspectBg)
                                        .border(1.dp, colors.suspectBorder, RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = colors.suspectFg,
                                        modifier = Modifier.padding(top = 1.dp).size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = if (isAm) "ሀሰተኛ" else "Suspect",
                                            color = colors.suspectFg,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = if (isAm) check.counterfeitAm else check.counterfeitEn,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Important Notice & Actions
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.suspectBg,
                    border = BorderStroke(1.dp, colors.suspectBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Gavel,
                                contentDescription = null,
                                tint = colors.suspectFg,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "ጠቃሚ ማስጠንቀቂያ" else "Important Notice",
                                color = colors.suspectFg,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            // [AM-REVIEW]
                            text = if (isAm)
                                "አጠራጣሪ ወይም ሀሰተኛ የብር ኖት ሲያገኙ ለፖሊስ ወዲያውኑ ያሳውቁ። ሀሰተኛ ገንዘብን መያዝ፣ ማሰራጨት ወይም ማተም በህግ ያስቀጣል።"
                            else
                                "Ethiopian law strictly bans holding, passing, or printing fake currency. Keep any suspect note separate and report it right away.",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = onReportIncident,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandLime,
                                contentColor = BrandInk
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("guide_report_button")
                        ) {
                            Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "ሀሰተኛ ሪፖርት አድርግ" else "Report a Fake Note",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = onOpenPolicyCenter,
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("guide_policy_center_button")
                        ) {
                            Icon(
                                Icons.Default.School,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                // [AM-REVIEW]
                                text = if (isAm) "ትምህርትና ህግን ይክፈቱ" else "Open Learn & Policy",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
