package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.auth.GoogleAuthManager
import com.example.auth.GoogleUserAccount
import com.example.data.local.*
import com.example.data.model.ChamberWithSchedules
import com.example.data.model.DayOfWeekBd
import com.example.data.model.DoctorFullProfile
import com.example.data.seed.SeedData
import com.example.i18n.AppLang
import com.example.i18n.tr
import com.example.ui.theme.*

enum class VisitorContributionTab(
    val routeKey: String,
    val labelBn: String,
    val labelEn: String,
    val icon: ImageVector
) {
    HOSPITAL("hospital", "হাসপাতাল", "Hospital", Icons.Rounded.LocalHospital),
    DIAGNOSTIC("diagnostic", "ডায়াগনস্টিক", "Diagnostic", Icons.Rounded.Biotech),
    DOCTOR("doctor", "ডাক্তার", "Doctor", Icons.Rounded.MedicalServices),
    CHAMBER("chamber", "চেম্বার", "Chamber", Icons.Rounded.Schedule);

    companion object {
        fun fromKey(key: String?): VisitorContributionTab =
            entries.firstOrNull { it.routeKey.equals(key?.trim(), ignoreCase = true) } ?: HOSPITAL
    }
}

private data class ScheduleTimePreset(
    val labelBn: String,
    val labelEn: String,
    val openTime: String,
    val closeTime: String,
    val slotLabel: String
)

private val COMMON_QUALIFICATION_CHIPS = listOf(
    "MBBS", "BCS (Health)", "FCPS", "MD", "MS", "MRCP", "FRCS", "DGO", "DLO", "DDV", "CCD", "MPH"
)

private val SCHEDULE_TIME_PRESETS = listOf(
    ScheduleTimePreset("সকাল ৯-১", "Morning 9-1", "9:00 AM", "1:00 PM", "Morning"),
    ScheduleTimePreset("বিকাল ৪-৮", "Afternoon 4-8", "4:00 PM", "8:00 PM", "Afternoon"),
    ScheduleTimePreset("সন্ধ্যা ৫-৯", "Evening 5-9", "5:00 PM", "9:00 PM", "Evening"),
    ScheduleTimePreset("রাত ৬-১০", "Night 6-10", "6:00 PM", "10:00 PM", "Night")
)

