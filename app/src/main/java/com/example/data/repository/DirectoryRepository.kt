package com.example.data.repository

import android.content.Context
import com.example.auth.GoogleAuthManager
import com.example.auth.GoogleUserAccount
import com.example.data.local.*
import com.example.data.model.*
import com.example.data.remote.RtdbSyncService
import com.example.data.seed.SeedData
import com.example.notifications.PushNotificationManager
import kotlinx.coroutines.flow.*
import java.util.UUID

class DirectoryRepository(context: Context) {
    private val appContext = context.applicationContext ?: context
    val db = AppDatabase.getInstance(appContext)
    val prefs = SessionPreferences(appContext)

    suspend fun initializeAndSync(): Result<Int> {
        SeedData.ensureCleanBootstrap(db)
        return RtdbSyncService.pullDirectoryIntoRoom(db, appContext)
    }

    suspend fun syncFromAdminCloud(): Result<Int> {
        return RtdbSyncService.pullDirectoryIntoRoom(db, appContext)
    }

    suspend fun forceSyncDoctorFromCloud(doctorId: String): Boolean {
        RtdbSyncService.forcePullDirectoryIntoRoom(db, appContext)
        val found = db.doctorDao().getById(doctorId.trim())
        return found != null && found.isActive
    }

    val specialties: Flow<List<SpecialtyEntity>> = db.specialtyDao().observeAll()
    val locations: Flow<List<LocationEntity>> = db.locationDao().observeAll()
    val hospitals: Flow<List<HospitalEntity>> = db.hospitalDao().observeAll()
    val diagnosticCenters: Flow<List<DiagnosticCenterEntity>> = db.diagnosticCenterDao().observeAll()
    val appointments: Flow<List<AppointmentRequestEntity>> = db.appointmentDao().observeAll()
    val notifications: Flow<List<NotificationEntity>> = db.notificationDao().observeAll()
    val settings: Flow<SiteSettingsEntity> = db.settingsDao().observe().map {
        it ?: SiteSettingsEntity(siteTitle = "Doctor List BD", showDemoData = false)
    }
    val adConfig: Flow<AdConfigEntity> = db.adConfigDao().observe().map {
        it ?: AdConfigEntity()
    }
    val sponsors: Flow<List<SponsorEntity>> = db.sponsorDao().observeAll()
    val sponsorPackages: Flow<List<SponsorPackageEntity>> = db.sponsorPackageDao().observeAll()
    val placementRateCards: Flow<List<PlacementRateCardEntity>> = db.placementRateCardDao().observeAll()
    val rateCardSettings: Flow<RateCardSettingsEntity> = db.rateCardSettingsDao().observe().map {
        it ?: RateCardSettingsEntity()
    }
    val paymentSettings: Flow<PaymentSettingsEntity> = db.paymentSettingsDao().observe().map {
        it ?: PaymentSettingsEntity()
    }
    val pendingViewEventsCount: Flow<Int> = db.pendingAdViewEventDao().observePendingCount()

    val doctorsFull: Flow<List<DoctorFullProfile>> = combine(
        db.doctorDao().observeAll(),
        db.specialtyDao().observeAll(),
        db.educationDao().observeAll(),
        db.employmentDao().observeAll(),
        combine(db.chamberDao().observeAll(), db.chamberScheduleDao().observeAll()) { chambers, schedules ->
            chambers to schedules
        }
    ) { doctors, specs, edus, emps, chambersPair ->
        val (chambers, schedules) = chambersPair
        val specMap = specs.associateBy { it.id }
        val eduMap = edus.groupBy { it.doctorId }
        val empMap = emps.groupBy { it.doctorId }
        val schedMap = schedules.groupBy { it.chamberId }
        val chamberMap = chambers.groupBy { it.doctorId }

        doctors.map { doc ->
            DoctorFullProfile(
                doctor = doc,
                specialty = specMap[doc.mainSpecialtyId],
                educations = eduMap[doc.id].orEmpty(),
                employmentHistory = empMap[doc.id].orEmpty(),
                chambers = chamberMap[doc.id].orEmpty().map { ch ->
                    ChamberWithSchedules(ch, schedMap[ch.id].orEmpty())
                }
            )
        }
    }

