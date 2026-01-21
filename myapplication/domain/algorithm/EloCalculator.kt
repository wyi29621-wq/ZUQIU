package com.yourcompany.myapplication.domain.algorithm.elo

import com.yourcompany.myapplication.data.database.entity.MatchEntity
import com.yourcompany.myapplication.data.database.entity.TeamEntity
import com.yourcompany.myapplication.domain.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.*

@Singleton
class EloCalculator @Inject constructor() {

    private val json = Json { prettyPrint = true }
    private val scope = CoroutineScope(Dispatchers.Default)

    // ELO配置
    data class EloConfig(
        val kFactorBase: Double = 32.0,
        val kFactorHigh: Double = 50.0,
        val kFactorLow: Double = 20.0,
        val homeAdvantage: Double = 100.0,
        val goalWeight: Double = 0.3,
        val goalExponent: Double = 1.5,
        val marginWeight: Double = 1.0,
        val competitionWeight: Double = 1.0,
        val decayFactor: Double = 0.001,
        val minRating: Double = 1000.0,
        val maxRating: Double = 2500.0,
        val ratingFloor: Double = 1300.0,
        val ratingCeiling: Double = 2200.0
    )

    // ELO预测结果
    @Serializable
    data class EloPredictionResult(
        val matchId: Long,
        val predictionTime: Long = System.currentTimeMillis(),

        // 球队信息
        val homeTeam: TeamInfo,
        val awayTeam: TeamInfo,

        // ELO评分
        val homeElo: Double,
        val awayElo: Double,
        val eloDifference: Double,
        val homeEffectiveElo: Double, // 考虑主场优势
        val awayEffectiveElo: Double,

        // 概率预测
        val homeWinProbability: Double,
        val drawProbability: Double,
        val awayWinProbability: Double,

        // 进球预测
        val expectedHomeGoals: Double,
        val expectedAwayGoals: Double,
        val expectedTotalGoals: Double,

        // 预测准确性指标
        val confidence: Double,
        val modelCertainty: Double,

        // 投注建议
        val bettingRecommendations: List<BettingRecommendation>,

        // 风险分析
        val riskAssessment: RiskAssessment,

        // 历史数据
        val historicalContext: HistoricalContext,

        // 特殊因素
        val specialFactors: List<SpecialFactor>
    ) {
        // 格式化输出
        fun formatReport(): String {
            return buildString {
                appendln("=== ELO算法预测报告 ===")
                appendln("比赛: ${homeTeam.name} vs ${awayTeam.name}")
                appendln("预测时间: ${Date(predictionTime)}")
                appendln()

                appendln("1. ELO评分分析")
                appendln("   主队ELO: ${homeElo.toInt()} (主场加成后: ${homeEffectiveElo.toInt()})")
                appendln("   客队ELO: ${awayElo.toInt()} (客场调整后: ${awayEffectiveElo.toInt()})")
                appendln("   ELO分差: ${eloDifference.toInt()}")
                appendln()

                appendln("2. 胜平负概率")
                appendln("   主胜: ${String.format("%.1f%%", homeWinProbability * 100)}")
                appendln("   平局: ${String.format("%.1f%%", drawProbability * 100)}")
                appendln("   客胜: ${String.format("%.1f%%", awayWinProbability * 100)}")
                appendln()

                appendln("3. 进球预测")
                appendln("   主队预期进球: ${String.format("%.2f", expectedHomeGoals)}")
                appendln("   客队预期进球: ${String.format("%.2f", expectedAwayGoals)}")
                appendln("   总预期进球: ${String.format("%.2f", expectedTotalGoals)}")
                appendln()

                appendln("4. 预测置信度")
                appendln("   模型置信度: ${String.format("%.1f%%", confidence * 100)}")
                appendln("   确定性: ${String.format("%.1f%%", modelCertainty * 100)}")
                appendln()

                appendln("5. 投注建议")
                if (bettingRecommendations.isEmpty()) {
                    appendln("   无明确投注建议")
                } else {
                    bettingRecommendations.forEach { rec ->
                        appendln("   ${rec.market}: ${rec.selection}")
                        appendln("   赔率: ${String.format("%.2f", rec.odds)}")
                        appendln("   优势: ${String.format("%.1f%%", rec.edge * 100)}")
                        appendln("   投注额: ${rec.stakeLevel}")
                        appendln("   理由: ${rec.rationale}")
                        appendln()
                    }
                }

                appendln("6. 风险分析")
                appendln("   总体风险: ${riskAssessment.overallRisk}")
                appendln("   主要风险: ${riskAssessment.primaryRisks.joinToString(", ")}")
                appendln("   建议: ${riskAssessment.recommendation}")
                appendln()

                appendln("7. 历史背景")
                appendln("   历史交锋: ${historicalContext.headToHeadMatches}场")
                appendln("   主队历史胜率: ${String.format("%.1f%%", historicalContext.homeTeamWinRate * 100)}")
                appendln("   客队历史胜率: ${String.format("%.1f%%", historicalContext.awayTeamWinRate * 100)}")
                appendln("   趋势: ${historicalContext.trend}")
                appendln()

                if (specialFactors.isNotEmpty()) {
                    appendln("8. 特殊因素")
                    specialFactors.forEach { factor ->
                        appendln("   ${factor.type}: ${factor.description}")
                        appendln("   影响: ${factor.impact}")
                        appendln()
                    }
                }

                appendln("=== 报告结束 ===")
            }
        }
    }

    // 球队信息
    @Serializable
    data class TeamInfo(
        val id: Long? = null,
        val name: String,
        val shortName: String? = null,
        val country: String,
        val league: String? = null,
        val currentForm: String = "", // 最近5场格式如"WWDLW"
        val homeRecord: String = "", // 主场记录
        val awayRecord: String = "" // 客场记录
    )

    // 投注建议
    @Serializable
    data class BettingRecommendation(
        val market: String,
        val selection: String,
        val odds: Double,
        val edge: Double, // 优势百分比
        val confidence: Double,
        val stakeLevel: StakeLevel,
        val rationale: String,
        val expectedValue: Double
    )

