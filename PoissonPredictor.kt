// domain/algorithm/PoissonPredictor.kt
package com.yourcompany.footballpredictor.domain.algorithm

import com.yourcompany.footballpredictor.domain.models.*
import kotlin.math.*
import kotlin.random.Random

/**
 * 基于泊松分布的足球比赛预测器
 * 用于预测比赛结果、进球数、比分等
 */
class PoissonPredictor {

    companion object {
        private const val MAX_GOALS = 8 // 最大考虑的进球数
        private const val HOME_ADVANTAGE_FACTOR = 0.15 // 主场优势系数
        private const val DEFAULT_LEAGUE_AVG_GOALS = 2.5 // 默认联赛平均进球数
    }

    data class PredictionResult(
        val homeWinProbability: Double,
        val drawProbability: Double,
        val awayWinProbability: Double,
        val homeExpectedGoals: Double,
        val awayExpectedGoals: Double,
        val mostLikelyScore: Pair<Int, Int>,
        val scoreProbabilities: List<ScoreProbability>,
        val overUnderProbabilities: Map<Double, Double>,
        val bttsProbability: Double,
        val cleanSheetProbabilities: Pair<Double, Double>
    )

    /**
     * 主预测方法
     */
    fun predict(
        homeTeamStats: TeamStats?,
        awayTeamStats: TeamStats?,
        leagueStats: LeagueStats? = null,
        context: MatchContext = MatchContext()
    ): PoissonPrediction {

        // 1. 计算预期进球数
        val (homeExpected, awayExpected) = calculateExpectedGoals(
            homeTeamStats, awayTeamStats, leagueStats, context
        )

        // 2. 计算比分概率
        val scoreProbabilities = calculateScoreProbabilities(homeExpected, awayExpected)

        // 3. 计算胜平负概率
        val (homeWinProb, drawProb, awayWinProb) = calculateWinDrawLoseProbabilities(scoreProbabilities)

        // 4. 计算其他概率
        val overUnderProbabilities = calculateOverUnderProbabilities(scoreProbabilities)
        val bttsProbability = calculateBttsProbability(scoreProbabilities)
        val cleanSheetProbabilities = calculateCleanSheetProbabilities(scoreProbabilities)
        val mostLikelyScores = getMostLikelyScores(scoreProbabilities, 5)

        // 5. 计算进攻防守强度
        val (homeAttackStr, homeDefenseStr) = calculateTeamStrength(homeTeamStats, leagueStats, true)
        val (awayAttackStr, awayDefenseStr) = calculateTeamStrength(awayTeamStats, leagueStats, false)

        // 6. 计算角球、卡片等预测
        val cornersPrediction = predictCorners(homeTeamStats, awayTeamStats, leagueStats)
        val yellowCardsPrediction = predictCards(homeTeamStats, awayTeamStats, false, context)
        val redCardsPrediction = predictCards(homeTeamStats, awayTeamStats, true, context)

        // 7. 生成半场/全场概率
        val halfTimeFullTimeProbabilities = calculateHalfTimeFullTimeProbabilities(homeExpected, awayExpected)

        // 8. 生成推荐
        val recommendations = generateRecommendations(
            homeWinProb, drawProb, awayWinProb,
            overUnderProbabilities, bttsProbability,
            homeExpected, awayExpected
        )

        // 9. 计算置信度
        val confidence = calculateConfidence(homeWinProb, drawProb, awayWinProb)

        return PoissonPrediction(
            homeTeam = homeTeamStats?.teamName ?: "主队",
            awayTeam = awayTeamStats?.teamName ?: "客队",
            homeAttackStrength = homeAttackStr,
            awayAttackStrength = awayAttackStr,
            homeDefenseStrength = homeDefenseStr,
            awayDefenseStrength = awayDefenseStr,
            expectedHomeGoals = homeExpected,
            expectedAwayGoals = awayExpected,
            homeWinProb = homeWinProb,
            drawProb = drawProb,
            awayWinProb = awayWinProb,
            scoreProbabilities = scoreProbabilities,
            overUnderProbabilities = overUnderProbabilities,
            mostLikelyScores = mostLikelyScores,
            cornersPrediction = cornersPrediction,
            yellowCardsPrediction = yellowCardsPrediction,
            redCardsPrediction = redCardsPrediction,
            bttsProbability = bttsProbability,
            cleanSheetHomeProbability = cleanSheetProbabilities.first,
            cleanSheetAwayProbability = cleanSheetProbabilities.second,
            halfTimeFullTimeProbabilities = halfTimeFullTimeProbabilities,
            correctScoreProbabilities = calculateCorrectScoreProbabilities(scoreProbabilities),
            recommendations = recommendations,
            confidence = confidence,
            predictionId = generatePredictionId(),
            timestamp = System.currentTimeMillis()
        )
    }

