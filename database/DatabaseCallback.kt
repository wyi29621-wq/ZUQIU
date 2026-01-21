// data/database/DatabaseCallback.kt
package com.yourcompany.myapplication.data.database

import android.content.Context
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yourcompany.myapplication.data.database.dao.TeamDao
import com.yourcompany.myapplication.data.database.entity.TeamEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.Executors
import javax.inject.Inject

class DatabaseCallback @Inject constructor(
    private val context: Context
) : RoomDatabase.Callback() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)

        applicationScope.launch {
            // 初始化数据
            initializeDefaultData()
        }
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        // 启用外键约束
        db.execSQL("PRAGMA foreign_keys = ON")
        // 启用WAL模式
        db.execSQL("PRAGMA journal_mode = WAL")
        // 设置缓存大小
        db.execSQL("PRAGMA cache_size = -2000")
    }

    private suspend fun initializeDefaultData() {
        try {
            val database = AppDatabase.getInstance(context)

            // 初始化默认球队
            initializeDefaultTeams(database.teamDao())

            // 初始化默认规则
            initializeDefaultRules(database.predictionRuleDao())

            // 初始化默认联赛
            initializeDefaultLeagues(database.leagueDao())

            Timber.d("Database initialization completed")
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize database")
        }
    }

    private suspend fun initializeDefaultTeams(teamDao: TeamDao) {
        // 检查是否已有数据
        val existingTeams = teamDao.getCount()
        if (existingTeams > 0) {
            Timber.d("Teams already exist: $existingTeams")
            return
        }

        // 插入热门球队
        val defaultTeams = listOf(
            TeamEntity(
                name = "Manchester United",
                shortName = "Man Utd",
                country = "England",
                league = "Premier League",
                eloRating = 1800.0,
                attackStrength = 1.2,
                defenseStrength = 1.0,
                homeAdvantage = 1.15
            ),
            TeamEntity(
                name = "Manchester City",
                shortName = "Man City",
                country = "England",
                league = "Premier League",
                eloRating = 1900.0,
                attackStrength = 1.4,
                defenseStrength = 0.9,
                homeAdvantage = 1.1
            ),
            TeamEntity(
                name = "Liverpool",
                shortName = "Liverpool",
                country = "England",
                league = "Premier League",
                eloRating = 1850.0,
                attackStrength = 1.3,
                defenseStrength = 0.95,
                homeAdvantage = 1.12
            ),
            TeamEntity(
                name = "Chelsea",
                shortName = "Chelsea",
                country = "England",
                league = "Premier League",
                eloRating = 1750.0,
                attackStrength = 1.1,
                defenseStrength = 1.05,
                homeAdvantage = 1.08
            ),
            TeamEntity(
                name = "Arsenal",
                shortName = "Arsenal",
                country = "England",
                league = "Premier League",
                eloRating = 1780.0,
                attackStrength = 1.25,
                defenseStrength = 1.02,
                homeAdvantage = 1.1
            ),
            TeamEntity(
                name = "Tottenham Hotspur",
                shortName = "Spurs",
                country = "England",
                league = "Premier League",
                eloRating = 1700.0,
                attackStrength = 1.15,
                defenseStrength = 1.08,
                homeAdvantage = 1.05
            ),
            TeamEntity(
                name = "Real Madrid",
                shortName = "Real Madrid",
                country = "Spain",
                league = "La Liga",
                eloRating = 1950.0,
                attackStrength = 1.35,
                defenseStrength = 0.85,
                homeAdvantage = 1.18
            ),
            TeamEntity(
                name = "Barcelona",
                shortName = "Barcelona",
                country = "Spain",
                league = "La Liga",
                eloRating = 1900.0,
                attackStrength = 1.4,
                defenseStrength = 0.9,
                homeAdvantage = 1.15
            ),
            TeamEntity(
                name = "Bayern Munich",
                shortName = "Bayern",
                country = "Germany",
                league = "Bundesliga",
                eloRating = 1920.0,
                attackStrength = 1.45,
                defenseStrength = 0.88,
                homeAdvantage = 1.12
            ),
            TeamEntity(
                name = "Paris Saint-Germain",
                shortName = "PSG",
                country = "France",
                league = "Ligue 1",
                eloRating = 1880.0,
                attackStrength = 1.38,
                defenseStrength = 0.92,
                homeAdvantage = 1.1
            ),
            TeamEntity(
                name = "Juventus",
                shortName = "Juve",
                country = "Italy",
                league = "Serie A",
                eloRating = 1820.0,
                attackStrength = 1.2,
                defenseStrength = 0.95,
                homeAdvantage = 1.08
            ),
            TeamEntity(
                name = "AC Milan",
                shortName = "Milan",
                country = "Italy",
                league = "Serie A",
                eloRating = 1780.0,
                attackStrength = 1.18,
                defenseStrength = 0.98,
                homeAdvantage = 1.07
            )
        )

        teamDao.insertAll(defaultTeams)
        Timber.d("Inserted ${defaultTeams.size} default teams")
    }

    private suspend fun initializeDefaultRules(predictionRuleDao: PredictionRuleDao) {
        // 检查是否已有规则
        val existingRules = predictionRuleDao.getCount()
        if (existingRules > 0) {
            Timber.d("Rules already exist: $existingRules")
            return
        }

        // 亚洲盘口规则
        val asianRules = listOf(
            // 规则1：盘口不变，水位上升则追该队
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-盘口不变水位升",
                description = "初始盘口和即时盘口相同，但某一方水位上升超过0.05，追水位上升方",
                conditionJson = """{
                    "type": "and",
                    "conditions": [
                        {"field": "initial_handicap", "operator": "==", "value": "live_handicap"},
                        {"field": "abs(water_change_home)", "operator": ">", "value": "0.05"}
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "asian_handicap",
                    "side": "if(water_change_home > water_change_away, 'home', 'away')",
                    "stake": "medium"
                }""",
                region = "Asia",
                priority = 90,
                isActive = true
            ),

            // 规则2：盘口上升，追让球方
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-升盘追让球方",
                description = "盘口上升（例如从-0.5升到-0.75），追让球方",
                conditionJson = """{
                    "type": "and",
                    "conditions": [
                        {"field": "handicap_change", "operator": ">", "value": "0"},
                        {"field": "initial_handicap", "operator": "!=", "value": "0"}
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "asian_handicap",
                    "side": "if(initial_handicap > 0, 'home', 'away')",
                    "stake": "high"
                }""",
                region = "Asia",
                priority = 85,
                isActive = true
            ),

            // 规则3：盘口下降，追受让方
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-降盘追受让方",
                description = "盘口下降（例如从-0.75降到-0.5），追受让方",
                conditionJson = """{
                    "type": "and",
                    "conditions": [
                        {"field": "handicap_change", "operator": "<", "value": "0"},
                        {"field": "initial_handicap", "operator": "!=", "value": "0"}
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "asian_handicap",
                    "side": "if(initial_handicap > 0, 'away', 'home')",
                    "stake": "high"
                }""",
                region = "Asia",
                priority = 85,
                isActive = true
            ),

            // 规则4：平手盘高水方
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-平手盘高水方",
                description = "平手盘（0球），选择高水位方（水位差大于0.1）",
                conditionJson = """{
                    "type": "and",
                    "conditions": [
                        {"field": "initial_handicap", "operator": "==", "value": "0"},
                        {"field": "live_handicap", "operator": "==", "value": "0"},
                        {"field": "abs(live_home_water - live_away_water)", "operator": ">", "value": "0.1"}
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "asian_handicap",
                    "side": "if(live_home_water > live_away_water, 'home', 'away')",
                    "stake": "medium"
                }""",
                region = "Asia",
                priority = 80,
                isActive = true
            ),

            // 规则5：半球生死盘
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-半球生死盘",
                description = "半球盘（-0.5或+0.5），水位低于0.85方",
                conditionJson = """{
                    "type": "or",
                    "conditions": [
                        {"field": "abs(initial_handicap)", "operator": "==", "value": "0.5"},
                        {"field": "abs(live_handicap)", "operator": "==", "value": "0.5"}
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "asian_handicap",
                    "side": "if(initial_handicap > 0, 'if(live_home_water < 0.85, 'home', 'away')', 'if(live_away_water < 0.85, 'away', 'home')')",
                    "stake": "high"
                }""",
                region = "Asia",
                priority = 95,
                isActive = true
            ),

            // 规则6：一球盘走盘风险
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-一球盘走水",
                description = "一球盘（-1或+1），选择实力较强且水位合理方",
                conditionJson = """{
                    "type": "and",
                    "conditions": [
                        {"field": "abs(initial_handicap)", "operator": "==", "value": "1"},
                        {"field": "elo_difference", "operator": ">", "value": "100"}
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "asian_handicap",
                    "side": "if(initial_handicap > 0, 'if(elo_difference > 150, 'home', 'avoid')', 'if(elo_difference < -150, 'away', 'avoid')')",
                    "stake": "if(elo_difference > 200, 'high', 'medium')"
                }""",
                region = "Asia",
                priority = 75,
                isActive = true
            ),

            // 规则7：大小球盘口
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-大小球盘口",
                description = "大小球盘口变化分析",
                conditionJson = """{
                    "type": "or",
                    "conditions": [
                        {"field": "total_goals_average", "operator": ">", "value": "3.0"},
                        {"field": "total_goals_average", "operator": "<", "value": "1.5"}
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "over_under",
                    "side": "if(total_goals_average > 3.0, 'over', 'under')",
                    "stake": "medium"
                }""",
                region = "Asia",
                priority = 70,
                isActive = true
            ),

            // 规则8：半全场盘口
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-半全场组合",
                description = "基于上半场预测的全场结果",
                conditionJson = """{
                    "type": "and",
                    "conditions": [
                        {"field": "home_first_half_strength", "operator": ">", "value": "1.2"},
                        {"field": "away_first_half_strength", "operator": "<", "value": "0.8"}
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "half_full",
                    "side": "home_home",
                    "stake": "high"
                }""",
                region = "Asia",
                priority = 65,
                isActive = true
            ),

            // 规则9：滚球盘口
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-滚球策略",
                description = "比赛进行中的滚球投注策略",
                conditionJson = """{
                    "type": "and",
                    "conditions": [
                        {"field": "match_status", "operator": "==", "value": "in_play"},
                        {"field": "minutes_played", "operator": ">=", "value": "20"},
                        {"field": "minutes_played", "operator": "<=", "value": "70"}
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "live_asian",
                    "side": "if(score_difference == 0 && expected_goals > 1.5, 'if(home_expected_goals > away_expected_goals, 'home', 'away')', 'avoid')",
                    "stake": "low"
                }""",
                region = "Asia",
                priority = 60,
                isActive = true
            ),

            // 规则10：特殊水位组合
            com.yourcompany.myapplication.data.database.entity.PredictionRuleEntity(
                name = "亚盘-特殊水位",
                description = "特殊水位组合（0.80/1.05等）的投注策略",
                conditionJson = """{
                    "type": "or",
                    "conditions": [
                        {
                            "type": "and",
                            "conditions": [
                                {"field": "live_home_water", "operator": "==", "value": "0.80"},
                                {"field": "live_away_water", "operator": "==", "value": "1.05"}
                            ]
                        },
                        {
                            "type": "and",
                            "conditions": [
                                {"field": "live_home_water", "operator": "==", "value": "1.05"},
                                {"field": "live_away_water", "operator": "==", "value": "0.80"}
                            ]
                        }
                    ]
                }""",
                actionJson = """{
                    "action": "bet",
                    "market": "asian_handicap",
                    "side": "if(live_home_water == 0.80, 'home', 'away')",
                    "stake": "very_high"
                }""",
                region = "Asia",
                priority = 99,
                isActive = true
            )
        )

        predictionRuleDao.insertAll(asianRules)
        Timber.d("Inserted ${asianRules.size} Asian handicap rules")
    }

    private suspend fun initializeDefaultLeagues(leagueDao: LeagueDao) {
        // 检查是否已有联赛
        val existingLeagues = leagueDao.getCount()
        if (existingLeagues > 0) {
            Timber.d("Leagues already exist: $existingLeagues")
            return
        }

        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val season = "${currentYear - 1}-${currentYear}"

        val defaultLeagues = listOf(
            com.yourcompany.myapplication.data.database.entity.LeagueEntity(
                name = "Premier League",
                country = "England",
                level = 1,
                avgGoals = 2.85,
                avgHomeGoals = 1.62,
                avgAwayGoals = 1.23,
                drawRate = 0.24,
                homeWinRate = 0.47,
                awayWinRate = 0.29,
                over25Rate = 0.52,
                bttsRate = 0.51,
                cleanSheetRate = 0.28,
                redCardRate = 0.03,
                totalTeams = 20,
                season = season,
                startDate = System.currentTimeMillis() - 2592000000L, // 30天前
                endDate = System.currentTimeMillis() + 2592000000L * 8, // 8个月后
                isActive = true
            ),
            com.yourcompany.myapplication.data.database.entity.LeagueEntity(
                name = "La Liga",
                country = "Spain",
                level = 1,
                avgGoals = 2.68,
                avgHomeGoals = 1.58,
                avgAwayGoals = 1.10,
                drawRate = 0.26,
                homeWinRate = 0.46,
                awayWinRate = 0.28,
                over25Rate = 0.48,
                bttsRate = 0.49,
                cleanSheetRate = 0.31,
                redCardRate = 0.04,
                totalTeams = 20,
                season = season,
                startDate = System.currentTimeMillis() - 2592000000L,
                endDate = System.currentTimeMillis() + 2592000000L * 8,
                isActive = true
            ),
            com.yourcompany.myapplication.data.database.entity.LeagueEntity(
                name = "Bundesliga",
                country = "Germany",
                level = 1,
                avgGoals = 3.18,
                avgHomeGoals = 1.78,
                avgAwayGoals = 1.40,
                drawRate = 0.22,
                homeWinRate = 0.43,
                awayWinRate = 0.35,
                over25Rate = 0.58,
                bttsRate = 0.55,
                cleanSheetRate = 0.25,
                redCardRate = 0.02,
                totalTeams = 18,
                season = season,
                startDate = System.currentTimeMillis() - 2592000000L,
                endDate = System.currentTimeMillis() + 2592000000L * 8,
                isActive = true
            ),
            com.yourcompany.myapplication.data.database.entity.LeagueEntity(
                name = "Serie A",
                country = "Italy",
                level = 1,
                avgGoals = 2.75,
                avgHomeGoals = 1.52,
                avgAwayGoals = 1.23,
                drawRate = 0.25,
                homeWinRate = 0.44,
                awayWinRate = 0.31,
                over25Rate = 0.50,
                bttsRate = 0.48,
                cleanSheetRate = 0.30,
                redCardRate = 0.05,
                totalTeams = 20,
                season = season,
                startDate = System.currentTimeMillis() - 2592000000L,
                endDate = System.currentTimeMillis() + 2592000000L * 8,
                isActive = true
            ),
            com.yourcompany.myapplication.data.database.entity.LeagueEntity(
                name = "Ligue 1",
                country = "France",
                level = 1,
                avgGoals = 2.62,
                avgHomeGoals = 1.48,
                avgAwayGoals = 1.14,
                drawRate = 0.27,
                homeWinRate = 0.45,
                awayWinRate = 0.28,
                over25Rate = 0.47,
                bttsRate = 0.46,
                cleanSheetRate = 0.32,
                redCardRate = 0.03,
                totalTeams = 18,
                season = season,
                startDate = System.currentTimeMillis() - 2592000000L,
                endDate = System.currentTimeMillis() + 2592000000L * 8,
                isActive = true
            ),
            com.yourcompany.myapplication.data.database.entity.LeagueEntity(
                name = "Chinese Super League",
                country = "China",
                level = 1,
                avgGoals = 2.95,
                avgHomeGoals = 1.65,
                avgAwayGoals = 1.30,
                drawRate = 0.23,
                homeWinRate = 0.48,
                awayWinRate = 0.29,
                over25Rate = 0.53,
                bttsRate = 0.52,
                cleanSheetRate = 0.26,
                redCardRate = 0.06,
                totalTeams = 16,
                season = season,
                startDate = System.currentTimeMillis() - 2592000000L,
                endDate = System.currentTimeMillis() + 2592000000L * 8,
                isActive = true
            ),
            com.yourcompany.myapplication.data.database.entity.LeagueEntity(
                name = "J League",
                country = "Japan",
                level = 1,
                avgGoals = 2.78,
                avgHomeGoals = 1.55,
                avgAwayGoals = 1.23,
                drawRate = 0.25,
                homeWinRate = 0.46,
                awayWinRate = 0.29,
                over25Rate = 0.51,
                bttsRate = 0.50,
                cleanSheetRate = 0.27,
                redCardRate = 0.04,
                totalTeams = 18,
                season = season,
                startDate = System.currentTimeMillis() - 2592000000L,
                endDate = System.currentTimeMillis() + 2592000000L * 8,
                isActive = true
            ),
            com.yourcompany.myapplication.data.database.entity.LeagueEntity(
                name = "K League",
                country = "South Korea",
                level = 1,
                avgGoals = 2.65,
                avgHomeGoals = 1.50,
                avgAwayGoals = 1.15,
                drawRate = 0.26,
                homeWinRate = 0.44,
                awayWinRate = 0.30,
                over25Rate = 0.49,
                bttsRate = 0.48,
                cleanSheetRate = 0.29,
                redCardRate = 0.05,
                totalTeams = 12,
                season = season,
                startDate = System.currentTimeMillis() - 2592000000L,
                endDate = System.currentTimeMillis() + 2592000000L * 8,
                isActive = true
            )
        )

        leagueDao.insertAll(defaultLeagues)
        Timber.d("Inserted ${defaultLeagues.size} default leagues")
    }
}