    // 风险分析
    @Serializable
    data class RiskAssessment(
        val overallRisk: RiskLevel,
        val primaryRisks: List<String>,
        val riskScore: Double, // 0-100分
        val recommendation: String
    )

    // 历史背景
    @Serializable
    data class HistoricalContext(
        val headToHeadMatches: Int,
        val homeTeamWinRate: Double,
        val awayTeamWinRate: Double,
        val drawRate: Double,
        val averageGoals: Double,
        val trend: HistoricalTrend,
        val recentFormWeight: Double
    )

    // 特殊因素
    @Serializable
    data class SpecialFactor(
        val type: SpecialFactorType,
        val description: String,
        val impact: FactorImpact,
        val magnitude: Double
    )

    // 枚举类型
    enum class StakeLevel {
        AVOID, VERY_LOW, LOW, MEDIUM, HIGH, VERY_HIGH
    }

    enum class RiskLevel {
        VERY_LOW, LOW, MEDIUM, HIGH, VERY_HIGH
    }

    enum class HistoricalTrend {
        IMPROVING, DECLINING, STABLE, VOLATILE
    }

    enum class SpecialFactorType {
        DERBY_MATCH, CUP_FINAL, RELEGATION_BATTLE, TITLE_RACE,
        INJURY_CRISIS, MANAGER_CHANGE, WEATHER_EXTREME,
        EUROPEAN_HANGOVER, NEW_SIGNINGS, SUSPENSIONS
    }

    enum class FactorImpact {
        POSITIVE, NEGATIVE, NEUTRAL, MIXED
    }

    // 内部ELO评分状态
    private data class TeamEloState(
        val teamId: Long?,
        val teamName: String,
        var rating: Double,
        var matchesPlayed: Int = 0,
        var wins: Int = 0,
        var draws: Int = 0,
        var losses: Int = 0,
        var goalsScored: Int = 0,
        var goalsConceded: Int = 0,
        var homeMatches: Int = 0,
        var homeWins: Int = 0,
        var awayMatches: Int = 0,
        var awayWins: Int = 0,
        var recentForm: String = "", // 最近10场，W/D/L
        var lastUpdated: Long = System.currentTimeMillis(),
        var attackStrength: Double = 1.0,
        var defenseStrength: Double = 1.0,
        var homeAdvantage: Double = 1.0,
        var consistency: Double = 0.5, // 表现一致性 0-1
        var trend: Double = 0.0 // 近期趋势
    )

    // 内存中的ELO状态
    private val teamEloStates = mutableMapOf<String, TeamEloState>()
    private var config = EloConfig()

    /**
     * 预测比赛
     */
    suspend fun predictMatch(
        match: MatchEntity,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?,
        historicalData: HistoricalData? = null
    ): Flow<EloPredictionResult> = flow {
        try {
            // 1. 准备球队数据
            val homeTeamInfo = createTeamInfo(homeTeam)
            val awayTeamInfo = createTeamInfo(awayTeam)

            // 2. 获取ELO评分
            val (homeElo, awayElo) = getTeamRatings(homeTeamInfo, awayTeamInfo)

            // 3. 计算有效ELO（考虑主场优势）
            val effectiveHomeElo = calculateEffectiveElo(homeElo, true, homeTeam)
            val effectiveAwayElo = calculateEffectiveElo(awayElo, false, awayTeam)

            // 4. 计算胜平负概率
            val (homeWinProb, drawProb, awayWinProb) = calculateWinDrawLoseProbabilities(
                effectiveHomeElo, effectiveAwayElo, homeTeam, awayTeam
            )

            // 5. 预测进球
            val (expectedHomeGoals, expectedAwayGoals) = predictGoals(
                homeElo, awayElo, homeTeam, awayTeam, historicalData
            )

            // 6. 计算置信度
            val confidence = calculateConfidence(homeWinProb, drawProb, awayWinProb)
            val modelCertainty = calculateModelCertainty(
                homeTeamInfo, awayTeamInfo, historicalData
            )

            // 7. 生成投注建议
            val bettingRecommendations = generateBettingRecommendations(
                homeWinProb, drawProb, awayWinProb,
                expectedHomeGoals, expectedAwayGoals,
                homeTeamInfo, awayTeamInfo
            )

            // 8. 风险分析
            val riskAssessment = assessRisk(
                homeTeamInfo, awayTeamInfo, historicalData,
                confidence, homeWinProb, awayWinProb
            )

            // 9. 历史背景
            val historicalContext = createHistoricalContext(
                homeTeamInfo, awayTeamInfo, historicalData
            )

            // 10. 识别特殊因素
            val specialFactors = identifySpecialFactors(
                match, homeTeam, awayTeam, historicalData
            )

            val result = EloPredictionResult(
                matchId = match.id,
                homeTeam = homeTeamInfo,
                awayTeam = awayTeamInfo,
                homeElo = homeElo,
                awayElo = awayElo,
                eloDifference = homeElo - awayElo,
                homeEffectiveElo = effectiveHomeElo,
                awayEffectiveElo = effectiveAwayElo,
                homeWinProbability = homeWinProb,
                drawProbability = drawProb,
                awayWinProbability = awayWinProb,
                expectedHomeGoals = expectedHomeGoals,
                expectedAwayGoals = expectedAwayGoals,
                expectedTotalGoals = expectedHomeGoals + expectedAwayGoals,
                confidence = confidence,
                modelCertainty = modelCertainty,
                bettingRecommendations = bettingRecommendations,
                riskAssessment = riskAssessment,
                historicalContext = historicalContext,
                specialFactors = specialFactors
            )

            emit(result)

            // 异步更新球队状态
            scope.launch {
                updateTeamStatesAfterPrediction(
                    homeTeamInfo, awayTeamInfo,
                    homeWinProb, drawProb, awayWinProb
                )
            }

        } catch (e: Exception) {
            throw EloPredictionException("ELO预测失败: ${e.message}", e)
        }
    }

