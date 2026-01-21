// repository/TrainingDataRepository.kt
package com.yourcompany.footballpredictor.repository

import com.yourcompany.footballpredictor.data.AppDatabase
import com.yourcompany.footballpredictor.data.dao.TrainingDataDao
import com.yourcompany.footballpredictor.data.entities.TrainingDataEntity
import com.yourcompany.footballpredictor.data.entities.Match
import com.yourcompany.footballpredictor.domain.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 训练数据仓库
 */
@Singleton
class TrainingDataRepository @Inject constructor(
    private val database: AppDatabase
) {
    private val trainingDataDao: TrainingDataDao = database.trainingDataDao()

    /**
     * 插入训练数据
     */
    suspend fun insertTrainingData(trainingData: TrainingDataEntity): Long {
        return trainingDataDao.insert(trainingData)
    }

    /**
     * 批量插入训练数据
     */
    suspend fun insertTrainingDataList(trainingDataList: List<TrainingDataEntity>): List<Long> {
        return trainingDataList.map { trainingDataDao.insert(it) }
    }

    /**
     * 更新训练数据
     */
    suspend fun updateTrainingData(trainingData: TrainingDataEntity) {
        trainingDataDao.update(trainingData)
    }

    /**
     * 删除训练数据
     */
    suspend fun deleteTrainingData(trainingData: TrainingDataEntity) {
        trainingDataDao.delete(trainingData)
    }

    /**
     * 获取所有训练数据
     */
    fun getAllTrainingData(): Flow<List<TrainingDataEntity>> {
        return trainingDataDao.getAll()
    }

    /**
     * 根据区域获取训练数据
     */
    suspend fun getTrainingDataByRegion(region: String): List<TrainingDataEntity> {
        return trainingDataDao.getByRegion(region)
    }

    /**
     * 根据ID获取训练数据
     */
    suspend fun getTrainingDataById(id: Long): TrainingDataEntity? {
        return trainingDataDao.getById(id)
    }

    /**
     * 获取训练数据数量
     */
    suspend fun getTrainingDataCount(): Int {
        return trainingDataDao.getCount()
    }

    /**
     * 根据ID删除训练数据
     */
    suspend fun deleteTrainingDataById(id: Long) {
        trainingDataDao.deleteById(id)
    }

    /**
     * 删除旧数据
     */
    suspend fun deleteOldData(daysToKeep: Int = 365) {
        val cutoffTime = System.currentTimeMillis() - (daysToKeep * 24 * 60 * 60 * 1000L)
        trainingDataDao.deleteOlderThan(cutoffTime)
    }

    /**
     * 清空所有训练数据
     */
    suspend fun deleteAllTrainingData() {
        trainingDataDao.deleteAll()
    }

    /**
     * 获取训练集和验证集
     */
    suspend fun getTrainingAndValidationSets(
        validationSplit: Float = 0.2f
    ): Pair<List<TrainingDataEntity>, List<TrainingDataEntity>> {
        val allData = getAllTrainingData().first()

        // 按时间排序
        val sortedData = allData.sortedBy { it.createdAt }

        // 计算分割点
        val splitIndex = (sortedData.size * (1 - validationSplit)).toInt()

        return Pair(
            sortedData.subList(0, splitIndex),
            sortedData.subList(splitIndex, sortedData.size)
        )
    }

    /**
     * 获取训练集（按时间分割）
     */
    suspend fun getTrainingSet(cutoffTime: Long): List<TrainingDataEntity> {
        return trainingDataDao.getTrainingSet(cutoffTime)
    }

    /**
     * 获取验证集（按时间分割）
     */
    suspend fun getValidationSet(cutoffTime: Long): List<TrainingDataEntity> {
        return trainingDataDao.getValidationSet(cutoffTime)
    }

    /**
     * 获取最新训练数据
     */
    suspend fun getLatestTrainingData(limit: Int = 100): List<TrainingDataEntity> {
        return trainingDataDao.getLatest(limit)
    }

    /**
     * 从比赛创建训练数据
     */
    suspend fun createTrainingDataFromMatch(
        match: Match,
        homeElo: Double,
        awayElo: Double,
        homeStats: com.yourcompany.footballpredictor.data.entities.TeamStatsEntity?,
        awayStats: com.yourcompany.footballpredictor.data.entities.TeamStatsEntity?,
        region: String = match.region
    ): TrainingDataEntity? {
        // 检查比赛是否有结果
        if (match.actualHomeGoals == null || match.actualAwayGoals == null) {
            return null
        }

        // 确定结果
        val result = when {
            match.actualHomeGoals!! > match.actualAwayGoals!! -> "HOME_WIN"
            match.actualHomeGoals!! < match.actualAwayGoals!! -> "AWAY_WIN"
            else -> "DRAW"
        }

        // 计算状态分数
        val homeFormScore = homeStats?.form?.let { form ->
            form.takeLast(5).count { it == 'W' }.toDouble() / 5
        } ?: 0.5

        val awayFormScore = awayStats?.form?.let { form ->
            form.takeLast(5).count { it == 'W' }.toDouble() / 5
        } ?: 0.5

        // 计算平均进球
        val homeGoalsAvg = homeStats?.let {
            if (it.matchesPlayed > 0) it.goalsScored.toDouble() / it.matchesPlayed else 1.5
        } ?: 1.5

        val awayGoalsAvg = awayStats?.let {
            if (it.matchesPlayed > 0) it.goalsScored.toDouble() / it.matchesPlayed else 1.2
        } ?: 1.2

        val homeConcededAvg = homeStats?.let {
            if (it.matchesPlayed > 0) it.goalsConceded.toDouble() / it.matchesPlayed else 1.2
        } ?: 1.2

        val awayConcededAvg = awayStats?.let {
            if (it.matchesPlayed > 0) it.goalsConceded.toDouble() / it.matchesPlayed else 1.5
        } ?: 1.5

        // 创建训练数据
        return TrainingDataEntity(
            homeTeam = match.homeTeam,
            awayTeam = match.awayTeam,
            region = region,
            homeElo = homeElo,
            awayElo = awayElo,
            initialHandicap = match.ahInitialHandicap,
            initialHomeWater = match.ahInitialHomePrice,
            initialAwayWater = match.ahInitialAwayPrice,
            liveHandicap = match.ahLiveHandicap,
            liveHomeWater = match.ahLiveHomePrice,
            liveAwayWater = match.ahLiveAwayPrice,
            homeFormLast5 = homeFormScore.toInt(),
            awayFormLast5 = awayFormScore.toInt(),
            homeGoalsAvg = homeGoalsAvg,
            awayGoalsAvg = awayGoalsAvg,
            homeConcededAvg = homeConcededAvg,
            awayConcededAvg = awayConcededAvg,
            isWeekend = isWeekend(match),
            isDerby = isDerbyMatch(match.homeTeam, match.awayTeam),
            importance = calculateImportance(match.region, homeElo, awayElo),
            regionCode = regionToCode(region),
            result = result,
            homeGoals = match.actualHomeGoals!!,
            awayGoals = match.actualAwayGoals!!,
            createdAt = System.currentTimeMillis()
        )
    }

    /**
     * 批量从比赛创建训练数据
     */
    suspend fun batchCreateTrainingDataFromMatches(
        matches: List<Match>,
        teamEloMap: Map<String, Double>,
        teamStatsMap: Map<String, com.yourcompany.footballpredictor.data.entities.TeamStatsEntity>,
        region: String? = null
    ): BatchCreationResult {
        val createdData = mutableListOf<TrainingDataEntity>()
        val errors = mutableListOf<String>()

        matches.forEach { match ->
            try {
                val homeElo = teamEloMap[match.homeTeam] ?: 1500.0
                val awayElo = teamEloMap[match.awayTeam] ?: 1500.0

                val homeStats = teamStatsMap[match.homeTeam]
                val awayStats = teamStatsMap[match.awayTeam]

                val dataRegion = region ?: match.region

                val trainingData = createTrainingDataFromMatch(
                    match = match,
                    homeElo = homeElo,
                    awayElo = awayElo,
                    homeStats = homeStats,
                    awayStats = awayStats,
                    region = dataRegion
                )

                trainingData?.let { createdData.add(it) }
            } catch (e: Exception) {
                errors.add("比赛 ${match.homeTeam} vs ${match.awayTeam}: ${e.message}")
            }
        }

        // 插入数据库
        val insertedIds = if (createdData.isNotEmpty()) {
            insertTrainingDataList(createdData)
        } else {
            emptyList()
        }

        return BatchCreationResult(
            totalMatches = matches.size,
            createdData = createdData.size,
            insertedData = insertedIds.size,
            errors = errors,
            successRate = if (matches.isNotEmpty()) createdData.size.toDouble() / matches.size else 0.0
        )
    }

    /**
     * 获取训练数据统计
     */
    suspend fun getTrainingDataStatistics(): TrainingDataStatistics {
        val allData = getAllTrainingData().first()

        val totalCount = allData.size
        val byRegion = allData.groupBy { it.region }
            .mapValues { it.value.size }

        val resultDistribution = allData.groupBy { it.result }
            .mapValues { it.value.size }

        val avgHomeGoals = if (allData.isNotEmpty()) {
            allData.sumOf { it.homeGoals } / allData.size.toDouble()
        } else 0.0

        val avgAwayGoals = if (allData.isNotEmpty()) {
            allData.sumOf { it.awayGoals } / allData.size.toDouble()
        } else 0.0

        val avgTotalGoals = avgHomeGoals + avgAwayGoals

        // 数据新鲜度
        val now = System.currentTimeMillis()
        val dataAges = allData.map { now - it.createdAt }
        val avgDataAge = if (dataAges.isNotEmpty()) dataAges.average() else 0.0

        return TrainingDataStatistics(
            totalCount = totalCount,
            byRegion = byRegion,
            resultDistribution = resultDistribution,
            avgHomeGoals = avgHomeGoals,
            avgAwayGoals = avgAwayGoals,
            avgTotalGoals = avgTotalGoals,
            avgDataAge = avgDataAge,
            oldestData = allData.minByOrNull { it.createdAt }?.createdAt,
            newestData = allData.maxByOrNull { it.createdAt }?.createdAt
        )
    }

    /**
     * 导出训练数据
     */
    suspend fun exportTrainingData(region: String? = null): List<TrainingDataEntity> {
        return if (region != null) {
            getTrainingDataByRegion(region)
        } else {
            getAllTrainingData().first()
        }
    }

    /**
     * 导入训练数据
     */
    suspend fun importTrainingData(
        trainingDataList: List<TrainingDataEntity>,
        replaceExisting: Boolean = false
    ): ImportResult {
        return try {
            if (replaceExisting) {
                deleteAllTrainingData()
            }

            val insertedIds = insertTrainingDataList(trainingDataList)

            ImportResult(
                success = true,
                importedCount = insertedIds.size,
                totalCount = trainingDataList.size,
                errors = emptyList()
            )
        } catch (e: Exception) {
            ImportResult(
                success = false,
                importedCount = 0,
                totalCount = trainingDataList.size,
                errors = listOf(e.message ?: "导入失败")
            )
        }
    }

    /**
     * 获取数据质量报告
     */
    suspend fun getDataQualityReport(): DataQualityReport {
        val allData = getAllTrainingData().first()

        val missingFields = allData.count { data ->
            data.homeTeam.isBlank() || data.awayTeam.isBlank() || data.result.isBlank()
        }

        val invalidScores = allData.count { data ->
            data.homeGoals < 0 || data.awayGoals < 0 ||
                    data.homeGoals > 20 || data.awayGoals > 20
        }

        val invalidProbabilities = allData.count { data ->
            data.initialHomeWater <= 0 || data.initialAwayWater <= 0 ||
                    data.liveHomeWater <= 0 || data.liveAwayWater <= 0
        }

        val totalFields = allData.size * 26 // 26个字段
        val validFields = totalFields - (missingFields + invalidScores + invalidProbabilities)

        return DataQualityReport(
            totalRecords = allData.size,
            missingFields = missingFields,
            invalidScores = invalidScores,
            invalidProbabilities = invalidProbabilities,
            validFields = validFields,
            totalFields = totalFields,
            completeness = if (totalFields > 0) validFields.toDouble() / totalFields else 0.0,
            recommendations = buildRecommendations(missingFields, invalidScores, invalidProbabilities, allData.size)
        )
    }

    // === 工具函数 ===

    private fun isWeekend(match: Match): Boolean {
        // 这里应该根据比赛日期判断
        // 暂时返回false
        return false
    }

    private fun isDerbyMatch(homeTeam: String, awayTeam: String): Boolean {
        val derbyKeywords = listOf("德比", "同城", "国家德比", "经典对决")
        return derbyKeywords.any { keyword ->
            homeTeam.contains(keyword) || awayTeam.contains(keyword)
        }
    }

    private fun calculateImportance(region: String, homeElo: Double, awayElo: Double): Double {
        val regionImportance = when (region) {
            "欧洲" -> 0.9
            "南美洲" -> 0.8
            "亚洲" -> 0.7
            "中北美" -> 0.6
            "非洲" -> 0.5
            else -> 0.5
        }

        val teamQuality = (homeElo + awayElo) / 3000.0
        return (regionImportance * 0.6 + teamQuality * 0.4)
    }

    private fun regionToCode(region: String): Int {
        return when (region) {
            "亚洲" -> 1
            "欧洲" -> 2
            "非洲" -> 3
            "中北美及南美洲" -> 4
            else -> 0
        }
    }

    private fun buildRecommendations(
        missingFields: Int,
        invalidScores: Int,
        invalidProbabilities: Int,
        totalRecords: Int
    ): List<String> {
        val recommendations = mutableListOf<String>()

        if (missingFields > 0) {
            recommendations.add("有 $missingFields 条记录缺少必要字段，建议补充")
        }

        if (invalidScores > 0) {
            recommendations.add("有 $invalidScores 条记录的比分异常，建议检查")
        }

        if (invalidProbabilities > 0) {
            recommendations.add("有 $invalidProbabilities 条记录的概率值异常，建议检查")
        }

        if (totalRecords < 100) {
            recommendations.add("训练数据不足，建议收集更多比赛数据")
        }

        return recommendations
    }
}

/**
 * 批量创建结果
 */
data class BatchCreationResult(
    val totalMatches: Int,
    val createdData: Int,
    val insertedData: Int,
    val errors: List<String>,
    val successRate: Double
)

/**
 * 训练数据统计
 */
data class TrainingDataStatistics(
    val totalCount: Int,
    val byRegion: Map<String, Int>,
    val resultDistribution: Map<String, Int>,
    val avgHomeGoals: Double,
    val avgAwayGoals: Double,
    val avgTotalGoals: Double,
    val avgDataAge: Double,
    val oldestData: Long?,
    val newestData: Long?
)

/**
 * 数据质量报告
 */
data class DataQualityReport(
    val totalRecords: Int,
    val missingFields: Int,
    val invalidScores: Int,
    val invalidProbabilities: Int,
    val validFields: Int,
    val totalFields: Int,
    val completeness: Double,
    val recommendations: List<String>
)