    fun observeFavorites(): Flow<Set<String>> {
        return db.favoriteDao().observeForUser("local_user").map { list -> list.map { it.doctorId }.toSet() }
    }

    fun observeFavoritesForUser(uid: String): Flow<Set<String>> {
        if (uid.isBlank()) return flowOf(emptySet())
        return db.favoriteDao().observeForUser(uid).map { list -> list.map { it.doctorId }.toSet() }
    }

    suspend fun toggleFavorite(doctorId: String, currentlyFav: Boolean) {
        toggleFavoriteForUser("local_user", doctorId, currentlyFav)
    }

    suspend fun toggleFavoriteForUser(uid: String, doctorId: String, currentlyFav: Boolean) {
        if (uid.isBlank() || doctorId.isBlank()) return
        if (currentlyFav) {
            db.favoriteDao().remove(uid, doctorId)
        } else {
            db.favoriteDao().insert(FavoriteEntity("fav_${uid}_$doctorId", uid, doctorId))
        }
    }

    suspend fun replaceDoctorFavoritesForUser(uid: String, doctorIds: Set<String>) {
        if (uid.isBlank()) return
        val existing = db.favoriteDao().observeForUser(uid).first().map { it.doctorId }.toSet()
        (existing - doctorIds).forEach { id -> db.favoriteDao().remove(uid, id) }
        (doctorIds - existing).forEach { id ->
            db.favoriteDao().insert(FavoriteEntity("fav_${uid}_$id", uid, id))
        }
    }

    suspend fun submitReport(doctorId: String, reason: String, details: String): Result<Unit> {
        if (reason.isBlank() || details.isBlank()) {
            return Result.failure(IllegalArgumentException("Reason and details required"))
        }
        val report = ReportEntity(
            id = "rep_${UUID.randomUUID().toString().take(8)}",
            doctorId = doctorId,
            reportedByUserId = "app_user",
            reason = reason.trim(),
            details = details.trim()
        )
        db.reportDao().insert(report)
        RtdbSyncService.pushReport(report)
        return Result.success(Unit)
    }

    suspend fun requestAppointment(
        patientName: String,
        patientPhone: String,
        doctorId: String,
        chamberId: String,
        preferredDay: String,
        preferredSlot: String,
        notes: String
    ): Result<Unit> {
        if (patientName.isBlank() || patientPhone.isBlank()) {
            return Result.failure(IllegalArgumentException("Patient name and phone required"))
        }
        val apt = AppointmentRequestEntity(
            id = "apt_${UUID.randomUUID().toString().take(8)}",
            patientUserId = "local_user",
            patientName = patientName.trim(),
            patientPhone = patientPhone.trim(),
            doctorId = doctorId,
            chamberId = chamberId,
            preferredDay = preferredDay,
            preferredSlot = preferredSlot,
            notes = notes.trim(),
            status = "PENDING"
        )
        db.appointmentDao().insert(apt)
        RtdbSyncService.pushAppointment(apt)
        return Result.success(Unit)
    }

    suspend fun markNotificationRead(id: String) {
        val cleanId = id.trim()
        if (cleanId.isBlank()) return
        val existing = db.notificationDao().getById(cleanId)
        db.notificationDao().markRead(cleanId)
        PushNotificationManager.syncUserNotificationState(
            context = appContext,
            notificationId = cleanId,
            type = existing?.messageType ?: PushNotificationManager.TYPE_GENERAL,
            isRead = true,
            isDisplayed = existing?.isDisplayed ?: false
        )
    }

    suspend fun markNotificationDisplayed(id: String) {
        val cleanId = id.trim()
        if (cleanId.isBlank()) return
        val existing = db.notificationDao().getById(cleanId)
        PushNotificationManager.markGeneralDisplayedLocally(appContext, cleanId)
        db.notificationDao().markDisplayed(cleanId)
        PushNotificationManager.syncUserNotificationState(
            context = appContext,
            notificationId = cleanId,
            type = existing?.messageType ?: PushNotificationManager.TYPE_GENERAL,
            isRead = true,
            isDisplayed = true
        )
    }