    /**
     * 更新比赛结果后的ELO评分
     */
    suspend fun updateRatingsAfterMatch(
        match: MatchEntity,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?,
        actualResult: MatchResult
    ) {
        try {
            val homeTeamInfo = createTeamInfo(homeTeam)
            val awayTeamInfo = createTeamInfo(awayTeam)

            // 获取当前评分
            val homeState = getOrCreateTeamState(homeTeamInfo)
            val awayState = getOrCreateTeamState(awayTeamInfo)

            // 计算比赛重要性
            val matchImportance = calculateMatchImportance(match, homeState, awayState)

            // 计算K因子
            val homeK = calculateKFactor(homeState, matchImportance)
            val awayK = calculateKFactor(awayState, matchImportance)

            // 计算预期结果
            val homeExpected = calculateExpectedScore(homeState.rating, awayState.rating, true)
            val awayExpected = 1.0 - homeExpected

            // 计算实际结果得分
            val (homeActual, awayActual) = when (actualResult) {
                MatchResult.HOME_WIN -> Pair(1.0, 0.0)
                MatchResult.DRAW -> Pair(0.5, 0.5)
                MatchResult.AWAY_WIN -> Pair(0.0, 1.0)
            }

            // 计算比分调整因子
            val marginMultiplier = calculateMarginMultiplier(
                match.fullTimeHomeScore ?: 0,
                match.fullTimeAwayScore ?: 0
            )

            // 更新ELO评分
            val homeRatingChange = homeK * marginMultiplier * (homeActual - homeExpected)
            val awayRatingChange = awayK * marginMultiplier * (awayActual - awayExpected)

            homeState.rating = (homeState.rating + homeRatingChange)
                .coerceIn(config.minRating, config.maxRating)
            awayState.rating = (awayState.rating + awayRatingChange)
                .coerceIn(config.minRating, config.maxRating)

            // 更新统计数据
            updateTeamStatistics(
                homeState, awayState,
                actualResult,
                match.fullTimeHomeScore ?: 0,
                match.fullTimeAwayScore ?: 0,
                match.halfTimeHomeScore ?: 0,
                match.halfTimeAwayScore ?: 0
            )

            // 更新进攻防守强度
            updateTeamStrengths(
                homeState, awayState,
                match.fullTimeHomeScore ?: 0,
                match.fullTimeAwayScore ?: 0
            )

            // 更新最近表现
            updateRecentForm(homeState, awayState, actualResult)

            // 更新时间戳
            homeState.lastUpdated = System.currentTimeMillis()
            awayState.lastUpdated = System.currentTimeMillis()

            // 保存到内存
            teamEloStates[homeTeamInfo.name] = homeState
            teamEloStates[awayTeamInfo.name] = awayState

        } catch (e: Exception) {
            throw EloUpdateException("ELO评分更新失败: ${e.message}", e)
        }
    }

    /**
     * 创建球队信息
     */
    private fun createTeamInfo(team: TeamEntity?): TeamInfo {
        return if (team != null) {
            TeamInfo(
                id = team.id,
                name = team.teamName,
                shortName = team.shortName,
                country = team.country,
                league = team.league,
                currentForm = team.form,
                homeRecord = "", // 这里应该从数据库获取
                awayRecord = ""
            )
        } else {
            TeamInfo(
                name = "未知球队",
                country = "未知"
            )
        }
    }

    /**
     * 获取球队评分
     */
    private fun getTeamRatings(
        homeTeam: TeamInfo,
        awayTeam: TeamInfo
    ): Pair<Double, Double> {
        val homeState = getOrCreateTeamState(homeTeam)
        val awayState = getOrCreateTeamState(awayTeam)

        // 应用衰减因子（长时间未比赛的球队评分下降）
        val homeRating = applyRatingDecay(homeState)
        val awayRating = applyRatingDecay(awayState)

        return Pair(homeRating, awayRating)
    }

    /**
     * 获取或创建球队状态
     */
    private fun getOrCreateTeamState(team: TeamInfo): TeamEloState {
        return teamEloStates.getOrPut(team.name) {
            TeamEloState(
                teamId = team.id,
                teamName = team.name,
                rating = calculateInitialRating(team),
                attackStrength = 1.0,
                defenseStrength = 1.0,
                homeAdvantage = calculateInitialHomeAdvantage(team)
            )
        }
    }

    /**
     * 计算初始评分
     */
    private fun calculateInitialRating(team: TeamInfo): Double {
        // 根据球队基本信息计算初始ELO
        var rating = 1500.0

        // 联赛加成
        when (team.league) {
            "Premier League", "La Liga", "Bundesliga", "Serie A" -> rating += 100
            "Ligue 1", "Primeira Liga", "Eredivisie" -> rating += 50
        }

        // 最近表现加成
        val formScore = calculateFormScore(team.currentForm)
        rating += formScore * 50

        return rating.coerceIn(config.ratingFloor, config.ratingCeiling)
    }

    /**
     * 计算初始主场优势
     */
    private fun calculateInitialHomeAdvantage(team: TeamInfo): Double {
        var advantage = 1.0

        // 根据联赛调整
        when (team.league) {
            "Premier League" -> advantage = 1.12
            "La Liga" -> advantage = 1.10
            "Bundesliga" -> advantage = 1.15
            "Serie A" -> advantage = 1.08
            "Ligue 1" -> advantage = 1.10
            else -> advantage = 1.05
        }

        return advantage
    }

    /**
     * 计算表现分数
     */
    private fun calculateFormScore(form: String): Double {
        if (form.isEmpty()) return 0.5

        var score = 0.0
        form.forEach { result ->
            when (result) {
                'W' -> score += 1.0
                'D' -> score += 0.5
                'L' -> score += 0.0
            }
        }

        return score / form.length
    }

