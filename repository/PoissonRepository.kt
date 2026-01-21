// repository/PoissonRepository.kt
package com.yourcompany.footballpredictor.repository

import com.yourcompany.footballpredictor.data.AppDatabase
import com.yourcompany.footballpredictor.data.dao.TeamStatsDao
import com.yourcompany.footballpredictor.data.entities.TeamStatsEntity
import com.yourcompany.footballpredictor.domain.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 泊松预测仓库
 */
@Singleton
class PoissonRepository @Inject constructor(
    private val database: AppDatabase
) {
    private val teamStatsDao: TeamStatsDao = database.teamStatsDao()

    /**
     * 获取球队统计数据
     */
    suspend fun getTeamStats(teamName: String): TeamHistoricalStats? {
        val stats = teamStatsDao.getTeamStats(teamName)
        return stats?.toDomainModel()
    }

    /**
     * 获取多个球队统计数据
     */
    suspend fun getTeamsStats(teamNames: List<String>): Map<String, TeamHistoricalStats> {
        val stats = teamStatsDao.getTeamsByName(teamNames)
        return stats.associate { it.teamName to it.toDomainModel() }
    }

    /**
     * 获取区域球队统计数据
     */
    suspend fun getTeamsStatsByRegion(region: String): List<TeamHistoricalStats> {
        val stats = teamStatsDao.getTeamsByRegion(region)
        return stats.map { it.toDomainModel() }
    }

    /**
     * 获取所有球队统计数据
     */
    fun getAllTeamStats(): Flow<List<TeamHistoricalStats>> {
        return teamStatsDao.getAllTeamsStream().map { list ->
            list.map { it.toDomainModel() }
        }
    }

    /**
     * 更新比赛结果
     */
    suspend fun updateMatchResult(
        homeTeam: String,
        awayTeam: String,
        homeGoals: Int,
        awayGoals: Int,
        isHomeGameForHome: Boolean = true,
        additionalStats: Map<String, Any> = emptyMap()
    ): UpdateResult {
        return try {
            // 获取现有统计
            val homeStats = teamStatsDao.getTeamStats(homeTeam) ?: createDefaultTeamStats(homeTeam)
            val awayStats = teamStatsDao.getTeamStats(awayTeam) ?: createDefaultTeamStats(awayTeam)

            // 更新统计
            val updatedHomeStats = updateTeamStats(
                homeStats,
                homeGoals,
                awayGoals,
                isHomeGameForHome,
                true,
                additionalStats
            )

            val updatedAwayStats = updateTeamStats(
                awayStats,
                awayGoals,
                homeGoals,
                !isHomeGameForHome,
                false,
                additionalStats
            )

            // 保存更新
            teamStatsDao.update(updatedHomeStats)
            teamStatsDao.update(updatedAwayStats)

            UpdateResult(
                success = true,
                message = "比赛结果已更新",
                updatedTeams = listOf(homeTeam, awayTeam)
            )

        } catch (e: Exception) {
            UpdateResult(
                success = false,
                message = "更新失败: ${e.message}",
                updatedTeams = emptyList()
            )
        }
    }

    /**
     * 批量更新比赛结果
     */
    suspend fun batchUpdateMatchResults(
        results: List<MatchResultUpdate>
    ): BatchUpdateResult {
        val updateResults = mutableListOf<UpdateResult>()

        results.forEach { result ->
            val updateResult = updateMatchResult(
                homeTeam = result.homeTeam,
                awayTeam = result.awayTeam,
                homeGoals = result.homeGoals,
                awayGoals = result.awayGoals,
                isHomeGameForHome = result.isHomeGameForHome,
                additionalStats = result.additionalStats
            )
            updateResults.add(updateResult)
        }

        val successful = updateResults.count { it.success }
        val failed = updateResults.count { !it.success }

        return BatchUpdateResult(
            total = results.size,
            successful = successful,
            failed = failed,
            successRate = if (results.isNotEmpty()) successful.toDouble() / results.size else 0.0,
            results = updateResults
        )
    }

    /**
     * 创建默认球队统计
     */
    private fun createDefaultTeamStats(teamName: String): TeamStatsEntity {
        return TeamStatsEntity(
            teamName = teamName,
            region = "未知",
            matchesPlayed = 0,
            wins = 0,
            draws = 0,
            losses = 0,
            goalsScored = 0,
            goalsConceded = 0,
            homeMatchesPlayed = 0,
            homeWins = 0,
            awayMatchesPlayed = 0,
            awayWins = 0,
            form = "",
            lastUpdated = System.currentTimeMillis(),
            season = getCurrentSeason()
        )
    }

    /**
     * 更新球队统计
     */
    private fun updateTeamStats(
        stats: TeamStatsEntity,
        goalsFor: Int,
        goalsAgainst: Int,
        isHomeGame: Boolean,
        isHomeTeam: Boolean,
        additionalStats: Map<String, Any>
    ): TeamStatsEntity {
        val isWin = goalsFor > goalsAgainst
        val isDraw = goalsFor == goalsAgainst

        // 获取附加统计
        val cornersFor = (additionalStats["${if (isHomeTeam) "home" else "away"}_corners"] as? Int) ?: 0
        val cornersAgainst = (additionalStats["${if (isHomeTeam) "away" else "home"}_corners"] as? Int) ?: 0
        val yellowCards = (additionalStats["${if (isHomeTeam) "home" else "away"}_yellow_cards"] as? Int) ?: 0
        val redCards = (additionalStats["${if (isHomeTeam) "home" else "away"}_red_cards"] as? Int) ?: 0

        return stats.copy(
            matchesPlayed = stats.matchesPlayed + 1,
            wins = stats.wins + if (isWin) 1 else 0,
            draws = stats.draws + if (isDraw) 1 else 0,
            losses = stats.losses + if (!isWin && !isDraw) 1 else 0,
            goalsScored = stats.goalsScored + goalsFor,
            goalsConceded = stats.goalsConceded + goalsAgainst,
            homeMatchesPlayed = stats.homeMatchesPlayed + if (isHomeGame) 1 else 0,
            homeWins = stats.homeWins + if (isHomeGame && isWin) 1 else 0,
            awayMatchesPlayed = stats.awayMatchesPlayed + if (!isHomeGame) 1 else 0,
            awayWins = stats.awayWins + if (!isHomeGame && isWin) 1 else 0,
            form = updateForm(stats.form, isWin, isDraw),
            lastUpdated = System.currentTimeMillis()
        )
    }

    /**
     * 更新状态
     */
    private fun updateForm(currentForm: String, isWin: Boolean, isDraw: Boolean): String {
        val result = when {
            isWin -> "W"
            isDraw -> "D"
            else -> "L"
        }
        val newForm = (currentForm + result).takeLast(5)
        return newForm
    }

    /**
     * 计算联赛统计
     */
    suspend fun calculateLeagueStats(region: String): LeagueStats? {
        val teams = getTeamsStatsByRegion(region)
        if (teams.isEmpty()) return null

        val totalMatches = teams.sumOf { it.matchesPlayed }
        val totalGoals = teams.sumOf { it.avgGoalsFor * it.matchesPlayed + it.avgGoalsAgainst * it.matchesPlayed }

        // 计算各种概率
        val homeWins = teams.sumOf { it.homeStats.winRate * it.homeStats.matches }
        val draws = teams.sumOf {
            (it.homeStats.drawRate * it.homeStats.matches + it.awayStats.drawRate * it.awayStats.matches) / 2
        }

        val avgGoalsPerGame = if (totalMatches > 0) totalGoals / (totalMatches * 2) else 2.5
        val homeWinRate = if (totalMatches > 0) homeWins / totalMatches else 0.45
        val drawRate = if (totalMatches > 0) draws / totalMatches else 0.25
        val awayWinRate = 1.0 - homeWinRate - drawRate

        // 估算其他统计
        val avgCorners = 10.0
        val avgYellowCards = 3.5
        val avgRedCards = 0.25
        val bttsRate = 0.52
        val over25Rate = 0.55
        val cleanSheetRate = 0.35

        return LeagueStats(
            name = "$region 联赛",
            avgGoalsPerGame = avgGoalsPerGame,
            avgHomeGoals = avgGoalsPerGame * 1.2,
            avgAwayGoals = avgGoalsPerGame * 0.8,
            avgCornersPerGame = avgCorners,
            avgYellowCardsPerGame = avgYellowCards,
            avgRedCardsPerGame = avgRedCards,
            drawRate = drawRate,
            over25Rate = over25Rate,
            bttsRate = bttsRate,
            cleanSheetRate = cleanSheetRate
        )
    }

    /**
     * 获取当前赛季
     */
    private fun getCurrentSeason(): String {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        return "$year-${year + 1}"
    }

    /**
     * 获取球队最近状态
     */
    suspend fun getTeamRecentForm(teamName: String, matchCount: Int = 5): RecentForm {
        val stats = getTeamStats(teamName)
        val form = stats?.recentForm?.takeLast(matchCount) ?: emptyList()

        val wins = form.count { it == MatchResult.HOME_WIN || it == MatchResult.AWAY_WIN }
        val draws = form.count { it == MatchResult.DRAW }
        val losses = form.count {
            (it == MatchResult.HOME_WIN && !stats.homeStats.winRate) ||
                    (it == MatchResult.AWAY_WIN && !stats.awayStats.winRate)
        }

        return RecentForm(
            teamName = teamName,
            matches = form.size,
            wins = wins,
            draws = draws,
            losses = losses,
            winRate = if (form.isNotEmpty()) wins.toDouble() / form.size else 0.0,
            formString = form.joinToString("") {
                when (it) {
                    MatchResult.HOME_WIN, MatchResult.AWAY_WIN -> "W"
                    MatchResult.DRAW -> "D"
                    else -> "L"
                }
            }
        )
    }

    /**
     * 搜索球队
     */
    suspend fun searchTeams(query: String, limit: Int = 20): List<TeamSearchResult> {
        val results = teamStatsDao.searchTeams(query)
        return results.take(limit).map { stats ->
            TeamSearchResult(
                teamName = stats.teamName,
                region = stats.region,
                matchesPlayed = stats.matchesPlayed,
                winRate = if (stats.matchesPlayed > 0)
                    stats.wins.toDouble() / stats.matchesPlayed
                else 0.0,
                avgGoalsFor = if (stats.matchesPlayed > 0)
                    stats.goalsScored.toDouble() / stats.matchesPlayed
                else 0.0,
                avgGoalsAgainst = if (stats.matchesPlayed > 0)
                    stats.goalsConceded.toDouble() / stats.matchesPlayed
                else 0.0,
                form = stats.form
            )
        }
    }
}

