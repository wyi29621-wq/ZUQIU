// data/database/entity/MatchEntity.kt
package com.yourcompany.myapplication.data.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Date

@Entity(
    tableName = "matches",
    foreignKeys = [
        ForeignKey(
            entity = TeamEntity::class,
            parentColumns = ["id"],
            childColumns = ["homeTeamId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = TeamEntity::class,
            parentColumns = ["id"],
            childColumns = ["awayTeamId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = LeagueEntity::class,
            parentColumns = ["id"],
            childColumns = ["leagueId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["homeTeamId"]),
        Index(value = ["awayTeamId"]),
        Index(value = ["leagueId"]),
        Index(value = ["matchTime"]),
        Index(value = ["status", "matchTime"]),
        Index(value = ["homeTeamId", "awayTeamId", "matchTime"], unique = true)
    ]
)
data class MatchEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // 基本信息
    val homeTeamId: Long? = null,
    val awayTeamId: Long? = null,
    val leagueId: Long? = null,
    val matchTime: Long, // Unix timestamp
    val status: MatchStatus = MatchStatus.SCHEDULED,

    // 亚盘数据
    val initialHandicap: Double = 0.0,
    val liveHandicap: Double = 0.0,
    val initialHomeWater: Double = 0.0,
    val initialAwayWater: Double = 0.0,
    val liveHomeWater: Double = 0.0,
    val liveAwayWater: Double = 0.0,

    // 欧盘数据
    val initialHomeWin: Double = 0.0,
    val initialDraw: Double = 0.0,
    val initialAwayWin: Double = 0.0,
    val liveHomeWin: Double = 0.0,
    val liveDraw: Double = 0.0,
    val liveAwayWin: Double = 0.0,

    // 大小球
    val initialOverUnder: Double = 2.5,
    val liveOverUnder: Double = 2.5,
    val initialOverWater: Double = 0.0,
    val initialUnderWater: Double = 0.0,
    val liveOverWater: Double = 0.0,
    val liveUnderWater: Double = 0.0,

    // 半全场
    val halfTimeHomeWin: Double = 0.0,
    val halfTimeDraw: Double = 0.0,
    val halfTimeAwayWin: Double = 0.0,

    // 比赛结果
    val halfTimeHomeScore: Int? = null,
    val halfTimeAwayScore: Int? = null,
    val fullTimeHomeScore: Int? = null,
    val fullTimeAwayScore: Int? = null,

    // 比赛详情
    val venue: String? = null,
    val attendance: Int? = null,
    val referee: String? = null,
    val weather: String? = null,
    val temperature: Double? = null,
    val pitchCondition: String? = null,

    // 预测数据
    val predictedHomeWin: Double? = null,
    val predictedDraw: Double? = null,
    val predictedAwayWin: Double? = null,
    val predictedHandicap: Double? = null,
    val predictedOverUnder: Double? = null,

    // 实时数据
    val liveData: String? = null, // JSON格式的实时数据
    val oddsHistory: String? = null, // JSON格式的赔率历史
    val predictionHistory: String? = null, // JSON格式的预测历史

    // 元数据
    val asianHandicapData: String? = null, // 亚盘详细数据
    val predictionMetadata: String? = null, // 预测元数据
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val source: String = "manual" // manual, api, import
) {
    val handicapChange: Double get() = liveHandicap - initialHandicap
    val homeWaterChange: Double get() = liveHomeWater - initialHomeWater
    val awayWaterChange: Double get() = liveAwayWater - initialAwayWater
    val isHandicapRise: Boolean get() = handicapChange > 0.0
    val isHandicapDrop: Boolean get() = handicapChange < 0.0

    fun getAsianHandicapResult(): AsianHandicapResult? {
        if (fullTimeHomeScore == null || fullTimeAwayScore == null) return null

        val homeScore = fullTimeHomeScore!!
        val awayScore = fullTimeAwayScore!!
        val adjustedHomeScore = homeScore + liveHandicap

        return when {
            adjustedHomeScore > awayScore -> AsianHandicapResult.HOME_WIN
            adjustedHomeScore < awayScore -> AsianHandicapResult.AWAY_WIN
            else -> AsianHandicapResult.DRAW
        }
    }

    fun getOverUnderResult(): OverUnderResult? {
        if (fullTimeHomeScore == null || fullTimeAwayScore == null) return null

        val totalGoals = fullTimeHomeScore!! + fullTimeAwayScore!!

        return when {
            totalGoals > liveOverUnder -> OverUnderResult.OVER
            totalGoals < liveOverUnder -> OverUnderResult.UNDER
            else -> OverUnderResult.PUSH
        }
    }
}

enum class MatchStatus {
    SCHEDULED,         // 未开始
    IN_PLAY,           // 进行中
    HALF_TIME,         // 中场休息
    FINISHED,          // 已结束
    POSTPONED,         // 推迟
    CANCELLED,         // 取消
    ABANDONED          // 中断
}

enum class AsianHandicapResult {
    HOME_WIN, AWAY_WIN, DRAW
}

enum class OverUnderResult {
    OVER, UNDER, PUSH
}