    /**
     * 应用评分衰减
     */
    private fun applyRatingDecay(state: TeamEloState): Double {
        val daysSinceUpdate = (System.currentTimeMillis() - state.lastUpdated) / (1000 * 60 * 60 * 24.0)

        if (daysSinceUpdate > 30) {
            // 每30天衰减1%
            val decayFactor = config.decayFactor * (daysSinceUpdate / 30.0)
            return state.rating * (1.0 - decayFactor)
        }

        return state.rating
    }

    /**
     * 计算有效ELO
     */
    private fun calculateEffectiveElo(
        baseElo: Double,
        isHome: Boolean,
        team: TeamEntity?
    ): Double {
        var effectiveElo = baseElo

        if (isHome) {
            // 主场加成
            val homeAdvantage = team?.homeAdvantage ?: config.homeAdvantage
            effectiveElo += homeAdvantage

            // 球场因素
            // 这里可以添加更多主场因素
        } else {
            // 客场劣势
            effectiveElo -= 50.0 // 基础客场劣势

            // 长途旅行等因素
            // 这里可以添加更多客场因素
        }

        return effectiveElo
    }

    /**
     * 计算胜平负概率
     */
    private fun calculateWinDrawLoseProbabilities(
        homeElo: Double,
        awayElo: Double,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?
    ): Triple<Double, Double, Double> {
        // 基础概率计算
        val homeWinExpected = calculateExpectedScore(homeElo, awayElo, true)
        val awayWinExpected = calculateExpectedScore(awayElo, homeElo, false)

        // 计算平局概率
        val drawProbability = calculateDrawProbability(
            homeElo, awayElo, homeWinExpected, awayWinExpected,
            homeTeam, awayTeam
        )

        // 调整胜/负概率
        val adjustedHomeWin = homeWinExpected * (1.0 - drawProbability)
        val adjustedAwayWin = awayWinExpected * (1.0 - drawProbability)

        // 确保总和为1
        val total = adjustedHomeWin + drawProbability + adjustedAwayWin

        return Triple(
            adjustedHomeWin / total,
            drawProbability / total,
            adjustedAwayWin / total
        )
    }

    /**
     * 计算预期得分
     */
    private fun calculateExpectedScore(
        ratingA: Double,
        ratingB: Double,
        isHomeTeam: Boolean
    ): Double {
        val ratingDiff = ratingA - ratingB

        // 标准ELO公式
        val baseProbability = 1.0 / (1.0 + 10.0.pow(-ratingDiff / 400.0))

        // 根据是否为主场调整
        return if (isHomeTeam) {
            baseProbability * 1.05 // 主场轻微加成
        } else {
            baseProbability * 0.95 // 客场轻微减成
        }
    }

    /**
     * 计算平局概率
     */
    private fun calculateDrawProbability(
        homeElo: Double,
        awayElo: Double,
        homeWinProb: Double,
        awayWinProb: Double,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?
    ): Double {
        val ratingDiff = abs(homeElo - awayElo)

        // 基础平局概率：实力越接近，平局概率越高
        val baseDrawProb = 0.25 * exp(-ratingDiff / 300.0)

        // 球队特征调整
        var drawProb = baseDrawProb

        // 进攻防守平衡调整
        val homeAttack = homeTeam?.attackStrength ?: 1.0
        val homeDefense = homeTeam?.defenseStrength ?: 1.0
        val awayAttack = awayTeam?.attackStrength ?: 1.0
        val awayDefense = awayTeam?.defenseStrength ?: 1.0

        val attackBalance = abs(homeAttack - awayAttack)
        val defenseBalance = abs(homeDefense - awayDefense)

        // 攻防越平衡，平局概率越高
        if (attackBalance < 0.3 && defenseBalance < 0.3) {
            drawProb *= 1.2
        }

        // 近期表现调整
        val homeForm = homeTeam?.form ?: ""
        val awayForm = awayTeam?.form ?: ""

        val homeFormScore = calculateFormScoreFromString(homeForm)
        val awayFormScore = calculateFormScoreFromString(awayForm)

        // 两队状态都差，平局概率增加
        if (homeFormScore < 0.4 && awayFormScore < 0.4) {
            drawProb *= 1.15
        }

        // 联赛特征调整
        // 这里可以添加不同联赛的平局率特征

        return drawProb.coerceIn(0.05, 0.5)
    }

    /**
     * 从字符串计算表现分数
     */
    private fun calculateFormScoreFromString(form: String): Double {
        if (form.isEmpty()) return 0.5

        var wins = 0
        var draws = 0
        var losses = 0

        form.forEach { result ->
            when (result.uppercaseChar()) {
                'W' -> wins++
                'D' -> draws++
                'L' -> losses++
            }
        }

        val total = wins + draws + losses
        if (total == 0) return 0.5

        return (wins * 1.0 + draws * 0.5) / total
    }

    /**
     * 预测进球
     */
    private fun predictGoals(
        homeElo: Double,
        awayElo: Double,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?,
        historicalData: HistoricalData?
    ): Pair<Double, Double> {
        // 基础进球率
        var homeGoals = 1.5
        var awayGoals = 1.2

        // ELO调整
        val eloDifference = homeElo - awayElo
        homeGoals += eloDifference / 400.0
        awayGoals -= eloDifference / 500.0

        // 球队实力调整
        val homeAttack = homeTeam?.attackStrength ?: 1.0
        val homeDefense = homeTeam?.defenseStrength ?: 1.0
        val awayAttack = awayTeam?.attackStrength ?: 1.0
        val awayDefense = awayTeam?.defenseStrength ?: 1.0

        homeGoals *= homeAttack / awayDefense
        awayGoals *= awayAttack / homeDefense

        // 主场优势调整
        val homeAdvantage = homeTeam?.homeAdvantage ?: 1.0
        homeGoals *= homeAdvantage
        awayGoals *= (2.0 - homeAdvantage) // 客场劣势

        // 历史数据调整
        historicalData?.let { data ->
            // 历史交锋平均进球
            if (data.averageGoals > 0) {
                val adjustment = data.averageGoals / 2.5 // 基准是2.5
                homeGoals *= adjustment
                awayGoals *= adjustment
            }

            // 近期状态
            if (data.homeRecentForm > 0) {
                homeGoals *= (1.0 + (data.homeRecentForm - 0.5) * 0.3)
            }
            if (data.awayRecentForm > 0) {
                awayGoals *= (1.0 + (data.awayRecentForm - 0.5) * 0.3)
            }
        }

        // 随机性调整
        val randomFactor = 0.2
        homeGoals *= (1.0 + (Random().nextDouble() - 0.5) * randomFactor)
        awayGoals *= (1.0 + (Random().nextDouble() - 0.5) * randomFactor)

        return Pair(
            homeGoals.coerceIn(0.1, 5.0),
            awayGoals.coerceIn(0.1, 4.0)
        )
    }