    /**
     * 计算预期进球数
     */
    private fun calculateExpectedGoals(
        homeStats: TeamStats?,
        awayStats: TeamStats?,
        leagueStats: LeagueStats?,
        context: MatchContext
    ): Pair<Double, Double> {

        // 获取联赛平均值
        val leagueAvg = leagueStats?.avgGoalsPerGame ?: DEFAULT_LEAGUE_AVG_GOALS
        val leagueHomeAvg = leagueStats?.avgHomeGoals ?: (leagueAvg * 1.2)
        val leagueAwayAvg = leagueStats?.avgAwayGoals ?: (leagueAvg * 0.8)

        // 获取球队统计数据
        val homeGoalsFor = homeStats?.avgGoalsScored ?: (leagueHomeAvg)
        val homeGoalsAgainst = homeStats?.avgGoalsConceded ?: (leagueHomeAvg * 1.1)
        val awayGoalsFor = awayStats?.avgGoalsScored ?: (leagueAwayAvg)
        val awayGoalsAgainst = awayStats?.avgGoalsConceded ?: (leagueAwayAvg * 1.1)

        // 计算进攻强度和防守强度
        val homeAttackStrength = homeGoalsFor / leagueHomeAvg
        val homeDefenseStrength = homeGoalsAgainst / leagueHomeAvg
        val awayAttackStrength = awayGoalsFor / leagueAwayAvg
        val awayDefenseStrength = awayGoalsAgainst / leagueAwayAvg

        // 基础预期进球
        var homeExpected = homeAttackStrength * awayDefenseStrength * leagueHomeAvg
        var awayExpected = awayAttackStrength * homeDefenseStrength * leagueAwayAvg

        // 应用修正因子
        homeExpected = applyCorrections(homeExpected, context, true)
        awayExpected = applyCorrections(awayExpected, context, false)

        return Pair(
            homeExpected.coerceIn(0.1, 5.0),
            awayExpected.coerceIn(0.1, 5.0)
        )
    }

    /**
     * 应用修正因子
     */
    private fun applyCorrections(
        expectedGoals: Double,
        context: MatchContext,
        isHomeTeam: Boolean
    ): Double {
        var correctedGoals = expectedGoals

        // 主场优势
        if (isHomeTeam) {
            correctedGoals *= (1.0 + HOME_ADVANTAGE_FACTOR)
        }

        // 比赛重要性
        correctedGoals *= (1.0 + context.importance * 0.1)

        // 天气影响
        val weatherFactor = when (context.weather.lowercase()) {
            "rain", "rainy", "下雨" -> 0.9
            "snow", "snowy", "下雪" -> 0.8
            "wind", "windy", "大风" -> 0.95
            "fog", "foggy", "雾天" -> 0.85
            else -> 1.0
        }
        correctedGoals *= weatherFactor

        // 德比战影响
        if (context.isDerby) {
            correctedGoals *= 0.9 // 德比战通常更保守
        }

        // 决赛影响
        if (context.isFinal) {
            correctedGoals *= 0.8 // 决赛通常进球较少
        }

        // 裁判严格程度
        context.refereeStats?.let { ref ->
            correctedGoals *= (1.0 + ref.strictness * 0.05)
        }

        // 随机波动 (±10%)
        val randomFactor = 0.9 + Random.nextDouble() * 0.2
        correctedGoals *= randomFactor

        return correctedGoals
    }