/**
 * 更新结果
 */
data class UpdateResult(
    val success: Boolean,
    val message: String,
    val updatedTeams: List<String>
)

/**
 * 批量更新结果
 */
data class BatchUpdateResult(
    val total: Int,
    val successful: Int,
    val failed: Int,
    val successRate: Double,
    val results: List<UpdateResult>
)

/**
 * 比赛结果更新
 */
data class MatchResultUpdate(
    val homeTeam: String,
    val awayTeam: String,
    val homeGoals: Int,
    val awayGoals: Int,
    val isHomeGameForHome: Boolean = true,
    val additionalStats: Map<String, Any> = emptyMap()
)

/**
 * 最近状态
 */
data class RecentForm(
    val teamName: String,
    val matches: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val winRate: Double,
    val formString: String
)

/**
 * 球队搜索结果
 */
data class TeamSearchResult(
    val teamName: String,
    val region: String,
    val matchesPlayed: Int,
    val winRate: Double,
    val avgGoalsFor: Double,
    val avgGoalsAgainst: Double,
    val form: String
)

/**
 * 扩展函数：转换到领域模型
 */
private fun TeamStatsEntity.toDomainModel(): TeamHistoricalStats {
    return TeamHistoricalStats(
        teamName = teamName,
        matchesPlayed = matchesPlayed,
        avgGoalsFor = if (matchesPlayed > 0) goalsScored.toDouble() / matchesPlayed else 0.0,
        avgGoalsAgainst = if (matchesPlayed > 0) goalsConceded.toDouble() / matchesPlayed else 0.0,
        avgCornersFor = 0.0, // 需要额外存储
        avgCornersAgainst = 0.0,
        avgYellowCards = 0.0,
        avgRedCards = 0.0,
        homeStats = VenueStats(
            matches = homeMatchesPlayed,
            avgGoalsFor = if (homeMatchesPlayed > 0) (goalsScored * 0.6) / homeMatchesPlayed else 0.0,
            avgGoalsAgainst = if (homeMatchesPlayed > 0) (goalsConceded * 0.4) / homeMatchesPlayed else 0.0,
            avgCornersFor = 0.0,
            avgCornersAgainst = 0.0,
            winRate = if (homeMatchesPlayed > 0) homeWins.toDouble() / homeMatchesPlayed else 0.0,
            drawRate = if (homeMatchesPlayed > 0) draws.toDouble() / (homeMatchesPlayed * 2) else 0.0,
            loseRate = if (homeMatchesPlayed > 0)
                (homeMatchesPlayed - homeWins - draws).toDouble() / homeMatchesPlayed
            else 0.0
        ),
        awayStats = VenueStats(
            matches = awayMatchesPlayed,
            avgGoalsFor = if (awayMatchesPlayed > 0) (goalsScored * 0.4) / awayMatchesPlayed else 0.0,
            avgGoalsAgainst = if (awayMatchesPlayed > 0) (goalsConceded * 0.6) / awayMatchesPlayed else 0.0,
            avgCornersFor = 0.0,
            avgCornersAgainst = 0.0,
            winRate = if (awayMatchesPlayed > 0) awayWins.toDouble() / awayMatchesPlayed else 0.0,
            drawRate = if (awayMatchesPlayed > 0) draws.toDouble() / (awayMatchesPlayed * 2) else 0.0,
            loseRate = if (awayMatchesPlayed > 0)
                (awayMatchesPlayed - awayWins - draws).toDouble() / awayMatchesPlayed
            else 0.0
        ),
        recentForm = form.map {
            when (it) {
                'W' -> MatchResult.HOME_WIN
                'D' -> MatchResult.DRAW
                'L' -> MatchResult.AWAY_WIN
                else -> MatchResult.DRAW
            }
        }
    )
}