    suspend fun markAllNotificationsRead() {
        val unread = db.notificationDao().observeAll().first().filter { !it.isRead }
        db.notificationDao().markAllRead()
        unread.forEach { n ->
            PushNotificationManager.syncUserNotificationState(
                context = appContext,
                notificationId = n.id,
                type = n.messageType,
                isRead = true,
                isDisplayed = n.isDisplayed
            )
        }
    }

    suspend fun deleteNotification(id: String) {
        val cleanId = id.trim()
        if (cleanId.isBlank()) return
        val existing = db.notificationDao().getById(cleanId)
        PushNotificationManager.markNotificationDeletedLocally(appContext, cleanId)
        db.notificationDao().deleteById(cleanId)
        PushNotificationManager.syncUserNotificationState(
            context = appContext,
            notificationId = cleanId,
            type = existing?.messageType ?: PushNotificationManager.TYPE_GENERAL,
            isRead = true,
            isDisplayed = true,
            isDeleted = true
        )
    }

    private fun sanitizeOptionalHttpUrl(raw: String): Result<String> {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return Result.success("")
        val lower = trimmed.lowercase()
        if ((!lower.startsWith("http://") && !lower.startsWith("https://")) || trimmed.length > 500) {
            return Result.failure(IllegalArgumentException("URL must start with http:// or https://"))
        }
        return Result.success(trimmed)
    }

    private fun newVisitorId(prefix: String): String {
        val stamp = java.lang.Long.toString(System.currentTimeMillis(), 36)
        val rand = UUID.randomUUID().toString().replace("-", "").take(8)
        return "${prefix}_${stamp}_${rand}"
    }

    private fun requireContributor(): Result<GoogleUserAccount> {
        val user = GoogleAuthManager.currentUser.value
            ?: return Result.failure(IllegalStateException("Please sign in first to add or manage your entries."))
        if (user.uid.isBlank()) {
            return Result.failure(IllegalStateException("Invalid account session. Please sign in again."))
        }
        return Result.success(user)
    }

    suspend fun submitVisitorHospital(
        nameBn: String,
        nameEn: String,
        district: String,
        upazila: String,
        address: String,
        contactNumber: String,
        imageUrl: String,
        editingId: String? = null
    ): Result<HospitalEntity> {
        val contributor = requireContributor().getOrElse { return Result.failure(it) }
        val cleanBn = nameBn.trim().take(160)
        val cleanEn = nameEn.trim().ifBlank { cleanBn }.take(160)
        val finalBn = cleanBn.ifBlank { cleanEn }
        val cleanDist = district.trim().take(80)
        val cleanUpz = upazila.trim().take(80)
        val cleanAddr = address.trim().take(300)
        val cleanPhone = contactNumber.trim().take(40)
        val urlRes = sanitizeOptionalHttpUrl(imageUrl)
        if (urlRes.isFailure) return Result.failure(urlRes.exceptionOrNull()!!)

        if (finalBn.length < 2 || cleanDist.length < 2 || cleanAddr.length < 3) {
            return Result.failure(IllegalArgumentException("Name, district, and address are required."))
        }

        val targetId = editingId?.trim()?.takeIf { it.isNotBlank() } ?: newVisitorId("vhosp")
        val entity = HospitalEntity(
            id = targetId,
            managerUserId = contributor.uid,
            nameBn = finalBn,
            nameEn = cleanEn,
            district = cleanDist,
            upazila = cleanUpz,
            address = cleanAddr,
            contactNumber = cleanPhone,
            imageUrl = urlRes.getOrDefault(""),
            status = "ACTIVE",
            isDemoData = false,
            submittedByUid = contributor.uid
        )
        val remoteRes = RtdbSyncService.pushVisitorHospital(entity, contributor.displayName, contributor.email)
        if (remoteRes.isFailure) return Result.failure(remoteRes.exceptionOrNull()!!)
        db.hospitalDao().insert(entity)
        return Result.success(entity)
    }

