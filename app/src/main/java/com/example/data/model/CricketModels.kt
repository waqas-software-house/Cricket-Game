package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MatchFormat(
    val displayName: String,
    val defaultOvers: Int,
    val maxInnings: Int,
    val ballColorHex: Long
) {
    T20("T20 International", 20, 2, 0xFFF8FAFC),
    ODI("ODI 50 Overs", 50, 2, 0xFFF8FAFC),
    TEST("Test Match", 90, 4, 0xFFB71C1C),
    QUICK("Quick Blitz", 5, 2, 0xFFF8FAFC)
}

enum class DifficultyLevel(
    val label: String,
    val aiTimingSkill: Float,
    val aiBowlingAccuracy: Float,
    val playerTimingWindowMs: Float
) {
    ROOKIE("Rookie", 0.52f, 0.55f, 240f),
    PRO("Pro", 0.72f, 0.75f, 185f),
    VETERAN("Veteran", 0.86f, 0.88f, 145f),
    LEGEND("Legend", 0.95f, 0.95f, 115f)
}

enum class WeatherCondition(
    val label: String,
    val swingMultiplier: Float,
    val spinMultiplier: Float,
    val visibilityAlpha: Float,
    val hasRain: Boolean,
    val floodlightsOn: Boolean
) {
    CLEAR_DAY("Clear Sunshine", 0.85f, 1.15f, 1.0f, false, false),
    OVERCAST("Overcast Swing", 1.45f, 0.95f, 0.86f, false, true),
    NIGHT_LIGHTS("Floodlit Night", 1.15f, 1.05f, 0.94f, false, true),
    DRIZZLE("Passing Drizzle", 1.55f, 0.80f, 0.76f, true, true)
}

enum class CameraAngle(val label: String) {
    BROADCAST("Broadcast"),
    ACTION_STRIKER("Striker Cam"),
    SPIDER_AERIAL("Spidercam"),
    BOWLING_END("Bowler End")
}

enum class GraphicsQuality(
    val label: String,
    val crowdCount: Int,
    val showShadows: Boolean,
    val showTurfStripes: Boolean,
    val showFloodlightBeams: Boolean,
    val particleCount: Int
) {
    LOW("Low (Battery)", 28, false, false, false, 16),
    MEDIUM("Medium", 64, true, true, false, 36),
    HIGH("High", 120, true, true, true, 64),
    ULTRA("Ultra (AAA)", 200, true, true, true, 100)
}

enum class FieldPreset(val label: String) {
    ATTACKING("Attacking"),
    BALANCED("Balanced"),
    DEFENSIVE("Defensive"),
    DEATH("Death Overs")
}

enum class PlayerRole(val shortTag: String) {
    BAT("BAT"),
    AR("ALL"),
    WK("WK"),
    PACE("PACE"),
    SPIN("SPIN")
}

enum class DeliveryType(
    val label: String,
    val baseSpeedKph: Float,
    val swingDir: Float,
    val spinTurn: Float,
    val isSpinner: Boolean
) {
    FAST_OUTSWING("Outswinger", 144f, 1.0f, 0.15f, false),
    FAST_INSWING("Inswinger", 142f, -1.0f, -0.15f, false),
    YORKER_SPEAR("Fast Yorker", 149f, 0.25f, 0.0f, false),
    BOUNCER_SHORT("Sharp Bouncer", 146f, -0.2f, 0.1f, false),
    OFF_CUTTER("Off Cutter", 129f, 0.3f, 0.65f, false),
    SLOWER_BALL("Slower Ball", 112f, 0.18f, 0.35f, false),
    OFF_SPIN("Off Break", 88f, 0.1f, 1.15f, true),
    LEG_SPIN("Leg Break", 85f, -0.1f, -1.25f, true),
    GOOGLY("Googly", 89f, 0.0f, 1.05f, true)
}

