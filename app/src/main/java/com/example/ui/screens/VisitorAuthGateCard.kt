package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.auth.GoogleAuthManager
import com.example.auth.GoogleUserAccount
import com.example.i18n.AppLang
import com.example.i18n.tr
import com.example.ui.components.ContinueWithGoogleButton
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun VisitorAuthGateCard(
    lang: AppLang,
    isOnline: Boolean,
    onAuthenticated: (GoogleUserAccount) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var isSignUpMode by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OutlineSoft),
        modifier = modifier
            .fillMaxWidth()
            .testTag("visitor_auth_gate_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MedicalBlueLight,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.ManageAccounts,
                        contentDescription = null,
                        tint = MedicalBlueDark,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Text(
                text = tr(
                    lang,
                    "ডিরেক্টরি কন্ট্রিবিউটর লগইন",
                    "Directory Contributor Sign In"
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = tr(
                    lang,
                    "সাইন-ইন করলে আপনি শুধু আপনার নিজের যুক্ত করা ডাক্তার, হাসপাতাল, ডায়াগনস্টিক ও চেম্বার দেখতে, এডিট ও ম্যানেজ করতে পারবেন।",
                    "Sign in to add entries and view, edit, or manage only the Doctors, Hospitals, Diagnostics, and Chambers you personally added."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

            // Quick benefits strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BackgroundIce,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BenefitBullet(
                        icon = Icons.Rounded.VerifiedUser,
                        text = tr(lang, "শুধুমাত্র আপনার যুক্ত করা ডাটাই আপনার ড্যাশবোর্ডে দেখাবে", "Private workspace showing only your own entries")
                    )
                    BenefitBullet(
                        icon = Icons.Rounded.EditNote,
                        text = tr(lang, "যেকোনো সময় নিজের যুক্ত করা তথ্য এডিট বা মুছতে পারবেন", "Edit or delete your own entries anytime")
                    )
                    BenefitBullet(
                        icon = Icons.Rounded.Bolt,
                        text = tr(lang, "১ ট্যাপেই ডিগ্রি, জেলা ও চেম্বার সময়সূচী সেট করুন", "1-tap degree chips, district memory & schedule presets")
                    )
                }
            }

            if (!isOnline) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmberSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = AmberPending, modifier = Modifier.size(18.dp))
                        Text(
                            text = tr(lang, "লগইন করতে ইন্টারনেট সংযোগ চালু করুন।", "Please connect to the internet to sign in."),
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberPending
                        )
                    }
                }
            }

            // Option 1: 1-tap Google Sign-In
            ContinueWithGoogleButton(
                label = tr(lang, "Google দিয়ে ১ ট্যাপে সাইন-ইন", "Continue with Google"),
                enabled = isOnline && !isBusy,
                onSuccess = { account ->
                    errorMsg = null
                    infoMsg = null
                    onAuthenticated(account)
                },
                onError = { msg -> errorMsg = msg },
                testTagName = "contributor_google_signin_btn"
            )

            if (!errorMsg.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RoseAlert.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = RoseAlert, modifier = Modifier.size(16.dp))
                            Text(
                                text = tr(lang, "সাইন-ইন নোটিশ", "Sign In Notice"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = RoseAlert
                            )
                        }
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            // Divider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = OutlineSoft)
                Text(
                    text = tr(lang, "অথবা সরাসরি ইমেইল দিয়ে", "OR WITH EMAIL"),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = OutlineSoft)
            }

            // Sign In / Create Account Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !isSignUpMode,
                    onClick = { isSignUpMode = false; errorMsg = null; infoMsg = null },
                    label = {
                        Text(
                            tr(lang, "লগইন", "Sign In"),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("contributor_mode_signin")
                )
                FilterChip(
                    selected = isSignUpMode,
                    onClick = { isSignUpMode = true; errorMsg = null; infoMsg = null },
                    label = {
                        Text(
                            tr(lang, "নতুন অ্যাকাউন্ট", "Create Account"),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("contributor_mode_signup")
                )
            }

            if (isSignUpMode) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(tr(lang, "আপনার নাম *", "Your Full Name *")) },
                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contributor_fullname_input")
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(tr(lang, "ইমেইল ঠিকানা *", "Email Address *")) },
                leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contributor_email_input")
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(tr(lang, "পাসওয়ার্ড (কমপক্ষে ৬ অক্ষর) *", "Password (min 6 chars) *")) },
                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = tr(lang, "পাসওয়ার্ড দেখুন", "Toggle password")
                        )
                    }
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contributor_password_input")
            )

            if (!errorMsg.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RoseAlert.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = RoseAlert,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (!infoMsg.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldAvailable.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = infoMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldAvailable,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                onClick = {
                    errorMsg = null
                    infoMsg = null
                    isBusy = true
                    scope.launch {
                        val res = if (isSignUpMode) {
                            GoogleAuthManager.signUpWithEmail(fullName, email, password)
                        } else {
                            GoogleAuthManager.signInWithEmail(email, password)
                        }
                        isBusy = false
                        res.onSuccess { account ->
                            onAuthenticated(account)
                        }.onFailure { err ->
                            errorMsg = err.message ?: tr(lang, "লগইন ব্যর্থ হয়েছে।", "Authentication failed.")
                        }
                    }
                },
                enabled = isOnline && !isBusy,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MedicalBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("contributor_email_submit_btn")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(Modifier.width(10.dp))
                } else {
                    Icon(
                        imageVector = if (isSignUpMode) Icons.Rounded.PersonAdd else Icons.Rounded.Login,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = if (isSignUpMode) {
                        tr(lang, "অ্যাকাউন্ট তৈরি করে শুরু করুন", "Create Account & Continue")
                    } else {
                        tr(lang, "ইমেইল দিয়ে লগইন করুন", "Sign In with Email")
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            if (!isSignUpMode) {
                TextButton(
                    onClick = {
                        errorMsg = null
                        infoMsg = null
                        isBusy = true
                        scope.launch {
                            val res = GoogleAuthManager.sendPasswordReset(email)
                            isBusy = false
                            res.onSuccess {
                                infoMsg = tr(
                                    lang,
                                    "পাসওয়ার্ড রিসেট লিংক আপনার ইমেইলে পাঠানো হয়েছে।",
                                    "Password reset email sent. Check your inbox."
                                )
                            }.onFailure { err ->
                                errorMsg = err.message
                            }
                        }
                    },
                    enabled = isOnline && !isBusy,
                    modifier = Modifier.testTag("contributor_forgot_password_btn")
                ) {
                    Text(
                        text = tr(lang, "পাসওয়ার্ড ভুলে গেছেন?", "Forgot password?"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MedicalBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun BenefitBullet(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MedicalTealDark, modifier = Modifier.size(16.dp))
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
    }
}