    suspend fun deleteVisitorHospital(id: String): Result<Unit> {
        val contributor = requireContributor().getOrElse { return Result.failure(it) }
        val existing = db.hospitalDao().observeAll().first().firstOrNull { it.id == id }
        if (existing != null && existing.submittedByUid != contributor.uid) {
            return Result.failure(IllegalStateException("You can only delete hospitals that you added."))
        }
        val remoteRes = RtdbSyncService.deleteVisitorNode("hospitals", id)
        if (remoteRes.isFailure) return remoteRes
        db.hospitalDao().deleteById(id)
        return Result.success(Unit)
    }

    suspend fun submitVisitorDiagnostic(
        nameBn: String,
        nameEn: String,
        district: String,
        upazila: String,
        address: String,
        contactNumber: String,
        imageUrl: String,
        editingId: String? = null
    ): Result<DiagnosticCenterEntity> {
        val contributor = requireContributor().getOrElse { return Result.failure(it) }
        val cleanBn = nameBn.trim().take(160)
        val cleanEn = nameEn.trim().ifBlank { cleanBn }.take(160)
        val finalBn = cleanBn.ifBlank { cleanEn }
        val cleanDist = district.trim().take(80)
        val cleanUpz = upazila.trim().take(80)
        val cleanAddr = address.trim().take(300)
        val cleanPhone = contactNumber.trim().take(40)
        val urlRes = sanitizeOptionalHttpUrl(imageUrl)
        if (urlRes.isFailure) return Result.failure(urlRes.exceptionOrNull()!!)

        if (finalBn.length < 2 || cleanDist.length < 2 || cleanAddr.length < 3) {
            return Result.failure(IllegalArgumentException("Name, district, and address are required."))
        }

        val targetId = editingId?.trim()?.takeIf { it.isNotBlank() } ?: newVisitorId("vdiag")
        val entity = DiagnosticCenterEntity(
            id = targetId,
            nameBn = finalBn,
            nameEn = cleanEn,
            district = cleanDist,
            upazila = cleanUpz,
            address = cleanAddr,
            contactNumber = cleanPhone,
            imageUrl = urlRes.getOrDefault(""),
            status = "ACTIVE",
            isDemoData = false,
            submittedByUid = contributor.uid
        )
        val remoteRes = RtdbSyncService.pushVisitorDiagnostic(entity, contributor.displayName, contributor.email)
        if (remoteRes.isFailure) return Result.failure(remoteRes.exceptionOrNull()!!)
        db.diagnosticCenterDao().insert(entity)
        return Result.success(entity)
    }

    suspend fun deleteVisitorDiagnostic(id: String): Result<Unit> {
        val contributor = requireContributor().getOrElse { return Result.failure(it) }
        val existing = db.diagnosticCenterDao().observeAll().first().firstOrNull { it.id == id }
        if (existing != null && existing.submittedByUid != contributor.uid) {
            return Result.failure(IllegalStateException("You can only delete diagnostic centers that you added."))
        }
        val remoteRes = RtdbSyncService.deleteVisitorNode("diagnostic_centers", id)
        if (remoteRes.isFailure) return remoteRes
        db.diagnosticCenterDao().deleteById(id)
        return Result.success(Unit)
    }

