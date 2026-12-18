package com.example.engine

import com.example.data.model.WeatherCondition
import kotlin.math.roundToInt

object CricketCommentaryEngine {

    fun generateDeliveryCommentary(
        bowlerName: String,
        batsmanName: String,
        sim: SimulatedDelivery,
        weather: WeatherCondition
    ): String {
        val speedStr = "${sim.speedKph.roundToInt()} km/h"
        if (sim.isWide) {
            return "WIDE! $bowlerName strays down the channel at $speedStr — extra run added."
        }
        if (sim.isNoBall) {
            val suffix = if (sim.runsOffBat > 0) " Slashed away for ${sim.runsOffBat} too!" else ""
            return "NO BALL! $bowlerName oversteps — Free Hit coming up next!$suffix"
        }
        return when (sim.dismissalType) {
            DismissalType.BOWLED ->
                "TIMBER! $bowlerName castles $batsmanName at $speedStr! Zing bails light up the night!"
            DismissalType.CAUGHT ->
                "CAUGHT! $batsmanName slices the ${sim.shotType.label.lowercase()} and the fielder clings on!"
            DismissalType.CAUGHT_BEHIND ->
                "EDGED AND GONE! Thin nick off ${sim.deliveryType.label} — keeper makes no mistake!"
            DismissalType.LBW ->
                "PLUMB IN FRONT! Huge appeal and the finger goes up! $batsmanName trapped on the crease!"
            DismissalType.STUMPED ->
                "STUMPED! Lightning glovework behind the stumps beats $batsmanName out of the crease!"
            DismissalType.RUN_OUT ->
                "DIRECT HIT! Run out! Brilliant throw from the deep!"
            DismissalType.NONE -> when {
                sim.isSix ->
                    "MAXIMUM SIX! $batsmanName launches ${sim.deliveryType.label} ($speedStr) high into the stands!"
                sim.isFour ->
                    "CRACKING FOUR! Pierces the gap like a bullet — races across the turf to the ropes!"
                sim.byesRuns > 0 ->
                    "Beat the keeper cleanly — batters sneak ${sim.byesRuns} Bye!"
                sim.legByesRuns > 0 ->
                    "Off the pads into the gap — ${sim.legByesRuns} Leg Bye signaled by the umpire."
                sim.contactQuality == ContactQuality.MISSED -> {
                    val swingNote = if (weather.swingMultiplier > 1.2f) " with vicious movement in these ${weather.label.lowercase()} conditions" else ""
                    "PLAYED AND MISSED! $bowlerName zips it past the outside edge at $speedStr$swingNote!"
                }
                sim.possibleRunningRuns >= 2 ->
                    "Into the gap! Fielder chases from the deep — chance for quick runs!"
                sim.possibleRunningRuns == 1 ->
                    "Crisp push into the infield! Single on offer."
                else ->
                    "Solid ${sim.shotType.label.lowercase()} by $batsmanName — dot ball at $speedStr."
            }
        }
    }

    fun generateDrsCommentary(drs: DrsHawkEyeData): String {
        return when {
            drs.isOut ->
                "BALL TRACKING: Pitching ${drs.pitchingZone}, Impact ${drs.impactZone}, Wickets ${drs.wicketsVerdict}. Three reds — OUT!"
            drs.isUmpiresCall ->
                "UMPIRE'S CALL! Clipping the outer stump — original on-field decision stands!"
            else ->
                "NOT OUT! Ball tracking shows ${drs.wicketsVerdict} — batter survives on review!"
        }
    }
}
