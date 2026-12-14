package com.example.data

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class PilotProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "NovaPilot",
    val bestScore: Long = 0L,
    val bestSector: Long = 1L,
    val bestCombo: Long = 0L,
    val stardust: Long = 50L,
    val totalRuns: Long = 0L,
    val equippedSkinId: String = "nova_dart",
    val unlockedSkinIds: List<String> = listOf("nova_dart"),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RunRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val score: Long = 0L,
    val sector: Long = 1L,
    val maxCombo: Long = 0L,
    val stardustEarned: Long = 0L,
    val skinId: String = "nova_dart",
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "NovaPilot",
    val bestScore: Long = 0L,
    val bestSector: Long = 1L,
    val bestCombo: Long = 0L,
    val skinId: String = "nova_dart",
    val visibility: String = "public",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class HullShape {
    DELTA,
    SPEAR,
    CRESCENT,
    PRISM,
    CROWN
}

data class ShipSkin(
    val id: String,
    val name: String,
    val tagline: String,
    val cost: Long,
    val primaryColor: Color,
    val accentColor: Color,
    val trailColor: Color,
    val hullShape: HullShape
)

object ShipCatalog {
    val allSkins: List<ShipSkin> = listOf(
        ShipSkin(
            id = "nova_dart",
            name = "Nova Dart",
            tagline = "Standard-issue orbital interceptor with ion cyan thrusters",
            cost = 0L,
            primaryColor = Color(0xFF00E5FF),
            accentColor = Color(0xFFFF2E93),
            trailColor = Color(0xFF00E5FF),
            hullShape = HullShape.DELTA
        ),
        ShipSkin(
            id = "solar_flare",
            name = "Solar Flare",
            tagline = "Helios-forged racing spear leaving molten gold plasma",
            cost = 80L,
            primaryColor = Color(0xFFFFB800),
            accentColor = Color(0xFFFF5E3A),
            trailColor = Color(0xFFFFA000),
            hullShape = HullShape.SPEAR
        ),
        ShipSkin(
            id = "void_wing",
            name = "Void Wing",
            tagline = "Twin-blade stealth crescent tuned for high-G slingshots",
            cost = 180L,
            primaryColor = Color(0xFFB388FF),
            accentColor = Color(0xFF00F5A0),
            trailColor = Color(0xFF9D4EDD),
            hullShape = HullShape.CRESCENT
        ),
        ShipSkin(
            id = "nebula_prism",
            name = "Nebula Prism",
            tagline = "Crystalline hull refracting magenta aurora shockwaves",
            cost = 320L,
            primaryColor = Color(0xFFFF2E93),
            accentColor = Color(0xFF00E5FF),
            trailColor = Color(0xFFFF6EC7),
            hullShape = HullShape.PRISM
        ),
        ShipSkin(
            id = "aether_crown",
            name = "Aether Crown",
            tagline = "Apex sovereign craft forged for deep-sector champions",
            cost = 550L,
            primaryColor = Color(0xFF00F5A0),
            accentColor = Color(0xFFFFD166),
            trailColor = Color(0xFF00F5A0),
            hullShape = HullShape.CROWN
        )
    )

    val allowedIds: Set<String> = allSkins.map { it.id }.toSet()

    fun findById(id: String): ShipSkin =
        allSkins.firstOrNull { it.id == id } ?: allSkins.first()
}