    /**
     * 计算所有比分概率
     */
    private fun calculateScoreProbabilities(
        homeExpected: Double,
        awayExpected: Double,
        maxGoals: Int = MAX_GOALS
    ): List<ScoreProbability> {
        val probabilities = mutableListOf<ScoreProbability>()
        var totalProbability = 0.0

        for (homeGoals in 0..maxGoals) {
            for (awayGoals in 0..maxGoals) {
                val probability = poissonProbability(homeGoals, homeExpected) *
                        poissonProbability(awayGoals, awayExpected)
                probabilities.add(ScoreProbability(homeGoals, awayGoals, probability))
                totalProbability += probability
            }
        }

        // 标准化概率
        if (totalProbability > 0) {
            return probabilities.map { prob ->
                ScoreProbability(prob.homeGoals, prob.awayGoals, prob.probability / totalProbability)
            }
        }

        return probabilities
    }

    /**
     * 泊松分布概率计算
     */
    private fun poissonProbability(k: Int, lambda: Double): Double {
        if (lambda <= 0) return 0.0
        return exp(-lambda) * lambda.pow(k) / factorial(k)
    }

    /**
     * 阶乘计算
     */
    private fun factorial(n: Int): Double {
        return when (n) {
            0 -> 1.0
            1 -> 1.0
            else -> (2..n).fold(1.0) { acc, i -> acc * i }
        }
    }

    /**
     * 计算胜平负概率
     */
    private fun calculateWinDrawLoseProbabilities(
        scores: List<ScoreProbability>
    ): Triple<Double, Double, Double> {
        var homeWin = 0.0
        var draw = 0.0
        var awayWin = 0.0

        for (score in scores) {
            when {
                score.homeGoals > score.awayGoals -> homeWin += score.probability
                score.homeGoals < score.awayGoals -> awayWin += score.probability
                else -> draw += score.probability
            }
        }

        return Triple(homeWin, draw, awayWin)
    }

    /**
     * 计算大小球概率
     */
    private fun calculateOverUnderProbabilities(
        scores: List<ScoreProbability>
    ): Map<Double, Double> {
        val thresholds = listOf(0.5, 1.5, 2.5, 3.5, 4.5)
        val probabilities = mutableMapOf<Double, Double>()

        for (threshold in thresholds) {
            val overProb = scores.filter { it.homeGoals + it.awayGoals > threshold }
                .sumOf { it.probability }
            probabilities[threshold] = overProb
        }

        return probabilities
    }

    /**
     * 计算双方都进球概率
     */
    private fun calculateBttsProbability(scores: List<ScoreProbability>): Double {
        return scores.filter { it.homeGoals > 0 && it.awayGoals > 0 }
            .sumOf { it.probability }
    }

    /**
     * 计算零封概率
     */
    private fun calculateCleanSheetProbabilities(
        scores: List<ScoreProbability>
    ): Pair<Double, Double> {
        val cleanSheetHome = scores.filter { it.awayGoals == 0 }
            .sumOf { it.probability }
        val cleanSheetAway = scores.filter { it.homeGoals == 0 }
            .sumOf { it.probability }

        return Pair(cleanSheetHome, cleanSheetAway)
    }

    /**
     * 计算球队进攻防守强度
     */
    private fun calculateTeamStrength(
        teamStats: TeamStats?,
        leagueStats: LeagueStats?,
        isHomeTeam: Boolean
    ): Pair<Float, Float> {
        val leagueAvg = leagueStats?.avgGoalsPerGame ?: DEFAULT_LEAGUE_AVG_GOALS
        val teamAvgFor = teamStats?.avgGoalsScored ?: (leagueAvg / 2)
        val teamAvgAgainst = teamStats?.avgGoalsConceded ?: (leagueAvg / 2)

        val attackStrength = (teamAvgFor / (leagueAvg / 2)).toFloat()
        val defenseStrength = (teamAvgAgainst / (leagueAvg / 2)).toFloat()

        return Pair(attackStrength, defenseStrength)
    }

