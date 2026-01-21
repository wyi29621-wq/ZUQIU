// repository/MatchRepository.kt
package com.yourcompany.footballpredictor.repository

import com.yourcompany.footballpredictor.data.AppDatabase
import com.yourcompany.footballpredictor.data.dao.MatchDao
import com.yourcompany.footballpredictor.data.entities.Match
import com.yourcompany.footballpredictor.domain.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 比赛数据仓库
 */
@Singleton
class MatchRepository @Inject constructor(
    private val database: AppDatabase
) {
    private val matchDao: MatchDao = database.matchDao()

    /**
     * 插入比赛
     */
    suspend fun insertMatch(match: Match): Long {
        return matchDao.insert(match)
    }

    /**
     * 批量插入比赛
     */
    suspend fun insertMatches(matches: List<Match>): List<Long> {
        return matches.map { matchDao.insert(it) }
    }

    /**
     * 获取所有比赛
     */
    fun getAllMatches(): Flow<List<Match>> {
        return matchDao.getAllMatches()
    }

    /**
     * 获取分页比赛
     */
    suspend fun getMatchesPaginated(
        page: Int,
        pageSize: Int = 20
    ): PaginatedResult<Match> {
        val allMatches = matchDao.getAllMatches()

        // 这里需要实现分页逻辑
        // 由于Room Flow的限制，需要先获取所有数据
        val matches = allMatches.first() // 注意：这会在IO线程执行

        val startIndex = (page - 1) * pageSize
        val endIndex = minOf(startIndex + pageSize, matches.size)

        return if (startIndex < matches.size) {
            PaginatedResult(
                items = matches.subList(startIndex, endIndex),
                totalItems = matches.size,
                currentPage = page,
                totalPages = (matches.size + pageSize - 1) / pageSize,
                hasNextPage = endIndex < matches.size,
                hasPreviousPage = page > 1
            )
        } else {
            PaginatedResult(
                items = emptyList(),
                totalItems = matches.size,
                currentPage = page,
                totalPages = 0,
                hasNextPage = false,
                hasPreviousPage = page > 1
            )
        }
    }

    /**
     * 根据ID获取比赛
     */
    suspend fun getMatchById(matchId: Long): Match? {
        return matchDao.getMatchById(matchId)
    }

    /**
     * 获取有结果的比赛
     */
    suspend fun getMatchesWithResult(): List<Match> {
        return matchDao.getMatchesWithResult()
    }

    /**
     * 更新比赛结果
     */
    suspend fun updateMatchResult(
        matchId: Long,
        homeGoals: Int,
        awayGoals: Int
    ): Boolean {
        return try {
            val match = getMatchById(matchId)
            match?.let {
                val updatedMatch = it.copy(
                    actualHomeGoals = homeGoals,
                    actualAwayGoals = awayGoals
                )
                updateMatch(updatedMatch)
                true
            } ?: false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 更新比赛
     */
    suspend fun updateMatch(match: Match) {
        matchDao.update(match)
    }

    /**
     * 删除比赛
     */
    suspend fun deleteMatch(match: Match) {
        matchDao.delete(match)
    }

    /**
     * 根据ID删除比赛
     */
    suspend fun deleteMatchById(id: Long) {
        matchDao.deleteById(id)
    }

    /**
     * 清空所有比赛
     */
    suspend fun deleteAllMatches() {
        matchDao.deleteAll()
    }

    /**
     * 获取比赛数量
     */
    suspend fun getMatchCount(): Int {
        return matchDao.getCount()
    }

    /**
     * 搜索比赛
     */
    suspend fun searchMatches(
        query: String,
        region: String? = null,
        dateRange: Pair<Long, Long>? = null
    ): List<Match> {
        // 这里需要扩展MatchDao来支持搜索
        // 暂时返回所有比赛
        return getAllMatches().first()
    }

    /**
     * 获取比赛统计
     */
    suspend fun getMatchStatistics(): MatchStatistics {
        val matches = getAllMatches().first()
        val completedMatches = matches.filter { it.hasResult() }

        val homeWins = completedMatches.count { it.actualHomeGoals!! > it.actualAwayGoals!! }
        val draws = completedMatches.count { it.actualHomeGoals!! == it.actualAwayGoals!! }
        val awayWins = completedMatches.count { it.actualHomeGoals!! < it.actualAwayGoals!! }

        val totalGoals = completedMatches.sumOf { (it.actualHomeGoals!! + it.actualAwayGoals!!) }
        val avgGoals = if (completedMatches.isNotEmpty()) {
            totalGoals.toDouble() / completedMatches.size
        } else 0.0

        return MatchStatistics(
            totalMatches = matches.size,
            completedMatches = completedMatches.size,
            homeWins = homeWins,
            draws = draws,
            awayWins = awayWins,
            totalGoals = totalGoals,
            avgGoals = avgGoals,
            homeWinRate = if (completedMatches.isNotEmpty()) homeWins.toDouble() / completedMatches.size else 0.0,
            drawRate = if (completedMatches.isNotEmpty()) draws.toDouble() / completedMatches.size else 0.0,
            awayWinRate = if (completedMatches.isNotEmpty()) awayWins.toDouble() / completedMatches.size else 0.0
        )
    }

    /**
     * 导入比赛数据
     */
    suspend fun importMatches(
        matches: List<Match>,
        replaceExisting: Boolean = false
    ): ImportResult {
        return try {
            if (replaceExisting) {
                deleteAllMatches()
            }

            val insertedIds = insertMatches(matches)

            ImportResult(
                success = true,
                importedCount = insertedIds.size,
                totalCount = matches.size,
                errors = emptyList()
            )
        } catch (e: Exception) {
            ImportResult(
                success = false,
                importedCount = 0,
                totalCount = matches.size,
                errors = listOf(e.message ?: "导入失败")
            )
        }
    }

    /**
     * 导出比赛数据
     */
    suspend fun exportMatches(): List<Match> {
        return getAllMatches().first()
    }
}

/**
 * 分页结果
 */
data class PaginatedResult<T>(
    val items: List<T>,
    val totalItems: Int,
    val currentPage: Int,
    val totalPages: Int,
    val hasNextPage: Boolean,
    val hasPreviousPage: Boolean
)

/**
 * 比赛统计
 */
data class MatchStatistics(
    val totalMatches: Int,
    val completedMatches: Int,
    val homeWins: Int,
    val draws: Int,
    val awayWins: Int,
    val totalGoals: Int,
    val avgGoals: Double,
    val homeWinRate: Double,
    val drawRate: Double,
    val awayWinRate: Double
)

/**
 * 导入结果
 */
data class ImportResult(
    val success: Boolean,
    val importedCount: Int,
    val totalCount: Int,
    val errors: List<String>
)