package com.example.presentation.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.OfficeDoc
import com.example.data.firebase.UserProfileDoc
import com.example.data.firebase.UserStatus
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*

@Composable
fun PendingStatusScreen(
    profile: UserProfileDoc?,
    office: OfficeDoc?,
    onSignOut: () -> Unit,
    onBackToHome: () -> Unit
) {
    val isAm = LocalAppLanguage.current.isAmharic()
    val status = profile?.parsedStatus ?: UserStatus.PENDING
    val officeInactive = office != null && !office.active

    val (badgeBg, badgeColor, icon, title, message) = when {
        officeInactive -> Quintuple(
            Color(0xFFFEFBE8),
            Color(0xFF716200),
            Icons.Default.DomainDisabled,
            if (isAm) "ቢሮው ታግዷል" else "Office Inactive",
            if (isAm)
                "የእርስዎ ቢሮ (${office?.name ?: ""}) አሁን ንቁ አይደለም። እባክዎ የስርዓት አስተዳዳሪውን ያነጋግሩ።"
            else
                "Your office (${office?.name ?: ""}) is currently inactive. Access is paused until the administrator reactivates it."
        )
        status == UserStatus.REJECTED -> Quintuple(
            BadgeCounterfeitBg,
            EthioRed,
            Icons.Default.Cancel,
            if (isAm) "ጥያቄዎ ውድቅ ተደርጓል" else "Registration Rejected",
            if (isAm)
                "የቢሮዎ ኃላፊ ይህንን የሰራተኛ ጥያቄ ውድቅ አድርጎታል። እባክዎ ቅርንጫፍዎን ያነጋግሩ።"
            else
                "Your office manager rejected this staff request. Please contact your branch manager if this was a mistake."
        )
        status == UserStatus.DISABLED -> Quintuple(
            BadgeCounterfeitBg,
            EthioRed,
            Icons.Default.Block,
            if (isAm) "መለያው ተሰናክሏል" else "Account Disabled",
            if (isAm)
                "የሰራተኛ መዳረሻዎ በቢሮዎ ኃላፊ ተዘግቷል።"
            else
                "Your staff access has been disabled by your office manager. You can still use public scanning."
        )
        else -> Quintuple(
            Color(0xFFFEFBE8),
            Color(0xFF716200),
            Icons.Default.HourglassTop,
            if (isAm) "ማጽደቅ በመጠባበቅ ላይ" else "Pending Manager Approval",
            if (isAm)
                "መገለጫዎ ተፈጥሯል። የቢሮዎ ኃላፊ ሲያጸድቁት ይህ ገጽ በራስ-ሰር ይከፈታል።"
            else
                "Your request has been sent. Once a manager of your office approves your account, your dashboard will open automatically."
        )
    }

    Scaffold(
        topBar = {
            TopShieldBar(
                title = if (isAm) "የመለያ ሁኔታ" else "Account Status",
                subtitle = profile?.email ?: "",
                showBack = true,
                onBackClick = onBackToHome
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(20.dp)
                .testTag("pending_status_screen"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceContainerLowest,
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(34.dp))
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = title,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = message,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )

                    if (profile != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${if (isAm) "ስም" else "Name"}: ${profile.displayName}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${if (isAm) "ሚና" else "Role"}: ${profile.role} (${profile.level})",
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "${if (isAm) "ቢሮ" else "Office"}: ${office?.name ?: profile.officeId}",
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "${if (isAm) "ሁኔታ" else "Status"}: ${profile.status}",
                                    fontSize = 12.sp,
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = onBackToHome,
                        colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pending_back_home_button")
                    ) {
                        Text(if (isAm) "ወደ ዋና ገጽ ተመለስ" else "Back to Public Scanner", color = Color.White, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, EthioRed),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pending_signout_button")
                    ) {
                        Text(if (isAm) "ውጣ" else "Sign Out", color = EthioRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
