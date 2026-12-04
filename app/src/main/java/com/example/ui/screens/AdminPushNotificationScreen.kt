package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.auth.GoogleAuthManager
import com.example.auth.GoogleUserAccount
import com.example.data.model.DoctorFullProfile
import com.example.i18n.AppLang
import com.example.i18n.tr
import com.example.notifications.AdminPushBackendStatus
import com.example.notifications.AdminPushDispatchResult
import com.example.notifications.AdminPushRequest
import com.example.notifications.AdminPushSenderService
import com.example.notifications.LocalDeviceFcmStatus
import com.example.notifications.PushNotificationManager
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun AdminPushNotificationScreen(
    lang: AppLang,
    isOnline: Boolean,
    currentUser: GoogleUserAccount?,
    doctors: List<DoctorFullProfile>,
    onBack: () -> Unit,
    onRefreshNotifications: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var backendStatus by remember { mutableStateOf<AdminPushBackendStatus?>(null) }
    var checkingBackend by remember { mutableStateOf(false) }
    var deviceFcmStatus by remember { mutableStateOf<LocalDeviceFcmStatus?>(null) }

    var selectedType by remember { mutableStateOf(PushNotificationManager.TYPE_GENERAL) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var imageUrl by remember { mutableStateOf("") }
    var selectedDoctor by remember { mutableStateOf<DoctorFullProfile?>(null) }
    var doctorSearch by remember { mutableStateOf("") }
    var updateMode by remember { mutableStateOf("FLEXIBLE") }
    var version by remember { mutableStateOf("") }
    var actionUrl by remember { mutableStateOf("") }
    var inboxOnlyMode by remember { mutableStateOf(false) }

    var isSending by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<AdminPushDispatchResult?>(null) }

    val refreshDiagnostics: () -> Unit = {
        scope.launch {
            checkingBackend = true
            deviceFcmStatus = AdminPushSenderService.inspectLocalDeviceFcm(context)
            if (currentUser != null && isOnline) {
                backendStatus = AdminPushSenderService.checkBackendConnection()
            } else {
                backendStatus = null
            }
            checkingBackend = false
        }
    }

    LaunchedEffect(currentUser?.uid, isOnline) {
        refreshDiagnostics()
    }

    val matchingDoctors = remember(doctors, doctorSearch) {
        val q = doctorSearch.trim().lowercase()
        if (q.length < 2) doctors.take(8)
        else doctors.filter {
            it.doctor.fullNameBn.lowercase().contains(q) ||
                it.doctor.fullNameEn.lowercase().contains(q) ||
                it.doctor.currentHospital.lowercase().contains(q)
        }.take(10)
    }

    val buildRequest: (Boolean) -> AdminPushRequest = { forceInboxOnly ->
        AdminPushRequest(
            title = title.trim(),
            body = body.trim(),
            type = selectedType,
            imageUrl = imageUrl.trim(),
            doctorId = selectedDoctor?.doctor?.id.orEmpty(),
            doctorName = selectedDoctor?.let {
                it.doctor.fullNameBn.ifBlank { it.doctor.fullNameEn }
            }.orEmpty(),
            actionUrl = actionUrl.trim(),
            updateMode = updateMode,
            version = version.trim(),
            inboxOnly = forceInboxOnly
        )
    }

    val executeDispatch: (Boolean) -> Unit = { forceInboxOnly ->
        scope.launch {
            isSending = true
            lastResult = null
            val req = buildRequest(forceInboxOnly)
            val result = if (forceInboxOnly && backendStatus?.connected != true) {
                AdminPushSenderService.saveInboxOnlyNotification(req)
            } else {
                AdminPushSenderService.sendPushNotification(req)
            }
            lastResult = result
            isSending = false
            if (result.ok) {
                onRefreshNotifications()
                val msg = when (result.status) {
                    "SENT" -> tr(lang, "পুশ নোটিফিকেশন সফলভাবে পাঠানো হয়েছে!", "Push notification sent successfully!")
                    "PARTIAL" -> tr(lang, "আংশিক ডেলিভারি হয়েছে — রিপোর্ট দেখুন।", "Partially delivered — review delivery stats.")
                    "INBOX_ONLY" -> tr(lang, "অ্যাপ ইনবক্সে সেভ হয়েছে (কোনো FCM পুশ পাঠানো হয়নি)।", "Saved to App Inbox only (no FCM push sent).")
                    else -> tr(lang, "নোটিফিকেশন প্রসেস সম্পন্ন হয়েছে।", "Notification processed.")
                }
                onShowMessage(msg)
                if (result.status == "SENT" || result.status == "INBOX_ONLY") {
                    title = ""
                    body = ""
                    imageUrl = ""
                }
            } else {
                onShowMessage(result.errorMessage.ifBlank { tr(lang, "পাঠানো যায়নি।", "Failed to send.") })
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundIce)
            .testTag("admin_push_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = SurfaceWhite,
                    border = BorderStroke(1.dp, OutlineSoft),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("admin_push_back_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = tr(lang, "পেছনে যান", "Back"),
                            tint = TextPrimary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr(lang, "অ্যাডমিন পুশ নোটিফিকেশন", "Admin Push Notification"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                    Text(
                        text = tr(
                            lang,
                            "সরাসরি সব ইউজারের মোবাইলে FCM পুশ ও অ্যাপ ইনবক্সে পাঠান",
                            "Send real FCM push & in-app alerts directly to all users"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(
                    onClick = refreshDiagnostics,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("admin_push_refresh_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = tr(lang, "রিফ্রেশ", "Refresh"),
                        tint = MedicalBlue
                    )
                }
            }
        }

        // Auth Gate if signed out
        if (currentUser == null) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MedicalBlueLight.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MedicalBlueContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = MedicalBlueDark)
                        Text(
                            text = tr(
                                lang,
                                "পুশ নোটিফিকেশন পাঠাতে অনুগ্রহ করে আপনার অনুমোদিত অ্যাডমিন Google বা ইমেইল অ্যাকাউন্ট দিয়ে সাইন-ইন করুন।",
                                "Sign in with your authorized Admin Google or Email account to dispatch push notifications."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }
            item {
                VisitorAuthGateCard(
                    lang = lang,
                    isOnline = isOnline,
                    onAuthenticated = { account ->
                        onShowMessage(
                            tr(lang, "সাইন-ইন সফল: ${account.displayName}", "Signed in: ${account.displayName}")
                        )
                    }
                )
            }
            return@LazyColumn
        }

        // Signed-in Admin Profile + Sign Out
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OutlineSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MedicalBlueLight,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MedicalBlueDark)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUser.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentUser.email.ifBlank { currentUser.uid },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = {
                            GoogleAuthManager.signOut(context, scope) {
                                backendStatus = null
                                onShowMessage(tr(lang, "লগআউট সম্পন্ন হয়েছে।", "Signed out."))
                            }
                        },
                        modifier = Modifier.testTag("admin_push_signout_btn")
                    ) {
                        Text(tr(lang, "লগআউট", "Sign Out"), color = RoseAlert, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Live Backend & Device FCM Status Card
        item {
            BackendStatusCard(
                lang = lang,
                checking = checkingBackend,
                isOnline = isOnline,
                status = backendStatus,
                deviceFcm = deviceFcmStatus,
                onSyncDeviceToken = {
                    PushNotificationManager.syncCurrentFcmToken(context, currentUser.uid)
                    refreshDiagnostics()
                    onShowMessage(tr(lang, "ডিভাইস FCM টোকেন সিঙ্ক করা হচ্ছে...", "Syncing device FCM token..."))
                }
            )
        }

        // Explicit Permission Denied Block (Server-verified non-admin)
        if (backendStatus?.errorCode == "PERMISSION_DENIED") {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = RoseAlert.copy(alpha = 0.08f),
                    border = BorderStroke(1.2.dp, RoseAlert.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_push_denied_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = RoseAlert)
                            Text(
                                text = tr(lang, "অ্যাডমিন অনুমতি নেই", "Admin Permission Required"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = RoseAlert
                            )
                        }
                        Text(
                            text = tr(
                                lang,
                                "এই অ্যাকাউন্টটি (${currentUser.email}) অ্যাডমিন হিসেবে অনুমোদিত নয়। অনুগ্রহ করে অ্যাডমিন অ্যাকাউন্ট দিয়ে লগইন করুন।",
                                "This account (${currentUser.email}) is not authorized as an Admin. Please sign in with your Admin account."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }
            return@LazyColumn
        }

        // Composer Form Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OutlineSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr(lang, "নোটিফিকেশন তৈরি করুন", "Compose Push Notification"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )

                    // Type Selector Chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val types = listOf(
                            PushNotificationManager.TYPE_GENERAL to tr(lang, "সাধারণ", "General"),
                            PushNotificationManager.TYPE_NEW_DOCTOR to tr(lang, "নতুন ডাক্তার", "New Doctor"),
                            PushNotificationManager.TYPE_APP_UPDATE to tr(lang, "আপডেট", "Update")
                        )
                        types.forEach { (typeKey, label) ->
                            FilterChip(
                                selected = selectedType == typeKey,
                                onClick = { selectedType = typeKey },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .testTag("admin_push_type_${typeKey.lowercase()}")
                            )
                        }
                    }

                    // NEW_DOCTOR selector
                    if (selectedType == PushNotificationManager.TYPE_NEW_DOCTOR) {
                        OutlinedTextField(
                            value = doctorSearch,
                            onValueChange = { doctorSearch = it },
                            label = { Text(tr(lang, "ডাক্তার খুঁজুন *", "Search Doctor *")) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (selectedDoctor != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldAvailable.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${tr(lang, "নির্বাচিত:", "Selected:")} ${selectedDoctor!!.doctor.fullNameBn.ifBlank { selectedDoctor!!.doctor.fullNameEn }}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldAvailable,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { selectedDoctor = null }) {
                                        Text(tr(lang, "পরিবর্তন", "Clear"))
                                    }
                                }
                            }
                        } else if (matchingDoctors.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = BackgroundIce,
                                border = BorderStroke(1.dp, OutlineSoft),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    matchingDoctors.take(5).forEach { doc ->
                                        val docName = doc.doctor.fullNameBn.ifBlank { doc.doctor.fullNameEn }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedDoctor = doc
                                                    if (title.isBlank()) {
                                                        title = tr(lang, "নতুন বিশেষজ্ঞ ডাক্তার যুক্ত হয়েছেন", "New Specialist Doctor Added")
                                                    }
                                                    if (body.isBlank()) {
                                                        body = "$docName — ${doc.doctor.qualification}".trimEnd(' ', '—')
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Rounded.MedicalServices, contentDescription = null, tint = MedicalBlue, modifier = Modifier.size(18.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(docName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                                if (doc.doctor.currentHospital.isNotBlank()) {
                                                    Text(doc.doctor.currentHospital, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
                                                }
                                            }
                                        }
                                        HorizontalDivider(color = OutlineSoft.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }
                    }

                    // APP_UPDATE fields
                    if (selectedType == PushNotificationManager.TYPE_APP_UPDATE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = updateMode == "FLEXIBLE",
                                onClick = { updateMode = "FLEXIBLE" },
                                label = { Text("Flexible") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = updateMode == "IMMEDIATE",
                                onClick = { updateMode = "IMMEDIATE" },
                                label = { Text("Immediate") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = version,
                            onValueChange = { version = it },
                            label = { Text(tr(lang, "নতুন ভার্সন (ঐচ্ছিক, যেমন 2.1.0)", "New Version (optional, e.g. 2.1.0)")) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = actionUrl,
                            onValueChange = { actionUrl = it },
                            label = { Text(tr(lang, "আপডেট / Play Store লিংক (ঐচ্ছিক)", "Update / Play Store URL (optional)")) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (it.length <= 160) title = it },
                        label = { Text(tr(lang, "শিরোনাম (Title) *", "Notification Title *")) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_push_title_input")
                    )

                    OutlinedTextField(
                        value = body,
                        onValueChange = { if (it.length <= 1200) body = it },
                        label = { Text(tr(lang, "বার্তা (Message) *", "Notification Message *")) },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_push_body_input")
                    )

                    OutlinedTextField(
                        value = imageUrl,
                        onValueChange = { imageUrl = it },
                        label = { Text(tr(lang, "ব্যানার ছবির URL (ঐচ্ছিক https://...)", "Banner Image URL (optional https://...)")) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_push_image_input")
                    )

                    // Delivery Mode Switch
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BackgroundIce,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (inboxOnlyMode) {
                                        tr(lang, "শুধুমাত্র অ্যাপ ইনবক্স (Inbox Only)", "Inbox Only Mode (No Push)")
                                    } else {
                                        tr(lang, "FCM পুশ + অ্যাপ ইনবক্স (সব ইউজার)", "FCM Push + App Inbox (All Users)")
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (inboxOnlyMode) {
                                        tr(lang, "মোবাইল সিস্টেম ট্রে-তে পুশ যাবে না, শুধু অ্যাপে দেখাবে।", "Saves to database inbox only; no system tray push.")
                                    } else {
                                        tr(lang, "অ্যাপ ওপেন, ব্যাকগ্রাউন্ড ও বন্ধ অবস্থাতেও নোটিফিকেশন যাবে।", "Delivers to foreground, background & closed apps via FCM.")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = !inboxOnlyMode,
                                onCheckedChange = { inboxOnlyMode = !it },
                                modifier = Modifier.testTag("admin_push_fcm_switch")
                            )
                        }
                    }

                    Button(
                        onClick = { showConfirmDialog = true },
                        enabled = isOnline && !isSending && title.trim().length >= 2 && body.trim().length >= 2,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MedicalBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("admin_push_send_btn")
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(tr(lang, "পাঠানো হচ্ছে...", "Sending..."), fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (inboxOnlyMode) {
                                    tr(lang, "ইনবক্সে সেভ করুন", "Save to App Inbox Only")
                                } else {
                                    tr(lang, "সকল ইউজারকে পুশ পাঠান", "Send Push Notification to All")
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Delivery Result Card
        lastResult?.let { result ->
            item {
                DispatchResultCard(
                    lang = lang,
                    result = result,
                    onFallbackInboxOnly = { executeDispatch(true) }
                )
            }
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MedicalBlue) },
            title = {
                Text(
                    text = tr(lang, "নোটিফিকেশন নিশ্চিত করুন", "Confirm Notification Send"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${tr(lang, "শিরোনাম:", "Title:")} ${title.trim()}",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${tr(lang, "ধরন:", "Type:")} $selectedType • ${
                            if (inboxOnlyMode) "Inbox Only" else "FCM Push + Inbox"
                        }"
                    )
                    Text(
                        text = body.trim().take(160),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        executeDispatch(inboxOnlyMode)
                    },
                    modifier = Modifier.testTag("admin_push_confirm_btn")
                ) {
                    Text(tr(lang, "এখনই পাঠান", "Send Now"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(tr(lang, "বাতিল", "Cancel"))
                }
            }
        )
    }
}

@Composable
private fun BackendStatusCard(
    lang: AppLang,
    checking: Boolean,
    isOnline: Boolean,
    status: AdminPushBackendStatus?,
    deviceFcm: LocalDeviceFcmStatus?,
    onSyncDeviceToken: () -> Unit
) {
    val isReady = status?.connected == true && status.isAdmin
    val accent = when {
        !isOnline -> AmberPending
        checking -> MedicalBlue
        isReady -> EmeraldAvailable
        status?.errorCode == "PERMISSION_DENIED" -> RoseAlert
        else -> AmberPending
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_push_status_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isReady) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                    contentDescription = null,
                    tint = accent
                )
                Text(
                    text = when {
                        !isOnline -> tr(lang, "অফলাইন — ইন্টারনেট চালু করুন", "Offline — Connect to Internet")
                        checking -> tr(lang, "পুশ সার্ভার যাচাই হচ্ছে...", "Checking Push Backend...")
                        isReady -> tr(lang, "FCM পুশ সার্ভার সংযুক্ত (${status?.region})", "FCM Push Backend Ready (${status?.region})")
                        status?.errorCode == "NOT_DEPLOYED" -> tr(lang, "Cloud Functions v2 ডিপ্লয় প্রয়োজন", "Cloud Functions v2 Not Deployed Yet")
                        status?.errorCode == "PERMISSION_DENIED" -> tr(lang, "অ্যাডমিন অনুমোদন নেই", "Not an Authorized Admin")
                        else -> tr(lang, "পুশ সার্ভার সংযোগ পাওয়া যায়নি", "Push Backend Unavailable")
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }

            if (isReady && status != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MiniStatChip(
                        label = tr(lang, "সক্রিয় FCM ডিভাইস", "Active FCM Devices"),
                        value = status.activeTokenCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    MiniStatChip(
                        label = tr(lang, "নিবন্ধিত ইউজার", "Registered Users"),
                        value = status.registeredUsersCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
            } else if (!checking && !status?.errorMessage.isNullOrBlank()) {
                Text(
                    text = status!!.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            deviceFcm?.let { fcm ->
                HorizontalDivider(color = OutlineSoft.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (fcm.hasToken) {
                                tr(lang, "এই ফোনের FCM টোকেন সক্রিয় (${fcm.tokenPreview})", "This Device FCM Active (${fcm.tokenPreview})")
                            } else {
                                tr(lang, "এই ফোনের FCM টোকেন এখনো রেজিস্টার হয়নি", "Device FCM Token Pending")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (fcm.hasToken) EmeraldAvailable else AmberPending,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(onClick = onSyncDeviceToken) {
                        Text(tr(lang, "টোকেন সিঙ্ক", "Sync Token"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = BackgroundIce,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MedicalBlueDark)
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}

@Composable
private fun DispatchResultCard(
    lang: AppLang,
    result: AdminPushDispatchResult,
    onFallbackInboxOnly: () -> Unit
) {
    val accent = when {
        result.ok && result.status == "SENT" -> EmeraldAvailable
        result.ok && (result.status == "PARTIAL" || result.status == "INBOX_ONLY") -> AmberPending
        else -> RoseAlert
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_push_result_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (result.ok) {
                    "${tr(lang, "ডেলিভারি স্ট্যাটাস:", "Delivery Status:")} ${result.status}"
                } else {
                    tr(lang, "পাঠানো ব্যর্থ হয়েছে", "Dispatch Failed")
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            if (result.ok) {
                Text(
                    text = tr(
                        lang,
                        "ডিভাইস সফল: ${result.successCount}/${result.totalRecipients} • ব্যর্থ: ${result.failureCount} • টপিক (all_app_users): ${if (result.topicDelivered) "সফল" else "নয়"}",
                        "Device Push: ${result.successCount}/${result.totalRecipients} • Failed: ${result.failureCount} • Topic (all_app_users): ${if (result.topicDelivered) "Delivered" else "No"}"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
                if (result.prunedInvalidTokens > 0) {
                    Text(
                        text = tr(
                            lang,
                            "অকার্যকর টোকেন মুছে ফেলা হয়েছে: ${result.prunedInvalidTokens}",
                            "Stale invalid tokens removed: ${result.prunedInvalidTokens}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                if (result.fcmError.isNotBlank()) {
                    Text(
                        text = result.fcmError,
                        style = MaterialTheme.typography.labelSmall,
                        color = RoseAlert
                    )
                }
            } else {
                Text(
                    text = result.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
                if (result.errorCode == "NOT_DEPLOYED" || result.errorCode == "BACKEND_UNAVAILABLE" || result.errorCode == "NETWORK_ERROR") {
                    OutlinedButton(
                        onClick = onFallbackInboxOnly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr(lang, "শুধু অ্যাপ ইনবক্সে সেভ করুন (Inbox Only)", "Save to App Inbox Only (No Push)"))
                    }
                }
            }
        }
    }
}
