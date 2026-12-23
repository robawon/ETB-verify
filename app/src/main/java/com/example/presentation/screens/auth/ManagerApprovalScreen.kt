package com.example.presentation.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.OfficeDoc
import com.example.data.firebase.UserLevel
import com.example.data.firebase.UserProfileDoc
import com.example.data.firebase.UserProfileRepository
import com.example.data.firebase.UserStatus
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Approved manager moderation screen:
 * Lists only users belonging to the manager's office & role.
 * Lets manager approve/reject pending staff, and disable approved staff who leave.
 */
@Composable
fun ManagerApprovalScreen(
    managerProfile: UserProfileDoc,
    office: OfficeDoc?,
    userProfileRepo: UserProfileRepository,
    onBackClick: () -> Unit
) {
    val isAm = LocalAppLanguage.current.isAmharic()
    val scope = rememberCoroutineScope()
    val role = managerProfile.parsedRole

    var busyUid by remember { mutableStateOf<String?>(null) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var feedbackOk by remember { mutableStateOf<String?>(null) }
    var confirmDisableUser by remember { mutableStateOf<UserProfileDoc?>(null) }

    val members by remember(managerProfile.officeId, role) {
        if (role == null) kotlinx.coroutines.flow.flowOf(emptyList())
        else userProfileRepo.observeOfficeUsers(managerProfile.officeId, role).catch {
            feedbackError = it.localizedMessage ?: "Failed to load office staff."
            emit(emptyList())
        }
    }.collectAsState(initial = emptyList())

    val staffOnly = remember(members, managerProfile.uid) {
        members.filter { it.uid != managerProfile.uid && it.parsedLevel == UserLevel.STAFF }
            .sortedBy {
                when (it.parsedStatus) {
                    UserStatus.PENDING -> 0
                    UserStatus.APPROVED -> 1
                    UserStatus.REJECTED -> 2
                    UserStatus.DISABLED -> 3
                    null -> 4
                }
            }
    }

    Scaffold(
        topBar = {
            TopShieldBar(
                title = if (isAm) "የሰራተኞች ማጽደቂያ" else "Staff Approvals",
                subtitle = office?.name ?: managerProfile.officeId,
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
                .testTag("manager_approval_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceContainerLow,
                    border = BorderStroke(1.dp, OutlineVariantLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = EthioGreen)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isAm)
                                "የዚህ ቢሮ ሰራተኞችን ብቻ ማጽደቅ፣ መቃወም ወይም ማሰናከል ይችላሉ።"
                            else
                                "You can approve or reject pending staff, or disable approved staff who leave your office.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            feedbackError?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BadgeCounterfeitBg,
                        border = BorderStroke(1.dp, EthioRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(err, color = BadgeCounterfeitText, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            feedbackOk?.let { ok ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BadgeAuthenticBg,
                        border = BorderStroke(1.dp, EthioGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(ok, color = BadgeAuthenticText, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            if (staffOnly.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceContainerLowest,
                        border = BorderStroke(1.dp, OutlineVariantLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.GroupOff, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (isAm) "እስካሁን ምንም ሰራተኛ የለም" else "No staff accounts in this office yet",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            } else {
                items(staffOnly, key = { it.uid }) { staff ->
                    val status = staff.parsedStatus ?: UserStatus.PENDING
                    val chipBg = when (status) {
                        UserStatus.APPROVED -> BadgeAuthenticBg
                        UserStatus.PENDING -> Color(0xFFFEFBE8)
                        else -> BadgeCounterfeitBg
                    }
                    val chipColor = when (status) {
                        UserStatus.APPROVED -> EthioGreen
                        UserStatus.PENDING -> Color(0xFF716200)
                        else -> EthioRed
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceContainerLowest,
                        border = BorderStroke(1.dp, OutlineVariantLight),
                        modifier = Modifier.fillMaxWidth().testTag("staff_card_${staff.uid}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(chipBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = chipColor)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(staff.displayName.ifBlank { staff.email }, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(staff.email, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Surface(color = chipBg, shape = RoundedCornerShape(12.dp)) {
                                    Text(
                                        text = status.wireValue.uppercase(),
                                        color = chipColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (status == UserStatus.PENDING) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        enabled = busyUid == null,
                                        onClick = {
                                            busyUid = staff.uid
                                            feedbackError = null
                                            feedbackOk = null
                                            scope.launch {
                                                val res = userProfileRepo.setStaffStatus(staff.uid, UserStatus.APPROVED)
                                                busyUid = null
                                                res.onSuccess {
                                                    feedbackOk = if (isAm) "ሰራተኛው ጸድቋል።" else "${staff.displayName} approved."
                                                }.onFailure { feedbackError = it.localizedMessage ?: "Update failed." }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("approve_${staff.uid}")
                                    ) {
                                        Text(if (isAm) "አጽድቅ" else "Approve", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        enabled = busyUid == null,
                                        onClick = {
                                            busyUid = staff.uid
                                            feedbackError = null
                                            feedbackOk = null
                                            scope.launch {
                                                val res = userProfileRepo.setStaffStatus(staff.uid, UserStatus.REJECTED)
                                                busyUid = null
                                                res.onSuccess {
                                                    feedbackOk = if (isAm) "ጥያቄው ውድቅ ተደርጓል።" else "${staff.displayName} rejected."
                                                }.onFailure { feedbackError = it.localizedMessage ?: "Update failed." }
                                            }
                                        },
                                        border = BorderStroke(1.dp, EthioRed),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("reject_${staff.uid}")
                                    ) {
                                        Text(if (isAm) "ውድቅ አድርግ" else "Reject", color = EthioRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else if (status == UserStatus.APPROVED) {
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(
                                    enabled = busyUid == null,
                                    onClick = { confirmDisableUser = staff },
                                    border = BorderStroke(1.dp, EthioRed),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("disable_${staff.uid}")
                                ) {
                                    Icon(Icons.Default.PersonOff, contentDescription = null, tint = EthioRed, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isAm) "መዳረሻ አሰናክል" else "Disable Staff Access", color = EthioRed, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmDisableUser?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDisableUser = null },
            title = { Text(if (isAm) "ሰራተኛውን ያሰናክሉ?" else "Disable staff member?") },
            text = {
                Text(
                    if (isAm)
                        "${target.displayName} (${target.email}) የቢሮ መዳረሻውን ወዲያውኑ ያጣል።"
                    else
                        "${target.displayName} (${target.email}) will immediately lose access to office reports."
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = EthioRed),
                    onClick = {
                        confirmDisableUser = null
                        busyUid = target.uid
                        feedbackError = null
                        feedbackOk = null
                        scope.launch {
                            val res = userProfileRepo.setStaffStatus(target.uid, UserStatus.DISABLED)
                            busyUid = null
                            res.onSuccess {
                                feedbackOk = if (isAm) "መለያው ተሰናክሏል።" else "${target.displayName} disabled."
                            }.onFailure { feedbackError = it.localizedMessage ?: "Disable failed." }
                        }
                    }
                ) {
                    Text(if (isAm) "አሰናክል" else "Disable", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisableUser = null }) {
                    Text(if (isAm) "ሰርዝ" else "Cancel")
                }
            }
        )
    }
}