    /**
     * 计算置信度
     */
    private fun calculateConfidence(
        homeWinProb: Double,
        drawProb: Double,
        awayWinProb: Double
    ): Double {
        // 使用信息熵计算不确定性
        fun safeLog(x: Double): Double {
            return if (x <= 0.0) 0.0 else ln(x)
        }

        val entropy = -(homeWinProb * safeLog(homeWinProb) +
                drawProb * safeLog(drawProb) +
                awayWinProb * safeLog(awayWinProb))

        // 最大熵是ln(3) ≈ 1.0986
        val maxEntropy = ln(3.0)

        // 不确定性越低，置信度越高
        val uncertainty = entropy / maxEntropy

        // 概率分布的清晰度
        val maxProb = maxOf(homeWinProb, drawProb, awayWinProb)
        val clarity = (maxProb - 1.0/3.0) * 1.5 // 基准是1/3

        // 综合置信度
        val confidence = (1.0 - uncertainty) * 0.6 + clarity * 0.4

        return confidence.coerceIn(0.0, 1.0)
    }

    /**
     * 计算模型确定性
     */
    private fun calculateModelCertainty(
        homeTeam: TeamInfo,
        awayTeam: TeamInfo,
        historicalData: HistoricalData?
    ): Double {
        var certainty = 0.5

        // 1. 数据充分性
        val homeDataPoints = if (homeTeam.currentForm.length >= 5) 1.0 else 0.5
        val awayDataPoints = if (awayTeam.currentForm.length >= 5) 1.0 else 0.5
        certainty += (homeDataPoints + awayDataPoints) * 0.1

        // 2. 历史数据质量
        historicalData?.let { data ->
            if (data.headToHeadMatches >= 5) certainty += 0.15
            if (data.recentMatches >= 10) certainty += 0.10
        }

        // 3. 球队知名度（知名球队数据更多）
        val homeFamous = isFamousTeam(homeTeam)
        val awayFamous = isFamousTeam(awayTeam)
        if (homeFamous || awayFamous) certainty += 0.1

        return certainty.coerceIn(0.0, 1.0)
    }

    /**
     * 判断是否为知名球队
     */
    private fun isFamousTeam(team: TeamInfo): Boolean {
        val famousTeams = listOf(
            "Manchester United", "Manchester City", "Liverpool", "Chelsea", "Arsenal",
            "Real Madrid", "Barcelona", "Bayern Munich", "Paris Saint-Germain",
            "Juventus", "AC Milan", "Inter Milan"
        )

        return famousTeams.any { team.name.contains(it, ignoreCase = true) }
    }

    /**
     * 生成投注建议
     */
    private fun generateBettingRecommendations(
        homeWinProb: Double,
        drawProb: Double,
        awayWinProb: Double,
        expectedHomeGoals: Double,
        expectedAwayGoals: Double,
        homeTeam: TeamInfo,
        awayTeam: TeamInfo
    ): List<BettingRecommendation> {
        val recommendations = mutableListOf<BettingRecommendation>()

        // 1. 胜平负市场
        val maxProb = maxOf(homeWinProb, drawProb, awayWinProb)
        val selection = when {
            homeWinProb == maxProb -> "主胜"
            awayWinProb == maxProb -> "客胜"
            else -> "平局"
        }

        val odds = when (selection) {
            "主胜" -> calculateFairOdds(homeWinProb)
            "客胜" -> calculateFairOdds(awayWinProb)
            else -> calculateFairOdds(drawProb)
        }

        // 计算优势（与市场平均赔率比较）
        val marketOdds = 1.9 // 假设市场平均赔率
        val edge = (marketOdds - odds) / marketOdds

        if (edge > 0.05) { // 至少5%的优势
            recommendations.add(
                BettingRecommendation(
                    market = "胜平负",
                    selection = selection,
                    odds = odds,
                    edge = edge,
                    confidence = maxProb,
                    stakeLevel = determineStakeLevel(maxProb, edge),
                    rationale = "ELO模型预测${selection}概率为${String.format("%.1f%%", maxProb * 100)}，价值投注",
                    expectedValue = edge * 100
                )
            )
        }

        // 2. 大小球市场
        val totalGoals = expectedHomeGoals + expectedAwayGoals
        val overUnderLine = 2.5 // 假设标准盘口

        if (abs(totalGoals - overUnderLine) > 0.3) {
            val selection2 = if (totalGoals > overUnderLine) "大2.5球" else "小2.5球"
            val probability = calculateOverUnderProbability(totalGoals, overUnderLine)
            val odds2 = calculateFairOdds(probability)

            recommendations.add(
                BettingRecommendation(
                    market = "大小球",
                    selection = selection2,
                    odds = odds2,
                    edge = 0.08, // 简化计算
                    confidence = probability,
                    stakeLevel = determineStakeLevel(probability, 0.08),
                    rationale = "预期总进球${String.format("%.2f", totalGoals)}，${if (totalGoals > overUnderLine) "高于" else "低于"}盘口${overUnderLine}",
                    expectedValue = 0.08 * 100
                )
            )
        }

        // 3. 双方都进球
        val bothTeamsScoreProb = calculateBothTeamsScoreProbability(
            expectedHomeGoals, expectedAwayGoals
        )

        if (abs(bothTeamsScoreProb - 0.5) > 0.15) {
            val selection3 = if (bothTeamsScoreProb > 0.5) "是" else "否"
            val odds3 = calculateFairOdds(bothTeamsScoreProb)

            recommendations.add(
                BettingRecommendation(
                    market = "双方都进球",
                    selection = selection3,
                    odds = odds3,
                    edge = 0.06,
                    confidence = bothTeamsScoreProb,
                    stakeLevel = determineStakeLevel(bothTeamsScoreProb, 0.06),
                    rationale = "双方进球概率${String.format("%.1f%%", bothTeamsScoreProb * 100)}",
                    expectedValue = 0.06 * 100
                )
            )
        }

        return recommendations
    }

