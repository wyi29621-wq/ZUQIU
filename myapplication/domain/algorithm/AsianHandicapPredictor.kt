package com.yourcompany.myapplication.domain.algorithm.asian

import com.yourcompany.myapplication.data.database.entity.MatchEntity
import com.yourcompany.myapplication.data.database.entity.TeamEntity
import com.yourcompany.myapplication.data.database.entity.LeagueEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.*

@Singleton
class AsianHandicapAnalyst @Inject constructor() {

    private val json = Json { prettyPrint = true }

    /**
     * 亚盘深度分析
     */
    data class AsianHandicapAnalysis(
        // 基础信息
        val matchId: Long,
        val analysisTime: Long = System.currentTimeMillis(),

        // 盘口数据
        val initialHandicap: Double,
        val liveHandicap: Double,
        val handicapMovement: List<HandicapMovement>,

        // 水位分析
        val waterAnalysis: WaterAnalysis,
        val waterMovement: List<WaterMovement>,

        // 盘口合理性分析
        val fairnessScore: Double, // 0-100分，越高越公平
        val marketEfficiency: Double, // 市场效率评分
        val bookmakerEdge: Double, // 庄家优势

        // 投注价值分析
        val valueBettingOpportunities: List<ValueBet>,
        val riskFactors: List<RiskFactor>,

        // 历史数据对比
        val historicalComparison: HistoricalComparison,

        // 市场情绪
        val marketSentiment: MarketSentiment,

        // 预测结果
        val prediction: HandicapPrediction,

        // 特殊盘口特征
        val specialFeatures: List<SpecialFeature>
    )

    /**
     * 盘口变动记录
     */
    @Serializable
    data class HandicapMovement(
        val timestamp: Long,
        val handicap: Double,
        val homeWater: Double,
        val awayWater: Double,
        val volume: Double? = null, // 交易量
        val reason: String? = null // 变动原因
    )

    /**
     * 水位分析
     */
    @Serializable
    data class WaterAnalysis(
        val currentHomeWater: Double,
        val currentAwayWater: Double,
        val waterDifference: Double,
        val impliedProbability: Double,
        val trueProbability: Double,
        val valueGap: Double,
        val isWaterReasonable: Boolean,
        val waterPressure: Double, // 水位压力 0-1，越高压力越大
        val expectedWaterChange: Double,
        val waterStability: Double // 水位稳定性
    )

    /**
     * 水位变动
     */
    @Serializable
    data class WaterMovement(
        val timestamp: Long,
        val homeWater: Double,
        val awayWater: Double,
        val changeType: WaterChangeType,
        val magnitude: Double
    )

    /**
     * 价值投注机会
     */
    @Serializable
    data class ValueBet(
        val market: String,
        val side: String,
        val currentOdds: Double,
        val fairOdds: Double,
        val edge: Double, // 优势百分比
        val confidence: Double,
        val stakeRecommendation: StakeLevel,
        val rationale: String
    )

    /**
     * 风险因素
     */
    @Serializable
    data class RiskFactor(
        val type: RiskType,
        val severity: SeverityLevel,
        val impact: Double,
        val description: String,
        val mitigation: String? = null
    )

    /**
     * 历史对比
     */
    @Serializable
    data class HistoricalComparison(
        val similarMatches: Int,
        val winRate: Double,
        val coverRate: Double,
        val pushRate: Double,
        val averageMargin: Double,
        val trend: TrendDirection
    )

    /**
     * 市场情绪
     */
    @Serializable
    data class MarketSentiment(
        val homeSentiment: Double, // -1到1，负数为看空，正数为看好
        val awaySentiment: Double,
        val sentimentTrend: SentimentTrend,
        val smartMoneyIndicator: Double, // 聪明钱指标
        val publicMoneyIndicator: Double, // 大众资金指标
        val divergence: Double // 分歧度
    )

    /**
     * 盘口预测
     */
    @Serializable
    data class HandicapPrediction(
        val predictedHandicap: Double,
        val predictedHomeWater: Double,
        val predictedAwayWater: Double,
        val confidence: Double,
        val timeframe: Timeframe,
        val reasoning: String
    )

    /**
     * 特殊特征
     */
    @Serializable
    data class SpecialFeature(
        val type: SpecialFeatureType,
        val value: Double,
        val significance: SignificanceLevel,
        val impact: FeatureImpact
    )

    // 枚举类型
    enum class WaterChangeType {
        RISE, DROP, STABLE, VOLATILE
    }

    enum class StakeLevel {
        AVOID, VERY_LOW, LOW, MEDIUM, HIGH, VERY_HIGH
    }

    enum class RiskType {
        MARKET_VOLATILITY, LIQUIDITY, TIMING, INFORMATION_ASYMMETRY,
        SPECIAL_EVENT, WEATHER, INJURY, REFEREE, VENUE
    }

