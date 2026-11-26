package com.sarotech.timelog.analytics

import com.sarotech.timelog.data.ActivityEvent

enum class ActivityClass {
    HUMAN_EVIDENCE, SYSTEM_ONLY, DEVICE_MOTION_ONLY, UNCERTAIN
}

data class ClassifiedActivity(
    val classification: ActivityClass,
    val confidence: Int,
    val explanation: String
)

object HumanClassifier {
    /**
     * Conservative heuristic. Android does not expose other apps' touch events
     * to ordinary apps, so this class reports evidence, not proof of touch.
     */
    fun classify(event: ActivityEvent, nearby: List<ActivityEvent>): ClassifiedActivity {
        if (event.eventType.startsWith("CALL_") ||
            event.eventType == "NOTIFICATION_POSTED"
        ) {
            return ClassifiedActivity(
                ActivityClass.SYSTEM_ONLY, 100,
                "A call or notification event was observed; it is not counted as human use."
            )
        }

        if (event.eventType == "MOTION_EVIDENCE") {
            return ClassifiedActivity(
                ActivityClass.DEVICE_MOTION_ONLY, 35,
                "Motion is supporting evidence only; movement does not prove human interaction."
            )
        }

        if (event.eventType == "SCREEN_ON" || event.eventType == "SCREEN_INTERACTIVE") {
            val systemTrigger = nearby.any {
                (it.eventType == "NOTIFICATION_POSTED" || it.eventType.startsWith("CALL_")) &&
                    kotlin.math.abs(it.timestamp - event.timestamp) <= 15_000L
            }
            return if (systemTrigger) {
                ClassifiedActivity(
                    ActivityClass.SYSTEM_ONLY, 95,
                    "Screen activity occurred near a call or notification event."
                )
            } else {
                ClassifiedActivity(
                    ActivityClass.UNCERTAIN, 25,
                    "Screen activation alone does not prove human interaction."
                )
            }
        }

        if (event.eventType == "APP_FOREGROUND") {
            val nearbyUnlock = nearby.any {
                (it.eventType == "USER_PRESENT" || it.eventType == "KEYGUARD_HIDDEN") &&
                    kotlin.math.abs(it.timestamp - event.timestamp) <= 45_000L
            }
            return if (nearbyUnlock) {
                ClassifiedActivity(
                    ActivityClass.HUMAN_EVIDENCE, 80,
                    "App foreground event occurred shortly after keyguard dismissal."
                )
            } else {
                ClassifiedActivity(
                    ActivityClass.UNCERTAIN, 30,
                    "App foreground event without a nearby unlock signal."
                )
            }
        }

        if (event.eventType == "USER_PRESENT" || event.eventType == "KEYGUARD_HIDDEN") {
            val hasForegroundApp = nearby.any {
                it.eventType == "APP_FOREGROUND" &&
                kotlin.math.abs(it.timestamp - event.timestamp) <= 45_000L
            }
            return if (hasForegroundApp) {
                ClassifiedActivity(
                    ActivityClass.HUMAN_EVIDENCE, 85,
                    "Unlock evidence followed by an app foreground event."
                )
            } else {
                ClassifiedActivity(
                    ActivityClass.HUMAN_EVIDENCE, 65,
                    "Keyguard dismissal was observed; sustained interaction is not proven."
                )
            }
        }

        return ClassifiedActivity(
            ActivityClass.UNCERTAIN, 0,
            "Available system events are insufficient to classify this as human use."
        )
    }
}