    /**
     * 计算公平赔率
     */
    private fun calculateFairOdds(probability: Double): Double {
        // 包含庄家优势（约5%）
        return 0.95 / probability
    }

    /**
     * 计算大小球概率
     */
    private fun calculateOverUnderProbability(
        expectedGoals: Double,
        line: Double
    ): Double {
        // 使用正态分布近似
        val stdDev = 1.5 // 标准差
        val zScore = (expectedGoals - line) / stdDev

        // 使用累积正态分布函数
        return cumulativeNormalDistribution(-zScore) // P(X > line)
    }

    /**
     * 累积正态分布函数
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
     * 计算双方都进球概率
     */
    private fun calculateBothTeamsScoreProbability(
        homeGoals: Double,
        awayGoals: Double
    ): Double {
        // 简化计算：假设进球独立
        val homeScoreProb = 1.0 - poissonProbability(0, homeGoals)
        val awayScoreProb = 1.0 - poissonProbability(0, awayGoals)

        return homeScoreProb * awayScoreProb
    }

    /**
     * 泊松概率
     */
    private fun poissonProbability(k: Int, lambda: Double): Double {
        return exp(-lambda) * lambda.pow(k) / factorial(k)
    }

    /**
     * 阶乘
     */
    private fun factorial(n: Int): Double {
        var result = 1.0
        for (i in 2..n) {
            result *= i
        }
        return result
    }

    /**
     * 确定投注额
     */
    private fun determineStakeLevel(confidence: Double, edge: Double): StakeLevel {
        val score = confidence * 100 * (1.0 + edge * 10)

        return when {
            score > 85 -> StakeLevel.HIGH
            score > 70 -> StakeLevel.MEDIUM
            score > 55 -> StakeLevel.LOW
            score > 40 -> StakeLevel.VERY_LOW
            else -> StakeLevel.AVOID
        }
    }

    /**
     * 风险分析
     */
    private fun assessRisk(
        homeTeam: TeamInfo,
        awayTeam: TeamInfo,
        historicalData: HistoricalData?,
        confidence: Double,
        homeWinProb: Double,
        awayWinProb: Double
    ): RiskAssessment {
        val risks = mutableListOf<String>()
        var riskScore = 50.0 // 基础50分

        // 1. 数据不足风险
        if (homeTeam.currentForm.length < 3 || awayTeam.currentForm.length < 3) {
            risks.add("球队近期数据不足")
            riskScore += 15
        }

        // 2. 实力接近风险
        val probabilityDiff = abs(homeWinProb - awayWinProb)
        if (probabilityDiff < 0.1) {
            risks.add("两队实力接近，结果难测")
            riskScore += 10
        }

        // 3. 模型置信度风险
        if (confidence < 0.6) {
            risks.add("模型置信度较低")
            riskScore += (0.6 - confidence) * 50
        }

        // 4. 历史数据风险
        historicalData?.let { data ->
            if (data.headToHeadMatches == 0) {
                risks.add("无历史交锋记录")
                riskScore += 10
            }

            if (data.averageGoals > 3.5) {
                risks.add("历史交锋进球多，不确定性高")
                riskScore += 5
            }
        }

        // 5. 特殊比赛风险
        if (isDerbyMatch(homeTeam, awayTeam)) {
            risks.add("德比战，情绪因素影响大")
            riskScore += 10
        }

        // 确定风险等级
        val riskLevel = when {
            riskScore >= 80 -> RiskLevel.VERY_HIGH
            riskScore >= 70 -> RiskLevel.HIGH
            riskScore >= 60 -> RiskLevel.MEDIUM
            riskScore >= 50 -> RiskLevel.LOW
            else -> RiskLevel.VERY_LOW
        }

        // 生成建议
        val recommendation = when (riskLevel) {
            RiskLevel.VERY_HIGH -> "高风险，建议避免投注或极小注额"
            RiskLevel.HIGH -> "较高风险，建议降低注额"
            RiskLevel.MEDIUM -> "中等风险，建议正常注额"
            RiskLevel.LOW -> "较低风险，可适当增加注额"
            RiskLevel.VERY_LOW -> "低风险，可考虑增加注额"
        }

        return RiskAssessment(
            overallRisk = riskLevel,
            primaryRisks = risks,
            riskScore = riskScore,
            recommendation = recommendation
        )
    }

    /**
     * 判断是否为德比战
     */
    private fun isDerbyMatch(homeTeam: TeamInfo, awayTeam: TeamInfo): Boolean {
        val derbyPairs = listOf(
            "Manchester United" to "Manchester City",
            "Liverpool" to "Everton",
            "Arsenal" to "Tottenham",
            "AC Milan" to "Inter Milan",
            "Real Madrid" to "Barcelona",
            "Bayern Munich" to "Borussia Dortmund"
        )

        return derbyPairs.any { (team1, team2) ->
            (homeTeam.name.contains(team1, ignoreCase = true) &&
                    awayTeam.name.contains(team2, ignoreCase = true)) ||
                    (homeTeam.name.contains(team2, ignoreCase = true) &&
                            awayTeam.name.contains(team1, ignoreCase = true))
        }
    }

