package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.AdConfigEntity
import com.example.data.local.PlacementRateCardEntity
import com.example.data.local.SiteSettingsEntity
import com.example.data.local.SponsorEntity
import com.example.i18n.AppLang
import com.example.i18n.AppStrings
import com.example.i18n.tr
import com.example.ui.ads.AboutUsSponsorSection
import com.example.ui.ads.PlacementRateCardEngine
import com.example.ui.ads.PlacementSponsorSlot
import com.example.ui.components.StatusPill
import com.example.ui.theme.*

@Composable
fun AboutUsScreen(
    lang: AppLang,
    settings: SiteSettingsEntity,
    adConfig: AdConfigEntity = AdConfigEntity(),
    sponsors: List<SponsorEntity> = emptyList(),
    rateCards: List<PlacementRateCardEntity> = PlacementRateCardEngine.defaultRateCards(),
    isOnline: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
    onSponsorDisplayed: (String, Boolean, String) -> Unit = { _, _, _ -> },
    onSponsorClicked: (String, Boolean) -> Unit = { _, _ -> },
    onOpenAdvertiserPortal: () -> Unit = {},
    onOpenContribute: (String) -> Unit = {},
    onOpenAdminPush: () -> Unit = {},
    contributorName: String? = null,
    myContributionsCount: Int = 0,
    doctorsCount: Int,
    hospitalsCount: Int,
    diagnosticCount: Int,
    specialtiesCount: Int,
    onNavigateInfo: (String) -> Unit,
    onToggleLang: () -> Unit = {},
    isDarkTheme: Boolean = false,
    onSetDarkTheme: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appTitle = settings.siteTitle.ifBlank { "Doctor List BD" }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundIce)
            .testTag("about_us_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Hero Banner
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MedicalBlueDark,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(MedicalBlueDark, MedicalBlue, MedicalTeal)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.White,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(84.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.doc_dir_icon_1794967683712),
                                contentDescription = "$appTitle logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(5.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = appTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tr(lang, settings.taglineBn, settings.taglineEn),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.92f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                text = "v${BuildConfig.VERSION_NAME}",
                                bgColor = Color.White.copy(alpha = 0.2f),
                                textColor = Color.White,
                                icon = Icons.Rounded.Verified
                            )
                            StatusPill(
                                text = tr(lang, "বাংলাদেশ হেলথ ডিরেক্টরি", "Bangladesh Healthcare"),
                                bgColor = Color.White.copy(alpha = 0.2f),
                                textColor = Color.White,
                                icon = Icons.Rounded.HealthAndSafety
                            )
                        }
                    }
                }
            }
        }

        // Live Directory Stats Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AboutStatCard(
                    value = doctorsCount.toString(),
                    label = tr(lang, "ডাক্তার", "Doctors"),
                    icon = Icons.Rounded.MedicalServices,
                    tint = MedicalBlue,
                    modifier = Modifier.weight(1f)
                )
                AboutStatCard(
                    value = (hospitalsCount + diagnosticCount).toString(),
                    label = tr(lang, "হাসপাতাল", "Facilities"),
                    icon = Icons.Rounded.LocalHospital,
                    tint = MedicalTeal,
                    modifier = Modifier.weight(1f)
                )
                AboutStatCard(
                    value = specialtiesCount.toString(),
                    label = tr(lang, "বিভাগ", "Specialties"),
                    icon = Icons.Rounded.Category,
                    tint = MedicalBlueDark,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Contributor Portal Card (Login to manage strictly your own entries)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.2.dp, EmeraldAvailable.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("about_visitor_contribute_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldAvailable.copy(alpha = 0.14f),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.AddBusiness,
                                    contentDescription = null,
                                    tint = EmeraldAvailable,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(lang, "ডিরেক্টরিতে তথ্য যুক্ত করুন", "Contribute to Directory"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                            Text(
                                text = if (!contributorName.isNullOrBlank()) {
                                    tr(
                                        lang,
                                        "লগইনকৃত: $contributorName • শুধু আপনার যুক্ত করা তালিকা দেখতে ও এডিট করতে পারবেন।",
                                        "Signed in as $contributorName • View & manage only your own added entries."
                                    )
                                } else {
                                    tr(
                                        lang,
                                        "লগইন করে খুব সহজে হাসপাতাল, ডায়াগনস্টিক, ডাক্তার ও চেম্বার যুক্ত করুন — শুধু আপনার যুক্ত করা তথ্য আপনি দেখতে ও এডিট করতে পারবেন।",
                                        "Sign in to easily add Hospitals, Diagnostics, Doctors & Chambers — view and edit only the entries you add."
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VisitorQuickAddTile(
                            title = tr(lang, "হাসপাতাল", "Hospital"),
                            subtitle = tr(lang, "যুক্ত ও এডিট", "Add / Edit"),
                            icon = Icons.Rounded.LocalHospital,
                            accent = MedicalBlue,
                            onClick = { onOpenContribute(VisitorContributionTab.HOSPITAL.routeKey) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("about_add_hospital_btn")
                        )
                        VisitorQuickAddTile(
                            title = tr(lang, "ডায়াগনস্টিক", "Diagnostic"),
                            subtitle = tr(lang, "যুক্ত ও এডিট", "Add / Edit"),
                            icon = Icons.Rounded.Biotech,
                            accent = MedicalTeal,
                            onClick = { onOpenContribute(VisitorContributionTab.DIAGNOSTIC.routeKey) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("about_add_diagnostic_btn")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VisitorQuickAddTile(
                            title = tr(lang, "ডাক্তার", "Doctor"),
                            subtitle = tr(lang, "যুক্ত ও এডিট", "Add / Edit"),
                            icon = Icons.Rounded.MedicalServices,
                            accent = MedicalBlueDark,
                            onClick = { onOpenContribute(VisitorContributionTab.DOCTOR.routeKey) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("about_add_doctor_btn")
                        )
                        VisitorQuickAddTile(
                            title = tr(lang, "চেম্বার", "Chamber"),
                            subtitle = tr(lang, "সময়সূচীসহ", "With Schedule"),
                            icon = Icons.Rounded.Schedule,
                            accent = EmeraldAvailable,
                            onClick = { onOpenContribute(VisitorContributionTab.CHAMBER.routeKey) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("about_add_chamber_btn")
                        )
                    }

                    FilledTonalButton(
                        onClick = { onOpenContribute("my_list") },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MedicalBlueLight,
                            contentColor = MedicalBlueDark
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("about_view_my_entries_btn")
                    ) {
                        Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (!contributorName.isNullOrBlank()) {
                                tr(
                                    lang,
                                    "আমার যুক্ত করা তালিকা দেখুন ($myContributionsCount)",
                                    "View My Added Entries ($myContributionsCount)"
                                )
                            } else {
                                tr(
                                    lang,
                                    "লগইন করে আমার তালিকা দেখুন",
                                    "Sign In to View My Entries"
                                )
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Admin Push Notification Sender Card (server-side verified Admin access)
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.2.dp, MedicalBlue.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("about_admin_push_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MedicalBlueLight,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Campaign,
                                contentDescription = null,
                                tint = MedicalBlueDark,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr(lang, "অ্যাডমিন পুশ নোটিফিকেশন", "Admin Push Notification"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextPrimary
                        )
                        Text(
                            text = tr(
                                lang,
                                "অ্যাডমিন লগইন করে সরাসরি অ্যাপ থেকে সব ইউজারকে পুশ পাঠান।",
                                "Sign in as Admin to send real FCM push alerts to all users."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenAdminPush,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MedicalBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("about_open_admin_push_btn")
                    ) {
                        Text(tr(lang, "পাঠান", "Send"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Mission & Overview Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OutlineSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MedicalBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr(lang, "আমাদের লক্ষ্য ও উদ্দেশ্য", "Our Mission"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = tr(
                            lang,
                            "Doctor List BD হলো বাংলাদেশের রোগী ও পরিবারের জন্য তৈরি একটি উন্মুক্ত ও নির্ভরযোগ্য ডাক্তার ডিরেক্টরি। বিশেষজ্ঞ ডাক্তার কোথায় বসেন, কোন দিন এবং কোন সময়ে চেম্বার করেন, শিক্ষাগত যোগ্যতা, BMDC নিবন্ধন ও সিরিয়ালের যোগাযোগ নম্বর — সব তথ্য এক জায়গায় সহজভাবে খুঁজে পেতে এই অ্যাপটি তৈরি করা হয়েছে।",
                            "Doctor List BD is a trusted, open healthcare directory built for patients and families across Bangladesh. Easily discover where specialist doctors practice, their weekly chamber schedules, qualifications, BMDC verification status, hospitals, diagnostic centers, and direct serial contact numbers — all in one fast app."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        }

        // Core Features Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OutlineSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr(lang, "অ্যাপটির প্রধান বৈশিষ্ট্যসমূহ", "Why Doctor List BD"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    AboutFeatureRow(
                        icon = Icons.Rounded.Search,
                        tint = MedicalBlue,
                        title = tr(lang, "স্মার্ট ও দ্রুত অনুসন্ধান", "Advanced Doctor & Chamber Search"),
                        subtitle = tr(
                            lang,
                            "নাম, বিভাগ, জেলা, উপজেলা, হাসপাতাল ও বার অনুযায়ী মুহূর্তেই ডাক্তার খুঁজুন।",
                            "Filter doctors instantly by name, specialty, district, upazila, hospital, or visiting day."
                        )
                    )
                    AboutFeatureRow(
                        icon = Icons.Rounded.VerifiedUser,
                        tint = EmeraldAvailable,
                        title = tr(lang, "BMDC ভেরিফায়েড প্রোফাইল", "BMDC Verified Profiles"),
                        subtitle = tr(
                            lang,
                            "অ্যাডমিন যাচাইকৃত ডাক্তারদের প্রোফাইলে বিশেষ ভেরিফিকেশন ব্যাজ দেখানো হয়।",
                            "Administrator-reviewed profiles display clear BMDC verification badges for confidence."
                        )
                    )
                    AboutFeatureRow(
                        icon = Icons.Rounded.LockOpen,
                        tint = MedicalTeal,
                        title = tr(lang, "কোনো লগইন ছাড়াই সম্পূর্ণ ফ্রি", "Free Access — Zero Login Required"),
                        subtitle = tr(
                            lang,
                            "অ্যাকাউন্ট খোলা ছাড়াই প্রিয় ডাক্তার সেভ করুন ও অফলাইনেও তথ্য দেখুন।",
                            "Browse everything, save favorites locally, and access cached schedules without signing in."
                        )
                    )
                    AboutFeatureRow(
                        icon = Icons.Rounded.Sync,
                        tint = MedicalBlueDark,
                        title = tr(lang, "তাৎক্ষণিক ক্লাউড আপডেট", "Real-Time Directory Sync"),
                        subtitle = tr(
                            lang,
                            "নতুন ডাক্তার, হাসপাতাল বা চেম্বার সময়সূচী যুক্ত হলেই অ্যাপে আপডেট হয়ে যায়।",
                            "New doctors, hospitals, and updated chamber timings sync smoothly to your device."
                        )
                    )
                }
            }
        }

        // Administrator-Controlled Direct Sponsor Advertisement Section (OTH-ABOUT) + Advertiser Portal CTA
        item {
            PlacementSponsorSlot(
                placementId = PlacementRateCardEngine.OTH_ABOUT,
                sponsors = sponsors,
                rateCards = rateCards,
                adConfig = adConfig,
                isOnline = isOnline,
                nowMs = nowMs,
                lang = lang,
                onSponsorDisplayed = onSponsorDisplayed,
                onSponsorClicked = onSponsorClicked,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            AboutUsSponsorSection(
                sponsors = sponsors,
                adConfig = adConfig,
                isOnline = isOnline,
                nowMs = nowMs,
                lang = lang,
                onSponsorDisplayed = onSponsorDisplayed,
                onSponsorClicked = onSponsorClicked,
                onOpenAdvertiserPortal = onOpenAdvertiserPortal
            )
        }

        // Contact, Share & Support Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OutlineSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = tr(lang, "যোগাযোগ ও সহায়তা", "Contact & Support"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = tr(
                            lang,
                            "যেকোনো তথ্য সংশোধন, নতুন ডাক্তার বা হাসপাতাল যুক্ত করতে যোগাযোগ করুন:",
                            "Reach out for listing updates, corrections, or directory support:"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))

                    // Email & Phone info rows
                    ContactDetailRow(
                        icon = Icons.Outlined.Email,
                        label = tr(lang, "ইমেইল", "Email"),
                        value = settings.contactEmail.ifBlank { "support@doctorlistbd.org" }
                    )
                    Spacer(Modifier.height(8.dp))
                    ContactDetailRow(
                        icon = Icons.Outlined.Phone,
                        label = tr(lang, "হেল্পলাইন", "Helpline"),
                        value = settings.contactPhone.ifBlank { "+880 1700-000000" }
                    )

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val phone = settings.contactPhone.ifBlank { "+8801700000000" }
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MedicalTeal),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("about_call_btn")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr(lang, "কল করুন", "Call"))
                        }
                        OutlinedButton(
                            onClick = {
                                val email = settings.contactEmail.ifBlank { "support@doctorlistbd.org" }
                                runCatching {
                                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("mailto:$email")
                                        putExtra(Intent.EXTRA_SUBJECT, "Doctor List BD Support")
                                    }
                                    context.startActivity(intent)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("about_email_btn")
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr(lang, "ইমেইল", "Email"))
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = {
                            val shareText = tr(
                                lang,
                                "Doctor List BD — বাংলাদেশের ডাক্তারদের চেম্বার ও সময়সূচী খুঁজুন এক অ্যাপেই!",
                                "Doctor List BD — Find verified doctor chambers & schedules across Bangladesh in one app!"
                            )
                            runCatching {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, appTitle)
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, appTitle))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("about_share_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "বন্ধুদের সাথে অ্যাপ শেয়ার করুন", "Share Doctor List BD"))
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = SurfaceMuted)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = tr(lang, "গুরুত্বপূর্ণ লিংকসমূহ", "Important Information"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MedicalBlueDark
                    )
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onNavigateInfo("contact") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("about_contact_btn")
                        ) {
                            Icon(Icons.Rounded.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(AppStrings.contactUs(lang), fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onNavigateInfo("privacy") },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("about_privacy_btn")
                            ) {
                                Text(AppStrings.privacyPolicy(lang), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onNavigateInfo("terms") },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("about_terms_btn")
                            ) {
                                Text(AppStrings.termsConditions(lang), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // App Developer Information Card (SPR IT ZONE)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.2.dp, MedicalTeal.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("about_developer_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MedicalTealLight,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.DeveloperMode,
                                    contentDescription = null,
                                    tint = MedicalTealDark,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = tr(lang, "অ্যাপ ডেভেলপার", "App Developer"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MedicalTealDark,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "SPR IT ZONE",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    ContactDetailRow(
                        icon = Icons.Rounded.Person,
                        label = tr(lang, "নাম", "Name"),
                        value = "Md Sajjad Ahmed"
                    )
                    Spacer(Modifier.height(8.dp))
                    ContactDetailRow(
                        icon = Icons.Rounded.LocationOn,
                        label = tr(lang, "ঠিকানা", "Address"),
                        value = "Munsigonj, Alamdanga, Chuadanga-7201"
                    )
                    Spacer(Modifier.height(8.dp))
                    ContactDetailRow(
                        icon = Icons.Rounded.Phone,
                        label = tr(lang, "মোবাইল", "Mobile"),
                        value = "01756144900"
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:01756144900")))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MedicalTealDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("about_dev_call_btn")
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "ডেভেলপারকে কল করুন (01756144900)", "Call Developer (01756144900)"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // App Theme Preference Card (Light = All screens Light, Dark = All screens Dark)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OutlineSoft),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("about_theme_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = null,
                            tint = EmeraldAvailable,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = tr(lang, "অ্যাপের থিম (Light / Dark)", "App Theme (Light / Dark)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            Text(
                                text = if (isDarkTheme) {
                                    tr(lang, "বর্তমান: ডার্ক মোড (সব স্ক্রিন ডার্ক)", "Current: Dark Mode (All screens Dark)")
                                } else {
                                    tr(lang, "বর্তমান: লাইট মোড (সব স্ক্রিন লাইট)", "Current: Light Mode (All screens Light)")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = { onSetDarkTheme(false) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (!isDarkTheme) EmeraldAvailable else SurfaceMuted,
                            border = BorderStroke(1.dp, if (!isDarkTheme) EmeraldAvailable else OutlineSoft),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("about_theme_light_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LightMode,
                                    contentDescription = null,
                                    tint = if (!isDarkTheme) Color.White else TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = tr(lang, "লাইট (Light)", "Light"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!isDarkTheme) Color.White else TextPrimary
                                )
                            }
                        }

                        Surface(
                            onClick = { onSetDarkTheme(true) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDarkTheme) EmeraldAvailable else SurfaceMuted,
                            border = BorderStroke(1.dp, if (isDarkTheme) EmeraldAvailable else OutlineSoft),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("about_theme_dark_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DarkMode,
                                    contentDescription = null,
                                    tint = if (isDarkTheme) Color.White else TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = tr(lang, "ডার্ক (Dark)", "Dark"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDarkTheme) Color.White else TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Language Preference Card (preserves bilingual BN/EN toggle while Top App Bar remains strictly 3 icons)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OutlineSoft),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = MedicalBlueDark,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = tr(lang, "অ্যাপের ভাষা", "App Language"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                            Text(
                                text = tr(lang, "বর্তমান: বাংলা", "Current: English"),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onToggleLang,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MedicalBlueLight,
                            contentColor = MedicalBlueDark
                        ),
                        modifier = Modifier.testTag("about_lang_toggle_btn")
                    ) {
                        Text(
                            text = if (lang == AppLang.BN) "English" else "বাংলা",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Medical Directory Disclaimer
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MedicalBlueLight.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MedicalBlueContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HealthAndSafety,
                        contentDescription = null,
                        tint = MedicalBlueDark,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tr(
                            lang,
                            "সতর্কতা: চেম্বারে যাওয়ার আগে অনুগ্রহ করে সিরিয়াল নম্বরে ফোন করে ডাক্তারের উপস্থিতি ও সময়সূচী নিশ্চিত হয়ে নিন। এই অ্যাপে কোনো ভিজিট বা ফি প্রদর্শন করা হয় না।",
                            "Note: Please call the chamber serial number before visiting to confirm availability. Doctor List BD does not display consultation fees or provide medical advice."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AboutStatCard(
    value: String,
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OutlineSoft),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AboutFeatureRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = tint.copy(alpha = 0.12f),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun ContactDetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MedicalBlue, modifier = Modifier.size(18.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun VisitorQuickAddTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier.heightIn(min = 64.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}
