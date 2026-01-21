// repository/TeamEloRepository.kt
package com.yourcompany.footballpredictor.repository

import com.yourcompany.footballpredictor.data.AppDatabase
import com.yourcompany.footballpredictor.data.dao.TeamEloDao
import com.yourcompany.footballpredictor.data.entities.TeamEloEntity
import com.yourcompany.footballpredictor.domain.algorithm.EloCalculator
import com.yourcompany.footballpredictor.domain.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 球队ELO评分仓库
 */
@Singleton
class TeamEloRepository @Inject constructor(
    private val database: AppDatabase,
    private val eloCalculator: EloCalculator
) {
    private val teamEloDao: TeamEloDao = database.teamEloDao()

    /**
     * 保存球队ELO评分
     */
    suspend fun saveTeamElo(teamName: String, region: String, eloRating: Double) {
        val entity = TeamEloEntity(
            teamName = teamName,
            eloRating = eloRating,
            region = region,
            matchCount = 0
        )
        teamEloDao.insert(entity)
    }

    /**
     * 更新球队ELO评分
     */
    suspend fun updateTeamElo(teamName: String, newRating: Double) {
        val existing = teamEloDao.getByTeamName(teamName)
        if (existing != null) {
            val updated = existing.copy(
                eloRating = newRating,
                matchCount = existing.matchCount + 1
            )
            teamEloDao.update(updated)
        } else {
            saveTeamElo(teamName, "未知", newRating)
        }
    }

    /**
     * 获取球队ELO评分
     */
    suspend fun getTeamElo(teamName: String): Double {
        val entity = teamEloDao.getTeamElo(teamName)
        return entity?.eloRating ?: 1500.0
    }

    /**
     * 获取多个球队ELO评分
     */
    suspend fun getTeamsElo(teamNames: List<String>): Map<String, Double> {
        val entities = teamNames.mapNotNull { teamName ->
            teamEloDao.getByTeamName(teamName)
        }

        return entities.associate { it.teamName to it.eloRating }
    }

    /**
     * 获取所有球队ELO评分
     */
    fun getAllTeamsByRating(): Flow<List<TeamEloEntity>> {
        return teamEloDao.getAllStream()
    }

    /**
     * 获取区域球队ELO评分
     */
    suspend fun getTeamsByRegion(region: String): List<TeamEloEntity> {
        return teamEloDao.getTeamsByRegion(region)
    }

    /**
     * 获取Top球队
     */
    suspend fun getTopTeams(limit: Int = 20): List<TeamEloEntity> {
        return teamEloDao.getAll().take(limit)
    }

    /**
     * 更新比赛结果并计算ELO
     */
    suspend fun updateMatchResult(
        homeTeam: String,
        awayTeam: String,
        homeGoals: Int,
        awayGoals: Int,
        region: String,
        competitionWeight: Double = 1.0
    ): MatchUpdateResult {
        return try {
            // 获取当前ELO
            val homeRating = getTeamElo(homeTeam)
            val awayRating = getTeamElo(awayTeam)

            // 设置到计算器
            eloCalculator.setTeamRating(homeTeam, homeRating)
            eloCalculator.setTeamRating(awayTeam, awayRating)

            // 创建比赛结果
            val outcome = MatchOutcome(
                homeGoals = homeGoals,
                awayGoals = awayGoals,
                matchResult = when {
                    homeGoals > awayGoals -> MatchResult.HOME_WIN
                    homeGoals < awayGoals -> MatchResult.AWAY_WIN
                    else -> MatchResult.DRAW
                }
            )

            // 更新ELO
            eloCalculator.updateRatings(homeTeam, awayTeam, outcome, competitionWeight)

            // 获取新ELO
            val newHomeRating = eloCalculator.getTeamRating(homeTeam).rating
            val newAwayRating = eloCalculator.getTeamRating(awayTeam).rating

            // 保存新ELO
            updateTeamElo(homeTeam, newHomeRating)
            updateTeamElo(awayTeam, newAwayRating)

            MatchUpdateResult(
                success = true,
                homeTeam = homeTeam,
                awayTeam = awayTeam,
                homeGoals = homeGoals,
                awayGoals = awayGoals,
                oldHomeElo = homeRating,
                oldAwayElo = awayRating,
                newHomeElo = newHomeRating,
                newAwayElo = newAwayRating,
                homeEloChange = newHomeRating - homeRating,
                awayEloChange = newAwayRating - awayRating,
                message = "ELO评分已更新"
            )

        } catch (e: Exception) {
            MatchUpdateResult(
                success = false,
                homeTeam = homeTeam,
                awayTeam = awayTeam,
                homeGoals = homeGoals,
                awayGoals = awayGoals,
                oldHomeElo = 0.0,
                oldAwayElo = 0.0,
                newHomeElo = 0.0,
                newAwayElo = 0.0,
                homeEloChange = 0.0,
                awayEloChange = 0.0,
                message = "更新失败: ${e.message}"
            )
        }
    }

    /**
     * 批量更新比赛结果
     */
    suspend fun batchUpdateMatchResults(
        matches: List<MatchUpdateRequest>
    ): BatchMatchUpdateResult {
        val results = mutableListOf<MatchUpdateResult>()

        matches.forEach { match ->
            val result = updateMatchResult(
                homeTeam = match.homeTeam,
                awayTeam = match.awayTeam,
                homeGoals = match.homeGoals,
                awayGoals = match.awayGoals,
                region = match.region,
                competitionWeight = match.competitionWeight
            )
            results.add(result)
        }

        val successful = results.count { it.success }
        val failed = results.count { !it.success }

        return BatchMatchUpdateResult(
            total = matches.size,
            successful = successful,
            failed = failed,
            successRate = if (matches.isNotEmpty()) successful.toDouble() / matches.size else 0.0,
            results = results
        )
    }

    /**
     * 导入球队数据
     */
    suspend fun importTeamData(teams: List<TeamEloEntity>): ImportResult {
        return try {
            teams.forEach { team ->
                teamEloDao.insert(team)
            }

            ImportResult(
                success = true,
                importedCount = teams.size,
                totalCount = teams.size,
                errors = emptyList()
            )
        } catch (e: Exception) {
            ImportResult(
                success = false,
                importedCount = 0,
                totalCount = teams.size,
                errors = listOf(e.message ?: "导入失败")
            )
        }
    }

    /**
     * 删除球队
     */
    suspend fun deleteTeam(teamName: String): Boolean {
        return try {
            teamEloDao.delete(teamName)
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 清空所有球队数据
     */
    suspend fun deleteAllTeams() {
        teamEloDao.deleteAll()
    }

    /**
     * 获取球队数量
     */
    suspend fun getTeamCount(): Int {
        return teamEloDao.getCount()
    }

    /**
     * 预测比赛
     */
    suspend fun predictMatch(
        homeTeam: String,
        awayTeam: String,
        isNeutralVenue: Boolean = false,
        isImportantMatch: Boolean = false
    ): EloPrediction {
        // 获取ELO评分
        val homeElo = getTeamElo(homeTeam)
        val awayElo = getTeamElo(awayTeam)

        // 设置到计算器
        eloCalculator.setTeamRating(homeTeam, homeElo)
        eloCalculator.setTeamRating(awayTeam, awayElo)

        // 预测
        return eloCalculator.predictMatch(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            isNeutralVenue = isNeutralVenue,
            isImportantMatch = isImportantMatch
        )
    }

    /**
     * 获取ELO分布统计
     */
    suspend fun getEloDistribution(): EloDistribution {
        val allTeams = teamEloDao.getAll()

        val ratings = allTeams.map { it.eloRating }
        val maxRating = ratings.maxOrNull() ?: 1500.0
        val minRating = ratings.minOrNull() ?: 1500.0
        val avgRating = if (ratings.isNotEmpty()) ratings.average() else 1500.0

        // 计算分布
        val buckets = mutableMapOf<String, Int>()
        ratings.forEach { rating ->
            when {
                rating >= 1800 -> buckets["1800+"] = buckets.getOrDefault("1800+", 0) + 1
                rating >= 1700 -> buckets["1700-1799"] = buckets.getOrDefault("1700-1799", 0) + 1
                rating >= 1600 -> buckets["1600-1699"] = buckets.getOrDefault("1600-1699", 0) + 1
                rating >= 1500 -> buckets["1500-1599"] = buckets.getOrDefault("1500-1599", 0) + 1
                rating >= 1400 -> buckets["1400-1499"] = buckets.getOrDefault("1400-1499", 0) + 1
                else -> buckets["<1400"] = buckets.getOrDefault("<1400", 0) + 1
            }
        }

        return EloDistribution(
            totalTeams = allTeams.size,
            maxRating = maxRating,
            minRating = minRating,
            avgRating = avgRating,
            ratingDistribution = buckets,
            topTeams = allTeams.sortedByDescending { it.eloRating }.take(10),
            bottomTeams = allTeams.sortedBy { it.eloRating }.take(10)
        )
    }

    /**
     * 搜索球队
     */
    suspend fun searchTeams(
        query: String,
        minElo: Double? = null,
        maxElo: Double? = null,
        region: String? = null
    ): List<TeamEloEntity> {
        val allTeams = teamEloDao.getAll()

        return allTeams.filter { team ->
            // 查询匹配
            val matchesQuery = query.isBlank() ||
                    team.teamName.contains(query, ignoreCase = true) ||
                    team.region.contains(query, ignoreCase = true)

            // ELO范围匹配
            val matchesEloRange = (minElo == null || team.eloRating >= minElo) &&
                    (maxElo == null || team.eloRating <= maxElo)

            // 区域匹配
            val matchesRegion = region == null || team.region == region

            matchesQuery && matchesEloRange && matchesRegion
        }
    }
}

/**
 * 比赛更新结果
 */
data class MatchUpdateResult(
    val success: Boolean,
    val homeTeam: String,
    val awayTeam: String,
    val homeGoals: Int,
    val awayGoals: Int,
    val oldHomeElo: Double,
    val oldAwayElo: Double,
    val newHomeElo: Double,
    val newAwayElo: Double,
    val homeEloChange: Double,
    val awayEloChange: Double,
    val message: String
)

/**
 * 批量比赛更新结果
 */
data class BatchMatchUpdateResult(
    val total: Int,
    val successful: Int,
    val failed: Int,
    val successRate: Double,
    val results: List<MatchUpdateResult>
)

/**
 * 比赛更新请求
 */
data class MatchUpdateRequest(
    val homeTeam: String,
    val awayTeam: String,
    val homeGoals: Int,
    val awayGoals: Int,
    val region: String,
    val competitionWeight: Double = 1.0
)

/**
 * ELO分布
 */
data class EloDistribution(
    val totalTeams: Int,
    val maxRating: Double,
    val minRating: Double,
    val avgRating: Double,
    val ratingDistribution: Map<String, Int>,
    val topTeams: List<TeamEloEntity>,
    val bottomTeams: List<TeamEloEntity>
)