    enum class SeverityLevel {
        LOW, MEDIUM, HIGH, CRITICAL
    }

    enum class TrendDirection {
        UPWARD, DOWNWARD, SIDEWAYS, UNCLEAR
    }

    enum class SentimentTrend {
        BULLISH, BEARISH, NEUTRAL, MIXED
    }

    enum class Timeframe {
        SHORT_TERM, // 赛前几小时
        MEDIUM_TERM, // 赛前几天
        LONG_TERM // 赛季长期
    }

    enum class SpecialFeatureType {
        QUARTER_BALL, // 0.25球盘
        DEATH_HANDICAP, // 生死盘
        CROSS_ZERO, // 跨越0球
        PUSH_HANDICAP, // 走盘盘口
        WATER_EXTREME, // 极端水位
        MARKET_MISMATCH, // 市场错配
        ARBITRAGE_OPPORTUNITY, // 套利机会
        SMART_MONEY_DETECTED // 聪明钱检测
    }

    enum class SignificanceLevel {
        LOW, MEDIUM, HIGH, VERY_HIGH
    }

    enum class FeatureImpact {
        POSITIVE, NEGATIVE, NEUTRAL, MIXED
    }

    /**
     * 执行亚盘深度分析
     */
    suspend fun analyzeAsianHandicap(
        match: MatchEntity,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?,
        league: LeagueEntity?,
        marketData: MarketData
    ): Flow<AsianHandicapAnalysis> = flow {
        try {
            // 1. 收集盘口变动历史
            val handicapMovement = analyzeHandicapMovement(match, marketData)

            // 2. 分析水位
            val waterAnalysis = analyzeWater(match, marketData)

            // 3. 分析盘口合理性
            val fairnessScore = calculateFairnessScore(match, homeTeam, awayTeam, league)
            val marketEfficiency = calculateMarketEfficiency(marketData)
            val bookmakerEdge = calculateBookmakerEdge(match, waterAnalysis)

            // 4. 寻找价值投注机会
            val valueBets = findValueBettingOpportunities(match, homeTeam, awayTeam, waterAnalysis)

            // 5. 识别风险因素
            val riskFactors = identifyRiskFactors(match, homeTeam, awayTeam, league, marketData)

            // 6. 历史对比分析
            val historicalComparison = compareWithHistory(match, homeTeam, awayTeam)

            // 7. 分析市场情绪
            val marketSentiment = analyzeMarketSentiment(marketData)

            // 8. 预测未来盘口
            val prediction = predictHandicap(match, marketData, handicapMovement)

            // 9. 识别特殊特征
            val specialFeatures = identifySpecialFeatures(match, marketData, waterAnalysis)

            val analysis = AsianHandicapAnalysis(
                matchId = match.id,
                initialHandicap = match.initialHandicap,
                liveHandicap = match.liveHandicap,
                handicapMovement = handicapMovement,
                waterAnalysis = waterAnalysis,
                waterMovement = analyzeWaterMovement(marketData),
                fairnessScore = fairnessScore,
                marketEfficiency = marketEfficiency,
                bookmakerEdge = bookmakerEdge,
                valueBettingOpportunities = valueBets,
                riskFactors = riskFactors,
                historicalComparison = historicalComparison,
                marketSentiment = marketSentiment,
                prediction = prediction,
                specialFeatures = specialFeatures
            )

            emit(analysis)
        } catch (e: Exception) {
            throw AsianHandicapAnalysisException("Failed to analyze Asian handicap", e)
        }
    }

    /**
     * 分析盘口变动
     */
    private fun analyzeHandicapMovement(
        match: MatchEntity,
        marketData: MarketData
    ): List<HandicapMovement> {
        val movements = mutableListOf<HandicapMovement>()

        // 添加初始盘口
        movements.add(
            HandicapMovement(
                timestamp = match.createdAt,
                handicap = match.initialHandicap,
                homeWater = match.initialHomeWater,
                awayWater = match.initialAwayWater,
                reason = "Initial handicap"
            )
        )

        // 添加市场数据中的变动
        marketData.handicapHistory.forEach { history ->
            movements.add(
                HandicapMovement(
                    timestamp = history.timestamp,
                    handicap = history.handicap,
                    homeWater = history.homeWater,
                    awayWater = history.awayWater,
                    volume = history.volume,
                    reason = history.reason
                )
            )
        }

        // 按时间排序
        return movements.sortedBy { it.timestamp }
    }