enum class ShotType(
    val label: String,
    val powerMultiplier: Float,
    val loftAngleDeg: Float,
    val riskFactor: Float
) {
    LEAVE("Leave", 0.0f, 0f, 0.0f),
    DEFEND("Defend", 0.35f, 4f, 0.05f),
    GROUND_DRIVE("Drive", 0.85f, 9f, 0.22f),
    CUT("Cut", 0.98f, 12f, 0.28f),
    LOFTED_HIT("Loft", 1.18f, 31f, 0.48f),
    PULL_HOOK("Pull", 1.06f, 22f, 0.36f),
    SWEEP_SLOG("Sweep", 0.96f, 24f, 0.38f)
}

enum class PitchZone(val label: String, val targetZ: Float) {
    YORKER("Yorker", 1.6f),
    FULL("Full", 4.2f),
    GOOD_LENGTH("Good Length", 6.8f),
    SHORT("Short", 9.6f)
}

data class CricketPlayer(
    val id: String,
    val name: String,
    val role: PlayerRole,
    val battingSkill: Int,
    val bowlingSkill: Int,
    val fieldingSkill: Int,
    val isLeftHanded: Boolean = false
)

data class CricketTeam(
    val id: String,
    val name: String,
    val shortCode: String,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val battingRating: Int,
    val bowlingRating: Int,
    val fieldingRating: Int,
    val players: List<CricketPlayer>,
    val isCustom: Boolean = false
)

data class StadiumVenue(
    val id: String,
    val name: String,
    val city: String,
    val boundaryRadiusMeters: Float,
    val pitchPaceFactor: Float,
    val pitchSpinFactor: Float,
    val seatColorHex: Long
)

// --- Firestore & Cloud Models ---

@Keep
@IgnoreExtraProperties
data class CareerProfile(
    val userId: String = "",
    val displayName: String = "Apex Striker",
    val matchesPlayed: Long = 0L,
    val matchesWon: Long = 0L,
    val totalRuns: Long = 0L,
    val totalWickets: Long = 0L,
    val highScore: Long = 0L,
    val sixesHit: Long = 0L,
    val foursHit: Long = 0L,
    val xp: Long = 0L,
    val level: Long = 1L,
    val skillBatting: Long = 68L,
    val skillBowling: Long = 65L,
    val skillFielding: Long = 66L,
    val trophiesWon: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPlayer(
    val name: String = "",
    val role: String = "BAT",
    val rating: Long = 75L
)

@Keep
@IgnoreExtraProperties
data class CustomTeamDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val shortCode: String = "",
    val primaryColorHex: Long = 0xFF0077FF,
    val secondaryColorHex: Long = 0xFFFFD700,
    val battingRating: Long = 75L,
    val bowlingRating: Long = 75L,
    val fieldingRating: Long = 75L,
    val players: List<CloudPlayer> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedMatchDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val format: String = "T20",
    val homeTeamName: String = "",
    val awayTeamName: String = "",
    val innings: Long = 1L,
    val runs: Long = 0L,
    val wickets: Long = 0L,
    val ballsBowled: Long = 0L,
    val targetScore: Long = 0L,
    val difficulty: String = "PRO",
    val weather: String = "NIGHT_LIGHTS",
    val stadiumName: String = "",
    val completed: Boolean = false,
    val resultSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TournamentDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val mode: String = "WORLD_CUP",
    val userTeamName: String = "",
    val stage: String = "GROUP",
    val matchesPlayed: Long = 0L,
    val matchesWon: Long = 0L,
    val points: Long = 0L,
    val netRunRate: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MultiplayerRoomDoc(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val hostTeam: String = "",
    val guestId: String? = null,
    val guestName: String? = null,
    val guestTeam: String? = null,
    val memberUids: List<String> = emptyList(),
    val format: String = "QUICK_5",
    val oversLimit: Long = 5L,
    val status: String = "WAITING",
    val battingUid: String = "",
    val turnUid: String = "",
    val innings: Long = 1L,
    val runs: Long = 0L,
    val wickets: Long = 0L,
    val ballsBowled: Long = 0L,
    val firstInningsScore: Long = 0L,
    val targetScore: Long = 0L,
    val lastDeliverySummary: String = "",
    val winnerId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