    /**
     * 预测角球数
     */
    private fun predictCorners(
        homeStats: TeamStats?,
        awayStats: TeamStats?,
        leagueStats: LeagueStats?
    ): CornersPrediction? {
        val leagueAvg = leagueStats?.avgCornersPerGame ?: 10.0

        val homeCorners = homeStats?.let { stats ->
            stats.avgGoalsScored?.let { goals ->
                // 角球数通常与进攻相关
                goals * 3.5
            }
        } ?: (leagueAvg / 2)

        val awayCorners = awayStats?.let { stats ->
            stats.avgGoalsScored?.let { goals ->
                goals * 3.0
            }
        } ?: (leagueAvg / 2)

        val totalCorners = homeCorners + awayCorners

        val overUnderProbabilities = mapOf(
            8.5 to if (totalCorners > 8.5) 0.65 else 0.35,
            9.5 to if (totalCorners > 9.5) 0.55 else 0.45,
            10.5 to if (totalCorners > 10.5) 0.45 else 0.55
        )

        return CornersPrediction(
            expectedHomeCorners = homeCorners,
            expectedAwayCorners = awayCorners,
            overUnderProbabilities = overUnderProbabilities
        )
    }

    /**
     * 预测黄牌/红牌
     */
    private fun predictCards(
        homeStats: TeamStats?,
        awayStats: TeamStats?,
        isRedCard: Boolean,
        context: MatchContext
    ): CardsPrediction {
        val leagueAvg = if (isRedCard) 0.25 else 3.5

        val homeCards = if (isRedCard) 0.1 else 2.0
        val awayCards = if (isRedCard) 0.1 else 1.8

        var totalCards = homeCards + awayCards

        // 裁判影响
        context.refereeStats?.let { ref ->
            totalCards *= if (isRedCard) {
                ref.avgRedCards / 0.25
            } else {
                ref.avgYellowCards / 3.5
            }
        }

        // 德比战影响
        if (context.isDerby) {
            totalCards *= 1.3
        }

        // 比赛重要性
        totalCards *= (1.0 + context.importance * 0.2)

        val thresholds = if (isRedCard) listOf(0.5, 1.5) else listOf(2.5, 3.5, 4.5)
        val overUnderProbabilities = thresholds.associate { threshold ->
            "超过$threshold" to if (totalCards > threshold) 0.6 else 0.4
        }

        return CardsPrediction(
            expectedCards = totalCards,
            overUnderProbabilities = overUnderProbabilities,
            isRedCard = isRedCard
        )
    }

    /**
     * 计算半场/全场概率
     */
    private fun calculateHalfTimeFullTimeProbabilities(
        homeExpected: Double,
        awayExpected: Double
    ): Map<String, Double> {
        // 简化的半场/全场概率计算
        val homeHalfWinProb = homeExpected / (homeExpected + awayExpected) * 0.6
        val drawHalfProb = 0.2
        val awayHalfWinProb = 1.0 - homeHalfWinProb - drawHalfProb

        val homeFullWinProb = homeExpected / (homeExpected + awayExpected) * 0.7
        val drawFullProb = 0.15
        val awayFullWinProb = 1.0 - homeFullWinProb - drawFullProb

        return mapOf(
            "主/主" to homeHalfWinProb * homeFullWinProb,
            "主/和" to homeHalfWinProb * drawFullProb,
            "主/客" to homeHalfWinProb * awayFullWinProb,
            "和/主" to drawHalfProb * homeFullWinProb,
            "和/和" to drawHalfProb * drawFullProb,
            "和/客" to drawHalfProb * awayFullWinProb,
            "客/主" to awayHalfWinProb * homeFullWinProb,
            "客/和" to awayHalfWinProb * drawFullProb,
            "客/客" to awayHalfWinProb * awayFullWinProb
        )
    }

    /**
     * 计算精确比分概率
     */
    private fun calculateCorrectScoreProbabilities(
        scores: List<ScoreProbability>
    ): Map<String, Double> {
        return scores.sortedByDescending { it.probability }
            .take(10)
            .associate { score ->
                "${score.homeGoals}-${score.awayGoals}" to score.probability
            }
    }

    /**
     * 生成最可能比分
     */
    private fun getMostLikelyScores(
        scores: List<ScoreProbability>,
        count: Int
    ): List<ScoreProbability> {
        return scores.sortedByDescending { it.probability }.take(count)
    }

