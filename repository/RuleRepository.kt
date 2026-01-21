// repository/RuleRepository.kt
package com.yourcompany.footballpredictor.repository

import com.yourcompany.footballpredictor.data.AppDatabase
import com.yourcompany.footballpredictor.data.dao.PredictionRuleDao
import com.yourcompany.footballpredictor.data.entities.PredictionRule
import com.yourcompany.footballpredictor.domain.algorithm.RuleEngine
import com.yourcompany.footballpredictor.domain.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 规则仓库
 */
@Singleton
class RuleRepository @Inject constructor(
    private val database: AppDatabase,
    private val ruleEngine: RuleEngine
) {
    private val ruleDao: PredictionRuleDao = database.predictionRuleDao()
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 插入规则
     */
    suspend fun insertRule(rule: PredictionRule): Long {
        return ruleDao.insert(rule)
    }

    /**
     * 更新规则
     */
    suspend fun updateRule(rule: PredictionRule) {
        ruleDao.update(rule)
    }

    /**
     * 删除规则
     */
    suspend fun deleteRule(rule: PredictionRule) {
        ruleDao.delete(rule)
    }

    /**
     * 获取所有规则
     */
    fun getAllRules(): Flow<List<PredictionRule>> {
        return ruleDao.getAllStream()
    }

    /**
     * 获取所有规则（一次性）
     */
    suspend fun getAllRulesList(): List<PredictionRule> {
        return ruleDao.getAll()
    }

    /**
     * 根据ID获取规则
     */
    suspend fun getRuleById(id: Long): PredictionRule? {
        return ruleDao.getById(id)
    }

    /**
     * 获取区域规则
     */
    suspend fun getRulesByRegion(region: String): List<PredictionRule> {
        return ruleDao.getRulesByRegion(region)
    }

    /**
     * 获取活跃规则
     */
    suspend fun getActiveRulesByRegion(region: String): List<PredictionRule> {
        return ruleDao.getActiveRulesByRegion(region)
    }

    /**
     * 获取所有活跃规则
     */
    suspend fun getAllActiveRules(): List<PredictionRule> {
        val allRules = getAllRulesList()
        return allRules.filter { it.isActive }
    }

    /**
     * 设置规则活跃状态
     */
    suspend fun setRuleActive(id: Long, isActive: Boolean) {
        ruleDao.setActive(id, isActive)
    }

    /**
     * 获取规则数量
     */
    suspend fun getRuleCount(): Int {
        return ruleDao.getCount()
    }

    /**
     * 清空所有规则
     */
    suspend fun deleteAllRules() {
        ruleDao.deleteAll()
    }

    /**
     * 导入规则
     */
    suspend fun importRules(
        rules: List<PredictionRule>,
        replaceExisting: Boolean = false
    ): ImportResult {
        return try {
            if (replaceExisting) {
                deleteAllRules()
            }

            val insertedIds = mutableListOf<Long>()
            rules.forEach { rule ->
                val id = insertRule(rule)
                insertedIds.add(id)
            }

            ImportResult(
                success = true,
                importedCount = insertedIds.size,
                totalCount = rules.size,
                errors = emptyList()
            )
        } catch (e: Exception) {
            ImportResult(
                success = false,
                importedCount = 0,
                totalCount = rules.size,
                errors = listOf(e.message ?: "导入失败")
            )
        }
    }

    /**
     * 导出规则
     */
    suspend fun exportRules(region: String? = null): List<PredictionRule> {
        return if (region != null) {
            getRulesByRegion(region)
        } else {
            getAllRulesList()
        }
    }

    /**
     * 验证规则
     */
    suspend fun validateRule(rule: PredictionRule): ValidationResult {
        return try {
            // 验证JSON格式
            json.decodeFromString<Map<String, Any>>(rule.conditionJson)
            json.decodeFromString<Map<String, Any>>(rule.actionJson)

            ValidationResult(
                isValid = true,
                error = null,
                details = "规则格式正确"
            )
        } catch (e: Exception) {
            ValidationResult(
                isValid = false,
                error = "JSON格式错误: ${e.message}",
                details = "请检查规则条件或动作的JSON格式"
            )
        }
    }

    /**
     * 执行规则
     */
    suspend fun executeRulesForMatch(
        match: com.yourcompany.footballpredictor.data.entities.Match,
        contextData: Map<String, Any> = emptyMap()
    ): RulePrediction {
        // 准备上下文
        val context = RuleEngine.PredictionContext(
            match = match,
            matchData = contextData,
            teamStats = emptyMap(),
            marketData = emptyMap(),
            environment = emptyMap(),
            userPreferences = emptyMap()
        )

        // 获取区域规则
        val regionRules = getActiveRulesByRegion(match.region)

        // 执行规则引擎
        return ruleEngine.executeRules(regionRules, context)
    }

    /**
     * 创建规则模板
     */
    suspend fun createRuleTemplate(
        region: String,
        conditionJson: String,
        actionJson: String,
        description: String,
        priority: Int = 100,
        isActive: Boolean = true
    ): Long {
        val rule = PredictionRule(
            region = region,
            conditionJson = conditionJson,
            actionJson = actionJson,
            description = description,
            isActive = isActive,
            priority = priority
        )

        return insertRule(rule)
    }

    /**
     * 复制规则
     */
    suspend fun duplicateRule(
        originalId: Long,
        newRegion: String? = null,
        newDescription: String? = null
    ): Long {
        val original = getRuleById(originalId) ?: throw IllegalArgumentException("规则不存在")

        val newRule = original.copy(
            id = 0, // 新的ID
            region = newRegion ?: original.region,
            description = newDescription ?: "${original.description} (副本)",
            isActive = false // 默认不激活
        )

        return insertRule(newRule)
    }

    /**
     * 获取规则统计
     */
    suspend fun getRuleStatistics(): RuleStatistics {
        val allRules = getAllRulesList()
        val activeRules = allRules.filter { it.isActive }

        val regionDistribution = allRules.groupBy { it.region }
            .mapValues { it.value.size }

        val priorityDistribution = allRules.groupBy { it.priority }
            .mapValues { it.value.size }

        return RuleStatistics(
            totalRules = allRules.size,
            activeRules = activeRules.size,
            inactiveRules = allRules.size - activeRules.size,
            regionDistribution = regionDistribution,
            priorityDistribution = priorityDistribution,
            averagePriority = if (allRules.isNotEmpty())
                allRules.map { it.priority }.average()
            else 0.0,
            mostCommonRegion = regionDistribution.entries.maxByOrNull { it.value }?.key,
            activationRate = if (allRules.isNotEmpty())
                activeRules.size.toDouble() / allRules.size
            else 0.0
        )
    }

    /**
     * 搜索规则
     */
    suspend fun searchRules(
        query: String,
        region: String? = null,
        isActive: Boolean? = null
    ): List<PredictionRule> {
        val allRules = getAllRulesList()

        return allRules.filter { rule ->
            // 查询匹配
            val matchesQuery = query.isBlank() ||
                    rule.description.contains(query, ignoreCase = true) ||
                    rule.region.contains(query, ignoreCase = true)

            // 区域匹配
            val matchesRegion = region == null || rule.region == region

            // 状态匹配
            val matchesStatus = isActive == null || rule.isActive == isActive

            matchesQuery && matchesRegion && matchesStatus
        }
    }

    /**
     * 批量更新规则状态
     */
    suspend fun batchUpdateRuleStatus(
        ruleIds: List<Long>,
        isActive: Boolean
    ): BatchUpdateResult {
        val updateResults = mutableListOf<UpdateResult>()

        ruleIds.forEach { id ->
            try {
                setRuleActive(id, isActive)
                updateResults.add(UpdateResult(
                    success = true,
                    message = "规则状态已更新",
                    updatedTeams = listOf(id.toString())
                ))
            } catch (e: Exception) {
                updateResults.add(UpdateResult(
                    success = false,
                    message = "更新失败: ${e.message}",
                    updatedTeams = emptyList()
                ))
            }
        }

        val successful = updateResults.count { it.success }
        val failed = updateResults.count { !it.success }

        return BatchUpdateResult(
            total = ruleIds.size,
            successful = successful,
            failed = failed,
            successRate = if (ruleIds.isNotEmpty()) successful.toDouble() / ruleIds.size else 0.0,
            results = updateResults
        )
    }
}

/**
 * 规则统计
 */
data class RuleStatistics(
    val totalRules: Int,
    val activeRules: Int,
    val inactiveRules: Int,
    val regionDistribution: Map<String, Int>,
    val priorityDistribution: Map<Int, Int>,
    val averagePriority: Double,
    val mostCommonRegion: String?,
    val activationRate: Double
)