    /**
     * 分析水位
     */
    private fun analyzeWater(
        match: MatchEntity,
        marketData: MarketData
    ): WaterAnalysis {
        val currentHomeWater = match.liveHomeWater
        val currentAwayWater = match.liveAwayWater
        val waterDifference = currentHomeWater - currentAwayWater

        // 计算隐含概率
        val impliedProbability = calculateImpliedProbability(currentHomeWater, currentAwayWater)

        // 计算真实概率（基于模型）
        val trueProbability = calculateTrueProbability(match, marketData)

        // 价值缺口
        val valueGap = trueProbability - impliedProbability

        // 判断水位合理性
        val isWaterReasonable = isWaterReasonable(currentHomeWater, currentAwayWater)

        // 计算水位压力
        val waterPressure = calculateWaterPressure(currentHomeWater, currentAwayWater)

        // 预测水位变化
        val expectedWaterChange = predictWaterChange(marketData)

        // 计算水位稳定性
        val waterStability = calculateWaterStability(marketData)

        return WaterAnalysis(
            currentHomeWater = currentHomeWater,
            currentAwayWater = currentAwayWater,
            waterDifference = waterDifference,
            impliedProbability = impliedProbability,
            trueProbability = trueProbability,
            valueGap = valueGap,
            isWaterReasonable = isWaterReasonable,
            waterPressure = waterPressure,
            expectedWaterChange = expectedWaterChange,
            waterStability = waterStability
        )
    }

    /**
     * 计算隐含概率
     */
    private fun calculateImpliedProbability(homeWater: Double, awayWater: Double): Double {
        val homeImplied = 1.0 / homeWater
        val awayImplied = 1.0 / awayWater
        val margin = homeImplied + awayImplied - 1.0

        // 调整后的概率
        return homeImplied / (1.0 + margin)
    }

    /**
     * 计算真实概率
     */
    private fun calculateTrueProbability(match: MatchEntity, marketData: MarketData): Double {
        // 这里可以集成机器学习模型
        // 暂时使用简化逻辑
        val baseProb = 0.5
        val handicapFactor = match.liveHandicap * 0.1
        val waterFactor = (match.liveHomeWater - 1.0) * 0.05

        return (baseProb + handicapFactor + waterFactor).coerceIn(0.0, 1.0)
    }

    /**
     * 判断水位是否合理
     */
    private fun isWaterReasonable(homeWater: Double, awayWater: Double): Boolean {
        return when {
            homeWater < 0.75 || awayWater < 0.75 -> false
            homeWater > 1.25 || awayWater > 1.25 -> false
            abs(homeWater - awayWater) > 0.4 -> false
            else -> true
        }
    }

    /**
     * 计算水位压力
     */
    private fun calculateWaterPressure(homeWater: Double, awayWater: Double): Double {
        // 水位越低，压力越大
        val homePressure = when {
            homeWater < 0.85 -> 1.0 - ((0.85 - homeWater) / 0.35)
            else -> 0.5
        }

        val awayPressure = when {
            awayWater < 0.85 -> 1.0 - ((0.85 - awayWater) / 0.35)
            else -> 0.5
        }

        return maxOf(homePressure, awayPressure)
    }

    /**
     * 预测水位变化
     */
    private fun predictWaterChange(marketData: MarketData): Double {
        if (marketData.waterHistory.size < 2) return 0.0

        val recentChanges = marketData.waterHistory.takeLast(5)
        var totalChange = 0.0

        for (i in 1 until recentChanges.size) {
            totalChange += recentChanges[i].homeWater - recentChanges[i-1].homeWater
            totalChange += recentChanges[i].awayWater - recentChanges[i-1].awayWater
        }

        return totalChange / (recentChanges.size - 1)
    }

    /**
     * 计算水位稳定性
     */
    private fun calculateWaterStability(marketData: MarketData): Double {
        if (marketData.waterHistory.size < 3) return 1.0

        val changes = mutableListOf<Double>()
        for (i in 1 until marketData.waterHistory.size) {
            val prev = marketData.waterHistory[i-1]
            val curr = marketData.waterHistory[i]

            val homeChange = abs(curr.homeWater - prev.homeWater)
            val awayChange = abs(curr.awayWater - prev.awayWater)

            changes.add(homeChange + awayChange)
        }

        val averageChange = changes.average()
        val variance = changes.map { (it - averageChange) * (it - averageChange) }.average()

        // 方差越小，稳定性越高
        return exp(-variance)
    }

    /**
     * 分析水位变动
     */
    private fun analyzeWaterMovement(marketData: MarketData): List<WaterMovement> {
        val movements = mutableListOf<WaterMovement>()

        if (marketData.waterHistory.size < 2) return movements

        for (i in 1 until marketData.waterHistory.size) {
            val prev = marketData.waterHistory[i-1]
            val curr = marketData.waterHistory[i]

            val homeChange = curr.homeWater - prev.homeWater
            val awayChange = curr.awayWater - prev.awayWater
            val totalChange = homeChange + awayChange

            val changeType = when {
                abs(totalChange) < 0.01 -> WaterChangeType.STABLE
                abs(totalChange) > 0.05 -> WaterChangeType.VOLATILE
                totalChange > 0 -> WaterChangeType.RISE
                else -> WaterChangeType.DROP
            }

            movements.add(
                WaterMovement(
                    timestamp = curr.timestamp,
                    homeWater = curr.homeWater,
                    awayWater = curr.awayWater,
                    changeType = changeType,
                    magnitude = abs(totalChange)
                )
            )
        }

        return movements
    }