    /**
     * 生成投注推荐
     */
    private fun generateRecommendations(
        homeWinProb: Double,
        drawProb: Double,
        awayWinProb: Double,
        overUnderProbabilities: Map<Double, Double>,
        bttsProbability: Double,
        homeExpected: Double,
        awayExpected: Double
    ): List<PredictionRecommendation> {
        val recommendations = mutableListOf<PredictionRecommendation>()

        // 1. 胜平负推荐
        val maxProb = maxOf(homeWinProb, drawProb, awayWinProb)
        val totalGoals = homeExpected + awayExpected

        when {
            homeWinProb == maxProb && homeWinProb > 0.5 -> {
                recommendations.add(PredictionRecommendation(
                    market = "胜平负",
                    pick = "主胜",
                    confidence = homeWinProb,
                    explanation = "主队获胜概率较高（${(homeWinProb * 100).toInt()}%）",
                    odds = 1.9,
                    stakePercentage = calculateStakePercentage(homeWinProb)
                ))
            }
            awayWinProb == maxProb && awayWinProb > 0.5 -> {
                recommendations.add(PredictionRecommendation(
                    market = "胜平负",
                    pick = "客胜",
                    confidence = awayWinProb,
                    explanation = "客队获胜概率较高（${(awayWinProb * 100).toInt()}%）",
                    odds = 2.2,
                    stakePercentage = calculateStakePercentage(awayWinProb)
                ))
            }
            drawProb > 0.35 -> {
                recommendations.add(PredictionRecommendation(
                    market = "胜平负",
                    pick = "平局",
                    confidence = drawProb,
                    explanation = "平局概率较高（${(drawProb * 100).toInt()}%）",
                    odds = 3.2,
                    stakePercentage = calculateStakePercentage(drawProb)
                ))
            }
        }

        // 2. 大小球推荐
        overUnderProbabilities[2.5]?.let { prob ->
            if (prob > 0.6) {
                recommendations.add(PredictionRecommendation(
                    market = "大小球",
                    pick = "大2.5",
                    confidence = prob,
                    explanation = "预期总进球${"%.1f".format(totalGoals)}，超过2.5概率${(prob * 100).toInt()}%",
                    odds = 1.85,
                    stakePercentage = 0.05
                ))
            } else if (prob < 0.4) {
                recommendations.add(PredictionRecommendation(
                    market = "大小球",
                    pick = "小2.5",
                    confidence = 1.0 - prob,
                    explanation = "预期总进球${"%.1f".format(totalGoals)}，低于2.5概率${((1.0 - prob) * 100).toInt()}%",
                    odds = 1.95,
                    stakePercentage = 0.05
                ))
            }
        }

        // 3. 双方都进球推荐
        if (bttsProbability > 0.65) {
            recommendations.add(PredictionRecommendation(
                market = "双方都进球",
                pick = "是",
                confidence = bttsProbability,
                explanation = "双方都可能进球（概率${(bttsProbability * 100).toInt()}%）",
                odds = 1.75,
                stakePercentage = 0.04
            ))
        } else if (bttsProbability < 0.35) {
            recommendations.add(PredictionRecommendation(
                market = "双方都进球",
                pick = "否",
                confidence = 1.0 - bttsProbability,
                explanation = "至少一方可能零封（概率${((1.0 - bttsProbability) * 100).toInt()}%）",
                odds = 1.85,
                stakePercentage = 0.04
            ))
        }

        return recommendations
    }

    /**
     * 计算投注仓位百分比
     */
    private fun calculateStakePercentage(probability: Double): Double {
        return when {
            probability > 0.7 -> 0.08
            probability > 0.6 -> 0.05
            probability > 0.55 -> 0.03
            else -> 0.02
        }
    }

    /**
     * 计算预测置信度
     */
    private fun calculateConfidence(
        homeWinProb: Double,
        drawProb: Double,
        awayWinProb: Double
    ): Double {
        val maxProb = maxOf(homeWinProb, drawProb, awayWinProb)
        val probabilities = listOf(homeWinProb, drawProb, awayWinProb).sortedDescending()
        val diff = maxProb - (probabilities.getOrNull(1) ?: 0.0)

        // 置信度 = 最大概率 × (1 + 与第二的差距) × 0.5
        val confidence = maxProb * (1.0 + diff) * 0.5
        return confidence.coerceIn(0.0, 1.0)
    }

    /**
     * 生成预测ID
     */
    private fun generatePredictionId(): String {
        return "POISSON_${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}"
    }

