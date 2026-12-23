package com.example.presentation.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.AuthRepository
import com.example.data.firebase.OfficeDoc
import com.example.data.firebase.OfficeRepository
import com.example.data.firebase.UserRole
import com.example.presentation.components.TopShieldBar
import com.example.presentation.localization.LocalAppLanguage
import com.example.ui.theme.*
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Staff portal sign-in and two-step registration screen:
 * 1) Create Email/Password account and send verification email.
 * 2) After clicking the email link, reload + force-refresh ID token + create /users/{uid} as pending staff.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffAuthScreen(
    currentUser: FirebaseUser?,
    authRepo: AuthRepository,
    officeRepo: OfficeRepository,
    isFirebaseReady: Boolean,
    onBackClick: () -> Unit,
    onAuthenticated: () -> Unit
) {
    val isAm = LocalAppLanguage.current.isAmharic()
    val scope = rememberCoroutineScope()

    val signedInStaffUser = currentUser?.takeIf { !it.isAnonymous }
    var isRegisterTab by remember(signedInStaffUser?.uid) {
        mutableStateOf(signedInStaffUser != null)
    }

    var email by remember { mutableStateOf(signedInStaffUser?.email ?: "") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var displayName by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.BANK) }
    var selectedOfficeId by remember { mutableStateOf("") }
    var officeMenuExpanded by remember { mutableStateOf(false) }

    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var awaitingEmailVerification by remember(signedInStaffUser?.uid) {
        mutableStateOf(signedInStaffUser != null && !signedInStaffUser.isEmailVerified)
    }

    val offices by remember(selectedRole, isFirebaseReady) {
        officeRepo.observeActiveOffices(selectedRole).catch { emit(emptyList()) }
    }.collectAsState(initial = emptyList())

    LaunchedEffect(offices, selectedRole) {
        if (offices.none { it.id == selectedOfficeId }) {
            selectedOfficeId = offices.firstOrNull()?.id ?: ""
        }
    }

    val selectedOffice: OfficeDoc? = offices.firstOrNull { it.id == selectedOfficeId }

    Scaffold(
        topBar = {
            TopShieldBar(
                title = if (isAm) "የባንክና ከተማ ሰራተኞች" else "Staff Portal",
                subtitle = if (isAm) "ለህዝብ ፍተሻ መግባት አያስፈልግም" else "Public scanning needs no account",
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
                .testTag("staff_auth_content"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!isFirebaseReady) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFEFBE8),
                        border = BorderStroke(1.dp, EthioGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFF716200))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isAm)
                                    "Firebase ገና አልተዋቀረም። google-services.json ያክሉ።"
                                else
                                    "Firebase is not configured yet. Add app/google-services.json to enable staff sign-in.",
                                fontSize = 12.sp,
                                color = Color(0xFF524700)
                            )
                        }
                    }
                }
            }

            // Tab Switcher
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceContainerLow)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        false to (if (isAm) "ግባ" else "Sign In"),
                        true to (if (isAm) "ተመዝገብ" else "Register Staff")
                    ).forEach { (regTab, label) ->
                        val active = isRegisterTab == regTab
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) EthioGreen else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    isRegisterTab = regTab
                                    errorMessage = null
                                    statusMessage = null
                                }
                                .testTag(if (regTab) "staff_tab_register" else "staff_tab_signin")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            errorMessage?.let { msg ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BadgeCounterfeitBg,
                        border = BorderStroke(1.dp, EthioRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = EthioRed, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(msg, color = BadgeCounterfeitText, fontSize = 12.sp)
                        }
                    }
                }
            }

            statusMessage?.let { msg ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BadgeAuthenticBg,
                        border = BorderStroke(1.dp, EthioGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.MarkEmailRead, contentDescription = null, tint = EthioGreen, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(msg, color = BadgeAuthenticText, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (!isRegisterTab) {
                // --- SIGN IN FORM ---
                item {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(if (isAm) "ኢሜይል" else "Work Email") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("staff_signin_email")
                    )
                }
                item {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (isAm) "የይለፍ ቃል" else "Password") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("staff_signin_password")
                    )
                }
                item {
                    Button(
                        enabled = isFirebaseReady && !isBusy && email.isNotBlank() && password.length >= 6,
                        onClick = {
                            isBusy = true
                            errorMessage = null
                            statusMessage = null
                            scope.launch {
                                val res = authRepo.signInWithEmail(email, password)
                                isBusy = false
                                res.onSuccess { onAuthenticated() }
                                    .onFailure { errorMessage = it.localizedMessage ?: "Sign-in failed." }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("staff_signin_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Login, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isAm) "ግባ" else "Sign In", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                // --- TWO-STEP VERIFIED REGISTRATION ---
                if (signedInStaffUser == null) {
                    // Step 1: Create Auth account & send verification email
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SurfaceContainerLow,
                            border = BorderStroke(1.dp, OutlineVariantLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (isAm) "ደረጃ 1፡ መለያ ይፍጠሩና ኢሜይል ያረጋግጡ" else "Step 1: Create account & verify email",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isAm)
                                        "አዲስ ሰራተኞች እንደ 'በመጠባበቅ ላይ' (pending staff) ይመዘገባሉ። ኃላፊ እስኪያጸድቅ ድረስ መዳረሻ የለም።"
                                    else
                                        "We send a verification email first. After confirming, your profile is created as pending staff until your office manager approves it.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text(if (isAm) "የስራ ኢሜይል" else "Work Email") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("staff_reg_email")
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(if (isAm) "የይለፍ ቃል (ቢያንስ 6 ፊደላት)" else "Password (min 6 characters)") },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showPassword) "Hide password" else "Show password"
                                    )
                                }
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("staff_reg_password")
                        )
                    }
                    item {
                        Button(
                            enabled = isFirebaseReady && !isBusy && email.contains("@") && password.length >= 6,
                            onClick = {
                                isBusy = true
                                errorMessage = null
                                statusMessage = null
                                scope.launch {
                                    val res = authRepo.createStaffAuthAndSendVerification(email, password)
                                    isBusy = false
                                    res.onSuccess {
                                        awaitingEmailVerification = true
                                        statusMessage = if (isAm) {
                                            "የማረጋገጫ ኢሜይል ተልኳል! ሊንኩን ከተጫኑ በኋላ ደረጃ 2ን ይጨርሱ።"
                                        } else {
                                            "Verification email sent! Click the link in your inbox, then complete Step 2 below."
                                        }
                                    }.onFailure {
                                        errorMessage = it.localizedMessage ?: "Registration failed."
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("staff_send_verification_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.MarkEmailUnread, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isAm) "መለያ ፍጠርና ኢሜይል ላክ" else "Create Account & Send Email",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    // Step 2: Confirm email verification, force-refresh ID token, submit pending staff profile
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (awaitingEmailVerification) Color(0xFFFEFBE8) else BadgeAuthenticBg,
                            border = BorderStroke(1.dp, if (awaitingEmailVerification) EthioGold else EthioGreen),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (isAm)
                                        "ደረጃ 2፡ ኢሜይልዎን አረጋግጠው መገለጫዎን ይላኩ"
                                    else
                                        "Step 2: Verify email & submit staff request",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isAm)
                                        "መለያ፡ ${signedInStaffUser.email ?: ""}"
                                    else
                                        "Signed in as: ${signedInStaffUser.email ?: ""}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isAm)
                                        "የኢሜይል ማረጋገጫ ሊንኩን ይጫኑ፣ ከዚያ 'ኢሜይል አረጋግጫለሁ — ላክ' የሚለውን ይንኩ።"
                                    else
                                        "Open the verification link sent to your inbox, then tap the button below to refresh your token and create your pending staff profile.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        enabled = !isBusy,
                                        onClick = {
                                            isBusy = true
                                            errorMessage = null
                                            scope.launch {
                                                val res = authRepo.resendVerificationEmail()
                                                isBusy = false
                                                res.onSuccess {
                                                    statusMessage = if (isAm) "የማረጋገጫ ኢሜይል በድጋሚ ተልኳል።" else "Verification email re-sent."
                                                }.onFailure {
                                                    errorMessage = it.localizedMessage ?: "Could not resend email."
                                                }
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("staff_resend_email_button")
                                    ) {
                                        Text(if (isAm) "በድጋሚ ላክ" else "Resend Email", fontSize = 12.sp)
                                    }
                                    TextButton(
                                        enabled = !isBusy,
                                        onClick = { authRepo.signOut() },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("staff_signout_mid_reg_button")
                                    ) {
                                        Text(if (isAm) "ውጣ" else "Sign Out", color = EthioRed, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text(if (isAm) "ሙሉ ስም" else "Full Name") },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("staff_reg_display_name")
                        )
                    }

                    item {
                        Text(
                            text = if (isAm) "የቢሮ አይነት" else "Office Role",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listOf(
                                UserRole.BANK to (if (isAm) "ባንክ" else "Bank Staff"),
                                UserRole.CITY_ADMIN to (if (isAm) "የከተማ አስተዳደር" else "City Admin Staff")
                            ).forEach { (role, label) ->
                                val active = selectedRole == role
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) BadgeAuthenticBg else SurfaceContainerLow,
                                    border = BorderStroke(1.dp, if (active) EthioGreen else OutlineVariantLight),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedRole = role }
                                        .testTag("staff_role_${role.wireValue}")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                        Text(
                                            text = label,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            color = if (active) EthioGreen else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        ExposedDropdownMenuBox(
                            expanded = officeMenuExpanded,
                            onExpandedChange = { officeMenuExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedOffice?.let { "${it.name} (${it.city})" }
                                    ?: (if (isAm) "ንቁ ቢሮ አልተገኘም" else "No active offices loaded"),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(if (isAm) "ቢሮ ይምረጡ" else "Select Active Office") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = officeMenuExpanded) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("staff_office_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = officeMenuExpanded,
                                onDismissRequest = { officeMenuExpanded = false }
                            ) {
                                if (offices.isEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(if (isAm) "ምንም ንቁ ቢሮ የለም" else "No active offices found") },
                                        onClick = { officeMenuExpanded = false }
                                    )
                                } else {
                                    offices.forEach { office ->
                                        DropdownMenuItem(
                                            text = { Text("${office.name} • ${office.city}") },
                                            onClick = {
                                                selectedOfficeId = office.id
                                                officeMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Button(
                            enabled = isFirebaseReady && !isBusy && displayName.isNotBlank() && selectedOfficeId.isNotBlank(),
                            onClick = {
                                isBusy = true
                                errorMessage = null
                                statusMessage = null
                                scope.launch {
                                    val res = authRepo.completeVerifiedStaffRegistration(
                                        displayName = displayName,
                                        role = selectedRole,
                                        officeId = selectedOfficeId
                                    )
                                    isBusy = false
                                    res.onSuccess {
                                        awaitingEmailVerification = false
                                        onAuthenticated()
                                    }.onFailure {
                                        errorMessage = it.localizedMessage ?: "Could not complete registration."
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EthioGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("staff_complete_registration_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isAm) "ኢሜይል አረጋግጫለሁ — ላክ" else "I Verified — Submit Request",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