    /**
     * 计算公平性分数
     */
    private fun calculateFairnessScore(
        match: MatchEntity,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?,
        league: LeagueEntity?
    ): Double {
        var score = 50.0

        // 1. 球队实力对比
        val eloDifference = (homeTeam?.eloRating ?: 1500.0) - (awayTeam?.eloRating ?: 1500.0)
        val expectedHandicap = eloDifference / 400.0 // 简化计算
        val actualHandicap = match.liveHandicap

        // 盘口与实力匹配度
        val handicapMatch = 1.0 - min(abs(expectedHandicap - actualHandicap) / 2.0, 1.0)
        score += handicapMatch * 20

        // 2. 水位合理性
        val homeWater = match.liveHomeWater
        val awayWater = match.liveAwayWater

        if (homeWater in 0.8..1.2 && awayWater in 0.8..1.2) {
            score += 15
        }

        // 3. 水位差
        val waterDiff = abs(homeWater - awayWater)
        if (waterDiff < 0.2) {
            score += 10
        } else if (waterDiff < 0.3) {
            score += 5
        }

        // 4. 联赛特征
        league?.let {
            val leagueAvgGoals = it.avgGoalsPerGame
            val expectedTotalGoals = leagueAvgGoals

            // 这里可以添加更多联赛特征分析
            score += 5
        }

        // 5. 盘口变动合理性
        val handicapChange = match.handicapChange
        if (abs(handicapChange) < 0.25) {
            score += 10
        }

        return score.coerceIn(0.0, 100.0)
    }

    /**
     * 计算市场效率
     */
    private fun calculateMarketEfficiency(marketData: MarketData): Double {
        // 市场效率：价格反映信息的程度
        // 简化计算：基于波动性和成交量
        var efficiency = 50.0

        // 1. 波动性分析
        if (marketData.handicapHistory.isNotEmpty()) {
            val handicaps = marketData.handicapHistory.map { it.handicap }
            val avgHandicap = handicaps.average()
            val variance = handicaps.map { (it - avgHandicap) * (it - avgHandicap) }.average()

            // 方差越小，效率越高
            efficiency += (1.0 - min(variance, 1.0)) * 20
        }

        // 2. 成交量分析
        val totalVolume = marketData.handicapHistory.sumOf { it.volume ?: 0.0 }
        if (totalVolume > 1000) { // 假设1000为合理成交量
            efficiency += 15
        }

        // 3. 买卖价差
        val spread = marketData.bidAskSpread ?: 0.0
        if (spread < 0.05) {
            efficiency += 15
        }

        return efficiency.coerceIn(0.0, 100.0)
    }

    /**
     * 计算庄家优势
     */
    private fun calculateBookmakerEdge(match: MatchEntity, waterAnalysis: WaterAnalysis): Double {
        // 庄家优势 = 1 - (1/主队水位 + 1/客队水位)
        val homeImplied = 1.0 / match.liveHomeWater
        val awayImplied = 1.0 / match.liveAwayWater

        return 1.0 - (homeImplied + awayImplied)
    }

