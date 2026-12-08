package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val name: String,
    val email: String,
    val passwordHash: String,
    val role: String, // UserRole.name
    val phone: String = "",
    val district: String = "",
    val isActive: Boolean = true,
    val isHidden: Boolean = false, // true for super admin so regular users never see admin
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "doctors")
data class DoctorEntity(
    @PrimaryKey val id: String,
    val userId: String = "",
    val fullNameBn: String,
    val fullNameEn: String,
    val photoUrl: String = "",
    val qualification: String = "",
    val bmdcNumber: String = "",
    val bmdcVerified: Boolean = false,
    val verificationStatus: String = "PENDING", // VerificationStatus.name
    val approvalStatus: String = "APPROVED", // PENDING, APPROVED, REJECTED
    val verificationDate: Long? = null,
    val verifiedBy: String = "",
    val verificationNotes: String = "",
    val gender: String = "",
    val bioBn: String = "",
    val bioEn: String = "",
    val contactNumber: String = "",
    val mainSpecialtyId: String = "",
    val subSpecialty: String = "",
    val expertise: String = "",
    val currentHospital: String = "",
    val currentMedicalCollege: String = "",
    val currentDepartment: String = "",
    val currentDesignation: String = "",
    val employmentStartDate: String = "",
    val totalExperienceYears: Int = 0,
    val teachingExperienceYears: Int = 0,
    val trainings: String = "",
    val isActive: Boolean = true,
    val isFeatured: Boolean = false,
    val isDemoData: Boolean = false,
    val isOfflineAvailable: Boolean = true,
    val availabilityMode: String = "OFFLINE", // OFFLINE (visible offline & bundled) or ONLINE (internet required)
    val submittedByUid: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "education")
data class EducationEntity(
    @PrimaryKey val id: String,
    val doctorId: String,
    val degreeName: String,
    val institution: String,
    val passingYear: String,
    val specialTraining: String = ""
)

@Entity(tableName = "employment_history")
data class EmploymentHistoryEntity(
    @PrimaryKey val id: String,
    val doctorId: String,
    val hospitalName: String,
    val medicalCollege: String = "",
    val designation: String,
    val department: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val description: String = ""
)

@Entity(tableName = "specialties")
data class SpecialtyEntity(
    @PrimaryKey val id: String,
    val nameBn: String,
    val nameEn: String,
    val iconKey: String = "medical",
    val iconUrl: String = ""
)

@Entity(tableName = "locations")
data class LocationEntity(
    @PrimaryKey val id: String,
    val division: String,
    val district: String,
    val upazila: String,
    val area: String = ""
)

@Entity(tableName = "hospitals")
data class HospitalEntity(
    @PrimaryKey val id: String,
    val managerUserId: String = "",
    val nameBn: String,
    val nameEn: String,
    val district: String,
    val upazila: String = "",
    val address: String,
    val contactNumber: String,
    val imageUrl: String = "",
    val status: String = "ACTIVE", // ACTIVE, PENDING, INACTIVE
    val isDemoData: Boolean = false,
    val submittedByUid: String = ""
)

@Entity(tableName = "diagnostic_centers")
data class DiagnosticCenterEntity(
    @PrimaryKey val id: String,
    val nameBn: String,
    val nameEn: String,
    val district: String,
    val upazila: String = "",
    val address: String,
    val contactNumber: String,
    val imageUrl: String = "",
    val status: String = "ACTIVE",
    val isDemoData: Boolean = false,
    val submittedByUid: String = ""
)

@Entity(tableName = "chambers")
data class ChamberEntity(
    @PrimaryKey val id: String,
    val doctorId: String,
    val facilityName: String,
    val facilityType: String = "HOSPITAL", // HOSPITAL, DIAGNOSTIC_CENTER, PRIVATE
    val chamberName: String = "",
    val district: String,
    val upazila: String = "",
    val fullAddress: String,
    val locationArea: String = "",
    val googleMapsUrl: String = "",
    val serialPhone: String = "",
    val instructions: String = "",
    val isActive: Boolean = true,
    val submittedByUid: String = ""
)