    /**
     * 创建历史背景
     */
    private fun createHistoricalContext(
        homeTeam: TeamInfo,
        awayTeam: TeamInfo,
        historicalData: HistoricalData?
    ): HistoricalContext {
        return historicalData?.let { data ->
            HistoricalContext(
                headToHeadMatches = data.headToHeadMatches,
                homeTeamWinRate = data.homeTeamWinRate,
                awayTeamWinRate = data.awayTeamWinRate,
                drawRate = data.drawRate,
                averageGoals = data.averageGoals,
                trend = determineHistoricalTrend(data),
                recentFormWeight = calculateRecentFormWeight(data)
            )
        } ?: HistoricalContext(
            headToHeadMatches = 0,
            homeTeamWinRate = 0.5,
            awayTeamWinRate = 0.5,
            drawRate = 0.25,
            averageGoals = 2.5,
            trend = HistoricalTrend.STABLE,
            recentFormWeight = 0.5
        )
    }

    /**
     * 确定历史趋势
     */
    private fun determineHistoricalTrend(data: HistoricalData): HistoricalTrend {
        if (data.recentFormTrend > 0.6) return HistoricalTrend.IMPROVING
        if (data.recentFormTrend < 0.4) return HistoricalTrend.DECLINING
        if (abs(data.recentFormTrend - 0.5) < 0.1) return HistoricalTrend.STABLE
        return HistoricalTrend.VOLATILE
    }

    /**
     * 计算近期表现权重
     */
    private fun calculateRecentFormWeight(data: HistoricalData): Double {
        // 近期比赛越多，权重越高
        return min(data.recentMatches / 20.0, 1.0)
    }

    /**
     * 识别特殊因素
     */
    private fun identifySpecialFactors(
        match: MatchEntity,
        homeTeam: TeamEntity?,
        awayTeam: TeamEntity?,
        historicalData: HistoricalData?
    ): List<SpecialFactor> {
        val factors = mutableListOf<SpecialFactor>()

        // 1. 德比战
        if (isDerbyMatch(
                createTeamInfo(homeTeam),
                createTeamInfo(awayTeam)
            )) {
            factors.add(
                SpecialFactor(
                    type = SpecialFactorType.DERBY_MATCH,
                    description = "本地德比，比赛激烈程度增加",
                    impact = FactorImpact.MIXED,
                    magnitude = 0.8
                )
            )
        }

        // 2. 杯赛决赛
        if (match.venue?.contains("Final", ignoreCase = true) == true) {
            factors.add(
                SpecialFactor(
                    type = SpecialFactorType.CUP_FINAL,
                    description = "杯赛决赛，压力较大",
                    impact = FactorImpact.NEGATIVE,
                    magnitude = 0.7
                )
            )
        }

        // 3. 极端天气
        if (match.weather?.contains("Rain", ignoreCase = true) == true ||
            match.weather?.contains("Snow", ignoreCase = true) == true) {
            factors.add(
                SpecialFactor(
                    type = SpecialFactorType.WEATHER_EXTREME,
                    description = "极端天气可能影响比赛",
                    impact = FactorImpact.NEGATIVE,
                    magnitude = 0.6
                )
            )
        }

        // 4. 伤病危机
        val homeInjuries = countInjuredPlayers(homeTeam)
        val awayInjuries = countInjuredPlayers(awayTeam)

        if (homeInjuries > 3 || awayInjuries > 3) {
            factors.add(
                SpecialFactor(
                    type = SpecialFactorType.INJURY_CRISIS,
                    description = "球队有重要球员伤缺",
                    impact = FactorImpact.NEGATIVE,
                    magnitude = min((homeInjuries + awayInjuries) / 10.0, 1.0)
                )
            )
        }

        return factors
    }

    /**
     * 统计受伤球员数量
     */
    private fun countInjuredPlayers(team: TeamEntity?): Int {
        // 这里应该从数据库查询
        // 暂时返回模拟数据
        return (0..5).random()
    }

    /**
     * 更新预测后的球队状态
     */
    private fun updateTeamStatesAfterPrediction(
        homeTeam: TeamInfo,
        awayTeam: TeamInfo,
        homeWinProb: Double,
        drawProb: Double,
        awayWinProb: Double
    ) {
        // 更新预测频率
        val homeState = getOrCreateTeamState(homeTeam)
        val awayState = getOrCreateTeamState(awayTeam)

        // 这里可以记录预测历史，用于后续模型优化
        // 暂时不实现具体逻辑
    }

    /**
     * 计算比赛重要性
     */
    private fun calculateMatchImportance(
        match: MatchEntity,
        homeState: TeamEloState,
        awayState: TeamEloState
    ): Double {
        var importance = 1.0

        // 联赛重要性
        when (match.leagueId) {
            // 顶级联赛
            1 -> importance = 1.2
            // 杯赛决赛
            2 -> importance = 1.5
            // 国际比赛
            3 -> importance = 1.3
        }

        // 球队排名差距
        val rankingDifference = abs(homeState.rating - awayState.rating)
        if (rankingDifference > 300) {
            importance *= 0.8 // 实力悬殊，重要性降低
        }

        return importance.coerceIn(0.5, 2.0)
    }

    /**
     * 计算K因子
     */
    private fun calculateKFactor(state: TeamEloState, matchImportance: Double): Double {
        var kFactor = config.kFactorBase

        // 根据比赛场次调整
        when {
            state.matchesPlayed < 10 -> kFactor = config.kFactorHigh
            state.matchesPlayed > 100 -> kFactor = config.kFactorLow
        }

        // 根据比赛重要性调整
        kFactor *= matchImportance

        return kFactor
    }

    /**
     * 计算比分调整因子
     */
    private fun calculateMarginMultiplier(
        homeGoals: Int,
        awayGoals: Int
    ): Double {
        val goalDifference = abs(homeGoals - awayGoals)

        // 使用对数增长，避免过度调整
        return 1.0 + ln(1.0 + goalDifference * config.goalWeight) / ln(2.0)
    }