    /**
     * 寻找价值投注机会
     */
    private fun findValueBettingOpportunities(
        match: MatchEntity,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?,
        waterAnalysis: WaterAnalysis
    ): List<ValueBet> {
        val opportunities = mutableListOf<ValueBet>()

        // 1. 主队价值分析
        val homeEdge = waterAnalysis.trueProbability - waterAnalysis.impliedProbability
        if (homeEdge > 0.05) {
            opportunities.add(
                ValueBet(
                    market = "亚洲让球盘",
                    side = "主队",
                    currentOdds = match.liveHomeWater,
                    fairOdds = 1.0 / waterAnalysis.trueProbability,
                    edge = homeEdge * 100,
                    confidence = min(homeEdge * 10, 0.9),
                    stakeRecommendation = when {
                        homeEdge > 0.1 -> StakeLevel.HIGH
                        homeEdge > 0.07 -> StakeLevel.MEDIUM
                        else -> StakeLevel.LOW
                    },
                    rationale = "基于模型计算，主队真实胜率高于市场隐含概率"
                )
            )
        }

        // 2. 客队价值分析
        val awayTrueProb = 1.0 - waterAnalysis.trueProbability
        val awayImpliedProb = 1.0 - waterAnalysis.impliedProbability
        val awayEdge = awayTrueProb - awayImpliedProb

        if (awayEdge > 0.05) {
            opportunities.add(
                ValueBet(
                    market = "亚洲让球盘",
                    side = "客队",
                    currentOdds = match.liveAwayWater,
                    fairOdds = 1.0 / awayTrueProb,
                    edge = awayEdge * 100,
                    confidence = min(awayEdge * 10, 0.9),
                    stakeRecommendation = when {
                        awayEdge > 0.1 -> StakeLevel.HIGH
                        awayEdge > 0.07 -> StakeLevel.MEDIUM
                        else -> StakeLevel.LOW
                    },
                    rationale = "基于模型计算，客队真实胜率高于市场隐含概率"
                )
            )
        }

        // 3. 大小球价值分析
        val totalGoalsExpected = calculateExpectedTotalGoals(match, homeTeam, awayTeam)
        val overUnderLine = match.liveOverUnder

        if (overUnderLine != null) {
            val overEdge = totalGoalsExpected - overUnderLine

            if (abs(overEdge) > 0.3) {
                val side = if (overEdge > 0) "大球" else "小球"
                val odds = if (overEdge > 0) match.liveOverWater else match.liveUnderWater

                opportunities.add(
                    ValueBet(
                        market = "大小球",
                        side = side,
                        currentOdds = odds,
                        fairOdds = calculateFairOverUnderOdds(totalGoalsExpected, overUnderLine, side == "大球"),
                        edge = abs(overEdge) * 30,
                        confidence = min(abs(overEdge) * 3, 0.8),
                        stakeRecommendation = when {
                            abs(overEdge) > 0.5 -> StakeLevel.MEDIUM
                            abs(overEdge) > 0.3 -> StakeLevel.LOW
                            else -> StakeLevel.VERY_LOW
                        },
                        rationale = "预期总进球与盘口存在显著差异"
                    )
                )
            }
        }

        return opportunities
    }

    /**
     * 计算预期总进球
     */
    private fun calculateExpectedTotalGoals(
        match: MatchEntity,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?
    ): Double {
        val homeAttack = homeTeam?.attackStrength ?: 1.0
        val homeDefense = homeTeam?.defenseStrength ?: 1.0
        val awayAttack = awayTeam?.attackStrength ?: 1.0
        val awayDefense = awayTeam?.defenseStrength ?: 1.0

        // 基础预期
        val baseHomeGoals = 1.5 * homeAttack / awayDefense
        val baseAwayGoals = 1.2 * awayAttack / homeDefense

        // 考虑主场优势
        val homeAdvantage = homeTeam?.homeAdvantage ?: 1.0

        return (baseHomeGoals * homeAdvantage + baseAwayGoals).coerceIn(1.0, 5.0)
    }

    /**
     * 计算公平大小球赔率
     */
    private fun calculateFairOverUnderOdds(
        expectedGoals: Double,
        line: Double,
        isOver: Boolean
    ): Double {
        // 简化计算：使用正态分布
        val stdDev = 1.5 // 标准差
        val zScore = (expectedGoals - line) / stdDev

        val probability = if (isOver) {
            // P(X > line)
            1.0 - cumulativeNormalDistribution(zScore)
        } else {
            // P(X < line)
            cumulativeNormalDistribution(zScore)
        }

        // 包含庄家优势
        return 0.95 / probability
    }

    /**
     * 正态分布累积函数
     */
    private fun cumulativeNormalDistribution(x: Double): Double {
        val t = 1.0 / (1.0 + 0.2316419 * abs(x))
        val d = 0.3989423 * exp(-x * x / 2.0)
        var probability = d * t * (0.3193815 + t * (-0.3565638 + t * (1.7814779 + t * (-1.821256 + t * 1.3302744))))

        if (x > 0) {
            probability = 1.0 - probability
        }

        return probability
    }