    suspend fun submitVisitorDoctor(
        fullNameBn: String,
        fullNameEn: String,
        qualification: String,
        mainSpecialtyId: String,
        subSpecialty: String,
        designation: String,
        currentHospital: String,
        bmdcNumber: String,
        contactNumber: String,
        experienceYears: Int,
        photoUrl: String,
        bio: String,
        availabilityMode: String = "OFFLINE",
        isOfflineAvailable: Boolean = true,
        editingId: String? = null
    ): Result<DoctorEntity> {
        val contributor = requireContributor().getOrElse { return Result.failure(it) }
        val cleanBn = fullNameBn.trim().take(160)
        val cleanEn = fullNameEn.trim().ifBlank { cleanBn }.take(160)
        val finalBn = cleanBn.ifBlank { cleanEn }
        val cleanQual = qualification.trim().take(240)
        val cleanSpec = mainSpecialtyId.trim().take(80)
        val urlRes = sanitizeOptionalHttpUrl(photoUrl)
        if (urlRes.isFailure) return Result.failure(urlRes.exceptionOrNull()!!)

        if (finalBn.length < 2 || cleanQual.length < 2 || cleanSpec.isBlank()) {
            return Result.failure(IllegalArgumentException("Doctor name, degrees/qualification, and specialty are required."))
        }

        val targetId = editingId?.trim()?.takeIf { it.isNotBlank() } ?: newVisitorId("vdoc")
        val cleanMode = if (availabilityMode.equals("ONLINE", ignoreCase = true)) "ONLINE" else "OFFLINE"
        val offlineFlag = (cleanMode == "OFFLINE" && isOfflineAvailable)

        val entity = DoctorEntity(
            id = targetId,
            userId = contributor.uid,
            fullNameBn = finalBn,
            fullNameEn = cleanEn,
            photoUrl = urlRes.getOrDefault(""),
            qualification = cleanQual,
            bmdcNumber = bmdcNumber.trim().take(40),
            bmdcVerified = false,
            verificationStatus = "PENDING",
            approvalStatus = "APPROVED",
            contactNumber = contactNumber.trim().take(40),
            mainSpecialtyId = cleanSpec,
            subSpecialty = subSpecialty.trim().take(160),
            currentDesignation = designation.trim().take(160),
            currentHospital = currentHospital.trim().take(180),
            totalExperienceYears = experienceYears.coerceIn(0, 75),
            bioBn = bio.trim().take(600),
            bioEn = bio.trim().take(600),
            isActive = true,
            isFeatured = false,
            isDemoData = false,
            isOfflineAvailable = offlineFlag,
            availabilityMode = cleanMode,
            submittedByUid = contributor.uid,
            updatedAt = System.currentTimeMillis()
        )
        val remoteRes = RtdbSyncService.pushVisitorDoctor(entity, contributor.displayName, contributor.email)
        if (remoteRes.isFailure) return Result.failure(remoteRes.exceptionOrNull()!!)
        db.doctorDao().insert(entity)
        return Result.success(entity)
    }

    suspend fun deleteVisitorDoctor(id: String): Result<Unit> {
        val contributor = requireContributor().getOrElse { return Result.failure(it) }
        val existing = db.doctorDao().getById(id)
        if (existing != null && existing.submittedByUid != contributor.uid) {
            return Result.failure(IllegalStateException("You can only delete doctors that you added."))
        }
        val ownedChambers = db.chamberDao().getByDoctorId(id).filter { it.submittedByUid == contributor.uid }
        val ownedSchedules = db.chamberScheduleDao().getByDoctorId(id).filter { it.submittedByUid == contributor.uid }
        for (sch in ownedSchedules) {
            RtdbSyncService.deleteVisitorNode("chamber_schedules", sch.id)
        }
        for (ch in ownedChambers) {
            RtdbSyncService.deleteVisitorNode("chambers", ch.id)
        }
        val remoteRes = RtdbSyncService.deleteVisitorNode("doctors", id)
        if (remoteRes.isFailure) return remoteRes
        db.chamberScheduleDao().deleteByDoctorId(id)
        db.chamberDao().deleteByDoctorId(id)
        db.doctorDao().deleteById(id)
        return Result.success(Unit)
    }