@Entity(tableName = "chamber_schedules")
data class ChamberScheduleEntity(
    @PrimaryKey val id: String,
    val chamberId: String,
    val doctorId: String,
    val dayOfWeek: String, // DayOfWeekBd.name
    val openTime: String,
    val closeTime: String,
    val slotLabel: String = "",
    val submittedByUid: String = ""
)

@Entity(tableName = "appointments")
data class AppointmentRequestEntity(
    @PrimaryKey val id: String,
    val patientUserId: String = "",
    val patientName: String,
    val patientPhone: String,
    val doctorId: String,
    val chamberId: String,
    val preferredDay: String,
    val preferredSlot: String,
    val notes: String = "",
    val status: String = "PENDING", // PENDING, CONFIRMED, REJECTED
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val doctorId: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "verification_requests")
data class VerificationRequestEntity(
    @PrimaryKey val id: String,
    val doctorId: String,
    val bmdcNumber: String,
    val submittedByUserId: String,
    val status: String = "PENDING", // PENDING, VERIFIED, REJECTED
    val notes: String = "",
    val submittedAt: Long = System.currentTimeMillis(),
    val reviewedAt: Long? = null,
    val reviewedBy: String = ""
)

@Entity(tableName = "reports")
data class ReportEntity(
    @PrimaryKey val id: String,
    val doctorId: String,
    val reportedByUserId: String = "",
    val reason: String,
    val details: String,
    val status: String = "OPEN", // OPEN, RESOLVED
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val titleBn: String,
    val titleEn: String,
    val messageBn: String,
    val messageEn: String,
    val targetRole: String = "ALL",
    val messageType: String = "GENERAL",
    val selectedDoctorId: String = "",
    val selectedDoctorName: String = "",
    val imageUrl: String = "",
    val deepLink: String = "",
    val actionUrl: String = "",
    val updateMode: String = "",
    val version: String = "",
    val isDisplayed: Boolean = false,
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "settings")
data class SiteSettingsEntity(
    @PrimaryKey val id: String = "global",
    val siteTitle: String = "Doctor Directory Bangladesh",
    val taglineBn: String = "ডাক্তার কোথায় বসেন, কখন বসেন — সব তথ্য এক জায়গায়।",
    val taglineEn: String = "Where doctors sit & when they sit — all verified chamber info in one place.",
    val contactEmail: String = "support@doctordirectorybd.org",
    val contactPhone: String = "+880 1700-000000",
    val allowOnlineBooking: Boolean = true,
    val showDemoData: Boolean = true
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val actorUserId: String,
    val actorRole: String,
    val action: String,
    val targetType: String,
    val targetId: String,
    val details: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "hospital_doctor_links")
data class HospitalDoctorLinkEntity(
    @PrimaryKey val id: String,
    val hospitalId: String,
    val doctorId: String,
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val requestedBy: String = ""
)

