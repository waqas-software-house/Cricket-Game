package com.example.data.model

object DefaultTeamsAndVenues {

    val stadiums: List<StadiumVenue> = listOf(
        StadiumVenue("melbourne", "Melbourne Grand Oval", "Melbourne", 78f, 1.12f, 0.96f, 0xFF1E3A8A),
        StadiumVenue("mumbai", "Wankhede Marine Arena", "Mumbai", 68f, 1.05f, 1.10f, 0xFF0369A1),
        StadiumVenue("london", "London Heritage Pavilion", "London", 74f, 1.02f, 0.92f, 0xFF7F1D1D),
        StadiumVenue("dubai", "Desert Ring Stadium", "Dubai", 72f, 0.98f, 1.18f, 0xFF0F766E),
        StadiumVenue("lahore", "Gaddafi Floodlight Bowl", "Lahore", 71f, 1.04f, 1.06f, 0xFF14532D),
        StadiumVenue("cape", "Table Mountain Oval", "Cape Town", 73f, 1.16f, 0.90f, 0xFF047857)
    )

    private fun buildSquad(prefix: String, names: List<String>, baseBat: Int, baseBowl: Int): List<CricketPlayer> {
        return names.mapIndexed { index, playerName ->
            val role = when (index) {
                0, 1, 2, 3 -> PlayerRole.BAT
                4 -> PlayerRole.WK
                5, 6 -> PlayerRole.AR
                7, 8 -> PlayerRole.PACE
                else -> PlayerRole.SPIN
            }
            val batBoost = if (role == PlayerRole.BAT || role == PlayerRole.WK) 12 else if (role == PlayerRole.AR) 4 else -14
            val bowlBoost = if (role == PlayerRole.PACE || role == PlayerRole.SPIN) 14 else if (role == PlayerRole.AR) 6 else -22
            CricketPlayer(
                id = "${prefix}_$index",
                name = playerName,
                role = role,
                battingSkill = (baseBat + batBoost).coerceIn(40, 96),
                bowlingSkill = (baseBowl + bowlBoost).coerceIn(35, 96),
                fieldingSkill = (76 + (index % 3) * 4).coerceIn(60, 95),
                isLeftHanded = index % 4 == 1
            )
        }
    }

    val builtInTeams: List<CricketTeam> = listOf(
        CricketTeam(
            id = "team_ind",
            name = "India Blues",
            shortCode = "IND",
            primaryColorHex = 0xFF1D4ED8,
            secondaryColorHex = 0xFFFF9800,
            battingRating = 92,
            bowlingRating = 89,
            fieldingRating = 88,
            players = buildSquad(
                "ind",
                listOf("R. Sharma", "S. Gill", "V. Kohli", "S. Yadav", "R. Pant", "H. Pandya", "R. Jadeja", "J. Bumrah", "M. Shami", "K. Yadav", "A. Singh"),
                80, 77
            )
        ),
        CricketTeam(
            id = "team_aus",
            name = "Australia Gold",
            shortCode = "AUS",
            primaryColorHex = 0xFFFACC15,
            secondaryColorHex = 0xFF15803D,
            battingRating = 90,
            bowlingRating = 91,
            fieldingRating = 92,
            players = buildSquad(
                "aus",
                listOf("T. Head", "M. Marsh", "S. Smith", "G. Maxwell", "J. Inglis", "C. Green", "P. Cummins", "M. Starc", "J. Hazlewood", "A. Zampa", "N. Lyon"),
                79, 79
            )
        ),
        CricketTeam(
            id = "team_eng",
            name = "England Lions",
            shortCode = "ENG",
            primaryColorHex = 0xFF1E3A8A,
            secondaryColorHex = 0xFFEF4444,
            battingRating = 89,
            bowlingRating = 86,
            fieldingRating = 89,
            players = buildSquad(
                "eng",
                listOf("P. Salt", "B. Duckett", "J. Root", "H. Brook", "J. Buttler", "B. Stokes", "L. Livingstone", "J. Archer", "M. Wood", "A. Rashid", "C. Woakes"),
                78, 75
            )
        ),
        CricketTeam(
            id = "team_pak",
            name = "Pakistan Falcons",
            shortCode = "PAK",
            primaryColorHex = 0xFF15803D,
            secondaryColorHex = 0xFFA3E635,
            battingRating = 86,
            bowlingRating = 90,
            fieldingRating = 82,
            players = buildSquad(
                "pak",
                listOf("S. Ayub", "F. Zaman", "B. Azam", "S. Shakeel", "M. Rizwan", "S. Khan", "I. Wasim", "S. Afridi", "N. Shah", "H. Rauf", "A. Ahmed"),
                76, 78
            )
        ),
        CricketTeam(
            id = "team_sa",
            name = "Proteas Emerald",
            shortCode = "RSA",
            primaryColorHex = 0xFF047857,
            secondaryColorHex = 0xFFFBBF24,
            battingRating = 88,
            bowlingRating = 88,
            fieldingRating = 90,
            players = buildSquad(
                "rsa",
                listOf("Q. de Kock", "R. Hendricks", "A. Markram", "H. Klaasen", "D. Miller", "M. Jansen", "K. Maharaj", "K. Rabada", "A. Nortje", "L. Ngidi", "T. Shamsi"),
                77, 77
            )
        ),
        CricketTeam(
            id = "team_nz",
            name = "Kiwi Blackcaps",
            shortCode = "NZL",
            primaryColorHex = 0xFF1F2937,
            secondaryColorHex = 0xFF9CA3AF,
            battingRating = 86,
            bowlingRating = 87,
            fieldingRating = 91,
            players = buildSquad(
                "nzl",
                listOf("D. Conway", "F. Allen", "K. Williamson", "D. Mitchell", "G. Phillips", "R. Ravindra", "M. Santner", "T. Boult", "M. Henry", "L. Ferguson", "I. Sodhi"),
                76, 76
            )
        ),
        CricketTeam(
            id = "team_wi",
            name = "Caribbean Titans",
            shortCode = "WI",
            primaryColorHex = 0xFF881337,
            secondaryColorHex = 0xFFFCD34D,
            battingRating = 87,
            bowlingRating = 82,
            fieldingRating = 85,
            players = buildSquad(
                "wi",
                listOf("B. King", "S. Hope", "N. Pooran", "S. Hetmyer", "R. Powell", "A. Russell", "J. Holder", "A. Joseph", "S. Joseph", "A. Hosein", "G. Motie"),
                77, 72
            )
        ),
        CricketTeam(
            id = "team_sl",
            name = "Lanka Kings",
            shortCode = "SL",
            primaryColorHex = 0xFF1E40AF,
            secondaryColorHex = 0xFFFACC15,
            battingRating = 83,
            bowlingRating = 85,
            fieldingRating = 84,
            players = buildSquad(
                "sl",
                listOf("P. Nissanka", "K. Mendis", "C. Asalanka", "S. Samarawickrama", "K. Perera", "W. Hasaranga", "D. Shanaka", "M. Pathirana", "D. Madushanka", "M. Theekshana", "D. Wellalage"),
                74, 75
            )
        )
    )
}