@Composable
fun VisitorDirectorySubmitScreen(
    initialTabKey: String,
    lang: AppLang,
    isOnline: Boolean,
    contributor: GoogleUserAccount?,
    specialties: List<SpecialtyEntity>,
    myDoctors: List<DoctorFullProfile>,
    myHospitals: List<HospitalEntity>,
    myDiagnostics: List<DiagnosticCenterEntity>,
    myChambers: List<ChamberWithSchedules>,
    onBack: () -> Unit,
    onSubmitHospital: (
        nameBn: String, nameEn: String, district: String, upazila: String,
        address: String, contactNumber: String, imageUrl: String, editingId: String?,
        onResult: (Result<HospitalEntity>) -> Unit
    ) -> Unit,
    onDeleteHospital: (String, (Result<Unit>) -> Unit) -> Unit,
    onSubmitDiagnostic: (
        nameBn: String, nameEn: String, district: String, upazila: String,
        address: String, contactNumber: String, imageUrl: String, editingId: String?,
        onResult: (Result<DiagnosticCenterEntity>) -> Unit
    ) -> Unit,
    onDeleteDiagnostic: (String, (Result<Unit>) -> Unit) -> Unit,
    onSubmitDoctor: (
        fullNameBn: String, fullNameEn: String, qualification: String, mainSpecialtyId: String,
        subSpecialty: String, designation: String, currentHospital: String, bmdcNumber: String,
        contactNumber: String, experienceYears: Int, photoUrl: String, bio: String,
        availabilityMode: String, isOfflineAvailable: Boolean, editingId: String?,
        onResult: (Result<DoctorEntity>) -> Unit
    ) -> Unit,
    onDeleteDoctor: (String, (Result<Unit>) -> Unit) -> Unit,
    onSubmitChamber: (
        doctorId: String, facilityName: String, facilityType: String, chamberName: String,
        district: String, upazila: String, fullAddress: String, serialPhone: String,
        googleMapsUrl: String, instructions: String, selectedDays: Set<DayOfWeekBd>,
        openTime: String, closeTime: String, slotLabel: String, editingId: String?,
        onResult: (Result<ChamberEntity>) -> Unit
    ) -> Unit,
    onDeleteChamber: (String, (Result<Unit>) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val openInMyList = initialTabKey.equals("my_list", ignoreCase = true)
    var activeTab by remember(initialTabKey) {
        mutableStateOf(
            if (openInMyList) VisitorContributionTab.DOCTOR else VisitorContributionTab.fromKey(initialTabKey)
        )
    }
    var showMyList by remember(initialTabKey) { mutableStateOf(openInMyList) }
    var isSubmitting by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var feedbackSuccess by remember { mutableStateOf<String?>(null) }
    var lastAddedDoctorId by remember { mutableStateOf<String?>(null) }

    // Remember last used district/upazila across tabs so repeat adding is effortless
    var rememberedDistrict by remember { mutableStateOf("") }
    var rememberedUpazila by remember { mutableStateOf("") }

    // Active Edit IDs (null = Add New mode)
    var editingFacilityId by remember { mutableStateOf<String?>(null) }
    var editingDoctorId by remember { mutableStateOf<String?>(null) }
    var editingChamberId by remember { mutableStateOf<String?>(null) }

    // Hospital / Diagnostic form fields
    var facNameBn by remember { mutableStateOf("") }
    var facNameEn by remember { mutableStateOf("") }
    var facDistrict by remember { mutableStateOf("") }
    var facUpazila by remember { mutableStateOf("") }
    var facAddress by remember { mutableStateOf("") }
    var facPhone by remember { mutableStateOf("") }
    var facImageUrl by remember { mutableStateOf("") }

    // Doctor form fields
    var docNameBn by remember { mutableStateOf("") }
    var docNameEn by remember { mutableStateOf("") }
    var docQualification by remember { mutableStateOf("") }
    var docSpecialtyId by remember { mutableStateOf(specialties.firstOrNull()?.id ?: "") }
    var docSubSpecialty by remember { mutableStateOf("") }
    var docDesignation by remember { mutableStateOf("") }
    var docHospital by remember { mutableStateOf("") }
    var docBmdc by remember { mutableStateOf("") }
    var docPhone by remember { mutableStateOf("") }
    var docExpYears by remember { mutableStateOf("") }
    var docPhotoUrl by remember { mutableStateOf("") }
    var docBio by remember { mutableStateOf("") }
    var docAvailMode by remember { mutableStateOf("OFFLINE") }

    // Chamber form fields
    var chDoctorId by remember { mutableStateOf("") }
    var chFacilityName by remember { mutableStateOf("") }
    var chFacilityType by remember { mutableStateOf("HOSPITAL") }
    var chChamberName by remember { mutableStateOf("") }
    var chDistrict by remember { mutableStateOf("") }
    var chUpazila by remember { mutableStateOf("") }
    var chFullAddress by remember { mutableStateOf("") }
    var chPhone by remember { mutableStateOf("") }
    var chMapsUrl by remember { mutableStateOf("") }
    var chInstructions by remember { mutableStateOf("") }
    var chSelectedDays by remember {
        mutableStateOf(
            setOf(
                DayOfWeekBd.SATURDAY, DayOfWeekBd.SUNDAY, DayOfWeekBd.MONDAY,
                DayOfWeekBd.TUESDAY, DayOfWeekBd.WEDNESDAY, DayOfWeekBd.THURSDAY
            )
        )
    }
    var chOpenTime by remember { mutableStateOf("4:00 PM") }
    var chCloseTime by remember { mutableStateOf("8:00 PM") }
    var chSlotLabel by remember { mutableStateOf("Afternoon") }

    // Picker dialog states
    var showFacDistrictDialog by remember { mutableStateOf(false) }
    var showChDistrictDialog by remember { mutableStateOf(false) }
    var showSpecialtyDialog by remember { mutableStateOf(false) }
    var showDoctorDialog by remember { mutableStateOf(false) }
    var showExistingFacilityDialog by remember { mutableStateOf(false) }

    LaunchedEffect(specialties) {
        if (docSpecialtyId.isBlank() && specialties.isNotEmpty()) {
            docSpecialtyId = specialties.first().id
        }
    }

    // Apply remembered district automatically when form field is empty
    LaunchedEffect(activeTab, rememberedDistrict, rememberedUpazila) {
        if (rememberedDistrict.isNotBlank()) {
            if (facDistrict.isBlank()) facDistrict = rememberedDistrict
            if (chDistrict.isBlank()) chDistrict = rememberedDistrict
        }
        if (rememberedUpazila.isNotBlank()) {
            if (facUpazila.isBlank()) facUpazila = rememberedUpazila
            if (chUpazila.isBlank()) chUpazila = rememberedUpazila
        }
    }

    fun clearFacilityForm() {
        editingFacilityId = null
        facNameBn = ""; facNameEn = ""; facAddress = ""; facPhone = ""; facImageUrl = ""
        facDistrict = rememberedDistrict
        facUpazila = rememberedUpazila
    }

    fun clearDoctorForm() {
        editingDoctorId = null
        docNameBn = ""; docNameEn = ""; docQualification = ""; docSubSpecialty = ""
        docDesignation = ""; docHospital = ""; docBmdc = ""; docPhone = ""
        docExpYears = ""; docPhotoUrl = ""; docBio = ""
        docAvailMode = "OFFLINE"
    }

    fun clearChamberForm() {
        editingChamberId = null
        chFacilityName = ""; chChamberName = ""; chFullAddress = ""
        chPhone = ""; chMapsUrl = ""; chInstructions = ""
        chDistrict = rememberedDistrict
        chUpazila = rememberedUpazila
    }

    fun startAddChamberAtFacility(
        name: String,
        type: String,
        district: String,
        upazila: String,
        address: String,
        phone: String
    ) {
        editingChamberId = null
        chFacilityName = name
        chFacilityType = type
        chDistrict = district
        chUpazila = upazila
        chFullAddress = address
        chPhone = phone
        if (chDoctorId.isBlank() && myDoctors.size == 1) {
            chDoctorId = myDoctors.first().doctor.id
        }
        activeTab = VisitorContributionTab.CHAMBER
        showMyList = false
        feedbackError = null
        feedbackSuccess = null
    }

    val districtOptions = remember(lang) {
        SeedData.allDistricts.map { d ->
            PickerOption(
                id = d.nameEn,
                title = tr(lang, "${d.nameBn} (${d.nameEn})", d.nameEn),
                subtitle = d.divisionEn
            )
        }
    }
    val specialtyOptions = remember(specialties, lang) {
        specialties.map { sp ->
            PickerOption(
                id = sp.id,
                title = tr(lang, sp.nameBn.ifBlank { sp.nameEn }, sp.nameEn.ifBlank { sp.nameBn }),
                subtitle = if (lang == AppLang.BN) sp.nameEn else sp.nameBn
            )
        }
    }
    // Strictly ONLY the logged-in contributor's own doctors
    val myDoctorOptions = remember(myDoctors, lang) {
        myDoctors.map { d ->
            val bn = d.doctor.fullNameBn.ifBlank { d.doctor.fullNameEn }
            val en = d.doctor.fullNameEn.ifBlank { d.doctor.fullNameBn }
            PickerOption(
                id = d.doctor.id,
                title = tr(lang, bn, en),
                subtitle = listOf(d.doctor.qualification, d.doctor.currentHospital)
                    .filter { it.isNotBlank() }.joinToString(" • ")
            )
        }
    }
    // Strictly ONLY the logged-in contributor's own hospitals & diagnostics
    val myFacilityOptions = remember(myHospitals, myDiagnostics) {
        buildList {
            myHospitals.forEach { h ->
                add(
                    PickerOption(
                        id = "HOSP|${h.id}",
                        title = h.nameEn.ifBlank { h.nameBn },
                        subtitle = "Hospital • ${h.district}${if (h.upazila.isNotBlank()) ", ${h.upazila}" else ""}"
                    )
                )
            }
            myDiagnostics.forEach { d ->
                add(
                    PickerOption(
                        id = "DIAG|${d.id}",
                        title = d.nameEn.ifBlank { d.nameBn },
                        subtitle = "Diagnostic • ${d.district}${if (d.upazila.isNotBlank()) ", ${d.upazila}" else ""}"
                    )
                )
            }
        }
    }

    val selectedSpecialtyLabel = specialtyOptions.firstOrNull { it.id == docSpecialtyId }?.title.orEmpty()
    val selectedDoctorLabel = myDoctorOptions.firstOrNull { it.id == chDoctorId }?.title.orEmpty()
    val tabCount = when (activeTab) {
        VisitorContributionTab.HOSPITAL -> myHospitals.size
        VisitorContributionTab.DIAGNOSTIC -> myDiagnostics.size
        VisitorContributionTab.DOCTOR -> myDoctors.size
        VisitorContributionTab.CHAMBER -> myChambers.size
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundIce)
            .testTag("visitor_contribute_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Banner
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MedicalBlueDark,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(MedicalBlueDark, MedicalBlue, MedicalTeal)))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("visitor_contribute_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = tr(lang, "ফিরে যান", "Back"),
                                    tint = Color.White
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr(lang, "আমার ডিরেক্টরি প্যানেল", "My Contributor Portal"),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = tr(
                                        lang,
                                        "শুধু আপনার যুক্ত করা ডাক্তার, হাসপাতাল, ডায়াগনস্টিক ও চেম্বার",
                                        "Add & manage only your own Doctors, Hospitals, Diagnostics & Chambers"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Auth Gate when not signed in
        if (contributor == null) {
            item {
                VisitorAuthGateCard(
                    lang = lang,
                    isOnline = isOnline,
                    onAuthenticated = {
                        feedbackError = null
                        feedbackSuccess = null
                    }
                )
            }
            return@LazyColumn
        }

        // Signed-in Contributor Summary + Quick Stats Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceWhite,
                border = BorderStroke(1.dp, OutlineSoft),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contributor_account_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MedicalBlueLight,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = contributor.displayName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MedicalBlueDark
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = contributor.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = contributor.email,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                GoogleAuthManager.signOut(context, scope) {
                                    clearFacilityForm()
                                    clearDoctorForm()
                                    clearChamberForm()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("contributor_logout_btn")
                        ) {
                            Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr(lang, "লগআউট", "Logout"), style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    // Clickable 4-stat strip of ONLY the user's own items
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MyMiniStatPill(
                            count = myHospitals.size,
                            label = tr(lang, "হাসপাতাল", "Hospitals"),
                            accent = MedicalBlue,
                            selected = activeTab == VisitorContributionTab.HOSPITAL,
                            onClick = { activeTab = VisitorContributionTab.HOSPITAL; showMyList = true },
                            modifier = Modifier.weight(1f)
                        )
                        MyMiniStatPill(
                            count = myDiagnostics.size,
                            label = tr(lang, "ডায়াগনস্টিক", "Diag"),
                            accent = MedicalTeal,
                            selected = activeTab == VisitorContributionTab.DIAGNOSTIC,
                            onClick = { activeTab = VisitorContributionTab.DIAGNOSTIC; showMyList = true },
                            modifier = Modifier.weight(1f)
                        )
                        MyMiniStatPill(
                            count = myDoctors.size,
                            label = tr(lang, "ডাক্তার", "Doctors"),
                            accent = MedicalBlueDark,
                            selected = activeTab == VisitorContributionTab.DOCTOR,
                            onClick = { activeTab = VisitorContributionTab.DOCTOR; showMyList = true },
                            modifier = Modifier.weight(1f)
                        )
                        MyMiniStatPill(
                            count = myChambers.size,
                            label = tr(lang, "চেম্বার", "Chambers"),
                            accent = EmeraldAvailable,
                            selected = activeTab == VisitorContributionTab.CHAMBER,
                            onClick = { activeTab = VisitorContributionTab.CHAMBER; showMyList = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Offline Notice
        if (!isOnline) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AmberSoft,
                    border = BorderStroke(1.dp, AmberPending.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = AmberPending)
                        Text(
                            text = tr(lang, "ডাটাবেজে সেভ করতে ইন্টারনেট সংযোগ চালু করুন।", "Turn on internet to save or edit entries."),
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberPending,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Category Tabs
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VisitorContributionTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    FilterChip(
                        selected = selected,
                        onClick = {
                            activeTab = tab
                            feedbackError = null
                            feedbackSuccess = null
                        },
                        label = { Text(tr(lang, tab.labelBn, tab.labelEn), fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MedicalBlue,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("visitor_tab_${tab.routeKey}")
                    )
                }
            }
        }

        // Mode Switcher: Add / Edit vs My List (N)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isEditingCurrent = when (activeTab) {
                    VisitorContributionTab.HOSPITAL, VisitorContributionTab.DIAGNOSTIC -> editingFacilityId != null
                    VisitorContributionTab.DOCTOR -> editingDoctorId != null
                    VisitorContributionTab.CHAMBER -> editingChamberId != null
                }
                FilledTonalButton(
                    onClick = {
                        showMyList = false
                        feedbackError = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (!showMyList) MedicalBlue else SurfaceWhite,
                        contentColor = if (!showMyList) Color.White else TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .testTag("contributor_mode_add_btn")
                ) {
                    Icon(
                        imageVector = if (isEditingCurrent) Icons.Rounded.Edit else Icons.Rounded.AddCircleOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isEditingCurrent) tr(lang, "এডিট করুন", "Edit Entry")
                        else tr(lang, "নতুন যুক্ত করুন", "Add New"),
                        fontWeight = FontWeight.Bold
                    )
                }

                FilledTonalButton(
                    onClick = {
                        showMyList = true
                        feedbackError = null
                        feedbackSuccess = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (showMyList) MedicalBlue else SurfaceWhite,
                        contentColor = if (showMyList) Color.White else TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 46.dp)
                        .testTag("contributor_mode_mylist_btn")
                ) {
                    Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tr(lang, "আমার তালিকা ($tabCount)", "My List ($tabCount)"),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Feedback Banners
        if (!feedbackError.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RoseAlert.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, RoseAlert.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = RoseAlert)
                        Text(feedbackError!!, style = MaterialTheme.typography.bodySmall, color = RoseAlert)
                    }
                }
            }
        }

        if (!feedbackSuccess.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EmeraldAvailable.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, EmeraldAvailable.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldAvailable)
                            Text(
                                feedbackSuccess!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldAvailable,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (lastAddedDoctorId != null && activeTab == VisitorContributionTab.DOCTOR) {
                                FilledTonalButton(
                                    onClick = {
                                        chDoctorId = lastAddedDoctorId!!
                                        activeTab = VisitorContributionTab.CHAMBER
                                        showMyList = false
                                        feedbackSuccess = null
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("visitor_add_chamber_for_new_doc_btn")
                                ) {
                                    Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr(lang, "চেম্বার যোগ করুন", "Add Chamber"))
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    showMyList = true
                                    feedbackSuccess = null
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(tr(lang, "আমার তালিকা দেখুন", "View My List"))
                            }
                        }
                    }
                }
            }
        }

        // MAIN CONTENT: Either "My List" (strictly owner-filtered) OR Easy-Add/Edit Form
        if (showMyList) {
            item {
                VisitorMyEntriesSection(
                    lang = lang,
                    activeTab = activeTab,
                    myHospitals = myHospitals,
                    myDiagnostics = myDiagnostics,
                    myDoctors = myDoctors,
                    myChambers = myChambers,
                    specialties = specialties,
                    isBusy = isSubmitting,
                    onAddNew = {
                        when (activeTab) {
                            VisitorContributionTab.HOSPITAL, VisitorContributionTab.DIAGNOSTIC -> clearFacilityForm()
                            VisitorContributionTab.DOCTOR -> clearDoctorForm()
                            VisitorContributionTab.CHAMBER -> clearChamberForm()
                        }
                        showMyList = false
                    },
                    onEditHospital = { h ->
                        editingFacilityId = h.id
                        facNameBn = h.nameBn; facNameEn = h.nameEn
                        facDistrict = h.district; facUpazila = h.upazila
                        facAddress = h.address; facPhone = h.contactNumber
                        facImageUrl = h.imageUrl
                        activeTab = VisitorContributionTab.HOSPITAL
                        showMyList = false
                    },
                    onDeleteHospital = { id ->
                        isSubmitting = true
                        onDeleteHospital(id) { isSubmitting = false }
                    },
                    onAddChamberAtHospital = { h ->
                        startAddChamberAtFacility(
                            name = h.nameEn.ifBlank { h.nameBn },
                            type = "HOSPITAL",
                            district = h.district,
                            upazila = h.upazila,
                            address = h.address,
                            phone = h.contactNumber
                        )
                    },
                    onEditDiagnostic = { d ->
                        editingFacilityId = d.id
                        facNameBn = d.nameBn; facNameEn = d.nameEn
                        facDistrict = d.district; facUpazila = d.upazila
                        facAddress = d.address; facPhone = d.contactNumber
                        facImageUrl = d.imageUrl
                        activeTab = VisitorContributionTab.DIAGNOSTIC
                        showMyList = false
                    },
                    onDeleteDiagnostic = { id ->
                        isSubmitting = true
                        onDeleteDiagnostic(id) { isSubmitting = false }
                    },
                    onAddChamberAtDiagnostic = { d ->
                        startAddChamberAtFacility(
                            name = d.nameEn.ifBlank { d.nameBn },
                            type = "DIAGNOSTIC_CENTER",
                            district = d.district,
                            upazila = d.upazila,
                            address = d.address,
                            phone = d.contactNumber
                        )
                    },
                    onEditDoctor = { doc ->
                        editingDoctorId = doc.id
                        docNameBn = doc.fullNameBn; docNameEn = doc.fullNameEn
                        docQualification = doc.qualification
                        docSpecialtyId = doc.mainSpecialtyId
                        docSubSpecialty = doc.subSpecialty
                        docDesignation = doc.currentDesignation
                        docHospital = doc.currentHospital
                        docBmdc = doc.bmdcNumber
                        docPhone = doc.contactNumber
                        docExpYears = if (doc.totalExperienceYears > 0) doc.totalExperienceYears.toString() else ""
                        docPhotoUrl = doc.photoUrl
                        docBio = doc.bioBn.ifBlank { doc.bioEn }
                        docAvailMode = doc.availabilityMode.ifBlank { if (doc.isOfflineAvailable) "OFFLINE" else "ONLINE" }
                        activeTab = VisitorContributionTab.DOCTOR
                        showMyList = false
                    },
                    onDeleteDoctor = { id ->
                        isSubmitting = true
                        onDeleteDoctor(id) { isSubmitting = false }
                    },
                    onAddChamberForDoctor = { docId ->
                        editingChamberId = null
                        chDoctorId = docId
                        activeTab = VisitorContributionTab.CHAMBER
                        showMyList = false
                        feedbackError = null
                        feedbackSuccess = null
                    },
                    onEditChamber = { item ->
                        val ch = item.chamber
                        editingChamberId = ch.id
                        chDoctorId = ch.doctorId
                        chFacilityName = ch.facilityName
                        chFacilityType = ch.facilityType
                        chChamberName = ch.chamberName
                        chDistrict = ch.district
                        chUpazila = ch.upazila
                        chFullAddress = ch.fullAddress
                        chPhone = ch.serialPhone
                        chMapsUrl = ch.googleMapsUrl
                        chInstructions = ch.instructions
                        val parsedDays = item.schedules.mapNotNull { sch ->
                            DayOfWeekBd.entries.firstOrNull { it.name.equals(sch.dayOfWeek, true) }
                        }.toSet()
                        if (parsedDays.isNotEmpty()) chSelectedDays = parsedDays
                        item.schedules.firstOrNull()?.let { first ->
                            chOpenTime = first.openTime.ifBlank { "4:00 PM" }
                            chCloseTime = first.closeTime.ifBlank { "8:00 PM" }
                            chSlotLabel = first.slotLabel.ifBlank { "Afternoon" }
                        }
                        activeTab = VisitorContributionTab.CHAMBER
                        showMyList = false
                    },
                    onDeleteChamber = { id ->
                        isSubmitting = true
                        onDeleteChamber(id) { isSubmitting = false }
                    }
                )
            }
        } else {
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
                        when (activeTab) {
                            VisitorContributionTab.HOSPITAL, VisitorContributionTab.DIAGNOSTIC -> {
                                val isHospital = activeTab == VisitorContributionTab.HOSPITAL
                                val isEditing = editingFacilityId != null
                                FormHeaderRow(
                                    title = if (isEditing) {
                                        tr(lang, "তথ্য এডিট করুন", "Edit Details")
                                    } else if (isHospital) {
                                        tr(lang, "নতুন হাসপাতাল যুক্ত করুন", "Add New Hospital")
                                    } else {
                                        tr(lang, "নতুন ডায়াগনস্টিক সেন্টার যুক্ত করুন", "Add New Diagnostic Center")
                                    },
                                    isEditing = isEditing,
                                    lang = lang,
                                    onCancelEdit = { clearFacilityForm() }
                                )

                                // Duplicate warning check within contributor's own list
                                val nameCheck = facNameBn.trim().ifBlank { facNameEn.trim() }.lowercase()
                                val hasDuplicate = !isEditing && nameCheck.length >= 3 && (
                                    if (isHospital) myHospitals.any {
                                        it.nameBn.lowercase() == nameCheck || it.nameEn.lowercase() == nameCheck
                                    } else myDiagnostics.any {
                                        it.nameBn.lowercase() == nameCheck || it.nameEn.lowercase() == nameCheck
                                    }
                                )
                                if (hasDuplicate) {
                                    DuplicateHintBanner(lang)
                                }

                                VisitorFormTextField(
                                    value = facNameBn,
                                    onValueChange = { facNameBn = it },
                                    label = tr(lang, "নাম (বাংলায়) *", "Name (Bangla) *"),
                                    placeholder = if (isHospital) "যেমন: স্কয়ার হাসপাতাল" else "যেমন: পপুলার ডায়াগনস্টিক সেন্টার",
                                    leadingIcon = Icons.Rounded.LocalHospital,
                                    testTagName = "visitor_fac_name_bn"
                                )
                                VisitorFormTextField(
                                    value = facNameEn,
                                    onValueChange = { facNameEn = it },
                                    label = tr(lang, "নাম (ইংরেজিতে - ঐচ্ছিক)", "Name (English - Optional)"),
                                    placeholder = if (isHospital) "e.g. Square Hospital" else "e.g. Popular Diagnostic",
                                    leadingIcon = Icons.Rounded.Badge,
                                    testTagName = "visitor_fac_name_en"
                                )
                                VisitorSelectorField(
                                    label = tr(lang, "জেলা নির্বাচন করুন *", "Select District *"),
                                    value = facDistrict,
                                    placeholder = tr(lang, "৬৪ জেলার মধ্য থেকে বাছাই করুন", "Choose from 64 districts"),
                                    leadingIcon = Icons.Rounded.LocationCity,
                                    onClick = { showFacDistrictDialog = true },
                                    testTagName = "visitor_fac_district_btn"
                                )
                                VisitorFormTextField(
                                    value = facUpazila,
                                    onValueChange = { facUpazila = it },
                                    label = tr(lang, "উপজেলা / থানা", "Upazila / Thana"),
                                    placeholder = "যেমন: ধানমন্ডি / সদর",
                                    leadingIcon = Icons.Rounded.Map,
                                    testTagName = "visitor_fac_upazila"
                                )
                                VisitorFormTextField(
                                    value = facAddress,
                                    onValueChange = { facAddress = it },
                                    label = tr(lang, "সম্পূর্ণ ঠিকানা *", "Full Address *"),
                                    placeholder = "রোড, বাড়ি নং, এলাকার নাম",
                                    leadingIcon = Icons.Rounded.Home,
                                    singleLine = false,
                                    minLines = 2,
                                    testTagName = "visitor_fac_address"
                                )
                                VisitorFormTextField(
                                    value = facPhone,
                                    onValueChange = { facPhone = it },
                                    label = tr(lang, "হটলাইন / মোবাইল নম্বর", "Hotline / Phone Number"),
                                    placeholder = "01XXXXXXXXX",
                                    leadingIcon = Icons.Rounded.Phone,
                                    keyboardType = KeyboardType.Phone,
                                    testTagName = "visitor_fac_phone"
                                )
                                VisitorFormTextField(
                                    value = facImageUrl,
                                    onValueChange = { facImageUrl = it },
                                    label = tr(lang, "ছবির লিংক (ঐচ্ছিক)", "Photo URL (Optional)"),
                                    placeholder = "https://...",
                                    leadingIcon = Icons.Rounded.Image,
                                    keyboardType = KeyboardType.Uri,
                                    testTagName = "visitor_fac_image"
                                )

                                SubmitActionButton(
                                    label = if (isEditing) tr(lang, "পরিবর্তন সেভ করুন", "Update Entry")
                                    else if (isHospital) tr(lang, "হাসপাতাল সেভ করুন", "Save Hospital")
                                    else tr(lang, "ডায়াগনস্টিক সেভ করুন", "Save Diagnostic Center"),
                                    isSubmitting = isSubmitting,
                                    isOnline = isOnline,
                                    testTagName = "visitor_fac_submit_btn",
                                    onClick = {
                                        feedbackError = null
                                        feedbackSuccess = null
                                        isSubmitting = true
                                        val savedDist = facDistrict
                                        val savedUpz = facUpazila
                                        val currentEditId = editingFacilityId
                                        if (isHospital) {
                                            onSubmitHospital(
                                                facNameBn, facNameEn, facDistrict, facUpazila,
                                                facAddress, facPhone, facImageUrl, currentEditId
                                            ) { res ->
                                                isSubmitting = false
                                                res.onSuccess {
                                                    rememberedDistrict = savedDist
                                                    rememberedUpazila = savedUpz
                                                    feedbackSuccess = if (currentEditId != null) {
                                                        tr(lang, "হাসপাতালের তথ্য আপডেট হয়েছে।", "Hospital updated!")
                                                    } else {
                                                        tr(lang, "হাসপাতাল আপনার তালিকায় ও ডাটাবেজে যুক্ত হয়েছে!", "Hospital added to your list & database!")
                                                    }
                                                    clearFacilityForm()
                                                }.onFailure { err ->
                                                    feedbackError = err.message ?: tr(lang, "সেভ করা যায়নি।", "Save failed.")
                                                }
                                            }
                                        } else {
                                            onSubmitDiagnostic(
                                                facNameBn, facNameEn, facDistrict, facUpazila,
                                                facAddress, facPhone, facImageUrl, currentEditId
                                            ) { res ->
                                                isSubmitting = false
                                                res.onSuccess {
                                                    rememberedDistrict = savedDist
                                                    rememberedUpazila = savedUpz
                                                    feedbackSuccess = if (currentEditId != null) {
                                                        tr(lang, "ডায়াগনস্টিক তথ্য আপডেট হয়েছে।", "Diagnostic updated!")
                                                    } else {
                                                        tr(lang, "ডায়াগনস্টিক আপনার তালিকায় ও ডাটাবেজে যুক্ত হয়েছে!", "Diagnostic added to your list & database!")
                                                    }
                                                    clearFacilityForm()
                                                }.onFailure { err ->
                                                    feedbackError = err.message ?: tr(lang, "সেভ করা যায়নি।", "Save failed.")
                                                }
                                            }
                                        }
                                    }
                                )
                            }

                            VisitorContributionTab.DOCTOR -> {
                                val isEditing = editingDoctorId != null
                                FormHeaderRow(
                                    title = if (isEditing) tr(lang, "ডাক্তারের তথ্য এডিট করুন", "Edit Doctor Profile")
                                    else tr(lang, "নতুন ডাক্তার যুক্ত করুন", "Add New Doctor"),
                                    isEditing = isEditing,
                                    lang = lang,
                                    onCancelEdit = { clearDoctorForm() }
                                )

                                val docCheck = docNameBn.trim().ifBlank { docNameEn.trim() }.lowercase()
                                val hasDupDoc = !isEditing && docCheck.length >= 3 && myDoctors.any {
                                    it.doctor.fullNameBn.lowercase() == docCheck || it.doctor.fullNameEn.lowercase() == docCheck
                                }
                                if (hasDupDoc) {
                                    DuplicateHintBanner(lang)
                                }

                                VisitorFormTextField(
                                    value = docNameBn,
                                    onValueChange = { docNameBn = it },
                                    label = tr(lang, "ডাক্তারের নাম (বাংলায়) *", "Doctor Full Name (Bangla) *"),
                                    placeholder = "যেমন: ডা. মোঃ কামরুল হাসান",
                                    leadingIcon = Icons.Rounded.Person,
                                    testTagName = "visitor_doc_name_bn"
                                )
                                VisitorFormTextField(
                                    value = docNameEn,
                                    onValueChange = { docNameEn = it },
                                    label = tr(lang, "ডাক্তারের নাম (ইংরেজিতে - ঐচ্ছিক)", "Doctor Name (English - Optional)"),
                                    placeholder = "e.g. Dr. Md. Kamrul Hasan",
                                    leadingIcon = Icons.Rounded.Badge,
                                    testTagName = "visitor_doc_name_en"
                                )

                                // 1-tap Qualification Preset Chips
                                Text(
                                    text = tr(lang, "ডিগ্রি দ্রুত যুক্ত করুন (ট্যাপ করুন):", "Quick-Add Degrees (Tap to append):"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    COMMON_QUALIFICATION_CHIPS.forEach { deg ->
                                        val alreadyIn = docQualification.contains(deg, ignoreCase = true)
                                        AssistChip(
                                            onClick = {
                                                if (!alreadyIn) {
                                                    docQualification = if (docQualification.isBlank()) deg else "${docQualification.trimEnd(',', ' ')}, $deg"
                                                }
                                            },
                                            label = { Text(deg, style = MaterialTheme.typography.labelSmall) },
                                            colors = AssistChipDefaults.assistChipColors(
                                                containerColor = if (alreadyIn) MedicalBlueLight else SurfaceWhite,
                                                labelColor = if (alreadyIn) MedicalBlueDark else TextPrimary
                                            )
                                        )
                                    }
                                }

                                VisitorFormTextField(
                                    value = docQualification,
                                    onValueChange = { docQualification = it },
                                    label = tr(lang, "ডিগ্রি ও যোগ্যতা *", "Degrees & Qualification *"),
                                    placeholder = "MBBS, BCS (Health), FCPS (Medicine)",
                                    leadingIcon = Icons.Rounded.School,
                                    testTagName = "visitor_doc_qual"
                                )
                                VisitorSelectorField(
                                    label = tr(lang, "বিভাগ / বিশেষজ্ঞতা *", "Specialty / Department *"),
                                    value = selectedSpecialtyLabel,
                                    placeholder = tr(lang, "বিভাগ নির্বাচন করুন", "Select specialty"),
                                    leadingIcon = Icons.Rounded.Category,
                                    onClick = { showSpecialtyDialog = true },
                                    testTagName = "visitor_doc_specialty_btn"
                                )
                                VisitorFormTextField(
                                    value = docSubSpecialty,
                                    onValueChange = { docSubSpecialty = it },
                                    label = tr(lang, "সাব-স্পেশালিটি (ঐচ্ছিক)", "Sub-Specialty (Optional)"),
                                    placeholder = "যেমন: হৃদরোগ ও মেডিসিন বিশেষজ্ঞ",
                                    leadingIcon = Icons.Rounded.MedicalInformation,
                                    testTagName = "visitor_doc_subspec"
                                )
                                VisitorFormTextField(
                                    value = docDesignation,
                                    onValueChange = { docDesignation = it },
                                    label = tr(lang, "পদবি (ঐচ্ছিক)", "Designation (Optional)"),
                                    placeholder = "যেমন: কনসালটেন্ট / সহকারী অধ্যাপক",
                                    leadingIcon = Icons.Rounded.Work,
                                    testTagName = "visitor_doc_designation"
                                )

                                // Quick-pick from contributor's own hospitals for Current Workplace
                                if (myHospitals.isNotEmpty()) {
                                    Text(
                                        text = tr(lang, "আমার যুক্ত হাসপাতাল থেকে বাছাই:", "Pick from My Hospitals:"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        myHospitals.take(6).forEach { h ->
                                            val hName = h.nameEn.ifBlank { h.nameBn }
                                            AssistChip(
                                                onClick = { docHospital = hName },
                                                label = { Text(hName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                leadingIcon = { Icon(Icons.Rounded.LocalHospital, null, modifier = Modifier.size(14.dp)) }
                                            )
                                        }
                                    }
                                }

                                VisitorFormTextField(
                                    value = docHospital,
                                    onValueChange = { docHospital = it },
                                    label = tr(lang, "বর্তমান কর্মস্থল / হাসপাতাল", "Current Hospital / Workplace"),
                                    placeholder = "যেমন: ঢাকা মেডিকেল কলেজ হাসপাতাল",
                                    leadingIcon = Icons.Rounded.Apartment,
                                    testTagName = "visitor_doc_hospital"
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    VisitorFormTextField(
                                        value = docBmdc,
                                        onValueChange = { docBmdc = it },
                                        label = tr(lang, "BMDC নং", "BMDC Reg"),
                                        placeholder = "A-XXXXX",
                                        modifier = Modifier.weight(1f),
                                        testTagName = "visitor_doc_bmdc"
                                    )
                                    VisitorFormTextField(
                                        value = docExpYears,
                                        onValueChange = { docExpYears = it.filter { ch -> ch.isDigit() }.take(2) },
                                        label = tr(lang, "অভিজ্ঞতা (বছর)", "Exp (Years)"),
                                        placeholder = "10",
                                        keyboardType = KeyboardType.Number,
                                        modifier = Modifier.weight(1f),
                                        testTagName = "visitor_doc_exp"
                                    )
                                }
                                VisitorFormTextField(
                                    value = docPhone,
                                    onValueChange = { docPhone = it },
                                    label = tr(lang, "যোগাযোগ / সিরিয়াল নম্বর", "Contact / Serial Phone"),
                                    placeholder = "01XXXXXXXXX",
                                    leadingIcon = Icons.Rounded.Phone,
                                    keyboardType = KeyboardType.Phone,
                                    testTagName = "visitor_doc_phone"
                                )
                                VisitorFormTextField(
                                    value = docPhotoUrl,
                                    onValueChange = { docPhotoUrl = it },
                                    label = tr(lang, "ডাক্তারের ছবির লিংক (ঐচ্ছিক)", "Photo URL (Optional)"),
                                    placeholder = "https://...",
                                    leadingIcon = Icons.Rounded.Image,
                                    keyboardType = KeyboardType.Uri,
                                    testTagName = "visitor_doc_photo"
                                )
                                VisitorFormTextField(
                                    value = docBio,
                                    onValueChange = { docBio = it },
                                    label = tr(lang, "সংক্ষিপ্ত পরিচিতি (ঐচ্ছিক)", "Short Bio (Optional)"),
                                    placeholder = "অভিজ্ঞতা ও চিকিৎসা সেবা সম্পর্কে লিখুন",
                                    singleLine = false,
                                    minLines = 2,
                                    testTagName = "visitor_doc_bio"
                                )

                                // Availability Mode (Offline vs Online)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = tr(lang, "উপলব্ধতা মোড (Availability Mode) *", "Availability Mode *"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = docAvailMode == "OFFLINE",
                                            onClick = { docAvailMode = "OFFLINE" },
                                            label = { Text(tr(lang, "অফলাইন (ইন্টারনেট ছাড়া চলবে)", "Offline Mode")) },
                                            leadingIcon = { Icon(Icons.Rounded.OfflinePin, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            modifier = Modifier.weight(1f).testTag("visitor_doc_mode_offline")
                                        )
                                        FilterChip(
                                            selected = docAvailMode == "ONLINE",
                                            onClick = { docAvailMode = "ONLINE" },
                                            label = { Text(tr(lang, "অনলাইন (নেট প্রয়োজন)", "Online Only")) },
                                            leadingIcon = { Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            modifier = Modifier.weight(1f).testTag("visitor_doc_mode_online")
                                        )
                                    }
                                    Text(
                                        text = if (docAvailMode == "OFFLINE") {
                                            tr(lang, "📱 এই ডাক্তার অ্যাপ নতুন ইনস্টল হলেও ইন্টারনেট ছাড়াই সাথে সাথে দেখাবে।", "Doctor is saved locally and visible even on fresh installs without internet.")
                                        } else {
                                            tr(lang, "🌐 এই ডাক্তার দেখার জন্য ব্যবহারকারীর ফোনে ইন্টারনেট সংযোগ থাকতে হবে।", "Doctor profile requires an active internet connection to load in the app.")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (docAvailMode == "OFFLINE") MedicalTealDark else AmberPending
                                    )
                                }

                                SubmitActionButton(
                                    label = if (isEditing) tr(lang, "ডাক্তার আপডেট করুন", "Update Doctor")
                                    else tr(lang, "ডাক্তার সেভ করুন", "Save Doctor"),
                                    isSubmitting = isSubmitting,
                                    isOnline = isOnline,
                                    testTagName = "visitor_doc_submit_btn",
                                    onClick = {
                                        feedbackError = null
                                        feedbackSuccess = null
                                        isSubmitting = true
                                        val currentEditId = editingDoctorId
                                        onSubmitDoctor(
                                            docNameBn, docNameEn, docQualification, docSpecialtyId,
                                            docSubSpecialty, docDesignation, docHospital, docBmdc,
                                            docPhone, docExpYears.toIntOrNull() ?: 0, docPhotoUrl, docBio,
                                            docAvailMode, docAvailMode == "OFFLINE",
                                            currentEditId
                                        ) { res ->
                                            isSubmitting = false
                                            res.onSuccess { savedDoc ->
                                                lastAddedDoctorId = savedDoc.id
                                                feedbackSuccess = if (currentEditId != null) {
                                                    tr(lang, "ডাক্তারের তথ্য আপডেট হয়েছে।", "Doctor profile updated!")
                                                } else {
                                                    tr(
                                                        lang,
                                                        "ডাক্তার সফলভাবে যুক্ত হয়েছেন! নিচে ট্যাপ করে তাঁর চেম্বার যোগ করুন।",
                                                        "Doctor saved! Tap below to add their chamber & schedule."
                                                    )
                                                }
                                                clearDoctorForm()
                                            }.onFailure { err ->
                                                feedbackError = err.message ?: tr(lang, "সেভ করা যায়নি।", "Save failed.")
                                            }
                                        }
                                    }
                                )
                            }

                            VisitorContributionTab.CHAMBER -> {
                                val isEditing = editingChamberId != null
                                FormHeaderRow(
                                    title = if (isEditing) tr(lang, "চেম্বার ও সময়সূচী এডিট করুন", "Edit Chamber & Schedule")
                                    else tr(lang, "নতুন চেম্বার ও সময়সূচী যুক্ত করুন", "Add Chamber & Schedule"),
                                    isEditing = isEditing,
                                    lang = lang,
                                    onCancelEdit = { clearChamberForm() }
                                )

                                // Strictly ONLY contributor's own doctors can be linked here
                                if (myDoctors.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MedicalBlueLight.copy(alpha = 0.6f),
                                        border = BorderStroke(1.dp, MedicalBlue.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = tr(
                                                    lang,
                                                    "চেম্বার যুক্ত করতে আগে আপনার একটি ডাক্তার যুক্ত করুন",
                                                    "Add a Doctor first before adding a Chamber"
                                                ),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MedicalBlueDark
                                            )
                                            Text(
                                                text = tr(
                                                    lang,
                                                    "নিরাপত্তার জন্য আপনি শুধু নিজের যুক্ত করা ডাক্তারের জন্য চেম্বার ও সময়সূচী যোগ করতে পারবেন।",
                                                    "For privacy & accuracy, you can link chambers only to doctors you added."
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                            Button(
                                                onClick = {
                                                    activeTab = VisitorContributionTab.DOCTOR
                                                    showMyList = false
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = MedicalBlue),
                                                modifier = Modifier.testTag("chamber_add_doctor_first_btn")
                                            ) {
                                                Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(tr(lang, "+ আগে ডাক্তার যুক্ত করুন", "+ Add Doctor First"))
                                            }
                                        }
                                    }
                                } else {
                                    VisitorSelectorField(
                                        label = tr(lang, "আমার ডাক্তার নির্বাচন করুন *", "Select My Doctor *"),
                                        value = selectedDoctorLabel,
                                        placeholder = tr(lang, "আপনার যুক্ত করা ডাক্তার বাছাই করুন", "Choose from your added doctors"),
                                        leadingIcon = Icons.Rounded.MedicalServices,
                                        onClick = { showDoctorDialog = true },
                                        testTagName = "visitor_ch_doctor_btn"
                                    )
                                }

                                // 1-Tap Quick-Fill from Contributor's Own Hospitals & Diagnostics
                                if (myFacilityOptions.isNotEmpty()) {
                                    Text(
                                        text = tr(lang, "আমার হাসপাতাল/ডায়াগনস্টিক থেকে ১ ট্যাপে অটো-ফিল:", "1-Tap Auto-Fill from My Facilities:"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        myHospitals.take(5).forEach { h ->
                                            AssistChip(
                                                onClick = {
                                                    chFacilityName = h.nameEn.ifBlank { h.nameBn }
                                                    chFacilityType = "HOSPITAL"
                                                    chDistrict = h.district
                                                    chUpazila = h.upazila
                                                    chFullAddress = h.address
                                                    if (h.contactNumber.isNotBlank()) chPhone = h.contactNumber
                                                },
                                                label = { Text(h.nameBn.ifBlank { h.nameEn }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                leadingIcon = { Icon(Icons.Rounded.LocalHospital, null, modifier = Modifier.size(14.dp), tint = MedicalBlue) }
                                            )
                                        }
                                        myDiagnostics.take(5).forEach { d ->
                                            AssistChip(
                                                onClick = {
                                                    chFacilityName = d.nameEn.ifBlank { d.nameBn }
                                                    chFacilityType = "DIAGNOSTIC_CENTER"
                                                    chDistrict = d.district
                                                    chUpazila = d.upazila
                                                    chFullAddress = d.address
                                                    if (d.contactNumber.isNotBlank()) chPhone = d.contactNumber
                                                },
                                                label = { Text(d.nameBn.ifBlank { d.nameEn }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                leadingIcon = { Icon(Icons.Rounded.Biotech, null, modifier = Modifier.size(14.dp), tint = MedicalTeal) }
                                            )
                                        }
                                    }
                                    if (myFacilityOptions.size > 5) {
                                        OutlinedButton(
                                            onClick = { showExistingFacilityDialog = true },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 44.dp)
                                                .testTag("visitor_ch_pick_facility_btn")
                                        ) {
                                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(tr(lang, "আমার সব প্রতিষ্ঠান থেকে খুঁজুন", "Search All My Facilities"))
                                        }
                                    }
                                }

                                VisitorFormTextField(
                                    value = chFacilityName,
                                    onValueChange = { chFacilityName = it },
                                    label = tr(lang, "চেম্বার / হাসপাতাল / ডায়াগনস্টিক নাম *", "Chamber / Facility Name *"),
                                    placeholder = "যেমন: পপুলার ডায়াগনস্টিক সেন্টার, ধানমন্ডি",
                                    leadingIcon = Icons.Rounded.LocalHospital,
                                    testTagName = "visitor_ch_facility_name"
                                )

                                // Facility Type Selector
                                Text(
                                    text = tr(lang, "প্রতিষ্ঠানের ধরন", "Facility Type"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        Triple("HOSPITAL", "হাসপাতাল", "Hospital"),
                                        Triple("DIAGNOSTIC_CENTER", "ডায়াগনস্টিক", "Diagnostic"),
                                        Triple("PRIVATE", "প্রাইভেট", "Private")
                                    ).forEach { (key, bn, en) ->
                                        FilterChip(
                                            selected = chFacilityType == key,
                                            onClick = { chFacilityType = key },
                                            label = { Text(tr(lang, bn, en)) },
                                            modifier = Modifier.heightIn(min = 42.dp)
                                        )
                                    }
                                }

                                VisitorFormTextField(
                                    value = chChamberName,
                                    onValueChange = { chChamberName = it },
                                    label = tr(lang, "রুম / ফ্লোর নং (ঐচ্ছিক)", "Room / Floor No. (Optional)"),
                                    placeholder = "যেমন: ৩য় তলা, রুম ৩০৪",
                                    leadingIcon = Icons.Rounded.MeetingRoom,
                                    testTagName = "visitor_ch_room"
                                )
                                VisitorSelectorField(
                                    label = tr(lang, "জেলা *", "District *"),
                                    value = chDistrict,
                                    placeholder = tr(lang, "জেলা নির্বাচন করুন", "Select district"),
                                    leadingIcon = Icons.Rounded.LocationCity,
                                    onClick = { showChDistrictDialog = true },
                                    testTagName = "visitor_ch_district_btn"
                                )
                                VisitorFormTextField(
                                    value = chUpazila,
                                    onValueChange = { chUpazila = it },
                                    label = tr(lang, "উপজেলা / এলাকা", "Upazila / Area"),
                                    placeholder = "যেমন: উত্তরা / সদর",
                                    leadingIcon = Icons.Rounded.Map,
                                    testTagName = "visitor_ch_upazila"
                                )
                                VisitorFormTextField(
                                    value = chFullAddress,
                                    onValueChange = { chFullAddress = it },
                                    label = tr(lang, "সম্পূর্ণ ঠিকানা *", "Full Chamber Address *"),
                                    placeholder = "বাড়ি নং, রোড, এলাকা",
                                    leadingIcon = Icons.Rounded.Home,
                                    singleLine = false,
                                    minLines = 2,
                                    testTagName = "visitor_ch_address"
                                )
                                VisitorFormTextField(
                                    value = chPhone,
                                    onValueChange = { chPhone = it },
                                    label = tr(lang, "সিরিয়াল ফোন নম্বর", "Serial Phone Number"),
                                    placeholder = "01XXXXXXXXX",
                                    leadingIcon = Icons.Rounded.Phone,
                                    keyboardType = KeyboardType.Phone,
                                    testTagName = "visitor_ch_phone"
                                )
                                VisitorFormTextField(
                                    value = chMapsUrl,
                                    onValueChange = { chMapsUrl = it },
                                    label = tr(lang, "গুগল ম্যাপস লিংক (ঐচ্ছিক)", "Google Maps URL (Optional)"),
                                    placeholder = "https://maps.google.com/...",
                                    leadingIcon = Icons.Rounded.LocationOn,
                                    keyboardType = KeyboardType.Uri,
                                    testTagName = "visitor_ch_maps"
                                )

                                HorizontalDivider(color = OutlineSoft)

                                // Weekly Schedule Section with 1-Tap Shortcuts
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tr(lang, "রোগী দেখার দিন ও সময়সূচী", "Visiting Days & Schedule"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                }

                                // 1-Tap Day Preset Shortcuts
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AssistChip(
                                        onClick = { chSelectedDays = DayOfWeekBd.entries.toSet() },
                                        label = { Text(tr(lang, "প্রতিদিন", "Daily")) }
                                    )
                                    AssistChip(
                                        onClick = {
                                            chSelectedDays = setOf(
                                                DayOfWeekBd.SATURDAY, DayOfWeekBd.SUNDAY, DayOfWeekBd.MONDAY,
                                                DayOfWeekBd.TUESDAY, DayOfWeekBd.WEDNESDAY, DayOfWeekBd.THURSDAY
                                            )
                                        },
                                        label = { Text(tr(lang, "শনি–বৃহঃ", "Sat–Thu")) }
                                    )
                                    AssistChip(
                                        onClick = { chSelectedDays = setOf(DayOfWeekBd.FRIDAY) },
                                        label = { Text(tr(lang, "শুধু শুক্র", "Fri Only")) }
                                    )
                                    AssistChip(
                                        onClick = { chSelectedDays = emptySet() },
                                        label = { Text(tr(lang, "সব মুছুন", "Clear")) }
                                    )
                                }

                                WeekdaySelectionChips(
                                    lang = lang,
                                    selectedDays = chSelectedDays,
                                    onToggleDay = { day ->
                                        chSelectedDays = if (day in chSelectedDays) chSelectedDays - day else chSelectedDays + day
                                    }
                                )

                                // 1-Tap Time Slot Presets
                                Text(
                                    text = tr(lang, "দ্রুত সময় বাছাই করুন:", "Quick Time Presets:"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SCHEDULE_TIME_PRESETS.forEach { preset ->
                                        val isCurrent = chOpenTime == preset.openTime && chCloseTime == preset.closeTime
                                        FilterChip(
                                            selected = isCurrent,
                                            onClick = {
                                                chOpenTime = preset.openTime
                                                chCloseTime = preset.closeTime
                                                chSlotLabel = preset.slotLabel
                                            },
                                            label = { Text(tr(lang, preset.labelBn, preset.labelEn), style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    VisitorFormTextField(
                                        value = chOpenTime,
                                        onValueChange = { chOpenTime = it },
                                        label = tr(lang, "শুরুর সময়", "Start Time"),
                                        placeholder = "4:00 PM",
                                        modifier = Modifier.weight(1f),
                                        testTagName = "visitor_ch_open_time"
                                    )
                                    VisitorFormTextField(
                                        value = chCloseTime,
                                        onValueChange = { chCloseTime = it },
                                        label = tr(lang, "শেষ সময়", "End Time"),
                                        placeholder = "8:00 PM",
                                        modifier = Modifier.weight(1f),
                                        testTagName = "visitor_ch_close_time"
                                    )
                                }
                                VisitorFormTextField(
                                    value = chSlotLabel,
                                    onValueChange = { chSlotLabel = it },
                                    label = tr(lang, "স্লট লেবেল", "Slot Label"),
                                    placeholder = "Morning / Afternoon / Evening",
                                    leadingIcon = Icons.Rounded.Schedule,
                                    testTagName = "visitor_ch_slot_label"
                                )
                                VisitorFormTextField(
                                    value = chInstructions,
                                    onValueChange = { chInstructions = it },
                                    label = tr(lang, "অতিরিক্ত নির্দেশনা (ঐচ্ছিক)", "Notes / Instructions (Optional)"),
                                    placeholder = "যেমন: সিরিয়ালের জন্য সকাল ১০টায় কল করুন",
                                    singleLine = false,
                                    minLines = 2,
                                    testTagName = "visitor_ch_instructions"
                                )

                                SubmitActionButton(
                                    label = if (isEditing) tr(lang, "চেম্বার আপডেট করুন", "Update Chamber")
                                    else tr(lang, "চেম্বার ও সময়সূচী সেভ করুন", "Save Chamber & Schedule"),
                                    isSubmitting = isSubmitting,
                                    isOnline = isOnline && myDoctors.isNotEmpty(),
                                    testTagName = "visitor_ch_submit_btn",
                                    onClick = {
                                        feedbackError = null
                                        feedbackSuccess = null
                                        isSubmitting = true
                                        val savedDist = chDistrict
                                        val savedUpz = chUpazila
                                        val currentEditId = editingChamberId
                                        onSubmitChamber(
                                            chDoctorId, chFacilityName, chFacilityType, chChamberName,
                                            chDistrict, chUpazila, chFullAddress, chPhone, chMapsUrl,
                                            chInstructions, chSelectedDays, chOpenTime, chCloseTime, chSlotLabel,
                                            currentEditId
                                        ) { res ->
                                            isSubmitting = false
                                            res.onSuccess {
                                                rememberedDistrict = savedDist
                                                rememberedUpazila = savedUpz
                                                feedbackSuccess = if (currentEditId != null) {
                                                    tr(lang, "চেম্বার ও সময়সূচী আপডেট হয়েছে।", "Chamber & schedule updated!")
                                                } else {
                                                    tr(lang, "চেম্বার ও সময়সূচী আপনার তালিকায় ও ডাটাবেজে যুক্ত হয়েছে!", "Chamber & schedule saved!")
                                                }
                                                clearChamberForm()
                                            }.onFailure { err ->
                                                feedbackError = err.message ?: tr(lang, "সেভ করা যায়নি।", "Save failed.")
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Searchable Picker Dialogs
    if (showFacDistrictDialog) {
        SearchableOptionDialog(
            title = tr(lang, "জেলা নির্বাচন করুন", "Select District"),
            lang = lang,
            options = districtOptions,
            selectedId = facDistrict,
            onSelect = {
                facDistrict = it.id
                rememberedDistrict = it.id
                showFacDistrictDialog = false
            },
            onDismiss = { showFacDistrictDialog = false }
        )
    }

    if (showChDistrictDialog) {
        SearchableOptionDialog(
            title = tr(lang, "চেম্বারের জেলা নির্বাচন করুন", "Select Chamber District"),
            lang = lang,
            options = districtOptions,
            selectedId = chDistrict,
            onSelect = {
                chDistrict = it.id
                rememberedDistrict = it.id
                showChDistrictDialog = false
            },
            onDismiss = { showChDistrictDialog = false }
        )
    }

    if (showSpecialtyDialog) {
        SearchableOptionDialog(
            title = tr(lang, "বিভাগ / বিশেষজ্ঞতা বাছাই করুন", "Select Specialty"),
            lang = lang,
            options = specialtyOptions,
            selectedId = docSpecialtyId,
            onSelect = {
                docSpecialtyId = it.id
                showSpecialtyDialog = false
            },
            onDismiss = { showSpecialtyDialog = false }
        )
    }

    if (showDoctorDialog) {
        SearchableOptionDialog(
            title = tr(lang, "আমার যুক্ত ডাক্তার বাছাই করুন", "Select from My Doctors"),
            lang = lang,
            options = myDoctorOptions,
            selectedId = chDoctorId,
            onSelect = {
                chDoctorId = it.id
                showDoctorDialog = false
            },
            onDismiss = { showDoctorDialog = false }
        )
    }

    if (showExistingFacilityDialog) {
        SearchableOptionDialog(
            title = tr(lang, "আমার হাসপাতাল বা ডায়াগনস্টিক", "My Hospitals & Diagnostics"),
            lang = lang,
            options = myFacilityOptions,
            selectedId = "",
            onSelect = { opt ->
                val parts = opt.id.split("|", limit = 2)
                val kind = parts.getOrNull(0)
                val id = parts.getOrNull(1).orEmpty()
                if (kind == "HOSP") {
                    myHospitals.firstOrNull { it.id == id }?.let { h ->
                        chFacilityName = h.nameEn.ifBlank { h.nameBn }
                        chFacilityType = "HOSPITAL"
                        chDistrict = h.district
                        chUpazila = h.upazila
                        chFullAddress = h.address
                        if (h.contactNumber.isNotBlank()) chPhone = h.contactNumber
                    }
                } else {
                    myDiagnostics.firstOrNull { it.id == id }?.let { d ->
                        chFacilityName = d.nameEn.ifBlank { d.nameBn }
                        chFacilityType = "DIAGNOSTIC_CENTER"
                        chDistrict = d.district
                        chUpazila = d.upazila
                        chFullAddress = d.address
                        if (d.contactNumber.isNotBlank()) chPhone = d.contactNumber
                    }
                }
                showExistingFacilityDialog = false
            },
            onDismiss = { showExistingFacilityDialog = false }
        )
    }
}

@Composable
private fun MyMiniStatPill(
    count: Int,
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else BackgroundIce,
        border = BorderStroke(1.dp, if (selected) accent else OutlineSoft),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FormHeaderRow(
    title: String,
    isEditing: Boolean,
    lang: AppLang,
    onCancelEdit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (isEditing) {
            TextButton(onClick = onCancelEdit) {
                Text(tr(lang, "এডিট বাতিল", "Cancel Edit"), color = RoseAlert)
            }
        }
    }
}

@Composable
private fun DuplicateHintBanner(lang: AppLang) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AmberSoft,
        border = BorderStroke(1.dp, AmberPending.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberPending, modifier = Modifier.size(18.dp))
            Text(
                text = tr(
                    lang,
                    "একই নামে আপনার তালিকায় ইতিমধ্যেই একটি এন্ট্রি রয়েছে। এডিট করতে 'আমার তালিকা' ট্যাব দেখুন।",
                    "You already have an entry with this exact name. Check 'My List' if you want to edit it."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = AmberPending
            )
        }
    }
}

@Composable
private fun SubmitActionButton(
    label: String,
    isSubmitting: Boolean,
    isOnline: Boolean,
    testTagName: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = !isSubmitting && isOnline,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MedicalBlue),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag(testTagName)
    ) {
        if (isSubmitting) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = Color.White
            )
            Spacer(Modifier.width(10.dp))
        } else {
            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontWeight = FontWeight.Bold)
    }
}