@Entity(tableName = "profile_change_requests")
data class ProfileChangeRequestEntity(
    @PrimaryKey val id: String,
    val doctorId: String,
    val requestedByUserId: String,
    val summary: String,
    val newDesignation: String = "",
    val newHospital: String = "",
    val newBioBn: String = "",
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ad_config")
data class AdConfigEntity(
    @PrimaryKey val id: String = "global",
    val adsEnabled: Boolean = false,
    // Legacy network fields are retained only for Room schema compatibility; live AdMob & Unity Ads use AdMobRemoteConfig.
    val activeNetwork: String = "SPONSORS_ONLY",
    val testMode: Boolean = true,
    val bannerEnabled: Boolean = false,
    val appOpenEnabled: Boolean = false,
    val nativeBannerEnabled: Boolean = false,
    val rewardedEnabled: Boolean = false,
    val nativeAdInterval: Int = 3,
    val appOpenCooldownSeconds: Int = 120,
    val unityGameId: String = "",
    val unityBannerPlacement: String = "Banner_Android",
    val unityAppOpenPlacement: String = "Interstitial_Android",
    val unityNativeBannerPlacement: String = "Banner_Android",
    val unityRewardedPlacement: String = "Rewarded_Android",
    val startIoAppId: String = "",
    // Wortise SDK v1.8.0 Online Configuration (preserved & backward-compatible)
    val wortiseEnabled: Boolean = false,
    val wortiseAppId: String = "",
    val wortiseBannerAdUnitId: String = "",
    val wortiseNativeAdUnitId: String = "",
    val wortiseInterstitialAdUnitId: String = "",
    val wortiseRewardedAdUnitId: String = "",
    // Custom Direct Sponsor Controls (Works ONLINE + OFFLINE Cached)
    val sponsorBannerEnabled: Boolean = true,
    val appOpenPopupEnabled: Boolean = true,
    // EVERY_LAUNCH | ONCE_DAILY
    val appOpenPopupFrequency: String = "EVERY_LAUNCH",
    // Empty = AUTO_PRIORITY (highest priority active valid sponsor)
    val appOpenPopupSponsorId: String = "",
    val nativeSponsorEnabled: Boolean = true,
    // Exact 3-card doctor list native interval (default 3)
    val nativeSponsorInterval: Int = 3,
    // About Us Page Administrator-Controlled Sponsor Advertisement Section
    val aboutUsSponsorEnabled: Boolean = true,
    val aboutUsSponsorTitleBn: String = "আমাদের স্পন্সর পার্টনার",
    val aboutUsSponsorTitleEn: String = "Our Sponsor Partners",
    val aboutUsSponsorMaxAds: Int = 3,
    // CARDS | BANNER_300x200 | COMPACT
    val aboutUsSponsorLayout: String = "CARDS",
    val aboutUsFeaturedAdId: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sponsors")
data class SponsorEntity(
    @PrimaryKey val id: String,
    val advertiserId: String = "",
    // ADVERTISER | ADMIN
    val submittedBy: String = "ADMIN",
    val packageId: String = "",
    val packageName: String = "",
    val widthPx: Int = 320,
    val heightPx: Int = 100,
    val durationDays: Int = 30,
    val priceBdt: Int = 0,
    // BANNER_300x200 | BANNER_320x100 | BANNER_728x90 | BANNER_CUSTOM | SPONSORED_NATIVE_CARD | POPUP_AD | ABOUT_US_SPONSOR | ALL
    val placementType: String = "BANNER_320x100",
    // PENDING_PAYMENT | PENDING_APPROVAL | ACTIVE | PAUSED | EXPIRED | REJECTED
    val status: String = "ACTIVE",
    val name: String,
    val logoUrl: String = "",
    val bannerImageUrl: String = "",
    val localLogoPath: String = "",
    val localBannerPath: String = "",
    val promoTitle: String = "",
    val description: String = "",
    val websiteUrl: String = "",
    val contactNumber: String = "",
    val startDate: String = "", // yyyy-MM-dd
    val endDate: String = "",   // yyyy-MM-dd
    // Server-authoritative activation & expiry timestamps (ms since epoch)
    val activatedAt: Long = 0L,
    val expiryAt: Long = Long.MAX_VALUE,
    val startTimestamp: Long = 0L,
    val endTimestamp: Long = Long.MAX_VALUE,
    val targetPages: String = "ALL", // ALL or comma-separated page keys
    val displayPriority: Int = 10,
    val displayFrequency: Int = 1,
    val isActive: Boolean = true,
    val renewalOfAdId: String = "",
    val totalViews: Int = 0,
    val uniqueViews: Int = 0,
    val cachedAt: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
    // Screen-Based Placement & Multi-Placement Rate Card metadata
    val placementIds: String = "", // Comma-separated e.g. "HOME-01,DOC-01,HOS-01"
    val moduleNames: String = "",  // Comma-separated e.g. "HOME,DOCTOR,HOSPITAL"
    val adSizeKey: String = "",    // 320x50 | 320x100 | 300x200 | 300x250 | 336x280 | 300x300 | RESPONSIVE | FULL_WIDTH | CUSTOM
    val placementBreakdownJson: String = "", // {"HOME-01":500,"DOC-01":300}
    val subtotalBdt: Int = 0,
    val bundleDiscountBdt: Int = 0,
    // Multi-Company Ad Rotation metadata (backward compatible: blank falls back to advertiserId/name)
    val companyId: String = "",
    val rotationOrder: Int = 0
)

@Entity(tableName = "ad_packages")
data class SponsorPackageEntity(
    @PrimaryKey val id: String,
    val name: String,
    val widthPx: Int,
    val heightPx: Int,
    val durationDays: Int,
    val priceBdt: Int,
    // BANNER_300x200 | BANNER_320x100 | BANNER_728x90 | BANNER_CUSTOM | SPONSORED_NATIVE_CARD | POPUP_AD | ABOUT_US_SPONSOR
    val placementType: String,
    val description: String = "",
    // ACTIVE | DISABLED
    val status: String = "ACTIVE",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "placement_rate_cards")
data class PlacementRateCardEntity(
    @PrimaryKey val placementId: String,
    val placementNameEn: String,
    val placementNameBn: String = "",
    val moduleName: String, // HOME | DOCTOR | HOSPITAL | DIAGNOSTIC | SPECIALIST | CHAMBER | OTHER | custom
    val allowedSizesCsv: String = "320x50,320x100,300x200,300x250,RESPONSIVE,FULL_WIDTH",
    val sizeRateOverridesJson: String = "", // Optional JSON map {"320x50":350,"300x250":650}
    val customWidthPx: Int = 300,
    val customHeightPx: Int = 200,
    val dailyRateBdt: Int = 30,
    val sevenDaysRateBdt: Int = 150,
    val fifteenDaysRateBdt: Int = 220,
    val thirtyDaysRateBdt: Int = 300,
    val customDailyRateBdt: Int = 25,
    val maxActiveAds: Int = 3,
    // WEIGHTED_ROTATION | PRIORITY_FIRST | SEQUENTIAL | RANDOM
    val rotationMode: String = "WEIGHTED_ROTATION",
    val cardInsertionFrequency: Int = 5,
    // ACTIVE | INACTIVE
    val status: String = "ACTIVE",
    val sortOrder: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "rate_card_settings")
data class RateCardSettingsEntity(
    @PrimaryKey val id: String = "global",
    val bundleEnabled: Boolean = true,
    val discount2Pct: Int = 5,
    val discount3Pct: Int = 10,
    val discount4PlusPct: Int = 15,
    val allowCustomDuration: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "payment_settings")
data class PaymentSettingsEntity(
    @PrimaryKey val id: String = "global",
    val bkashNumber: String = "",
    val bkashAccountType: String = "Personal",
    val nagadNumber: String = "",
    val nagadAccountType: String = "Personal",
    val instructionsBn: String = "",
    val instructionsEn: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_ad_view_events")
data class PendingAdViewEventEntity(
    @PrimaryKey val eventKey: String,
    val adId: String,
    val packageId: String = "",
    val dateKey: String,
    val deviceHash: String,
    val isUnique: Boolean = false,
    // IMPRESSION | CLICK
    val eventType: String = "IMPRESSION",
    val wasOffline: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_installations")
data class AppInstallationEntity(
    @PrimaryKey val installationId: String,
    val packageFirstInstallTime: Long = 0L,
    val firstInstallDate: Long = 0L,
    val firstInstallDateKey: String = "",
    val lastActiveDate: Long = 0L,
    val lastActiveDateKey: String = "",
    val appVersion: String = "",
    val appVersionCode: Int = 1,
    val androidVersion: String = "",
    val deviceManufacturer: String = "",
    val deviceModel: String = "",
    // ACTIVE | INACTIVE | UNINSTALLED_ESTIMATE
    val status: String = "ACTIVE",
    val fcmToken: String = "",
    // NOT_CONFIGURED | VALID | UNREGISTERED
    val fcmTokenStatus: String = "NOT_CONFIGURED",
    val uninstallEvidence: String = "",
    val totalAppOpens: Int = 0,
    val syncedFirstInstall: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_app_analytics_events")
data class PendingAppAnalyticsEventEntity(
    @PrimaryKey val eventId: String,
    val installationId: String,
    // FIRST_INSTALL | APP_OPEN | APP_ACTIVE | VERSION_UPDATE | FCM_TOKEN_REFRESH
    val eventType: String,
    val eventTimestamp: Long = System.currentTimeMillis(),
    val eventDateKey: String = "",
    val appVersion: String = "",
    val wasOffline: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)



