package com.example.engine

/**
 * Pure-Kotlin action-moment audio cue scheduler used by both live ball playout
 * and slow-motion instant replays so sounds fire once at the exact simulation frame
 * and reset cleanly on loop, seek, or new delivery.
 */
enum class DeliveryAudioEvent {
    PITCH_BOUNCE,
    BAT_SWEET_SPOT,
    BAT_MISHIT,
    BAT_EDGE,
    STUMP_CRASH,
    CATCH_TAKEN,
    APPEAL,
    NEAR_MISS_OOH,
    FOUR_APPLAUSE,
    SIX_ROAR,
    WICKET_CELEBRATION
}

data class ScheduledAudioCue(
    val event: DeliveryAudioEvent,
    val timeSec: Float
)

object DeliveryAudioTimeline {

    fun buildForSimulation(sim: SimulatedDelivery): List<ScheduledAudioCue> {
        val cues = mutableListOf<ScheduledAudioCue>()
        val hitT = sim.ballHitTimeSec
        val lastBallT = sim.postImpactFrames.lastOrNull()?.timeSec ?: (hitT + 1.0f)

        // Pre-impact pitch bounce timestamp derived directly from preImpactFrames if available
        if (sim.bounceCountBeforeCrease > 0) {
            val bounceFrame = sim.preImpactFrames.minByOrNull { it.pos.y }
            val bounceT = bounceFrame?.timeSec ?: (hitT * 0.58f)
            cues += ScheduledAudioCue(DeliveryAudioEvent.PITCH_BOUNCE, bounceT.coerceIn(0.05f, (hitT - 0.04f).coerceAtLeast(0.06f)))
        }

        // Bat contact / edge / miss right at hitT
        when (sim.contactQuality) {
            ContactQuality.SWEET_SPOT -> cues += ScheduledAudioCue(DeliveryAudioEvent.BAT_SWEET_SPOT, hitT)
            ContactQuality.GOOD -> cues += ScheduledAudioCue(DeliveryAudioEvent.BAT_MISHIT, hitT)
            ContactQuality.THICK_EDGE,
            ContactQuality.OUTSIDE_EDGE -> cues += ScheduledAudioCue(DeliveryAudioEvent.BAT_EDGE, hitT)
            ContactQuality.MISSED -> {
                if (sim.stumpsHit) {
                    cues += ScheduledAudioCue(DeliveryAudioEvent.STUMP_CRASH, hitT + 0.04f)
                } else if (sim.dismissalType != DismissalType.LBW && sim.dismissalType != DismissalType.STUMPED) {
                    cues += ScheduledAudioCue(DeliveryAudioEvent.NEAR_MISS_OOH, hitT + 0.14f)
                }
            }
        }

        // Dismissal-specific foley & reaction synced to the exact visual moment
        when (sim.dismissalType) {
            DismissalType.BOWLED -> {
                // Stump crash already queued above; crowd erupts immediately after stumps scatter
                cues += ScheduledAudioCue(DeliveryAudioEvent.WICKET_CELEBRATION, hitT + 0.36f)
            }
            DismissalType.CAUGHT -> {
                val catchT = sim.fielderPickupTimeSec.coerceAtLeast(hitT + 0.25f)
                cues += ScheduledAudioCue(DeliveryAudioEvent.CATCH_TAKEN, catchT)
                cues += ScheduledAudioCue(DeliveryAudioEvent.WICKET_CELEBRATION, catchT + 0.22f)
            }
            DismissalType.CAUGHT_BEHIND -> {
                val keeperTakeT = hitT + 0.16f
                cues += ScheduledAudioCue(DeliveryAudioEvent.CATCH_TAKEN, keeperTakeT)
                cues += ScheduledAudioCue(DeliveryAudioEvent.APPEAL, keeperTakeT + 0.10f)
                cues += ScheduledAudioCue(DeliveryAudioEvent.WICKET_CELEBRATION, keeperTakeT + 0.34f)
            }
            DismissalType.STUMPED -> {
                val keeperTakeT = hitT + 0.16f
                cues += ScheduledAudioCue(DeliveryAudioEvent.CATCH_TAKEN, keeperTakeT)
                cues += ScheduledAudioCue(DeliveryAudioEvent.STUMP_CRASH, keeperTakeT + 0.06f)
                cues += ScheduledAudioCue(DeliveryAudioEvent.WICKET_CELEBRATION, keeperTakeT + 0.32f)
            }
            DismissalType.LBW -> {
                cues += ScheduledAudioCue(DeliveryAudioEvent.APPEAL, hitT + 0.12f)
                cues += ScheduledAudioCue(DeliveryAudioEvent.WICKET_CELEBRATION, hitT + 0.55f)
            }
            DismissalType.RUN_OUT -> {
                cues += ScheduledAudioCue(DeliveryAudioEvent.STUMP_CRASH, sim.throwArrivalTimeSec)
                cues += ScheduledAudioCue(DeliveryAudioEvent.WICKET_CELEBRATION, sim.throwArrivalTimeSec + 0.26f)
            }
            DismissalType.NONE -> {
                if (sim.isSix) {
                    val ropeT = (hitT + (lastBallT - hitT) * 0.62f).coerceAtLeast(hitT + 0.45f)
                    cues += ScheduledAudioCue(DeliveryAudioEvent.SIX_ROAR, ropeT)
                } else if (sim.isFour) {
                    val ropeT = (hitT + (lastBallT - hitT) * 0.72f).coerceAtLeast(hitT + 0.50f)
                    cues += ScheduledAudioCue(DeliveryAudioEvent.FOUR_APPLAUSE, ropeT)
                }
            }
        }

        return cues.sortedBy { it.timeSec }
    }
}

class DeliveryAudioSync {
    private val fired = mutableSetOf<DeliveryAudioEvent>()

    fun reset() {
        fired.clear()
    }

    /**
     * Marks cues whose timestamps fall at or before [currentTimeSec] (and were skipped/pre-seeded
     * at [startTimeSec]) so jumping directly into the middle of a replay does not blast stale cues.
     */
    fun seedAlreadyPassed(cues: List<ScheduledAudioCue>, startTimeSec: Float) {
        fired.clear()
        for (cue in cues) {
            if (cue.timeSec < startTimeSec) {
                fired += cue.event
            }
        }
    }

    fun markFired(event: DeliveryAudioEvent) {
        fired += event
    }

    fun collectDue(
        cues: List<ScheduledAudioCue>,
        currentTimeSec: Float
    ): List<DeliveryAudioEvent> {
        val due = mutableListOf<DeliveryAudioEvent>()
        for (cue in cues) {
            if (cue.event !in fired && currentTimeSec >= cue.timeSec) {
                fired += cue.event
                due += cue.event
            }
        }
        return due
    }
}
