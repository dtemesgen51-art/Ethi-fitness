package com.example.core

import com.example.model.EffectiveSubscriptionInfo
import com.example.model.SubscriptionStatus
import com.example.model.UserProfile
import com.example.model.VerificationRequest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object EthioFitnessRules {
    const val SUPER_ADMIN_EMAIL = "danitem077@gmail.com"
    const val TELEBIRR_ACCOUNT_NAME = "Meseret Alem"
    const val TELEBIRR_PHONE_NUMBER = "0923242922"
    const val TELEGRAM_VERIFY_URL = "https://t.me/Ethiofitnesset"
    const val PREMIUM_DAYS = 30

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
            "Sedentary" -> 1.25
            "Moderate" -> 1.55
            "Active" -> 1.75
            else -> 1.4
        }
        val tdee = bmr * multiplier
        val adjusted = when (fitnessGoal) {
            "Weight Loss" -> tdee - 450.0
            "Muscle Gain" -> tdee + 320.0
            "Endurance" -> tdee + 220.0
            else -> tdee // Maintenance
        }
        return adjusted.roundToInt().coerceIn(1200, 5000)
    }

    fun todayDateKey(now: Date = Date()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(now)
    }

    fun resolveEffectiveSubscription(
        profile: UserProfile?,
        verificationRequest: VerificationRequest?,
        now: Date = Date()
    ): EffectiveSubscriptionInfo {
        if (profile == null) {
            return EffectiveSubscriptionInfo(
                status = SubscriptionStatus.FREE,
                isPremiumActive = false,
                daysRemaining = 0,
                isExpiredByDate = false
            )
        }

        val rawStatus = SubscriptionStatus.fromRaw(profile.subscriptionStatus)
        val endDate = profile.subscriptionEndDate?.toDate()

        if (rawStatus == SubscriptionStatus.ACTIVE) {
            if (endDate != null && now.after(endDate)) {
                // Auto-lock when 30 days have passed (Current Date > subscriptionEndDate)
                return EffectiveSubscriptionInfo(
                    status = SubscriptionStatus.EXPIRED,
                    isPremiumActive = false,
                    daysRemaining = 0,
                    isExpiredByDate = true
                )
            }
            val diffMillis = if (endDate != null) (endDate.time - now.time).coerceAtLeast(0L) else 0L
            val days = if (endDate == null) 0 else TimeUnit.MILLISECONDS.toDays(diffMillis).toInt().coerceAtLeast(1)
            return EffectiveSubscriptionInfo(
                status = SubscriptionStatus.ACTIVE,
                isPremiumActive = true,
                daysRemaining = days,
                isExpiredByDate = false
            )
        }

        if (rawStatus == SubscriptionStatus.EXPIRED) {
            // If user re-submitted a Telebirr request after expiring, reflect pending verification
            if (verificationRequest?.status == SubscriptionStatus.PENDING_VERIFICATION.wireValue) {
                return EffectiveSubscriptionInfo(
                    status = SubscriptionStatus.PENDING_VERIFICATION,
                    isPremiumActive = false,
                    daysRemaining = 0,
                    isExpiredByDate = false
                )
            }
            return EffectiveSubscriptionInfo(
                status = SubscriptionStatus.EXPIRED,
                isPremiumActive = false,
                daysRemaining = 0,
                isExpiredByDate = true
            )
        }

        if (rawStatus == SubscriptionStatus.PENDING_VERIFICATION ||
            verificationRequest?.status == SubscriptionStatus.PENDING_VERIFICATION.wireValue
        ) {
            return EffectiveSubscriptionInfo(
                status = SubscriptionStatus.PENDING_VERIFICATION,
                isPremiumActive = false,
                daysRemaining = 0,
                isExpiredByDate = false
            )
        }

        return EffectiveSubscriptionInfo(
            status = SubscriptionStatus.FREE,
            isPremiumActive = false,
            daysRemaining = 0,
            isExpiredByDate = false
        )
    }
}