    suspend fun submitVisitorChamber(
        doctorId: String,
        facilityName: String,
        facilityType: String,
        chamberName: String,
        district: String,
        upazila: String,
        fullAddress: String,
        serialPhone: String,
        googleMapsUrl: String,
        instructions: String,
        selectedDays: Set<DayOfWeekBd>,
        openTime: String,
        closeTime: String,
        slotLabel: String,
        editingId: String? = null
    ): Result<ChamberEntity> {
        val contributor = requireContributor().getOrElse { return Result.failure(it) }
        val cleanDoctorId = doctorId.trim()
        val cleanFacility = facilityName.trim().take(160)
        val cleanType = when (facilityType.trim().uppercase()) {
            "DIAGNOSTIC_CENTER" -> "DIAGNOSTIC_CENTER"
            "PRIVATE" -> "PRIVATE"
            else -> "HOSPITAL"
        }
        val cleanDist = district.trim().take(80)
        val cleanUpz = upazila.trim().take(80)
        val cleanAddr = fullAddress.trim().take(300)
        val mapUrlRes = sanitizeOptionalHttpUrl(googleMapsUrl)
        if (mapUrlRes.isFailure) return Result.failure(mapUrlRes.exceptionOrNull()!!)

        if (cleanDoctorId.isBlank() || cleanFacility.length < 2 || cleanDist.length < 2 || cleanAddr.length < 3) {
            return Result.failure(IllegalArgumentException("Doctor, facility name, district, and full address are required."))
        }

        val targetDoctor = db.doctorDao().getById(cleanDoctorId)
        if (targetDoctor != null && targetDoctor.submittedByUid != contributor.uid) {
            return Result.failure(IllegalStateException("You can only add chambers for doctors that you added."))
        }

        val targetId = editingId?.trim()?.takeIf { it.isNotBlank() } ?: newVisitorId("vch")
        val previousScheduleIds = if (!editingId.isNullOrBlank()) {
            db.chamberScheduleDao().getByChamberId(targetId)
                .filter { it.submittedByUid == contributor.uid }
                .map { it.id }
        } else emptyList()

        val chamber = ChamberEntity(
            id = targetId,
            doctorId = cleanDoctorId,
            facilityName = cleanFacility,
            facilityType = cleanType,
            chamberName = chamberName.trim().take(160),
            district = cleanDist,
            upazila = cleanUpz,
            fullAddress = cleanAddr,
            locationArea = cleanUpz,
            googleMapsUrl = mapUrlRes.getOrDefault(""),
            serialPhone = serialPhone.trim().take(40),
            instructions = instructions.trim().take(300),
            isActive = true,
            submittedByUid = contributor.uid
        )

        val cleanOpen = openTime.trim().take(30)
        val cleanClose = closeTime.trim().take(30)
        val cleanLabel = slotLabel.trim().take(40)
        val schedules = if (selectedDays.isNotEmpty() && cleanOpen.length >= 3 && cleanClose.length >= 3) {
            selectedDays.map { day ->
                ChamberScheduleEntity(
                    id = newVisitorId("vsch"),
                    chamberId = chamber.id,
                    doctorId = cleanDoctorId,
                    dayOfWeek = day.name,
                    openTime = cleanOpen,
                    closeTime = cleanClose,
                    slotLabel = cleanLabel.ifBlank { "Visiting Hours" },
                    submittedByUid = contributor.uid
                )
            }
        } else {
            emptyList()
        }

        val remoteRes = RtdbSyncService.pushVisitorChamberWithSchedules(
            chamber = chamber,
            schedules = schedules,
            ownerName = contributor.displayName,
            ownerEmail = contributor.email,
            previousScheduleIds = previousScheduleIds
        )
        if (remoteRes.isFailure) return Result.failure(remoteRes.exceptionOrNull()!!)
        db.chamberDao().insert(chamber)
        if (!editingId.isNullOrBlank()) {
            db.chamberScheduleDao().deleteByChamberId(chamber.id)
        }
        if (schedules.isNotEmpty()) {
            db.chamberScheduleDao().insertAll(schedules)
        }
        return Result.success(chamber)
    }

    suspend fun deleteVisitorChamber(id: String): Result<Unit> {
        val contributor = requireContributor().getOrElse { return Result.failure(it) }
        val existing = db.chamberDao().observeAll().first().firstOrNull { it.id == id }
        if (existing != null && existing.submittedByUid != contributor.uid) {
            return Result.failure(IllegalStateException("You can only delete chambers that you added."))
        }
        val ownedSchedules = db.chamberScheduleDao().getByChamberId(id).filter { it.submittedByUid == contributor.uid }
        for (sch in ownedSchedules) {
            RtdbSyncService.deleteVisitorNode("chamber_schedules", sch.id)
        }
        val remoteRes = RtdbSyncService.deleteVisitorNode("chambers", id)
        if (remoteRes.isFailure) return remoteRes
        db.chamberScheduleDao().deleteByChamberId(id)
        db.chamberDao().deleteById(id)
        return Result.success(Unit)
    }
}