    /**
     * 更新球队统计数据
     */
    private fun updateTeamStatistics(
        homeState: TeamEloState,
        awayState: TeamEloState,
        result: MatchResult,
        homeGoals: Int,
        awayGoals: Int,
        halfTimeHomeGoals: Int,
        halfTimeAwayGoals: Int
    ) {
        // 更新主队数据
        homeState.matchesPlayed++
        homeState.goalsScored += homeGoals
        homeState.goalsConceded += awayGoals
        homeState.homeMatches++

        // 更新客队数据
        awayState.matchesPlayed++
        awayState.goalsScored += awayGoals
        awayState.goalsConceded += homeGoals
        awayState.awayMatches++

        // 更新胜负记录
        when (result) {
            MatchResult.HOME_WIN -> {
                homeState.wins++
                homeState.homeWins++
                awayState.losses++
            }
            MatchResult.DRAW -> {
                homeState.draws++
                awayState.draws++
            }
            MatchResult.AWAY_WIN -> {
                homeState.losses++
                awayState.wins++
                awayState.awayWins++
            }
        }
    }

    /**
     * 更新球队实力
     */
    private fun updateTeamStrengths(
        homeState: TeamEloState,
        awayState: TeamEloState,
        homeGoals: Int,
        awayGoals: Int
    ) {
        val goalDifference = homeGoals - awayGoals

        // 更新进攻防守强度
        if (goalDifference > 0) {
            // 主队表现好
            homeState.attackStrength *= (1.0 + goalDifference * 0.05)
            homeState.defenseStrength *= (1.0 + goalDifference * 0.03)
            awayState.defenseStrength *= (1.0 - goalDifference * 0.02)
        } else if (goalDifference < 0) {
            // 客队表现好
            awayState.attackStrength *= (1.0 + abs(goalDifference) * 0.05)
            awayState.defenseStrength *= (1.0 + abs(goalDifference) * 0.03)
            homeState.defenseStrength *= (1.0 - abs(goalDifference) * 0.02)
        }

        // 限制在合理范围
        homeState.attackStrength = homeState.attackStrength.coerceIn(0.5, 2.0)
        homeState.defenseStrength = homeState.defenseStrength.coerceIn(0.5, 2.0)
        awayState.attackStrength = awayState.attackStrength.coerceIn(0.5, 2.0)
        awayState.defenseStrength = awayState.defenseStrength.coerceIn(0.5, 2.0)
    }

    /**
     * 更新近期表现
     */
    private fun updateRecentForm(
        homeState: TeamEloState,
        awayState: TeamEloState,
        result: MatchResult
    ) {
        // 更新主队表现
        val homeResult = when (result) {
            MatchResult.HOME_WIN -> 'W'
            MatchResult.DRAW -> 'D'
            else -> 'L'
        }

        homeState.recentForm = (homeState.recentForm + homeResult)
            .takeLast(10)

        // 更新客队表现
        val awayResult = when (result) {
            MatchResult.HOME_WIN -> 'L'
            MatchResult.DRAW -> 'D'
            else -> 'W'
        }

        awayState.recentForm = (awayState.recentForm + awayResult)
            .takeLast(10)

        // 计算趋势
        homeState.trend = calculateTrendFromForm(homeState.recentForm)
        awayState.trend = calculateTrendFromForm(awayState.recentForm)

        // 计算一致性
        homeState.consistency = calculateConsistency(homeState.recentForm)
        awayState.consistency = calculateConsistency(awayState.recentForm)
    }

    /**
     * 从表现字符串计算趋势
     */
    private fun calculateTrendFromForm(form: String): Double {
        if (form.length < 3) return 0.0

        var score = 0.0
        form.forEachIndexed { index, result ->
            val weight = (index + 1).toDouble() / form.length // 越近权重越高
            when (result) {
                'W' -> score += weight
                'D' -> score += weight * 0.5
                'L' -> score += 0.0
            }
        }

        return score / form.length
    }

    /**
     * 计算一致性
     */
    private fun calculateConsistency(form: String): Double {
        if (form.isEmpty()) return 0.5

        val wins = form.count { it == 'W' }
        val draws = form.count { it == 'D' }
        val losses = form.count { it == 'L' }

        val total = wins + draws + losses
        val maxCategory = maxOf(wins, draws, losses)

        // 最大类别占比越高，一致性越高
        return maxCategory.toDouble() / total
    }

    /**
     * 获取所有球队ELO评分
     */
    fun getAllTeamRatings(): Map<String, Double> {
        return teamEloStates.mapValues { it.value.rating }
    }

    /**
     * 获取球队详细状态
     */
    fun getTeamState(teamName: String): TeamEloState? {
        return teamEloStates[teamName]
    }

    /**
     * 重置ELO评分
     */
    fun resetRatings() {
        teamEloStates.clear()
    }

    /**
     * 导出ELO数据
     */
    fun exportEloData(): String {
        return json.encodeToString(teamEloStates)
    }

    /**
     * 导入ELO数据
     */
    fun importEloData(jsonData: String) {
        try {
            val importedData = json.decodeFromString<Map<String, TeamEloState>>(jsonData)
            teamEloStates.putAll(importedData)
        } catch (e: Exception) {
            throw EloDataImportException("ELO数据导入失败", e)
        }
    }

    /**
     * 更新配置
     */
    fun updateConfig(newConfig: EloConfig) {
        config = newConfig
    }

    /**
     * 获取当前配置
     */
    fun getCurrentConfig(): EloConfig {
        return config.copy()
    }
}

/**
 * 历史数据
 */
data class HistoricalData(
    val headToHeadMatches: Int,
    val homeTeamWinRate: Double,
    val awayTeamWinRate: Double,
    val drawRate: Double,
    val averageGoals: Double,
    val recentFormTrend: Double,
    val recentMatches: Int,
    val homeRecentForm: Double,
    val awayRecentForm: Double
)

/**
 * 比赛结果
 */
enum class MatchResult {
    HOME_WIN, DRAW, AWAY_WIN
}

/**
 * ELO预测异常
 */
class EloPredictionException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * ELO更新异常
 */
class EloUpdateException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * ELO数据导入异常
 */
class EloDataImportException(message: String, cause: Throwable? = null) :
    Exception(message, cause)