    /**
     * 识别风险因素
     */
    private fun identifyRiskFactors(
        match: MatchEntity,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?,
        league: LeagueEntity?,
        marketData: MarketData
    ): List<RiskFactor> {
        val risks = mutableListOf<RiskFactor>()

        // 1. 市场波动性风险
        if (marketData.handicapHistory.size >= 3) {
            val handicaps = marketData.handicapHistory.map { it.handicap }
            val variance = calculateVariance(handicaps)

            if (variance > 0.1) {
                risks.add(
                    RiskFactor(
                        type = RiskType.MARKET_VOLATILITY,
                        severity = when {
                            variance > 0.2 -> SeverityLevel.HIGH
                            variance > 0.15 -> SeverityLevel.MEDIUM
                            else -> SeverityLevel.LOW
                        },
                        impact = min(variance * 5, 1.0),
                        description = "盘口波动性较高，市场不确定性大",
                        mitigation = "等待市场稳定或降低投注额"
                    )
                )
            }
        }

        // 2. 流动性风险
        val totalVolume = marketData.handicapHistory.sumOf { it.volume ?: 0.0 }
        if (totalVolume < 500) {
            risks.add(
                RiskFactor(
                    type = RiskType.LIQUIDITY,
                    severity = when {
                        totalVolume < 100 -> SeverityLevel.HIGH
                        totalVolume < 300 -> SeverityLevel.MEDIUM
                        else -> SeverityLevel.LOW
                    },
                    impact = 1.0 - (totalVolume / 500.0),
                    description = "市场流动性不足，可能导致较大买卖价差",
                    mitigation = "降低单注金额，避免大额投注"
                )
            )
        }

        // 3. 时机风险
        val timeToMatch = match.matchTime - System.currentTimeMillis()
        val hoursToMatch = timeToMatch / (1000 * 60 * 60.0)

        if (hoursToMatch < 1) {
            risks.add(
                RiskFactor(
                    type = RiskType.TIMING,
                    severity = SeverityLevel.HIGH,
                    impact = 0.8,
                    description = "比赛即将开始，市场反应时间有限",
                    mitigation = "立即决策或放弃投注"
                )
            )
        }

        // 4. 信息不对称风险
        if (match.weather != null || match.referee != null) {
            // 有额外信息，风险较低
        } else {
            risks.add(
                RiskFactor(
                    type = RiskType.INFORMATION_ASYMMETRY,
                    severity = SeverityLevel.MEDIUM,
                    impact = 0.4,
                    description = "缺乏比赛细节信息（天气、裁判等）",
                    mitigation = "等待赛前信息或参考历史数据"
                )
            )
        }

        // 5. 伤病风险
        val homeInjuries = homeTeam?.let { countInjuredPlayers(it) } ?: 0
        val awayInjuries = awayTeam?.let { countInjuredPlayers(it) } ?: 0

        if (homeInjuries > 2 || awayInjuries > 2) {
            risks.add(
                RiskFactor(
                    type = RiskType.INJURY,
                    severity = when {
                        homeInjuries > 3 || awayInjuries > 3 -> SeverityLevel.HIGH
                        homeInjuries > 2 || awayInjuries > 2 -> SeverityLevel.MEDIUM
                        else -> SeverityLevel.LOW
                    },
                    impact = min((homeInjuries + awayInjuries) / 10.0, 0.7),
                    description = "球队有重要球员伤缺",
                    mitigation = "调整预期，参考替补球员表现"
                )
            )
        }

        return risks
    }

    /**
     * 计算方差
     */
    private fun calculateVariance(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0

        val mean = values.average()
        return values.map { (it - mean) * (it - mean) }.average()
    }

    /**
     * 统计受伤球员数量（简化版）
     */
    private fun countInjuredPlayers(team: TeamEntity): Int {
        // 这里应该从数据库查询球员状态
        // 暂时返回随机值用于演示
        return (0..5).random()
    }

    /**
     * 历史对比分析
     */
    private fun compareWithHistory(
        match: MatchEntity,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?
    ): HistoricalComparison {
        // 这里应该查询数据库获取历史数据
        // 暂时返回模拟数据

        return HistoricalComparison(
            similarMatches = 45,
            winRate = 0.62,
            coverRate = 0.58,
            pushRate = 0.12,
            averageMargin = 0.85,
            trend = TrendDirection.UPWARD
        )
    }

    /**
     * 分析市场情绪
     */
    private fun analyzeMarketSentiment(marketData: MarketData): MarketSentiment {
        // 简化分析

        return MarketSentiment(
            homeSentiment = 0.3,
            awaySentiment = -0.2,
            sentimentTrend = SentimentTrend.BULLISH,
            smartMoneyIndicator = 0.65,
            publicMoneyIndicator = 0.35,
            divergence = 0.3
        )
    }

    /**
     * 预测未来盘口
     */
    private fun predictHandicap(
        match: MatchEntity,
        marketData: MarketData,
        handicapMovement: List<HandicapMovement>
    ): HandicapPrediction {
        if (handicapMovement.size < 2) {
            return HandicapPrediction(
                predictedHandicap = match.liveHandicap,
                predictedHomeWater = match.liveHomeWater,
                predictedAwayWater = match.liveAwayWater,
                confidence = 0.5,
                timeframe = Timeframe.SHORT_TERM,
                reasoning = "数据不足，维持当前盘口"
            )
        }

        // 分析趋势
        val recentMovements = handicapMovement.takeLast(5)
        val handicapTrend = calculateTrend(recentMovements.map { it.handicap })
        val waterTrend = calculateTrend(recentMovements.map { it.homeWater })

        // 预测
        val predictedHandicap = match.liveHandicap + handicapTrend * 0.1
        val predictedHomeWater = match.liveHomeWater + waterTrend * 0.05
        val predictedAwayWater = 2.0 - predictedHomeWater // 简化

        val confidence = when {
            recentMovements.size >= 5 -> 0.7
            recentMovements.size >= 3 -> 0.6
            else -> 0.5
        }

        return HandicapPrediction(
            predictedHandicap = predictedHandicap,
            predictedHomeWater = predictedHomeWater,
            predictedAwayWater = predictedAwayWater,
            confidence = confidence,
            timeframe = Timeframe.SHORT_TERM,
            reasoning = "基于近期${recentMovements.size}次盘口变动趋势预测"
        )
    }

