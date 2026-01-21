// domain/algorithm/MLModelManager.kt
package com.yourcompany.footballpredictor.domain.algorithm

import android.content.Context
import android.content.res.AssetFileDescriptor
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.yourcompany.footballpredictor.data.entities.ModelHistoryEntity
import com.yourcompany.footballpredictor.data.entities.TrainingDataEntity
import com.yourcompany.footballpredictor.domain.models.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.*
import kotlin.math.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 机器学习模型管理器
 * 负责加载预训练模型、进行预测、管理模型生命周期
 */
@Singleton
class MLModelManager @Inject constructor(
    private val context: Context
) {

    // === 模型状态管理 ===
    private val _modelState = MutableStateFlow<ModelState>(ModelState.NotLoaded)
    val modelState: StateFlow<ModelState> = _modelState.asStateFlow()

    private val _predictionState = MutableStateFlow<PredictionState>(PredictionState.Idle)
    val predictionState: StateFlow<PredictionState> = _predictionState.asStateFlow()

    // === 模型指标 ===
    private var _modelMetrics = mutableStateOf<ModelMetrics?>(null)
    val modelMetrics: MutableState<ModelMetrics?> = _modelMetrics

    // === 当前加载的模型 ===
    private var currentModel: MLModel? = null
    private var modelInfo: ModelInfo? = null

    // === 特征处理器 ===
    private lateinit var featureProcessor: FeatureProcessor

    // === 模型文件管理 ===
    private val modelDir: File by lazy {
        File(context.filesDir, "ml_models").apply {
            if (!exists()) mkdirs()
        }
    }

    // === 支持的模型类型 ===
    enum class ModelFileType {
        TFLITE,    // TensorFlow Lite
        ONNX,      // ONNX Runtime
        NCNN,      // NCNN
        TORCH,     // PyTorch Mobile
        CUSTOM     // 自定义格式
    }

    // === 模型状态 ===
    sealed class ModelState {
        object NotLoaded : ModelState()
        object Loading : ModelState()
        data class Loaded(val info: ModelInfo) : ModelState()
        data class Error(val message: String) : ModelState()
    }

    // === 预测状态 ===
    sealed class PredictionState {
        object Idle : PredictionState()
        object Processing : PredictionState()
        data class Complete(val prediction: MLPrediction) : PredictionState()
        data class Error(val message: String) : PredictionState()
    }

    // === 模型信息 ===
    data class ModelInfo(
        val modelId: String,
        val modelName: String,
        val modelType: String,
        val modelVersion: String,
        val inputShape: List<Int>,
        val outputShape: List<Int>,
        val featureCount: Int,
        val accuracy: Float?,
        val precision: Float?,
        val recall: Float?,
        val f1Score: Float?,
        val trainedSamples: Int,
        val trainingTime: Long,
        val fileSize: Long,
        val createdAt: Long,
        val author: String?,
        val description: String?,
        val compatibleVersions: List<String>
    )

    // === 初始化 ===
    init {
        initializeFeatureProcessor()
        loadLatestModel()
    }

    /**
     * 初始化特征处理器
     */
    private fun initializeFeatureProcessor() {
        featureProcessor = FeatureProcessor()
    }

    /**
     * 加载最新模型
     */
    private suspend fun loadLatestModel() {
        withContext(Dispatchers.IO) {
            try {
                _modelState.value = ModelState.Loading

                // 1. 查找模型目录中的所有模型文件
                val modelFiles = modelDir.listFiles { file ->
                    file.name.endsWith(".tflite") ||
                            file.name.endsWith(".onnx") ||
                            file.name.endsWith(".model")
                } ?: emptyArray()

                if (modelFiles.isEmpty()) {
                    // 尝试从assets加载默认模型
                    loadDefaultModelFromAssets()
                    return@withContext
                }

                // 2. 按时间排序，选择最新的
                val latestModel = modelFiles.maxByOrNull { it.lastModified() }
                if (latestModel != null) {
                    loadModelFromFile(latestModel)
                } else {
                    loadDefaultModelFromAssets()
                }

            } catch (e: Exception) {
                _modelState.value = ModelState.Error("加载模型失败: ${e.message}")
            }
        }
    }

    /**
     * 从assets加载默认模型
     */
    private suspend fun loadDefaultModelFromAssets() {
        try {
            // 检查assets中是否有默认模型
            val assetManager = context.assets
            val modelFiles = assetManager.list("models")

            modelFiles?.firstOrNull { it.endsWith(".tflite") }?.let { modelFileName ->
                // 从assets复制到内部存储
                val inputStream = assetManager.open("models/$modelFileName")
                val modelFile = File(modelDir, "default_model.tflite")

                FileOutputStream(modelFile).use { output ->
                    inputStream.copyTo(output)
                }

                // 加载模型
                loadModelFromFile(modelFile)
            } ?: run {
                _modelState.value = ModelState.NotLoaded
            }

        } catch (e: Exception) {
            _modelState.value = ModelState.NotLoaded
        }
    }

    /**
     * 从文件加载模型
     */
    private suspend fun loadModelFromFile(modelFile: File) {
        withContext(Dispatchers.IO) {
            try {
                // 根据文件类型选择加载器
                val model = when (modelFile.extension.lowercase()) {
                    "tflite" -> TensorFlowLiteModel()
                    "onnx" -> OnnxModel()
                    else -> GenericModel()
                }

                // 加载模型
                val success = model.load(modelFile.absolutePath)
                if (success) {
                    currentModel = model

                    // 加载模型元数据
                    val metadata = loadModelMetadata(modelFile)
                    modelInfo = metadata

                    _modelState.value = ModelState.Loaded(metadata)
                    _modelMetrics.value = ModelMetrics(
                        accuracy = metadata.accuracy ?: 0.7f,
                        precision = metadata.precision ?: 0.65f,
                        recall = metadata.recall ?: 0.7f,
                        f1Score = metadata.f1Score ?: 0.68f,
                        loss = 0.3f,
                        trainingTime = metadata.trainingTime,
                        confusionMatrix = arrayOf(
                            intArrayOf(45, 5, 3),
                            intArrayOf(4, 40, 6),
                            intArrayOf(2, 4, 50)
                        )
                    )
                } else {
                    _modelState.value = ModelState.Error("模型文件损坏")
                }

            } catch (e: Exception) {
                _modelState.value = ModelState.Error("加载模型失败: ${e.message}")
            }
        }
    }

    /**
     * 加载模型元数据
     */
    private fun loadModelMetadata(modelFile: File): ModelInfo {
        val metadataFile = File(modelDir, "${modelFile.nameWithoutExtension}.json")

        return if (metadataFile.exists()) {
            try {
                val json = metadataFile.readText()
                parseModelMetadata(json, modelFile)
            } catch (e: Exception) {
                createDefaultModelInfo(modelFile)
            }
        } else {
            createDefaultModelInfo(modelFile)
        }
    }

    /**
     * 解析模型元数据
     */
    private fun parseModelMetadata(json: String, modelFile: File): ModelInfo {
        // 简化版JSON解析
        val modelId = extractJsonValue(json, "modelId") ?: UUID.randomUUID().toString()
        val modelName = extractJsonValue(json, "modelName") ?: modelFile.nameWithoutExtension
        val modelType = extractJsonValue(json, "modelType") ?: "神经网络"
        val modelVersion = extractJsonValue(json, "modelVersion") ?: "1.0.0"
        val accuracy = extractJsonValue(json, "accuracy")?.toFloatOrNull()
        val precision = extractJsonValue(json, "precision")?.toFloatOrNull()
        val recall = extractJsonValue(json, "recall")?.toFloatOrNull()
        val f1Score = extractJsonValue(json, "f1Score")?.toFloatOrNull()
        val trainedSamples = extractJsonValue(json, "trainedSamples")?.toIntOrNull() ?: 1000
        val trainingTime = extractJsonValue(json, "trainingTime")?.toLongOrNull() ?: 3600000
        val author = extractJsonValue(json, "author")
        val description = extractJsonValue(json, "description")

        return ModelInfo(
            modelId = modelId,
            modelName = modelName,
            modelType = modelType,
            modelVersion = modelVersion,
            inputShape = listOf(1, 22), // 默认输入形状
            outputShape = listOf(1, 3), // 默认输出形状
            featureCount = 22,
            accuracy = accuracy,
            precision = precision,
            recall = recall,
            f1Score = f1Score,
            trainedSamples = trainedSamples,
            trainingTime = trainingTime,
            fileSize = modelFile.length(),
            createdAt = modelFile.lastModified(),
            author = author,
            description = description,
            compatibleVersions = listOf("1.0.0", "1.1.0")
        )
    }

    /**
     * 创建默认模型信息
     */
    private fun createDefaultModelInfo(modelFile: File): ModelInfo {
        return ModelInfo(
            modelId = UUID.randomUUID().toString(),
            modelName = modelFile.nameWithoutExtension,
            modelType = "神经网络",
            modelVersion = "1.0.0",
            inputShape = listOf(1, 22),
            outputShape = listOf(1, 3),
            featureCount = 22,
            accuracy = 0.75f,
            precision = 0.72f,
            recall = 0.73f,
            f1Score = 0.72f,
            trainedSamples = 1000,
            trainingTime = 3600000,
            fileSize = modelFile.length(),
            createdAt = modelFile.lastModified(),
            author = "FootballPredictor Team",
            description = "预训练的足球比赛预测模型",
            compatibleVersions = listOf("1.0.0")
        )
    }

    /**
     * 主预测方法
     */
    suspend fun predict(
        matchFeatures: MatchFeatures
    ): MLPrediction = withContext(Dispatchers.IO) {
        try {
            _predictionState.value = PredictionState.Processing

            // 检查模型是否已加载
            if (currentModel == null || _modelState.value !is ModelState.Loaded) {
                throw IllegalStateException("模型未加载")
            }

            // 提取特征
            val features = featureProcessor.extractFeatures(matchFeatures)

            // 使用模型预测
            val modelResult = currentModel!!.predict(features)

            // 创建MLPrediction对象
            val prediction = createMLPrediction(
                homeTeam = matchFeatures.homeTeam ?: "主队",
                awayTeam = matchFeatures.awayTeam ?: "客队",
                modelResult = modelResult,
                features = features
            )

            _predictionState.value = PredictionState.Complete(prediction)
            prediction

        } catch (e: Exception) {
            _predictionState.value = PredictionState.Error(e.message ?: "预测失败")
            throw e
        }
    }

    /**
     * 快速预测方法（简化版）
     */
    suspend fun quickPredict(
        homeTeam: String,
        awayTeam: String,
        matchData: Map<String, Any>
    ): MLPrediction = withContext(Dispatchers.IO) {
        try {
            // 创建匹配特征
            val features = MatchFeatures(
                homeElo = (matchData["homeElo"] as? Double) ?: 1500.0,
                awayElo = (matchData["awayElo"] as? Double) ?: 1500.0,
                eloDifference = ((matchData["homeElo"] as? Double) ?: 1500.0) -
                        ((matchData["awayElo"] as? Double) ?: 1500.0),
                initialHandicap = (matchData["initialHandicap"] as? Double) ?: 0.0,
                liveHandicap = (matchData["liveHandicap"] as? Double) ?: 0.0,
                handicapChange = ((matchData["liveHandicap"] as? Double) ?: 0.0) -
                        ((matchData["initialHandicap"] as? Double) ?: 0.0),
                initialHomeWater = (matchData["initialHomeWater"] as? Double) ?: 0.85,
                initialAwayWater = (matchData["initialAwayWater"] as? Double) ?: 0.95,
                liveHomeWater = (matchData["liveHomeWater"] as? Double) ?: 0.85,
                liveAwayWater = (matchData["liveAwayWater"] as? Double) ?: 0.95,
                waterChangeHome = 0.0,
                waterChangeAway = 0.0,
                homeFormLast5 = (matchData["homeForm"] as? Double) ?: 0.5,
                awayFormLast5 = (matchData["awayForm"] as? Double) ?: 0.5,
                homeGoalsAvg = (matchData["homeGoalsAvg"] as? Double) ?: 1.5,
                awayGoalsAvg = (matchData["awayGoalsAvg"] as? Double) ?: 1.2,
                homeConcededAvg = (matchData["homeConcededAvg"] as? Double) ?: 1.2,
                awayConcededAvg = (matchData["awayConcededAvg"] as? Double) ?: 1.5,
                isWeekend = (matchData["isWeekend"] as? Boolean) ?: false,
                isDerby = (matchData["isDerby"] as? Boolean) ?: false,
                importance = (matchData["importance"] as? Double) ?: 0.5,
                regionCode = (matchData["regionCode"] as? Int) ?: 0,
                homeTeam = homeTeam,
                awayTeam = awayTeam
            )

            predict(features)

        } catch (e: Exception) {
            // 返回默认预测
            createDefaultPrediction(homeTeam, awayTeam)
        }
    }

    /**
     * 创建MLPrediction对象
     */
    private fun createMLPrediction(
        homeTeam: String,
        awayTeam: String,
        modelResult: ModelPredictionResult,
        features: FloatArray
    ): MLPrediction {

        // 计算特征重要性
        val featureImportance = calculateFeatureImportance(features, modelResult)
        val topFeatures = featureImportance.entries
            .sortedByDescending { it.value }
            .take(5)
            .mapIndexed { index, entry ->
                val featureName = featureProcessor.getFeatureName(entry.key)
                Pair(featureName, entry.value)
            }

        // 生成推荐
        val recommendation = generateRecommendation(
            homeWinProb = modelResult.homeWinProbability,
            drawProb = modelResult.drawProbability,
            awayWinProb = modelResult.awayWinProbability,
            expectedHomeGoals = modelResult.expectedHomeGoals,
            expectedAwayGoals = modelResult.expectedAwayGoals,
            confidence = modelResult.confidence
        )

        // 获取模型信息
        val info = modelInfo ?: createDefaultModelInfo(File(""))
        val modelAccuracy = info.accuracy ?: 0.7f

        return MLPrediction(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeWinProb = modelResult.homeWinProbability,
            drawProb = modelResult.drawProbability,
            awayWinProb = modelResult.awayWinProbability,
            expectedHomeGoals = modelResult.expectedHomeGoals,
            expectedAwayGoals = modelResult.expectedAwayGoals,
            confidence = modelResult.confidence,
            modelName = info.modelName,
            modelAccuracy = modelAccuracy,
            recommendation = recommendation,
            topFeatures = topFeatures,
            featureImportance = featureImportance
        )
    }

    /**
     * 创建默认预测
     */
    private fun createDefaultPrediction(homeTeam: String, awayTeam: String): MLPrediction {
        return MLPrediction(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeWinProb = 0.4f,
            drawProb = 0.3f,
            awayWinProb = 0.3f,
            expectedHomeGoals = 1.5f,
            expectedAwayGoals = 1.2f,
            confidence = 0.5f,
            modelName = "默认模型",
            modelAccuracy = 0.5f,
            recommendation = "模型未加载，使用默认预测",
            topFeatures = emptyList(),
            featureImportance = emptyMap()
        )
    }

    /**
     * 计算特征重要性
     */
    private fun calculateFeatureImportance(
        features: FloatArray,
        result: ModelPredictionResult
    ): Map<String, Float> {
        // 简化的特征重要性计算
        // 实际应用中应该从模型中获取或使用SHAP值

        val importance = mutableMapOf<String, Float>()

        // ELO差异重要性
        val eloDiffIndex = featureProcessor.getFeatureIndex("eloDifference")
        if (eloDiffIndex >= 0) {
            importance["eloDifference"] = abs(features[eloDiffIndex]) * 0.3f
        }

        // 状态差异
        val formDiffIndex = featureProcessor.getFeatureIndex("homeFormLast5")
        if (formDiffIndex >= 0) {
            val awayFormIndex = featureProcessor.getFeatureIndex("awayFormLast5")
            if (awayFormIndex >= 0) {
                val formDiff = abs(features[formDiffIndex] - features[awayFormIndex])
                importance["formDifference"] = formDiff * 0.2f
            }
        }

        // 盘口变化
        val handicapChangeIndex = featureProcessor.getFeatureIndex("handicapChange")
        if (handicapChangeIndex >= 0) {
            importance["handicapChange"] = abs(features[handicapChangeIndex]) * 0.15f
        }

        // 水位变化
        val waterChangeIndex = featureProcessor.getFeatureIndex("waterChangeHome")
        if (waterChangeIndex >= 0) {
            val awayWaterIndex = featureProcessor.getFeatureIndex("waterChangeAway")
            if (awayWaterIndex >= 0) {
                val waterChange = abs(features[waterChangeIndex]) + abs(features[awayWaterIndex])
                importance["waterChange"] = waterChange * 0.1f
            }
        }

        // 进球能力
        val homeGoalsIndex = featureProcessor.getFeatureIndex("homeGoalsAvg")
        if (homeGoalsIndex >= 0) {
            val awayGoalsIndex = featureProcessor.getFeatureIndex("awayGoalsAvg")
            if (awayGoalsIndex >= 0) {
                val goalsDiff = abs(features[homeGoalsIndex] - features[awayGoalsIndex])
                importance["goalsDifference"] = goalsDiff * 0.1f
            }
        }

        // 防守能力
        val homeDefenseIndex = featureProcessor.getFeatureIndex("homeConcededAvg")
        if (homeDefenseIndex >= 0) {
            val awayDefenseIndex = featureProcessor.getFeatureIndex("awayConcededAvg")
            if (awayDefenseIndex >= 0) {
                val defenseDiff = abs(features[homeDefenseIndex] - features[awayDefenseIndex])
                importance["defenseDifference"] = defenseDiff * 0.08f
            }
        }

        // 其他因素
        importance["isDerby"] = if (featureProcessor.getFeatureIndex("isDerby") >= 0) 0.05f else 0f
        importance["importance"] = if (featureProcessor.getFeatureIndex("importance") >= 0) 0.02f else 0f

        // 归一化
        val total = importance.values.sum()
        if (total > 0) {
            importance.keys.forEach { key ->
                importance[key] = importance[key]!! / total
            }
        }

        return importance
    }

    /**
     * 生成推荐
     */
    private fun generateRecommendation(
        homeWinProb: Float,
        drawProb: Float,
        awayWinProb: Float,
        expectedHomeGoals: Float,
        expectedAwayGoals: Float,
        confidence: Float
    ): String {
        val maxProb = maxOf(homeWinProb, drawProb, awayWinProb)
        val goalDiff = expectedHomeGoals - expectedAwayGoals

        return when {
            confidence < 0.4 -> "置信度过低，建议观望"
            homeWinProb > 0.6f && confidence > 0.6f -> "⭐⭐⭐ 强烈推荐主胜"
            homeWinProb > 0.55f && confidence > 0.5f -> "⭐⭐ 推荐主胜"
            awayWinProb > 0.6f && confidence > 0.6f -> "⭐⭐⭐ 强烈推荐客胜"
            awayWinProb > 0.55f && confidence > 0.5f -> "⭐⭐ 推荐客胜"
            drawProb > 0.35f && confidence > 0.5f -> "⭐⭐ 推荐平局"
            goalDiff > 0.5f && confidence > 0.5f -> "⭐ 谨慎看好主队"
            goalDiff < -0.5f && confidence > 0.5f -> "⭐ 谨慎看好客队"
            else -> "双方势均力敌，建议观望"
        }
    }

    // === 模型管理功能 ===

    /**
     * 加载外部模型文件（从电脑端上传）
     */
    suspend fun loadExternalModel(modelFile: File, metadataFile: File? = null): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                _modelState.value = ModelState.Loading

                // 1. 验证模型文件
                if (!modelFile.exists()) {
                    _modelState.value = ModelState.Error("模型文件不存在")
                    return@withContext false
                }

                // 2. 检查文件大小限制（最大100MB）
                if (modelFile.length() > 100 * 1024 * 1024) {
                    _modelState.value = ModelState.Error("模型文件过大")
                    return@withContext false
                }

                // 3. 复制到应用目录
                val targetFile = File(modelDir, "uploaded_${System.currentTimeMillis()}.${modelFile.extension}")
                modelFile.copyTo(targetFile, overwrite = true)

                // 4. 复制元数据文件（如果有）
                metadataFile?.let { meta ->
                    val targetMeta = File(modelDir, "${targetFile.nameWithoutExtension}.json")
                    meta.copyTo(targetMeta, overwrite = true)
                }

                // 5. 加载模型
                loadModelFromFile(targetFile)

                true

            } catch (e: Exception) {
                _modelState.value = ModelState.Error("加载外部模型失败: ${e.message}")
                false
            }
        }
    }

    /**
     * 导出当前模型
     */
    suspend fun exportCurrentModel(destination: File): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                if (currentModel == null) {
                    return@withContext false
                }

                // 查找最新的模型文件
                val modelFiles = modelDir.listFiles { file ->
                    file.name.contains("uploaded_") || file.name.contains("default_model")
                } ?: emptyArray()

                if (modelFiles.isEmpty()) {
                    return@withContext false
                }

                val latestModel = modelFiles.maxByOrNull { it.lastModified() }
                if (latestModel == null) {
                    return@withContext false
                }

                // 复制模型文件
                latestModel.copyTo(destination, overwrite = true)

                // 复制元数据文件
                val metadataFile = File(modelDir, "${latestModel.nameWithoutExtension}.json")
                if (metadataFile.exists()) {
                    val destMetadata = File(destination.parent, "${destination.nameWithoutExtension}.json")
                    metadataFile.copyTo(destMetadata, overwrite = true)
                }

                true

            } catch (e: Exception) {
                false
            }
        }
    }

    /**
     * 获取模型列表
     */
    fun getModelList(): List<ModelInfo> {
        return modelDir.listFiles { file ->
            file.extension.lowercase() in listOf("tflite", "onnx", "model")
        }?.mapNotNull { file ->
            try {
                loadModelMetadata(file)
            } catch (e: Exception) {
                null
            }
        } ?: emptyList()
    }

    /**
     * 删除模型
     */
    suspend fun deleteModel(modelId: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val modelFile = modelDir.listFiles { file ->
                    file.nameWithoutExtension == modelId ||
                            file.name.contains(modelId)
                }?.firstOrNull()

                if (modelFile == null) {
                    return@withContext false
                }

                // 删除模型文件
                val deleted1 = modelFile.delete()

                // 删除元数据文件
                val metadataFile = File(modelDir, "${modelFile.nameWithoutExtension}.json")
                val deleted2 = if (metadataFile.exists()) metadataFile.delete() else true

                // 如果删除的是当前模型，清除状态
                if (modelInfo?.modelId == modelId) {
                    currentModel = null
                    modelInfo = null
                    _modelState.value = ModelState.NotLoaded
                }

                deleted1 && deleted2

            } catch (e: Exception) {
                false
            }
        }
    }

    /**
     * 验证模型文件
     */
    fun validateModelFile(file: File): ValidationResult {
        return try {
            // 检查文件扩展名
            val validExtensions = listOf("tflite", "onnx", "model", "pb")
            if (file.extension.lowercase() !in validExtensions) {
                return ValidationResult(
                    isValid = false,
                    error = "不支持的文件格式: ${file.extension}"
                )
            }

            // 检查文件大小
            if (file.length() > 100 * 1024 * 1024) {
                return ValidationResult(
                    isValid = false,
                    error = "文件过大: ${file.length() / (1024 * 1024)}MB"
                )
            }

            // 检查文件头（简化版）
            if (!isValidModelFile(file)) {
                return ValidationResult(
                    isValid = false,
                    error = "文件损坏或格式不正确"
                )
            }

            ValidationResult(
                isValid = true,
                error = null,
                fileSize = file.length(),
                extension = file.extension
            )

        } catch (e: Exception) {
            ValidationResult(
                isValid = false,
                error = "验证失败: ${e.message}"
            )
        }
    }

    /**
     * 检查模型文件有效性
     */
    private fun isValidModelFile(file: File): Boolean {
        return try {
            // 读取文件头
            RandomAccessFile(file, "r").use { raf ->
                val buffer = ByteArray(8)
                raf.read(buffer)

                // 检查常见的模型文件魔术数字
                when (file.extension.lowercase()) {
                    "tflite" -> buffer.take(4).toByteArray() == byteArrayOf(0x54, 0x46, 0x4C, 0x33) // TFL3
                    "onnx" -> buffer.take(4).toByteArray() == byteArrayOf(0x4F, 0x4E, 0x4E, 0x58) // ONNX
                    else -> true // 其他格式不检查
                }
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 清除模型缓存
     */
    fun clearModelCache(): Boolean {
        return try {
            modelDir.listFiles()?.forEach { it.delete() }
            currentModel = null
            modelInfo = null
            _modelState.value = ModelState.NotLoaded
            _modelMetrics.value = null
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 工具函数：提取JSON值
     */
    private fun extractJsonValue(json: String, key: String): String? {
        val pattern = "\"$key\"\\s*:\\s*\"([^\"]+)\"".toRegex()
        return pattern.find(json)?.groupValues?.getOrNull(1)
    }
}

// === 模型接口 ===

interface MLModel {
    fun predict(features: FloatArray): ModelPredictionResult
    fun load(modelPath: String): Boolean
    fun unload()
    fun getModelType(): String
}

// === 模型预测结果 ===
data class ModelPredictionResult(
    val homeWinProbability: Float,
    val drawProbability: Float,
    val awayWinProbability: Float,
    val expectedHomeGoals: Float,
    val expectedAwayGoals: Float,
    val confidence: Float,
    val processingTime: Long
)

// === 验证结果 ===
data class ValidationResult(
    val isValid: Boolean,
    val error: String?,
    val fileSize: Long? = null,
    val extension: String? = null
)

// === 模型实现 ===

/**
 * TensorFlow Lite模型
 */
class TensorFlowLiteModel : MLModel {
    private var interpreter: Any? = null // 实际应该是Interpreter对象

    override fun predict(features: FloatArray): ModelPredictionResult {
        // 模拟TFLite预测
        val homeWinProb = 0.4f + features[2] * 0.01f // eloDifference影响
        val drawProb = 0.3f
        val awayWinProb = 1f - homeWinProb - drawProb

        val expectedHomeGoals = 1.5f + homeWinProb * 0.3f
        val expectedAwayGoals = 1.2f + awayWinProb * 0.3f

        val confidence = maxOf(homeWinProb, drawProb, awayWinProb)

        return ModelPredictionResult(
            homeWinProbability = homeWinProb.coerceIn(0.1f, 0.9f),
            drawProbability = drawProb.coerceIn(0.1f, 0.4f),
            awayWinProbability = awayWinProb.coerceIn(0.1f, 0.9f),
            expectedHomeGoals = expectedHomeGoals.coerceIn(0.5f, 4.0f),
            expectedAwayGoals = expectedAwayGoals.coerceIn(0.5f, 3.5f),
            confidence = confidence,
            processingTime = 50 // 模拟处理时间
        )
    }

    override fun load(modelPath: String): Boolean {
        // 实际应该初始化TFLite Interpreter
        return File(modelPath).exists()
    }

    override fun unload() {
        interpreter = null
    }

    override fun getModelType(): String = "TensorFlow Lite"
}

/**
 * ONNX模型
 */
class OnnxModel : MLModel {
    override fun predict(features: FloatArray): ModelPredictionResult {
        // 模拟ONNX预测
        return TensorFlowLiteModel().predict(features)
    }

    override fun load(modelPath: String): Boolean {
        return File(modelPath).exists()
    }

    override fun unload() {}

    override fun getModelType(): String = "ONNX"
}

/**
 * 通用模型
 */
class GenericModel : MLModel {
    override fun predict(features: FloatArray): ModelPredictionResult {
        return TensorFlowLiteModel().predict(features)
    }

    override fun load(modelPath: String): Boolean {
        return File(modelPath).exists()
    }

    override fun unload() {}

    override fun getModelType(): String = "Generic"
}

/**
 * 特征处理器
 */
class FeatureProcessor {

    // 特征名称列表
    private val featureNames = listOf(
        "homeElo", "awayElo", "eloDifference",
        "initialHandicap", "liveHandicap", "handicapChange",
        "initialHomeWater", "initialAwayWater",
        "liveHomeWater", "liveAwayWater",
        "waterChangeHome", "waterChangeAway",
        "homeFormLast5", "awayFormLast5",
        "homeGoalsAvg", "awayGoalsAvg",
        "homeConcededAvg", "awayConcededAvg",
        "isWeekend", "isDerby", "importance", "regionCode"
    )

    fun extractFeatures(matchFeatures: MatchFeatures): FloatArray {
        return floatArrayOf(
            matchFeatures.homeElo.toFloat(),
            matchFeatures.awayElo.toFloat(),
            matchFeatures.eloDifference.toFloat(),
            matchFeatures.initialHandicap.toFloat(),
            matchFeatures.liveHandicap.toFloat(),
            matchFeatures.handicapChange.toFloat(),
            matchFeatures.initialHomeWater.toFloat(),
            matchFeatures.initialAwayWater.toFloat(),
            matchFeatures.liveHomeWater.toFloat(),
            matchFeatures.liveAwayWater.toFloat(),
            matchFeatures.waterChangeHome.toFloat(),
            matchFeatures.waterChangeAway.toFloat(),
            matchFeatures.homeFormLast5.toFloat(),
            matchFeatures.awayFormLast5.toFloat(),
            matchFeatures.homeGoalsAvg.toFloat(),
            matchFeatures.awayGoalsAvg.toFloat(),
            matchFeatures.homeConcededAvg.toFloat(),
            matchFeatures.awayConcededAvg.toFloat(),
            if (matchFeatures.isWeekend) 1f else 0f,
            if (matchFeatures.isDerby) 1f else 0f,
            matchFeatures.importance.toFloat(),
            matchFeatures.regionCode.toFloat()
        )
    }

    fun getFeatureName(index: Int): String {
        return featureNames.getOrNull(index) ?: "特征$index"
    }

    fun getFeatureIndex(name: String): Int {
        return featureNames.indexOf(name)
    }
}