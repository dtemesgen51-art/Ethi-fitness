package com.example.core

import com.example.model.EffectiveSubscriptionInfo
import com.example.model.PlanTier
import com.example.model.SubscriptionStatus
import com.example.model.UserProfile
import com.example.model.VerificationRequest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object EthioFitnessRules {
    const val TELEBIRR_ACCOUNT_NAME = "Meseret Alem"
    const val TELEBIRR_PHONE_NUMBER = "0923242922"
    const val TELEGRAM_VERIFY_URL = "https://t.me/Ethiofitnesset"
    const val PREMIUM_DAYS = 30
    const val ECONOMY_DAILY_SCAN_LIMIT = 5

    private val ethiopianPhoneRegex = Regex("^(\\+251[79][0-9]{8}|0[79][0-9]{8})$")

    fun normalizePhoneNumber(raw: String): String {
        val stripped = raw.replace(" ", "").replace("-", "").trim()
        return if (stripped.startsWith("251") && !stripped.startsWith("+")) {
            "+$stripped"
        } else {
            stripped
        }
    }

    fun isValidEthiopianPhone(raw: String): Boolean {
        return ethiopianPhoneRegex.matches(normalizePhoneNumber(raw))
    }

    fun calculateDailyCalorieGoal(
        age: Int,
        gender: String,
        weightKg: Double,
        heightCm: Double,
        activityLevel: String,
        fitnessGoal: String
    ): Int {
        // Mifflin-St Jeor equation
        val genderOffset = when (gender) {
            "Male" -> 5.0
            "Female" -> -161.0
            else -> -78.0
        }
        val bmr = (10.0 * weightKg) + (6.25 * heightCm) - (5.0 * age) + genderOffset
        val multiplier = when (activityLevel) {
            "Sedentary" -> 1.2
            "Lightly Active" -> 1.375
            "Moderately Active", "Moderate" -> 1.55
            "Very Active", "Active" -> 1.725
            else -> 1.45
        }
        val tdee = bmr * multiplier
        val adjusted = when (fitnessGoal) {
            "Weight Loss" -> tdee - 450.0
            "Muscle Gain" -> tdee + 320.0
            "Endurance" -> tdee + 220.0
            else -> tdee // Maintain Weight / Maintenance
        }
        return adjusted.roundToInt().coerceIn(1200, 5000)
    }

    fun todayDateKey(now: Date = Date()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(now)
    }

    fun daysAgoDateKey(days: Int, now: Date = Date()): String {
        val cal = Calendar.getInstance().apply {
            time = now
            add(Calendar.DAY_OF_YEAR, -days)
        }
        return todayDateKey(cal.time)
    }

    fun needsAutoExpirationLock(profile: UserProfile?, now: Date = Date()): Boolean {
        if (profile == null) return false
        val rawStatus = SubscriptionStatus.fromRaw(profile.subscriptionStatus)
        val endDate = profile.subscriptionEndDate?.toDate() ?: return false
        return rawStatus == SubscriptionStatus.ACTIVE && now.after(endDate)
    }

    fun resolveEffectiveSubscription(
        profile: UserProfile?,
        verificationRequest: VerificationRequest?,
        now: Date = Date()
    ): EffectiveSubscriptionInfo {
        if (profile == null) {
            return EffectiveSubscriptionInfo(
                planTier = PlanTier.FREE,
                status = SubscriptionStatus.FREE,
                isPaidActive = false,
                canUseFoodScanner = false,
                canUseUnlimitedScans = false,
                canUseGymWorkouts = false,
                canUseTrainerChatbot = false,
                canUsePremiumInsights = false,
                scansUsedToday = 0,
                dailyScanLimit = 0,
                scansRemainingToday = 0,
                daysRemaining = 0,
                isExpiredByDate = false,
                requestedPlanTier = null
            )
        }

        val today = todayDateKey(now)
        val scansUsed = if (profile.dailyScanDateKey == today) profile.dailyScanCount.coerceAtLeast(0) else 0
        val rawStatus = SubscriptionStatus.fromRaw(profile.subscriptionStatus)
        val endDate = profile.subscriptionEndDate?.toDate()
        val reqTier = (profile.requestedPlanTier ?: verificationRequest?.requestedPlanTier)?.let {
            PlanTier.fromRaw(it)
        }?.takeIf { it == PlanTier.ECONOMY || it == PlanTier.PREMIUM }

        if (rawStatus == SubscriptionStatus.ACTIVE) {
            if (endDate != null && now.after(endDate)) {
                return EffectiveSubscriptionInfo(
                    planTier = PlanTier.FREE,
                    status = SubscriptionStatus.EXPIRED,
                    isPaidActive = false,
                    canUseFoodScanner = false,
                    canUseUnlimitedScans = false,
                    canUseGymWorkouts = false,
                    canUseTrainerChatbot = false,
                    canUsePremiumInsights = false,
                    scansUsedToday = scansUsed,
                    dailyScanLimit = 0,
                    scansRemainingToday = 0,
                    daysRemaining = 0,
                    isExpiredByDate = true,
                    requestedPlanTier = reqTier
                )
            }

            // Active paid subscription: resolve Economy vs Premium
            val resolvedTier = when (PlanTier.fromRaw(profile.planTier)) {
                PlanTier.ECONOMY -> PlanTier.ECONOMY
                PlanTier.PREMIUM -> PlanTier.PREMIUM
                PlanTier.FREE -> if (profile.planTier.isBlank()) PlanTier.PREMIUM else PlanTier.ECONOMY
            }
            val diffMillis = if (endDate != null) (endDate.time - now.time).coerceAtLeast(0L) else 0L
            val days = if (endDate == null) 30 else TimeUnit.MILLISECONDS.toDays(diffMillis).toInt().coerceAtLeast(1)

            val isPremium = resolvedTier == PlanTier.PREMIUM
            val limit = if (isPremium) Int.MAX_VALUE else ECONOMY_DAILY_SCAN_LIMIT
            val remaining = if (isPremium) Int.MAX_VALUE else (ECONOMY_DAILY_SCAN_LIMIT - scansUsed).coerceAtLeast(0)

            return EffectiveSubscriptionInfo(
                planTier = resolvedTier,
                status = SubscriptionStatus.ACTIVE,
                isPaidActive = true,
                canUseFoodScanner = true,
                canUseUnlimitedScans = isPremium,
                canUseGymWorkouts = isPremium,
                canUseTrainerChatbot = isPremium,
                canUsePremiumInsights = isPremium,
                scansUsedToday = scansUsed,
                dailyScanLimit = limit,
                scansRemainingToday = remaining,
                daysRemaining = days,
                isExpiredByDate = false,
                requestedPlanTier = reqTier
            )
        }

        if (rawStatus == SubscriptionStatus.EXPIRED) {
            if (verificationRequest?.status == SubscriptionStatus.PENDING_VERIFICATION.wireValue) {
                return EffectiveSubscriptionInfo(
                    planTier = PlanTier.FREE,
                    status = SubscriptionStatus.PENDING_VERIFICATION,
                    isPaidActive = false,
                    canUseFoodScanner = false,
                    canUseUnlimitedScans = false,
                    canUseGymWorkouts = false,
                    canUseTrainerChatbot = false,
                    canUsePremiumInsights = false,
                    scansUsedToday = scansUsed,
                    dailyScanLimit = 0,
                    scansRemainingToday = 0,
                    daysRemaining = 0,
                    isExpiredByDate = false,
                    requestedPlanTier = reqTier
                )
            }
            return EffectiveSubscriptionInfo(
                planTier = PlanTier.FREE,
                status = SubscriptionStatus.EXPIRED,
                isPaidActive = false,
                canUseFoodScanner = false,
                canUseUnlimitedScans = false,
                canUseGymWorkouts = false,
                canUseTrainerChatbot = false,
                canUsePremiumInsights = false,
                scansUsedToday = scansUsed,
                dailyScanLimit = 0,
                scansRemainingToday = 0,
                daysRemaining = 0,
                isExpiredByDate = true,
                requestedPlanTier = reqTier
            )
        }

        if (rawStatus == SubscriptionStatus.PENDING_VERIFICATION ||
            verificationRequest?.status == SubscriptionStatus.PENDING_VERIFICATION.wireValue
        ) {
            return EffectiveSubscriptionInfo(
                planTier = PlanTier.FREE,
                status = SubscriptionStatus.PENDING_VERIFICATION,
                isPaidActive = false,
                canUseFoodScanner = false,
                canUseUnlimitedScans = false,
                canUseGymWorkouts = false,
                canUseTrainerChatbot = false,
                canUsePremiumInsights = false,
                scansUsedToday = scansUsed,
                dailyScanLimit = 0,
                scansRemainingToday = 0,
                daysRemaining = 0,
                isExpiredByDate = false,
                requestedPlanTier = reqTier
            )
        }

        return EffectiveSubscriptionInfo(
            planTier = PlanTier.FREE,
            status = SubscriptionStatus.FREE,
            isPaidActive = false,
            canUseFoodScanner = false,
            canUseUnlimitedScans = false,
            canUseGymWorkouts = false,
            canUseTrainerChatbot = false,
            canUsePremiumInsights = false,
            scansUsedToday = scansUsed,
            dailyScanLimit = 0,
            scansRemainingToday = 0,
            daysRemaining = 0,
            isExpiredByDate = false,
            requestedPlanTier = reqTier
        )
    }
}
