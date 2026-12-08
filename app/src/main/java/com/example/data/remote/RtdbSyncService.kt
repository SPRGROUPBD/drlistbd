package com.example.data.remote

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.auth.GoogleAuthManager
import com.example.data.local.*
import com.example.notifications.PushNotificationManager
import com.example.ui.ads.SponsorCampaignSelector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Syncs live directory data managed via index.html Admin Portal from the
 * Firebase Realtime Database REST endpoint directly into the local Room database.
 * Uses payload hashing + atomic Room transactions so UI screens never flicker or refresh.
 */
object RtdbSyncService {
    private const val BASE_URL = "https://octor-aad88-default-rtdb.europe-west1.firebasedatabase.app"
    private const val TAG = "RtdbSyncService"

    @Volatile
    private var lastSyncedCombinedHash: String? = null

    @Volatile
    private var lastSyncedDoctorCount: Int = 0

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun forcePullDirectoryIntoRoom(db: AppDatabase, context: Context? = null): Result<Int> {
        lastSyncedCombinedHash = null
        return pullDirectoryIntoRoom(db, context)
    }

    suspend fun pullDirectoryIntoRoom(db: AppDatabase, context: Context? = null): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("$BASE_URL/directory.json").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext Result.failure(IllegalStateException("HTTP $code"))
            }
            // Capture authoritative server timestamp from HTTP Date header (prevents offline clock rollback abuse)
            val serverHeaderDateMs = conn.date.takeIf { it > 0L } ?: System.currentTimeMillis()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            if (context != null) {
                SessionPreferences(context.applicationContext).saveServerSyncAnchor(serverHeaderDateMs)
            }

            if (body.isBlank() || body == "null") {
                return@withContext Result.success(0)
            }

            // Optional top-level /notifications.json support for Firebase-pushed notifications
            val rootNotifBody = runCatching {
                val nConn = (URL("$BASE_URL/notifications.json").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val text = if (nConn.responseCode in 200..299) {
                    nConn.inputStream.bufferedReader().use { it.readText() }
                } else ""
                nConn.disconnect()
                text
            }.getOrDefault("")

            // If Firebase payload is identical to what was already committed in this session,
            // skip rewriting Room tables so the UI never refreshes or flickers.
            val combinedHash = sha256("$body||$rootNotifBody")
            if (lastSyncedCombinedHash == combinedHash) {
                return@withContext Result.success(lastSyncedDoctorCount)
            }

            val root = JSONObject(body)
            var syncedDoctors = 0

            val parsedSpecialties: List<SpecialtyEntity>? = root.optJSONObject("specialties")?.let { obj ->
                parseMap(obj) { id, o ->
                    SpecialtyEntity(
                        id = id,
                        nameBn = o.optString("nameBn", o.optString("nameEn")),
                        nameEn = o.optString("nameEn", o.optString("nameBn")),
                        iconKey = o.optString("iconKey", "medical"),
                        iconUrl = o.optString("iconUrl", "").trim()
                    )
                }.takeIf { it.isNotEmpty() }
            }

            val parsedLocations: List<LocationEntity>? = root.optJSONObject("locations")?.let { obj ->
                parseMap(obj) { id, o ->
                    LocationEntity(
                        id = id,
                        division = o.optString("division", ""),
                        district = o.optString("district", ""),
                        upazila = o.optString("upazila", ""),
                        area = o.optString("area", "")
                    )
                }.takeIf { it.isNotEmpty() }
            }

            val hasDoctors = root.has("doctors")
            val parsedDoctors: List<DoctorEntity> = if (hasDoctors) {
                val obj = root.optJSONObject("doctors")
                if (obj != null) parseMap(obj) { id, o ->
                    val fallbackName = o.optString("doctorName", "")
                    val nameBn = o.optString("fullNameBn", "").ifBlank { fallbackName }
                    val nameEn = o.optString("fullNameEn", "").ifBlank { fallbackName.ifBlank { nameBn } }
                    val qual = o.optString("qualification", "")
                        .ifBlank { o.optString("degree", "") }
                        .ifBlank { o.optString("trainings", "") }
                    val rawAvailMode = o.optString("availabilityMode", "").uppercase().trim()
                    val isOffline = if (rawAvailMode == "ONLINE") false else o.optBoolean("isOfflineAvailable", true)
                    val availMode = if (rawAvailMode == "ONLINE" || !isOffline) "ONLINE" else "OFFLINE"
                    DoctorEntity(
                        id = id,
                        userId = o.optString("userId", ""),
                        fullNameBn = nameBn,
                        fullNameEn = nameEn,
                        photoUrl = o.optString("photoUrl", ""),
                        qualification = qual,
                        bmdcNumber = o.optString("bmdcNumber", ""),
                        bmdcVerified = o.optBoolean("bmdcVerified", false),
                        verificationStatus = o.optString("verificationStatus", "PENDING"),
                        approvalStatus = o.optString("approvalStatus", "APPROVED"),
                        verificationNotes = o.optString("verificationNotes", ""),
                        gender = o.optString("gender", ""),
                        bioBn = o.optString("bioBn", ""),
                        bioEn = o.optString("bioEn", ""),
                        contactNumber = o.optString("contactNumber", ""),
                        mainSpecialtyId = o.optString("mainSpecialtyId", ""),
                        subSpecialty = o.optString("subSpecialty", ""),
                        expertise = o.optString("expertise", ""),
                        currentHospital = o.optString("currentHospital", ""),
                        currentMedicalCollege = o.optString("currentMedicalCollege", ""),
                        currentDepartment = o.optString("currentDepartment", ""),
                        currentDesignation = o.optString("currentDesignation", ""),
                        employmentStartDate = o.optString("employmentStartDate", ""),
                        totalExperienceYears = o.optInt("totalExperienceYears", 0),
                        teachingExperienceYears = o.optInt("teachingExperienceYears", 0),
                        trainings = o.optString("trainings", ""),
                        isActive = o.optBoolean("isActive", true),
                        isFeatured = o.optBoolean("isFeatured", false),
                        isDemoData = false,
                        isOfflineAvailable = isOffline,
                        availabilityMode = availMode,
                        submittedByUid = o.optString("submittedByUid", ""),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                } else emptyList()
            } else emptyList()
            if (hasDoctors) syncedDoctors = parsedDoctors.size

            val hasEducation = root.has("education")
            val parsedEducation: List<EducationEntity> = if (hasEducation) {
                root.optJSONObject("education")?.let { obj ->
                    parseMap(obj) { id, o ->
                        EducationEntity(
                            id = id,
                            doctorId = o.optString("doctorId", ""),
                            degreeName = o.optString("degreeName", ""),
                            institution = o.optString("institution", ""),
                            passingYear = o.optString("passingYear", ""),
                            specialTraining = o.optString("specialTraining", "")
                        )
                    }
                } ?: emptyList()
            } else emptyList()

            val hasEmployment = root.has("employment_history")
            val parsedEmployment: List<EmploymentHistoryEntity> = if (hasEmployment) {
                root.optJSONObject("employment_history")?.let { obj ->
                    parseMap(obj) { id, o ->
                        EmploymentHistoryEntity(
                            id = id,
                            doctorId = o.optString("doctorId", ""),
                            hospitalName = o.optString("hospitalName", ""),
                            medicalCollege = o.optString("medicalCollege", ""),
                            designation = o.optString("designation", ""),
                            department = o.optString("department", ""),
                            startDate = o.optString("startDate", ""),
                            endDate = o.optString("endDate", ""),
                            description = o.optString("description", "")
                        )
                    }
                } ?: emptyList()
            } else emptyList()

            val hasChambers = root.has("chambers")
            val parsedChambers: List<ChamberEntity> = if (hasChambers) {
                root.optJSONObject("chambers")?.let { obj ->
                    parseMap(obj) { id, o ->
                        ChamberEntity(
                            id = id,
                            doctorId = o.optString("doctorId", ""),
                            facilityName = o.optString("facilityName", ""),
                            facilityType = o.optString("facilityType", "HOSPITAL"),
                            chamberName = o.optString("chamberName", ""),
                            district = o.optString("district", ""),
                            upazila = o.optString("upazila", ""),
                            fullAddress = o.optString("fullAddress", ""),
                            locationArea = o.optString("locationArea", ""),
                            googleMapsUrl = o.optString("googleMapsUrl", ""),
                            serialPhone = o.optString("serialPhone", ""),
                            instructions = o.optString("instructions", ""),
                            isActive = o.optBoolean("isActive", true),
                            submittedByUid = o.optString("submittedByUid", "")
                        )
                    }
                } ?: emptyList()
            } else emptyList()

            val hasSchedules = root.has("chamber_schedules")
            val parsedSchedules: List<ChamberScheduleEntity> = if (hasSchedules) {
                root.optJSONObject("chamber_schedules")?.let { obj ->
                    parseMap(obj) { id, o ->
                        ChamberScheduleEntity(
                            id = id,
                            chamberId = o.optString("chamberId", ""),
                            doctorId = o.optString("doctorId", ""),
                            dayOfWeek = o.optString("dayOfWeek", "SATURDAY"),
                            openTime = o.optString("openTime", ""),
                            closeTime = o.optString("closeTime", ""),
                            slotLabel = o.optString("slotLabel", ""),
                            submittedByUid = o.optString("submittedByUid", "")
                        )
                    }
                } ?: emptyList()
            } else emptyList()

            val hasHospitals = root.has("hospitals")
            val parsedHospitals: List<HospitalEntity> = if (hasHospitals) {
                root.optJSONObject("hospitals")?.let { obj ->
                    parseMap(obj) { id, o ->
                        HospitalEntity(
                            id = id,
                            managerUserId = o.optString("managerUserId", ""),
                            nameBn = o.optString("nameBn", ""),
                            nameEn = o.optString("nameEn", ""),
                            district = o.optString("district", ""),
                            upazila = o.optString("upazila", ""),
                            address = o.optString("address", ""),
                            contactNumber = o.optString("contactNumber", ""),
                            imageUrl = o.optString("imageUrl", ""),
                            status = o.optString("status", "ACTIVE"),
                            isDemoData = false,
                            submittedByUid = o.optString("submittedByUid", "")
                        )
                    }
                } ?: emptyList()
            } else emptyList()

            val hasDiagnostics = root.has("diagnostic_centers")
            val parsedDiagnostics: List<DiagnosticCenterEntity> = if (hasDiagnostics) {
                root.optJSONObject("diagnostic_centers")?.let { obj ->
                    parseMap(obj) { id, o ->
                        DiagnosticCenterEntity(
                            id = id,
                            nameBn = o.optString("nameBn", ""),
                            nameEn = o.optString("nameEn", ""),
                            district = o.optString("district", ""),
                            upazila = o.optString("upazila", ""),
                            address = o.optString("address", ""),
                            contactNumber = o.optString("contactNumber", ""),
                            imageUrl = o.optString("imageUrl", ""),
                            status = o.optString("status", "ACTIVE"),
                            isDemoData = false,
                            submittedByUid = o.optString("submittedByUid", "")
                        )
                    }
                } ?: emptyList()
            } else emptyList()

            // Notifications (preserve local & remote userNotifications read/display/delete status and merge direct per-user inbox records)
            val existingReadIds = runCatching { db.notificationDao().getReadIds().toMutableSet() }.getOrDefault(mutableSetOf())
            val existingDisplayedIds = runCatching { db.notificationDao().getDisplayedIds().toMutableSet() }.getOrDefault(mutableSetOf())
            val existingDeletedIds = mutableSetOf<String>()
            var directUserNotifRecords: List<Pair<String, JSONObject>> = emptyList()
            if (context != null) {
                val inboxSnap = PushNotificationManager.fetchUserInboxSyncSnapshot(context)
                existingReadIds.addAll(inboxSnap.readIds)
                existingDisplayedIds.addAll(inboxSnap.displayedIds)
                existingDeletedIds.addAll(inboxSnap.deletedIds)
                directUserNotifRecords = inboxSnap.directRecords
            }
            val mergedNotifications = linkedMapOf<String, NotificationEntity>()
            fun parseNotificationRecord(id: String, o: JSONObject): NotificationEntity {
                val notifId = cleanOptString(o, "notificationId").ifBlank { id }
                val rawType = cleanOptString(o, "type").ifBlank { cleanOptString(o, "messageType", "GENERAL") }
                val normalizedType = PushNotificationManager.normalizeType(rawType)
                val bodyFallback = cleanOptString(o, "body").ifBlank { cleanOptString(o, "message") }
                val docId = cleanOptString(o, "doctorId").ifBlank { cleanOptString(o, "selectedDoctorId") }
                val docName = cleanOptString(o, "selectedDoctorName").ifBlank { cleanOptString(o, "doctorName") }
                val actionUrl = PushNotificationManager.sanitizeActionUrl(
                    cleanOptString(o, "actionUrl").ifBlank { cleanOptString(o, "updateUrl") }
                )
                val updateMode = cleanOptString(o, "updateMode").uppercase().let {
                    if (it == "IMMEDIATE" || it == "FLEXIBLE") it else ""
                }
                val version = cleanOptString(o, "version").ifBlank { cleanOptString(o, "updateVersion") }
                val deepLink = PushNotificationManager.sanitizeDeepLink(
                    cleanOptString(o, "deepLink").ifBlank { actionUrl }
                )
                val isDisplayed = notifId in existingDisplayedIds || id in existingDisplayedIds
                val isRead = isDisplayed || notifId in existingReadIds || id in existingReadIds
                return NotificationEntity(
                    id = notifId,
                    titleBn = cleanOptString(o, "titleBn").ifBlank { cleanOptString(o, "title") },
                    titleEn = cleanOptString(o, "titleEn").ifBlank { cleanOptString(o, "title") },
                    messageBn = cleanOptString(o, "messageBn").ifBlank { bodyFallback },
                    messageEn = cleanOptString(o, "messageEn").ifBlank { bodyFallback },
                    targetRole = cleanOptString(o, "targetRole", "ALL"),
                    messageType = normalizedType,
                    selectedDoctorId = docId,
                    selectedDoctorName = docName,
                    imageUrl = PushNotificationManager.sanitizeHttpUrl(cleanOptString(o, "imageUrl")),
                    deepLink = deepLink,
                    actionUrl = actionUrl,
                    updateMode = updateMode,
                    version = version,
                    isDisplayed = isDisplayed,
                    isRead = isRead,
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
            root.optJSONObject("notifications")?.let { obj ->
                parseMap(obj) { id, o -> parseNotificationRecord(id, o) }
                    .filter { it.id !in existingDeletedIds }
                    .forEach { mergedNotifications[it.id] = it }
            }
            if (rootNotifBody.isNotBlank() && rootNotifBody != "null") {
                runCatching {
                    parseMap(JSONObject(rootNotifBody)) { id, o ->
                        // Skip single-user notifications belonging to other users
                        val rMode = cleanOptString(o, "recipientMode").uppercase()
                        if (rMode == "USER") null else parseNotificationRecord(id, o)
                    }
                        .filterNotNull()
                        .filter { it.id !in existingDeletedIds }
                        .forEach { mergedNotifications[it.id] = it }
                }
            }
            directUserNotifRecords.forEach { (id, o) ->
                val entity = parseNotificationRecord(id, o)
                if (entity.id !in existingDeletedIds) {
                    mergedNotifications[entity.id] = entity
                }
            }
            val shouldUpdateNotifications = root.has("notifications") || mergedNotifications.isNotEmpty() || existingDeletedIds.isNotEmpty()

            val parsedSettings: SiteSettingsEntity? = root.optJSONObject("settings")?.let { s ->
                SiteSettingsEntity(
                    id = "global",
                    siteTitle = s.optString("siteTitle", "Doctor List BD"),
                    taglineBn = s.optString("taglineBn", "ডাক্তার কোথায় বসেন, কখন বসেন — সব তথ্য এক জায়গায়।"),
                    taglineEn = s.optString("taglineEn", "Where doctors sit & when they sit — all verified chamber info in one place."),
                    contactEmail = s.optString("contactEmail", "support@doctorlistbd.org"),
                    contactPhone = s.optString("contactPhone", "+880 1700-000000"),
                    allowOnlineBooking = s.optBoolean("allowOnlineBooking", true),
                    showDemoData = false
                )
            }

            // Single atomic Room transaction: prevents intermediate empty list emissions and page refresh flicker
            db.withTransaction {
                parsedSpecialties?.let { list ->
                    db.specialtyDao().deleteAll()
                    db.specialtyDao().insertAll(list)
                }
                parsedLocations?.let { list ->
                    db.locationDao().insertAll(list)
                }
                if (hasDoctors) {
                    db.doctorDao().deleteAll()
                    if (parsedDoctors.isNotEmpty()) db.doctorDao().insertAll(parsedDoctors)
                }
                if (hasEducation) {
                    db.educationDao().deleteAll()
                    if (parsedEducation.isNotEmpty()) db.educationDao().insertAll(parsedEducation)
                }
                if (hasEmployment) {
                    db.employmentDao().deleteAll()
                    if (parsedEmployment.isNotEmpty()) db.employmentDao().insertAll(parsedEmployment)
                }
                if (hasChambers) {
                    db.chamberDao().deleteAll()
                    if (parsedChambers.isNotEmpty()) db.chamberDao().insertAll(parsedChambers)
                }
                if (hasSchedules) {
                    db.chamberScheduleDao().deleteAll()
                    if (parsedSchedules.isNotEmpty()) db.chamberScheduleDao().insertAll(parsedSchedules)
                }
                if (hasHospitals) {
                    db.hospitalDao().deleteAll()
                    if (parsedHospitals.isNotEmpty()) db.hospitalDao().insertAll(parsedHospitals)
                }
                if (hasDiagnostics) {
                    db.diagnosticCenterDao().deleteAll()
                    if (parsedDiagnostics.isNotEmpty()) db.diagnosticCenterDao().insertAll(parsedDiagnostics)
                }
                if (shouldUpdateNotifications) {
                    db.notificationDao().deleteAll()
                    if (mergedNotifications.isNotEmpty()) {
                        db.notificationDao().insertAll(mergedNotifications.values.toList())
                    }
                }
                parsedSettings?.let { db.settingsDao().save(it) }

                // Keep legacy ad caches disabled cleanly inside the same transaction
                db.sponsorDao().deleteAll()
                db.sponsorPackageDao().deleteAll()
                db.placementRateCardDao().deleteAll()
                db.adConfigDao().save(
                    AdConfigEntity(
                        adsEnabled = false,
                        bannerEnabled = false,
                        appOpenEnabled = false,
                        nativeBannerEnabled = false,
                        rewardedEnabled = false,
                        sponsorBannerEnabled = false,
                        appOpenPopupEnabled = false,
                        nativeSponsorEnabled = false,
                        aboutUsSponsorEnabled = false
                    )
                )
                db.paymentSettingsDao().save(PaymentSettingsEntity())
            }

            lastSyncedCombinedHash = combinedHash
            lastSyncedDoctorCount = syncedDoctors
            Result.success(syncedDoctors)
        } catch (e: Exception) {
            Log.w(TAG, "Cloud sync skipped/failed (using local Room cache): ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun pushReport(report: ReportEntity) = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("id", report.id)
                put("doctorId", report.doctorId)
                put("reason", report.reason)
                put("details", report.details)
                put("status", report.status)
                put("createdAt", report.createdAt)
            }
            putJson("$BASE_URL/directory/reports/${report.id}.json", json.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Push report offline: ${e.message}")
        }
    }

    suspend fun pushAppointment(apt: AppointmentRequestEntity) = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("id", apt.id)
                put("patientName", apt.patientName)
                put("patientPhone", apt.patientPhone)
                put("doctorId", apt.doctorId)
                put("chamberId", apt.chamberId)
                put("preferredDay", apt.preferredDay)
                put("preferredSlot", apt.preferredSlot)
                put("notes", apt.notes)
                put("status", apt.status)
                put("createdAt", apt.createdAt)
            }
            putJson("$BASE_URL/directory/appointments/${apt.id}.json", json.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Push appointment offline: ${e.message}")
        }
    }

    suspend fun pushVisitorHospital(
        hospital: HospitalEntity,
        ownerName: String,
        ownerEmail: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val json = JSONObject().apply {
            put("id", hospital.id)
            put("nameBn", hospital.nameBn)
            put("nameEn", hospital.nameEn)
            put("district", hospital.district)
            put("upazila", hospital.upazila)
            put("address", hospital.address)
            put("contactNumber", hospital.contactNumber)
            put("imageUrl", hospital.imageUrl)
            put("status", "ACTIVE")
            put("isDemoData", false)
            put("submittedBy", "VISITOR_APP")
            put("submittedByUid", hospital.submittedByUid)
            put("submittedByName", ownerName)
            put("submittedByEmail", ownerEmail)
            put("createdAt", now)
            put("updatedAt", now)
        }
        authenticatedPutJson("$BASE_URL/directory/hospitals/${hospital.id}.json", json.toString())
            .also { if (it.isSuccess) lastSyncedCombinedHash = null }
    }

    suspend fun pushVisitorDiagnostic(
        center: DiagnosticCenterEntity,
        ownerName: String,
        ownerEmail: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val json = JSONObject().apply {
            put("id", center.id)
            put("nameBn", center.nameBn)
            put("nameEn", center.nameEn)
            put("district", center.district)
            put("upazila", center.upazila)
            put("address", center.address)
            put("contactNumber", center.contactNumber)
            put("imageUrl", center.imageUrl)
            put("status", "ACTIVE")
            put("isDemoData", false)
            put("submittedBy", "VISITOR_APP")
            put("submittedByUid", center.submittedByUid)
            put("submittedByName", ownerName)
            put("submittedByEmail", ownerEmail)
            put("createdAt", now)
            put("updatedAt", now)
        }
        authenticatedPutJson("$BASE_URL/directory/diagnostic_centers/${center.id}.json", json.toString())
            .also { if (it.isSuccess) lastSyncedCombinedHash = null }
    }

    suspend fun pushVisitorDoctor(
        doctor: DoctorEntity,
        ownerName: String,
        ownerEmail: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val json = JSONObject().apply {
            put("id", doctor.id)
            put("doctorName", doctor.fullNameEn.ifBlank { doctor.fullNameBn })
            put("fullNameBn", doctor.fullNameBn)
            put("fullNameEn", doctor.fullNameEn)
            put("photoUrl", doctor.photoUrl)
            put("qualification", doctor.qualification)
            put("bmdcNumber", doctor.bmdcNumber)
            put("bmdcVerified", false)
            put("verificationStatus", "PENDING")
            put("approvalStatus", "APPROVED")
            put("contactNumber", doctor.contactNumber)
            put("mainSpecialtyId", doctor.mainSpecialtyId)
            put("subSpecialty", doctor.subSpecialty)
            put("currentDesignation", doctor.currentDesignation)
            put("currentHospital", doctor.currentHospital)
            put("totalExperienceYears", doctor.totalExperienceYears)
            put("bioBn", doctor.bioBn)
            put("bioEn", doctor.bioEn)
            put("isActive", true)
            put("isFeatured", false)
            put("isDemoData", false)
            put("availabilityMode", doctor.availabilityMode)
            put("isOfflineAvailable", doctor.isOfflineAvailable)
            put("submittedBy", "VISITOR_APP")
            put("submittedByUid", doctor.submittedByUid)
            put("submittedByName", ownerName)
            put("submittedByEmail", ownerEmail)
            put("createdAt", now)
            put("updatedAt", now)
        }
        authenticatedPutJson("$BASE_URL/directory/doctors/${doctor.id}.json", json.toString())
            .also { if (it.isSuccess) lastSyncedCombinedHash = null }
    }

    suspend fun pushVisitorChamberWithSchedules(
        chamber: ChamberEntity,
        schedules: List<ChamberScheduleEntity>,
        ownerName: String,
        ownerEmail: String,
        previousScheduleIds: List<String> = emptyList()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val chJson = JSONObject().apply {
            put("id", chamber.id)
            put("doctorId", chamber.doctorId)
            put("facilityName", chamber.facilityName)
            put("facilityType", chamber.facilityType)
            put("chamberName", chamber.chamberName)
            put("district", chamber.district)
            put("upazila", chamber.upazila)
            put("fullAddress", chamber.fullAddress)
            put("locationArea", chamber.locationArea)
            put("googleMapsUrl", chamber.googleMapsUrl)
            put("serialPhone", chamber.serialPhone)
            put("instructions", chamber.instructions)
            put("isActive", true)
            put("submittedBy", "VISITOR_APP")
            put("submittedByUid", chamber.submittedByUid)
            put("submittedByName", ownerName)
            put("submittedByEmail", ownerEmail)
            put("createdAt", now)
            put("updatedAt", now)
        }
        val chResult = authenticatedPutJson("$BASE_URL/directory/chambers/${chamber.id}.json", chJson.toString())
        if (chResult.isFailure) return@withContext chResult

        for (oldSchId in previousScheduleIds) {
            authenticatedDelete("$BASE_URL/directory/chamber_schedules/$oldSchId.json")
        }

        for (sch in schedules) {
            val schJson = JSONObject().apply {
                put("id", sch.id)
                put("chamberId", sch.chamberId)
                put("doctorId", sch.doctorId)
                put("dayOfWeek", sch.dayOfWeek)
                put("openTime", sch.openTime)
                put("closeTime", sch.closeTime)
                put("slotLabel", sch.slotLabel)
                put("submittedBy", "VISITOR_APP")
                put("submittedByUid", sch.submittedByUid)
                put("createdAt", now)
            }
            val schRes = authenticatedPutJson("$BASE_URL/directory/chamber_schedules/${sch.id}.json", schJson.toString())
            if (schRes.isFailure) {
                Log.w(TAG, "Schedule push warning (${sch.id}): ${schRes.exceptionOrNull()?.message}")
            }
        }
        lastSyncedCombinedHash = null
        Result.success(Unit)
    }

    suspend fun deleteVisitorNode(collection: String, id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanId = id.trim()
        if (cleanId.isBlank() || cleanId.contains("/") || cleanId.contains("..")) {
            return@withContext Result.failure(IllegalArgumentException("Invalid record ID"))
        }
        authenticatedDelete("$BASE_URL/directory/$collection/$cleanId.json")
            .also { if (it.isSuccess) lastSyncedCombinedHash = null }
    }

    private suspend fun authenticatedPutJson(baseUrl: String, payload: String): Result<Unit> {
        val token = GoogleAuthManager.getIdToken(forceRefresh = false)
            ?: return Result.failure(IllegalStateException("Please sign in first to save your entry."))
        val first = putJsonChecked(appendAuthToken(baseUrl, token), payload)
        if (first.isSuccess) return first
        val msg = first.exceptionOrNull()?.message.orEmpty()
        if (msg.contains("401")) {
            val freshToken = GoogleAuthManager.getIdToken(forceRefresh = true)
            if (!freshToken.isNullOrBlank()) {
                return putJsonChecked(appendAuthToken(baseUrl, freshToken), payload)
            }
        }
        return first
    }

    private suspend fun authenticatedDelete(baseUrl: String): Result<Unit> {
        val token = GoogleAuthManager.getIdToken(forceRefresh = false)
            ?: return Result.failure(IllegalStateException("Please sign in first to delete your entry."))
        val first = deleteChecked(appendAuthToken(baseUrl, token))
        if (first.isSuccess) return first
        val msg = first.exceptionOrNull()?.message.orEmpty()
        if (msg.contains("401")) {
            val freshToken = GoogleAuthManager.getIdToken(forceRefresh = true)
            if (!freshToken.isNullOrBlank()) {
                return deleteChecked(appendAuthToken(baseUrl, freshToken))
            }
        }
        return first
    }

    private fun appendAuthToken(url: String, token: String): String {
        val encoded = URLEncoder.encode(token, "UTF-8")
        return if (url.contains("?")) "$url&auth=$encoded" else "$url?auth=$encoded"
    }

    private fun putJsonChecked(url: String, payload: String): Result<Unit> {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 10000
                readTimeout = 10000
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            val errBody = if (code !in 200..299) {
                runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty() }.getOrDefault("")
            } else ""
            conn.disconnect()
            if (code in 200..299) {
                Result.success(Unit)
            } else {
                Log.w(TAG, "RTDB write rejected ($code): $errBody")
                val msg = when (code) {
                    401, 403 -> "Database permission denied (HTTP $code). Please sign in again or deploy updated database.rules.json."
                    else -> "Database save failed (HTTP $code)"
                }
                Result.failure(IllegalStateException(msg))
            }
        } catch (e: Exception) {
            Log.w(TAG, "RTDB write error: ${e.message}")
            Result.failure(IllegalStateException(e.message ?: "Network error while saving to database"))
        }
    }

    private fun deleteChecked(url: String): Result<Unit> {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 10000
                readTimeout = 10000
            }
            val code = conn.responseCode
            val errBody = if (code !in 200..299) {
                runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty() }.getOrDefault("")
            } else ""
            conn.disconnect()
            if (code in 200..299) {
                Result.success(Unit)
            } else {
                Log.w(TAG, "RTDB delete rejected ($code): $errBody")
                val msg = when (code) {
                    401, 403 -> "Delete permission denied (HTTP $code). You can only delete entries you created."
                    else -> "Database delete failed (HTTP $code)"
                }
                Result.failure(IllegalStateException(msg))
            }
        } catch (e: Exception) {
            Log.w(TAG, "RTDB delete error: ${e.message}")
            Result.failure(IllegalStateException(e.message ?: "Network error while deleting from database"))
        }
    }

    private fun putJson(url: String, payload: String) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 6000
            readTimeout = 6000
        }
        OutputStreamWriter(conn.outputStream).use { it.write(payload) }
        conn.responseCode
        conn.disconnect()
    }

    private fun cleanOptString(obj: JSONObject?, key: String, fallback: String = ""): String {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return fallback
        val v = obj.optString(key, fallback).trim()
        return if (v.equals("null", ignoreCase = true)) fallback else v
    }

    private fun <T> parseMap(obj: JSONObject, mapper: (String, JSONObject) -> T): List<T> {
        val out = mutableListOf<T>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val item = obj.optJSONObject(key)
            if (item != null) out.add(mapper(key, item))
        }
        return out
    }
}