    /**
     * 计算趋势
     */
    private fun calculateTrend(values: List<Double>): Double {
        if (values.size < 2) return 0.0

        val x = List(values.size) { it.toDouble() }
        val y = values

        val n = x.size.toDouble()
        val sumX = x.sum()
        val sumY = y.sum()
        val sumXY = x.zip(y).sumOf { it.first * it.second }
        val sumX2 = x.sumOf { it * it }

        val slope = (n * sumXY - sumX * sumY) / (n * sumX2 - sumX * sumX)

        return slope
    }

    /**
     * 识别特殊特征
     */
    private fun identifySpecialFeatures(
        match: MatchEntity,
        marketData: MarketData,
        waterAnalysis: WaterAnalysis
    ): List<SpecialFeature> {
        val features = mutableListOf<SpecialFeature>()

        // 1. 四分之一球盘
        if (match.liveHandicap % 0.25 == 0.0 && match.liveHandicap % 0.5 != 0.0) {
            features.add(
                SpecialFeature(
                    type = SpecialFeatureType.QUARTER_BALL,
                    value = match.liveHandicap,
                    significance = SignificanceLevel.HIGH,
                    impact = FeatureImpact.MIXED
                )
            )
        }

        // 2. 生死盘（半球盘）
        if (abs(match.liveHandicap % 0.5) < 0.01) {
            features.add(
                SpecialFeature(
                    type = SpecialFeatureType.DEATH_HANDICAP,
                    value = match.liveHandicap,
                    significance = SignificanceLevel.VERY_HIGH,
                    impact = FeatureImpact.MIXED
                )
            )
        }

        // 3. 跨越0球
        if (match.initialHandicap * match.liveHandicap < 0) {
            features.add(
                SpecialFeature(
                    type = SpecialFeatureType.CROSS_ZERO,
                    value = abs(match.liveHandicap - match.initialHandicap),
                    significance = SignificanceLevel.HIGH,
                    impact = FeatureImpact.POSITIVE
                )
            )
        }

        // 4. 极端水位
        if (match.liveHomeWater < 0.8 || match.liveAwayWater < 0.8) {
            features.add(
                SpecialFeature(
                    type = SpecialFeatureType.WATER_EXTREME,
                    value = min(match.liveHomeWater, match.liveAwayWater),
                    significance = SignificanceLevel.MEDIUM,
                    impact = FeatureImpact.NEGATIVE
                )
            )
        }

        // 5. 市场错配
        val expectedHandicap = calculateExpectedHandicap(match)
        if (abs(match.liveHandicap - expectedHandicap) > 0.3) {
            features.add(
                SpecialFeature(
                    type = SpecialFeatureType.MARKET_MISMATCH,
                    value = match.liveHandicap - expectedHandicap,
                    significance = SignificanceLevel.HIGH,
                    impact = FeatureImpact.POSITIVE
                )
            )
        }

        return features
    }

    /**
     * 计算预期盘口
     */
    private fun calculateExpectedHandicap(match: MatchEntity): Double {
        // 简化计算
        return match.initialHandicap * 0.8 + match.liveHandicap * 0.2
    }

