package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.model.ChamberWithSchedules
import com.example.data.model.DoctorFullProfile
import com.example.i18n.AppLang
import com.example.i18n.tr
import com.example.ui.theme.*

private data class PendingDeleteItem(
    val title: String,
    val subtitle: String,
    val onConfirm: () -> Unit
)

@Composable
fun VisitorMyEntriesSection(
    lang: AppLang,
    activeTab: VisitorContributionTab,
    myHospitals: List<HospitalEntity>,
    myDiagnostics: List<DiagnosticCenterEntity>,
    myDoctors: List<DoctorFullProfile>,
    myChambers: List<ChamberWithSchedules>,
    specialties: List<SpecialtyEntity>,
    isBusy: Boolean,
    onAddNew: () -> Unit,
    onEditHospital: (HospitalEntity) -> Unit,
    onDeleteHospital: (String) -> Unit,
    onAddChamberAtHospital: (HospitalEntity) -> Unit,
    onEditDiagnostic: (DiagnosticCenterEntity) -> Unit,
    onDeleteDiagnostic: (String) -> Unit,
    onAddChamberAtDiagnostic: (DiagnosticCenterEntity) -> Unit,
    onEditDoctor: (DoctorEntity) -> Unit,
    onDeleteDoctor: (String) -> Unit,
    onAddChamberForDoctor: (String) -> Unit,
    onEditChamber: (ChamberWithSchedules) -> Unit,
    onDeleteChamber: (String) -> Unit
) {
    var searchQuery by remember(activeTab) { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<PendingDeleteItem?>(null) }

    val specMap = remember(specialties) { specialties.associateBy { it.id } }
    val doctorNameMap = remember(myDoctors) {
        myDoctors.associate { it.doctor.id to it.doctor.fullNameBn.ifBlank { it.doctor.fullNameEn } }
    }

    val totalInTab = when (activeTab) {
        VisitorContributionTab.HOSPITAL -> myHospitals.size
        VisitorContributionTab.DIAGNOSTIC -> myDiagnostics.size
        VisitorContributionTab.DOCTOR -> myDoctors.size
        VisitorContributionTab.CHAMBER -> myChambers.size
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (totalInTab >= 3) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(tr(lang, "আমার তালিকায় খুঁজুন...", "Search my entries...")) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = tr(lang, "মুছুন", "Clear"))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("my_entries_search_input")
            )
        }

        val q = searchQuery.trim().lowercase()

        when (activeTab) {
            VisitorContributionTab.HOSPITAL -> {
                val filtered = myHospitals.filter { h ->
                    q.isBlank() ||
                        h.nameBn.lowercase().contains(q) ||
                        h.nameEn.lowercase().contains(q) ||
                        h.district.lowercase().contains(q) ||
                        h.upazila.lowercase().contains(q)
                }
                if (filtered.isEmpty()) {
                    EmptyMyListCard(
                        lang = lang,
                        label = tr(lang, "এখনও কোনো হাসপাতাল যুক্ত করেননি", "No hospitals added yet"),
                        hint = tr(lang, "শুধু আপনার যুক্ত করা হাসপাতালগুলো এখানে দেখাবে।", "Only hospitals you add will appear here."),
                        onAddNew = onAddNew
                    )
                } else {
                    filtered.forEach { hosp ->
                        MyEntryCard(
                            title = hosp.nameBn.ifBlank { hosp.nameEn },
                            subtitle = if (hosp.nameEn.isNotBlank() && hosp.nameEn != hosp.nameBn) hosp.nameEn else "",
                            metaLine = listOf(hosp.upazila, hosp.district).filter { it.isNotBlank() }.joinToString(", "),
                            addressLine = hosp.address,
                            phoneLine = hosp.contactNumber,
                            badgeText = tr(lang, "হাসপাতাল", "Hospital"),
                            badgeColor = MedicalBlue,
                            quickActionLabel = tr(lang, "+ এখানে চেম্বার", "+ Add Chamber Here"),
                            onQuickAction = { onAddChamberAtHospital(hosp) },
                            onEdit = { onEditHospital(hosp) },
                            onDelete = {
                                pendingDelete = PendingDeleteItem(
                                    title = hosp.nameBn.ifBlank { hosp.nameEn },
                                    subtitle = tr(lang, "এই হাসপাতালটি ডাটাবেজ থেকে স্থায়ীভাবে মুছে যাবে।", "This hospital will be permanently removed from the database."),
                                    onConfirm = { onDeleteHospital(hosp.id) }
                                )
                            },
                            enabled = !isBusy
                        )
                    }
                }
            }

            VisitorContributionTab.DIAGNOSTIC -> {
                val filtered = myDiagnostics.filter { dc ->
                    q.isBlank() ||
                        dc.nameBn.lowercase().contains(q) ||
                        dc.nameEn.lowercase().contains(q) ||
                        dc.district.lowercase().contains(q) ||
                        dc.upazila.lowercase().contains(q)
                }
                if (filtered.isEmpty()) {
                    EmptyMyListCard(
                        lang = lang,
                        label = tr(lang, "এখনও কোনো ডায়াগনস্টিক যুক্ত করেননি", "No diagnostic centers added yet"),
                        hint = tr(lang, "শুধু আপনার যুক্ত করা ডায়াগনস্টিকগুলো এখানে দেখাবে।", "Only diagnostic centers you add will appear here."),
                        onAddNew = onAddNew
                    )
                } else {
                    filtered.forEach { dc ->
                        MyEntryCard(
                            title = dc.nameBn.ifBlank { dc.nameEn },
                            subtitle = if (dc.nameEn.isNotBlank() && dc.nameEn != dc.nameBn) dc.nameEn else "",
                            metaLine = listOf(dc.upazila, dc.district).filter { it.isNotBlank() }.joinToString(", "),
                            addressLine = dc.address,
                            phoneLine = dc.contactNumber,
                            badgeText = tr(lang, "ডায়াগনস্টিক", "Diagnostic"),
                            badgeColor = MedicalTeal,
                            quickActionLabel = tr(lang, "+ এখানে চেম্বার", "+ Add Chamber Here"),
                            onQuickAction = { onAddChamberAtDiagnostic(dc) },
                            onEdit = { onEditDiagnostic(dc) },
                            onDelete = {
                                pendingDelete = PendingDeleteItem(
                                    title = dc.nameBn.ifBlank { dc.nameEn },
                                    subtitle = tr(lang, "এই ডায়াগনস্টিক সেন্টারটি ডাটাবেজ থেকে মুছে যাবে।", "This diagnostic center will be permanently removed."),
                                    onConfirm = { onDeleteDiagnostic(dc.id) }
                                )
                            },
                            enabled = !isBusy
                        )
                    }
                }
            }

            VisitorContributionTab.DOCTOR -> {
                val filtered = myDoctors.filter { prof ->
                    val d = prof.doctor
                    q.isBlank() ||
                        d.fullNameBn.lowercase().contains(q) ||
                        d.fullNameEn.lowercase().contains(q) ||
                        d.qualification.lowercase().contains(q) ||
                        d.currentHospital.lowercase().contains(q)
                }
                if (filtered.isEmpty()) {
                    EmptyMyListCard(
                        lang = lang,
                        label = tr(lang, "এখনও কোনো ডাক্তার যুক্ত করেননি", "No doctors added yet"),
                        hint = tr(lang, "শুধু আপনার যুক্ত করা ডাক্তারদের প্রোফাইল এখানে দেখাবে।", "Only doctors you add will appear here."),
                        onAddNew = onAddNew
                    )
                } else {
                    filtered.forEach { prof ->
                        val doc = prof.doctor
                        val spec = specMap[doc.mainSpecialtyId]
                        val specLabel = if (spec != null) {
                            tr(lang, spec.nameBn.ifBlank { spec.nameEn }, spec.nameEn.ifBlank { spec.nameBn })
                        } else ""
                        val chamberCount = myChambers.count { it.chamber.doctorId == doc.id }
                        MyEntryCard(
                            title = doc.fullNameBn.ifBlank { doc.fullNameEn },
                            subtitle = doc.qualification,
                            metaLine = listOfNotNull(
                                specLabel.takeIf { it.isNotBlank() },
                                doc.currentDesignation.takeIf { it.isNotBlank() },
                                tr(lang, "চেম্বার: $chamberCount টি", "Chambers: $chamberCount")
                            ).joinToString(" • "),
                            addressLine = doc.currentHospital,
                            phoneLine = doc.contactNumber,
                            badgeText = tr(lang, "ডাক্তার", "Doctor"),
                            badgeColor = MedicalBlueDark,
                            quickActionLabel = tr(lang, "+ চেম্বার যোগ করুন", "+ Add Chamber"),
                            onQuickAction = { onAddChamberForDoctor(doc.id) },
                            onEdit = { onEditDoctor(doc) },
                            onDelete = {
                                pendingDelete = PendingDeleteItem(
                                    title = doc.fullNameBn.ifBlank { doc.fullNameEn },
                                    subtitle = tr(
                                        lang,
                                        "এই ডাক্তার এবং তাঁর সাথে যুক্ত আপনার চেম্বারগুলোও মুছে যাবে।",
                                        "This doctor and any chambers you linked to them will also be removed."
                                    ),
                                    onConfirm = { onDeleteDoctor(doc.id) }
                                )
                            },
                            enabled = !isBusy
                        )
                    }
                }
            }

            VisitorContributionTab.CHAMBER -> {
                val filtered = myChambers.filter { item ->
                    val ch = item.chamber
                    val docName = doctorNameMap[ch.doctorId].orEmpty()
                    q.isBlank() ||
                        ch.facilityName.lowercase().contains(q) ||
                        ch.district.lowercase().contains(q) ||
                        ch.upazila.lowercase().contains(q) ||
                        docName.lowercase().contains(q)
                }
                if (filtered.isEmpty()) {
                    EmptyMyListCard(
                        lang = lang,
                        label = tr(lang, "এখনও কোনো চেম্বার যুক্ত করেননি", "No chambers added yet"),
                        hint = tr(lang, "শুধু আপনার যুক্ত করা চেম্বার ও সময়সূচী এখানে দেখাবে।", "Only chambers and schedules you add will appear here."),
                        onAddNew = onAddNew
                    )
                } else {
                    filtered.forEach { item ->
                        val ch = item.chamber
                        val docName = doctorNameMap[ch.doctorId] ?: tr(lang, "আমার ডাক্তার", "My Doctor")
                        val scheduleSummary = if (item.schedules.isNotEmpty()) {
                            val first = item.schedules.first()
                            val days = item.schedules.joinToString(", ") { it.dayOfWeek.take(3) }
                            "$days • ${first.openTime} - ${first.closeTime}"
                        } else {
                            tr(lang, "সময়সূচী দেওয়া হয়নি", "No schedule set")
                        }
                        MyEntryCard(
                            title = ch.facilityName,
                            subtitle = docName,
                            metaLine = listOf(ch.upazila, ch.district).filter { it.isNotBlank() }.joinToString(", "),
                            addressLine = "${ch.fullAddress}\n⏰ $scheduleSummary",
                            phoneLine = ch.serialPhone,
                            badgeText = tr(lang, "চেম্বার", "Chamber"),
                            badgeColor = EmeraldAvailable,
                            quickActionLabel = null,
                            onQuickAction = null,
                            onEdit = { onEditChamber(item) },
                            onDelete = {
                                pendingDelete = PendingDeleteItem(
                                    title = "${ch.facilityName} ($docName)",
                                    subtitle = tr(lang, "এই চেম্বার ও এর সময়সূচী ডাটাবেজ থেকে মুছে যাবে।", "This chamber and its visiting schedule will be removed."),
                                    onConfirm = { onDeleteChamber(ch.id) }
                                )
                            },
                            enabled = !isBusy
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { del ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = RoseAlert) },
            title = { Text(tr(lang, "মুছে ফেলার নিশ্চিতকরণ", "Confirm Delete"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(del.title, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text(del.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val action = del.onConfirm
                        pendingDelete = null
                        action()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseAlert),
                    modifier = Modifier.testTag("confirm_delete_entry_btn")
                ) {
                    Text(tr(lang, "হ্যাঁ, মুছে ফেলুন", "Delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(tr(lang, "বাতিল", "Cancel"))
                }
            }
        )
    }
}

@Composable
private fun EmptyMyListCard(
    lang: AppLang,
    label: String,
    hint: String,
    onAddNew: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OutlineSoft),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = TextSecondary.copy(alpha = 0.7f),
                modifier = Modifier.size(42.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Button(
                onClick = onAddNew,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MedicalBlue),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("empty_my_list_add_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr(lang, "নতুন যুক্ত করুন", "Add New Now"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MyEntryCard(
    title: String,
    subtitle: String,
    metaLine: String,
    addressLine: String,
    phoneLine: String,
    badgeText: String,
    badgeColor: Color,
    quickActionLabel: String?,
    onQuickAction: (() -> Unit)?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    enabled: Boolean
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, OutlineSoft),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MedicalBlueDark,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onEdit,
                        enabled = enabled,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit",
                            tint = MedicalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        enabled = enabled,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete",
                            tint = RoseAlert,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
            if (addressLine.isNotBlank()) {
                Text(
                    text = addressLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            if (phoneLine.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Phone, contentDescription = null, tint = MedicalTealDark, modifier = Modifier.size(14.dp))
                    Text(
                        text = phoneLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MedicalTealDark,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (quickActionLabel != null && onQuickAction != null) {
                Spacer(Modifier.height(2.dp))
                FilledTonalButton(
                    onClick = onQuickAction,
                    enabled = enabled,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = EmeraldAvailable.copy(alpha = 0.14f),
                        contentColor = EmeraldAvailable
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                ) {
                    Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(quickActionLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
