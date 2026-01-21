// repository/ModelHistoryRepository.kt
package com.yourcompany.footballpredictor.repository

import com.yourcompany.footballpredictor.data.AppDatabase
import com.yourcompany.footballpredictor.data.dao.ModelHistoryDao
import com.yourcompany.footballpredictor.data.entities.ModelHistoryEntity
import com.yourcompany.footballpredictor.domain.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import java.util.*

/**
 * 模型历史仓库
 */
@Singleton
class ModelHistoryRepository @Inject constructor(
    private val database: AppDatabase
) {
    private val dao: ModelHistoryDao = database.modelHistoryDao()

    /**
     * 插入模型历史
     */
    suspend fun insertModelHistory(entity: ModelHistoryEntity): Long {
        return dao.insert(entity)
    }

    /**
     * 更新模型历史
     */
    suspend fun updateModelHistory(entity: ModelHistoryEntity) {
        dao.update(entity)
    }

    /**
     * 删除模型历史
     */
    suspend fun deleteModelHistory(entity: ModelHistoryEntity) {
        dao.delete(entity)
    }

    /**
     * 获取所有模型历史
     */
    fun getAllModelHistory(): Flow<List<ModelHistoryEntity>> {
        return dao.getAll()
    }

    /**
     * 获取活跃模型
     */
    suspend fun getActiveModel(): ModelHistoryEntity? {
        return dao.getActiveModel()
    }

    /**
     * 根据ID获取模型历史
     */
    suspend fun getModelHistoryById(id: Long): ModelHistoryEntity? {
        return dao.getById(id)
    }

    /**
     * 获取最新模型
     */
    suspend fun getLatestModelByName(modelName: String): ModelHistoryEntity? {
        return dao.getLatestModelByName(modelName)
    }

    /**
     * 获取Top模型
     */
    suspend fun getTopModels(limit: Int = 5): List<ModelHistoryEntity> {
        return dao.getTopModels()
    }

    /**
     * 获取模型数量
     */
    suspend fun getModelCount(): Int {
        return dao.getCount()
    }

    /**
     * 停用所有模型
     */
    suspend fun deactivateAllModels() {
        dao.deactivateAll()
    }

    /**
     * 设置模型活跃状态
     */
    suspend fun setModelActive(id: Long, isActive: Boolean) {
        dao.setActive(id, isActive)
    }

    /**
     * 根据ID删除模型历史
     */
    suspend fun deleteModelHistoryById(id: Long) {
        dao.deleteById(id)
    }

    /**
     * 清空所有模型历史
     */
    suspend fun deleteAllModelHistory() {
        dao.deleteAll()
    }

    /**
     * 保存训练历史
     */
    suspend fun saveTrainingHistory(history: TrainingHistoryRecord): String {
        val entity = ModelHistoryEntity(
            modelName = history.config.modelType.name,
            modelType = history.config.modelType.toString(),
            accuracy = history.metrics.accuracy,
            precision = history.metrics.precision,
            recall = history.metrics.recall,
            f1Score = history.metrics.f1Score,
            loss = history.metrics.loss,
            trainingTime = history.metrics.trainingTime,
            samplesUsed = history.samplesUsed,
            configJson = serializeConfig(history.config),
            featureNamesJson = history.featureNames.joinToString(","),
            savedPath = "models/${UUID.randomUUID()}.tflite",
            createdAt = history.trainingTime,
            isActive = true
        )

        // 停用所有模型，激活当前模型
        deactivateAllModels()
        val id = insertModelHistory(entity)

        return entity.id
    }

    /**
     * 获取模型性能趋势
     */
    suspend fun getModelPerformanceTrend(
        modelName: String,
        limit: Int = 10
    ): List<ModelPerformance> {
        val allHistory = getAllModelHistory().first()
        val modelHistory = allHistory
            .filter { it.modelName == modelName }
            .sortedByDescending { it.createdAt }
            .take(limit)

        return modelHistory.map { entity ->
            ModelPerformance(
                modelId = entity.id,
                modelName = entity.modelName,
                accuracy = entity.accuracy,
                precision = entity.precision,
                recall = entity.recall,
                f1Score = entity.f1Score,
                loss = entity.loss,
                trainingTime = entity.trainingTime,
                samplesUsed = entity.samplesUsed,
                createdAt = Date(entity.createdAt),
                isActive = entity.isActive
            )
        }
    }

    /**
     * 获取最佳模型
     */
    suspend fun getBestModel(metric: ModelMetric = ModelMetric.ACCURACY): ModelHistoryEntity? {
        val topModels = getTopModels(10)

        return when (metric) {
            ModelMetric.ACCURACY -> topModels.maxByOrNull { it.accuracy }
            ModelMetric.F1_SCORE -> topModels.maxByOrNull { it.f1Score }
            ModelMetric.PRECISION -> topModels.maxByOrNull { it.precision }
            ModelMetric.RECALL -> topModels.maxByOrNull { it.recall }
            ModelMetric.LOSS -> topModels.minByOrNull { it.loss }
        }
    }

    /**
     * 序列化配置
     */
    private fun serializeConfig(config: TrainingConfig): String {
        return """
            {
                "modelType": "${config.modelType}",
                "epochs": ${config.epochs},
                "batchSize": ${config.batchSize},
                "learningRate": ${config.learningRate},
                "validationSplit": ${config.validationSplit}
            }
        """.trimIndent()
    }
}

/**
 * 模型性能
 */
data class ModelPerformance(
    val modelId: String,
    val modelName: String,
    val accuracy: Float,
    val precision: Float,
    val recall: Float,
    val f1Score: Float,
    val loss: Float,
    val trainingTime: Long,
    val samplesUsed: Int,
    val createdAt: Date,
    val isActive: Boolean
)

/**
 * 模型评估指标
 */
enum class ModelMetric {
    ACCURACY, F1_SCORE, PRECISION, RECALL, LOSS
}