    /**
     * 生成分析报告
     */
    fun generateAnalysisReport(analysis: AsianHandicapAnalysis): String {
        return buildString {
            appendln("=== 亚盘深度分析报告 ===")
            appendln("分析时间: ${Date(analysis.analysisTime)}")
            appendln("比赛ID: ${analysis.matchId}")
            appendln()

            appendln("1. 盘口分析")
            appendln("   初始盘口: ${analysis.initialHandicap}")
            appendln("   即时盘口: ${analysis.liveHandicap}")
            appendln("   盘口变动次数: ${analysis.handicapMovement.size}")
            appendln()

            appendln("2. 水位分析")
            appendln("   主队水位: ${analysis.waterAnalysis.currentHomeWater}")
            appendln("   客队水位: ${analysis.waterAnalysis.currentAwayWater}")
            appendln("   水位差: ${analysis.waterAnalysis.waterDifference}")
            appendln("   隐含概率: ${String.format("%.1f%%", analysis.waterAnalysis.impliedProbability * 100)}")
            appendln("   真实概率: ${String.format("%.1f%%", analysis.waterAnalysis.trueProbability * 100)}")
            appendln("   价值缺口: ${String.format("%.1f%%", analysis.waterAnalysis.valueGap * 100)}")
            appendln()

            appendln("3. 市场评估")
            appendln("   公平性评分: ${String.format("%.1f/100", analysis.fairnessScore)}")
            appendln("   市场效率: ${String.format("%.1f/100", analysis.marketEfficiency)}")
            appendln("   庄家优势: ${String.format("%.1f%%", analysis.bookmakerEdge * 100)}")
            appendln()

            appendln("4. 价值投注机会")
            if (analysis.valueBettingOpportunities.isEmpty()) {
                appendln("   未发现明显价值投注机会")
            } else {
                analysis.valueBettingOpportunities.forEach { bet ->
                    appendln("   ${bet.market} - ${bet.side}")
                    appendln("   当前赔率: ${bet.currentOdds}, 公平赔率: ${String.format("%.3f", bet.fairOdds)}")
                    appendln("   优势: ${String.format("%.1f%%", bet.edge)}, 置信度: ${String.format("%.1f%%", bet.confidence * 100)}")
                    appendln("   投注建议: ${bet.stakeRecommendation}")
                    appendln("   理由: ${bet.rationale}")
                    appendln()
                }
            }

            appendln("5. 风险因素")
            if (analysis.riskFactors.isEmpty()) {
                appendln("   无明显风险因素")
            } else {
                analysis.riskFactors.forEach { risk ->
                    appendln("   ${risk.type} - 严重程度: ${risk.severity}")
                    appendln("   影响程度: ${String.format("%.1f%%", risk.impact * 100)}")
                    appendln("   描述: ${risk.description}")
                    risk.mitigation?.let { appendln("   缓解措施: $it") }
                    appendln()
                }
            }

            appendln("6. 历史对比")
            appendln("   相似比赛: ${analysis.historicalComparison.similarMatches}场")
            appendln("   胜率: ${String.format("%.1f%%", analysis.historicalComparison.winRate * 100)}")
            appendln("   赢盘率: ${String.format("%.1f%%", analysis.historicalComparison.coverRate * 100)}")
            appendln("   走盘率: ${String.format("%.1f%%", analysis.historicalComparison.pushRate * 100)}")
            appendln("   平均赢盘幅度: ${String.format("%.2f球", analysis.historicalComparison.averageMargin)}")
            appendln("   趋势: ${analysis.historicalComparison.trend}")
            appendln()

            appendln("7. 市场情绪")
            appendln("   主队情绪: ${analysis.marketSentiment.homeSentiment}")
            appendln("   客队情绪: ${analysis.marketSentiment.awaySentiment}")
            appendln("   情绪趋势: ${analysis.marketSentiment.sentimentTrend}")
            appendln("   聪明钱指标: ${analysis.marketSentiment.smartMoneyIndicator}")
            appendln("   大众资金指标: ${analysis.marketSentiment.publicMoneyIndicator}")
            appendln()

            appendln("8. 盘口预测")
            appendln("   预测盘口: ${analysis.prediction.predictedHandicap}")
            appendln("   预测主队水位: ${analysis.prediction.predictedHomeWater}")
            appendln("   预测客队水位: ${analysis.prediction.predictedAwayWater}")
            appendln("   置信度: ${String.format("%.1f%%", analysis.prediction.confidence * 100)}")
            appendln("   时间范围: ${analysis.prediction.timeframe}")
            appendln("   预测依据: ${analysis.prediction.reasoning}")
            appendln()

            appendln("9. 特殊特征")
            if (analysis.specialFeatures.isEmpty()) {
                appendln("   无特殊盘口特征")
            } else {
                analysis.specialFeatures.forEach { feature ->
                    appendln("   ${feature.type} - 数值: ${feature.value}")
                    appendln("   显著性: ${feature.significance}, 影响: ${feature.impact}")
                    appendln()
                }
            }

            appendln("=== 分析结束 ===")
        }
    }
}

/**
 * 市场数据
 */
@Serializable
data class MarketData(
    val handicapHistory: List<HandicapHistory>,
    val waterHistory: List<WaterHistory>,
    val bidAskSpread: Double? = null,
    val volume: Double? = null,
    val openInterest: Double? = null
)

@Serializable
data class HandicapHistory(
    val timestamp: Long,
    val handicap: Double,
    val homeWater: Double,
    val awayWater: Double,
    val volume: Double? = null,
    val reason: String? = null
)

@Serializable
data class WaterHistory(
    val timestamp: Long,
    val homeWater: Double,
    val awayWater: Double
)

/**
 * 亚盘分析异常
 */
class AsianHandicapAnalysisException(message: String, cause: Throwable? = null) :
    Exception(message, cause)