    /**
     * 快速预测方法（简化版）
     */
    fun quickPredict(
        homeTeam: String,
        awayTeam: String,
        homeAvgGoals: Double = 1.5,
        awayAvgGoals: Double = 1.2,
        homeConceded: Double = 1.2,
        awayConceded: Double = 1.5,
        isHomeAdvantage: Boolean = true
    ): PoissonPrediction {
        // 简化的预测逻辑
        val homeExpected = homeAvgGoals * (awayConceded / 1.2) * if (isHomeAdvantage) 1.15 else 1.0
        val awayExpected = awayAvgGoals * (homeConceded / 1.2)

        val scoreProbabilities = calculateScoreProbabilities(homeExpected, awayExpected)
        val (homeWinProb, drawProb, awayWinProb) = calculateWinDrawLoseProbabilities(scoreProbabilities)

        return PoissonPrediction(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeAttackStrength = 1.0f,
            awayAttackStrength = 1.0f,
            homeDefenseStrength = 1.0f,
            awayDefenseStrength = 1.0f,
            expectedHomeGoals = homeExpected,
            expectedAwayGoals = awayExpected,
            homeWinProb = homeWinProb,
            drawProb = drawProb,
            awayWinProb = awayWinProb,
            scoreProbabilities = scoreProbabilities,
            overUnderProbabilities = calculateOverUnderProbabilities(scoreProbabilities),
            mostLikelyScores = getMostLikelyScores(scoreProbabilities, 3),
            cornersPrediction = null,
            yellowCardsPrediction = null,
            redCardsPrediction = null,
            bttsProbability = calculateBttsProbability(scoreProbabilities),
            cleanSheetHomeProbability = 0.0,
            cleanSheetAwayProbability = 0.0,
            halfTimeFullTimeProbabilities = emptyMap(),
            correctScoreProbabilities = emptyMap(),
            recommendations = emptyList(),
            confidence = calculateConfidence(homeWinProb, drawProb, awayWinProb)
        )
    }

    /**
     * 批量预测方法
     */
    fun batchPredict(
        matches: List<Triple<String, String, MatchContext>>,
        teamStatsMap: Map<String, TeamStats>,
        leagueStats: LeagueStats? = null
    ): List<PoissonPrediction> {
        return matches.map { match ->
            val (homeTeam, awayTeam, context) = match
            predict(
                teamStatsMap[homeTeam],
                teamStatsMap[awayTeam],
                leagueStats,
                context
            )
        }
    }

    /**
     * 验证数据有效性
     */
    fun validateInput(
        homeStats: TeamStats?,
        awayStats: TeamStats?
    ): Boolean {
        if (homeStats == null || awayStats == null) return false

        val validHomeStats = homeStats.avgGoalsScored ?: 0.0 > 0 &&
                homeStats.avgGoalsConceded ?: 0.0 > 0

        val validAwayStats = awayStats.avgGoalsScored ?: 0.0 > 0 &&
                awayStats.avgGoalsConceded ?: 0.0 > 0

        return validHomeStats && validAwayStats
    }

    /**
     * 获取预测摘要
     */
    fun getPredictionSummary(prediction: PoissonPrediction): String {
        return buildString {
            append("${prediction.homeTeam} vs ${prediction.awayTeam}\n")
            append("预测结果: ")
            append(when {
                prediction.homeWinProb > prediction.awayWinProb && prediction.homeWinProb > prediction.drawProb ->
                    "主胜 (${(prediction.homeWinProb * 100).toInt()}%)"
                prediction.awayWinProb > prediction.homeWinProb && prediction.awayWinProb > prediction.drawProb ->
                    "客胜 (${(prediction.awayWinProb * 100).toInt()}%)"
                else -> "平局 (${(prediction.drawProb * 100).toInt()}%)"
            })
            append("\n")
            append("预期比分: ${"%.1f".format(prediction.expectedHomeGoals)}-${"%.1f".format(prediction.expectedAwayGoals)}\n")
            append("最可能比分: ${prediction.mostLikelyScores.firstOrNull()?.let { "${it.homeGoals}-${it.awayGoals}" } ?: "N/A"}\n")
            append("置信度: ${(prediction.confidence * 100).toInt()}%")
        }
    }
}