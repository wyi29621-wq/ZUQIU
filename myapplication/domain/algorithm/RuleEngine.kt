// domain/algorithm/RuleEngine.kt
package com.yourcompany.footballpredictor.domain.algorithm

import com.yourcompany.footballpredictor.data.entities.Match
import com.yourcompany.footballpredictor.data.entities.PredictionRule
import com.yourcompany.footballpredictor.domain.models.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.*
import kotlin.reflect.KProperty1
import kotlin.reflect.full.memberProperties
import kotlin.reflect.jvm.isAccessible

/**
 * 规则引擎
 * 负责解析和执行预测规则，支持条件判断、规则组合、优先级管理等
 */
class RuleEngine {

    // JSON序列化工具
    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // 规则缓存
    private val ruleCache = mutableMapOf<Long, CompiledRule>()

    // 支持的运算符
    private enum class Operator {
        EQUALS,          // 等于
        NOT_EQUALS,      // 不等于
        GREATER_THAN,    // 大于
        LESS_THAN,       // 小于
        GREATER_EQUAL,   // 大于等于
        LESS_EQUAL,      // 小于等于
        CONTAINS,        // 包含
        NOT_CONTAINS,    // 不包含
        IN,              // 在集合中
        NOT_IN,          // 不在集合中
        STARTS_WITH,     // 以...开头
        ENDS_WITH,       // 以...结尾
        MATCHES,         // 正则匹配
        IS_NULL,         // 为空
        IS_NOT_NULL      // 不为空
    }

    // 支持的逻辑连接符
    private enum class Connector {
        AND,  // 与
        OR,   // 或
        NOT   // 非
    }

    // 动作类型
    private enum class ActionType {
        RECOMMEND_HOME,      // 推荐主队
        RECOMMEND_AWAY,      // 推荐客队
        RECOMMEND_DRAW,      // 推荐平局
        RECOMMEND_OVER,      // 推荐大球
        RECOMMEND_UNDER,     // 推荐小球
        RECOMMEND_BTTS_YES,  // 推荐双方都进球
        RECOMMEND_BTTS_NO,   // 推荐至少一方不进球
        SET_CONFIDENCE,      // 设置置信度
        ADD_TAG,             // 添加标签
        BLOCK_RULE,          // 阻止其他规则
        CUSTOM               // 自定义动作
    }

    // 规则优先级
    data class RulePriority(
        val level: Int,
        val weight: Double,
        val exclusive: Boolean = false  // 是否排他（执行后停止后续规则）
    ) {
        companion object {
            val HIGHEST = RulePriority(1, 1.0, true)
            val HIGH = RulePriority(2, 0.8, false)
            val MEDIUM = RulePriority(3, 0.6, false)
            val LOW = RulePriority(4, 0.4, false)
            val LOWEST = RulePriority(5, 0.2, false)
        }
    }

    // 条件节点
    sealed class ConditionNode {
        data class FieldCondition(
            val field: String,
            val operator: Operator,
            val value: Any?,
            val valueType: ValueType = ValueType.STATIC
        ) : ConditionNode() {
            enum class ValueType { STATIC, FIELD, FUNCTION }
        }

        data class LogicalCondition(
            val connector: Connector,
            val conditions: List<ConditionNode>,
            val negated: Boolean = false
        ) : ConditionNode()

        data class FunctionCondition(
            val functionName: String,
            val parameters: List<Any>
        ) : ConditionNode()
    }

    // 动作节点
    sealed class ActionNode {
        data class BasicAction(
            val type: ActionType,
            val target: String? = null,
            val parameters: Map<String, Any> = emptyMap()
        ) : ActionNode()

        data class CompositeAction(
            val actions: List<ActionNode>,
            val executionOrder: ExecutionOrder = ExecutionOrder.SEQUENTIAL
        ) : ActionNode() {
            enum class ExecutionOrder { SEQUENTIAL, PARALLEL }
        }

        data class ConditionalAction(
            val condition: ConditionNode,
            val trueAction: ActionNode,
            val falseAction: ActionNode? = null
        ) : ActionNode()
    }

    // 编译后的规则
    data class CompiledRule(
        val ruleId: Long,
        val ruleName: String,
        val description: String,
        val condition: ConditionNode,
        val action: ActionNode,
        val priority: RulePriority,
        val region: String? = null,
        val enabled: Boolean = true,
        val metadata: Map<String, Any> = emptyMap()
    )

    // 规则执行结果
    data class RuleExecutionResult(
        val ruleId: Long,
        val ruleName: String,
        val matched: Boolean,
        val actions: List<RuleAction>,
        val confidence: Double = 1.0,
        val executionTime: Long = 0,
        val messages: List<String> = emptyList(),
        val error: String? = null
    )

    // 规则动作
    data class RuleAction(
        val type: ActionType,
        val target: String?,
        val value: Any? = null,
        val parameters: Map<String, Any> = emptyMap(),
        val success: Boolean = true,
        val message: String = ""
    )

    // 预测上下文
    data class PredictionContext(
        val match: Match? = null,
        val matchData: Map<String, Any> = emptyMap(),
        val teamStats: Map<String, Any> = emptyMap(),
        val marketData: Map<String, Any> = emptyMap(),
        val environment: Map<String, Any> = emptyMap(),
        val previousPredictions: List<RulePrediction> = emptyList(),
        val userPreferences: Map<String, Any> = emptyMap()
    ) {
        operator fun get(key: String): Any? {
            return when {
                match != null && key.startsWith("match.") -> {
                    val fieldName = key.removePrefix("match.")
                    getMatchField(match, fieldName)
                }
                teamStats.containsKey(key) -> teamStats[key]
                marketData.containsKey(key) -> marketData[key]
                environment.containsKey(key) -> environment[key]
                userPreferences.containsKey(key) -> userPreferences[key]
                else -> matchData[key]
            }
        }

        private fun getMatchField(match: Match, fieldName: String): Any? {
            return try {
                val property = Match::class.memberProperties
                    .firstOrNull { it.name == fieldName }
                    ?.apply { isAccessible = true }

                property?.get(match)
            } catch (e: Exception) {
                null
            }
        }

        fun getAllKeys(): Set<String> {
            val keys = mutableSetOf<String>()

            // 添加匹配字段
            match?.let { matchObj ->
                Match::class.memberProperties.forEach { property ->
                    keys.add("match.${property.name}")
                }
            }

            // 添加其他数据源
            keys.addAll(matchData.keys)
            keys.addAll(teamStats.keys)
            keys.addAll(marketData.keys)
            keys.addAll(environment.keys)
            keys.addAll(userPreferences.keys)

            return keys
        }

        fun getValueAsDouble(key: String): Double? {
            return when (val value = this[key]) {
                is Number -> value.toDouble()
                is String -> value.toDoubleOrNull()
                is Boolean -> if (value) 1.0 else 0.0
                else -> null
            }
        }

        fun getValueAsString(key: String): String? {
            return when (val value = this[key]) {
                null -> null
                else -> value.toString()
            }
        }

        fun getValueAsBoolean(key: String): Boolean? {
            return when (val value = this[key]) {
                is Boolean -> value
                is Number -> value.toDouble() != 0.0
                is String -> when (value.lowercase()) {
                    "true", "yes", "1", "on" -> true
                    "false", "no", "0", "off" -> false
                    else -> null
                }
                else -> null
            }
        }
    }

    /**
     * 执行规则引擎
     */
    fun executeRules(
        rules: List<PredictionRule>,
        context: PredictionContext
    ): RulePrediction {
        val startTime = System.currentTimeMillis()

        // 1. 编译规则
        val compiledRules = rules.mapNotNull { rule ->
            compileRule(rule)
        }

        // 2. 排序规则（按优先级）
        val sortedRules = compiledRules.sortedWith(compareBy(
            { it.priority.level },
            { -it.priority.weight }
        ))

        // 3. 执行规则
        val executionResults = mutableListOf<RuleExecutionResult>()
        val finalActions = mutableListOf<RuleAction>()
        var shouldStop = false

        for (rule in sortedRules) {
            if (!rule.enabled || shouldStop) continue

            val result = executeSingleRule(rule, context)
            executionResults.add(result)

            if (result.matched) {
                finalActions.addAll(result.actions)

                // 如果规则是排他的，停止执行后续规则
                if (rule.priority.exclusive) {
                    shouldStop = true
                }
            }
        }

        // 4. 生成最终预测
        val recommendation = generateFinalRecommendation(finalActions, context)
        val confidence = calculateConfidence(executionResults)

        val executionTime = System.currentTimeMillis() - startTime

        return RulePrediction(
            homeTeam = context.match?.homeTeam ?: "主队",
            awayTeam = context.match?.awayTeam ?: "客队",
            region = context.match?.region ?: "未知",
            appliedRules = executionResults.filter { it.matched }.map { result ->
                AppliedRule(
                    ruleId = result.ruleId.toString(),
                    ruleName = result.ruleName,
                    ruleDescription = "规则匹配成功",
                    result = recommendation,
                    confidence = confidence.toFloat()
                )
            },
            recommendedTeam = recommendation,
            predictionType = "规则引擎",
            finalRecommendation = recommendation,
            confidence = confidence.toFloat(),
            ruleApplied = executionResults.count { it.matched }.toString(),
            explanation = generateExplanation(executionResults, recommendation),
            riskLevel = calculateRiskLevel(confidence),
            executionTime = executionTime,
            matchedRulesCount = executionResults.count { it.matched },
            totalRulesCount = rules.size
        )
    }

    /**
     * 编译规则
     */
    private fun compileRule(rule: PredictionRule): CompiledRule? {
        try {
            return ruleCache.getOrPut(rule.id) {
                val conditionJson = rule.conditionJson
                val actionJson = rule.actionJson

                // 解析条件
                val condition = parseCondition(conditionJson)

                // 解析动作
                val action = parseAction(actionJson)

                // 确定优先级
                val priority = when (rule.priority) {
                    in 1..20 -> RulePriority.HIGHEST
                    in 21..40 -> RulePriority.HIGH
                    in 41..60 -> RulePriority.MEDIUM
                    in 61..80 -> RulePriority.LOW
                    else -> RulePriority.LOWEST
                }

                CompiledRule(
                    ruleId = rule.id,
                    ruleName = "规则-${rule.id}",
                    description = rule.description,
                    condition = condition,
                    action = action,
                    priority = priority,
                    region = rule.region,
                    enabled = rule.isActive
                )
            }
        } catch (e: Exception) {
            println("编译规则失败 (ID: ${rule.id}): ${e.message}")
            return null
        }
    }

    /**
     * 解析条件
     */
    private fun parseCondition(json: String): ConditionNode {
        val data = json.decodeFromString<Map<String, Any>>(json)

        return when (val type = data["type"] as? String) {
            "field" -> parseFieldCondition(data)
            "logical" -> parseLogicalCondition(data)
            "function" -> parseFunctionCondition(data)
            else -> throw IllegalArgumentException("未知的条件类型: $type")
        }
    }

    /**
     * 解析字段条件
     */
    private fun parseFieldCondition(data: Map<String, Any>): ConditionNode.FieldCondition {
        val field = data["field"] as? String ?: throw IllegalArgumentException("缺少字段名")
        val operatorStr = data["operator"] as? String ?: throw IllegalArgumentException("缺少操作符")
        val value = data["value"]
        val valueTypeStr = data["valueType"] as? String ?: "static"

        val operator = when (operatorStr.lowercase()) {
            "=", "==", "equals" -> Operator.EQUALS
            "!=", "<>" -> Operator.NOT_EQUALS
            ">", "gt" -> Operator.GREATER_THAN
            "<", "lt" -> Operator.LESS_THAN
            ">=", "gte" -> Operator.GREATER_EQUAL
            "<=", "lte" -> Operator.LESS_EQUAL
            "contains" -> Operator.CONTAINS
            "not_contains" -> Operator.NOT_CONTAINS
            "in" -> Operator.IN
            "not_in" -> Operator.NOT_IN
            "starts_with" -> Operator.STARTS_WITH
            "ends_with" -> Operator.ENDS_WITH
            "matches" -> Operator.MATCHES
            "is_null" -> Operator.IS_NULL
            "is_not_null" -> Operator.IS_NOT_NULL
            else -> throw IllegalArgumentException("未知的操作符: $operatorStr")
        }

        val valueType = when (valueTypeStr.lowercase()) {
            "static" -> ConditionNode.FieldCondition.ValueType.STATIC
            "field" -> ConditionNode.FieldCondition.ValueType.FIELD
            "function" -> ConditionNode.FieldCondition.ValueType.FUNCTION
            else -> ConditionNode.FieldCondition.ValueType.STATIC
        }

        return ConditionNode.FieldCondition(
            field = field,
            operator = operator,
            value = value,
            valueType = valueType
        )
    }

    /**
     * 解析逻辑条件
     */
    private fun parseLogicalCondition(data: Map<String, Any>): ConditionNode.LogicalCondition {
        val connectorStr = data["connector"] as? String ?: "and"
        val conditionsData = data["conditions"] as? List<Map<String, Any>> ?: emptyList()
        val negated = data["negated"] as? Boolean ?: false

        val connector = when (connectorStr.lowercase()) {
            "and" -> Connector.AND
            "or" -> Connector.OR
            "not" -> Connector.NOT
            else -> Connector.AND
        }

        val conditions = conditionsData.map { parseCondition(json.encodeToString(it)) }

        return ConditionNode.LogicalCondition(
            connector = connector,
            conditions = conditions,
            negated = negated
        )
    }

    /**
     * 解析函数条件
     */
    private fun parseFunctionCondition(data: Map<String, Any>): ConditionNode.FunctionCondition {
        val functionName = data["function"] as? String ?: throw IllegalArgumentException("缺少函数名")
        val parameters = data["parameters"] as? List<Any> ?: emptyList()

        return ConditionNode.FunctionCondition(
            functionName = functionName,
            parameters = parameters
        )
    }

    /**
     * 解析动作
     */
    private fun parseAction(json: String): ActionNode {
        val data = json.decodeFromString<Map<String, Any>>(json)

        return when (val type = data["type"] as? String) {
            "basic" -> parseBasicAction(data)
            "composite" -> parseCompositeAction(data)
            "conditional" -> parseConditionalAction(data)
            else -> throw IllegalArgumentException("未知的动作类型: $type")
        }
    }

    /**
     * 解析基本动作
     */
    private fun parseBasicAction(data: Map<String, Any>): ActionNode.BasicAction {
        val typeStr = data["actionType"] as? String ?: throw IllegalArgumentException("缺少动作类型")
        val target = data["target"] as? String
        val parameters = data["parameters"] as? Map<String, Any> ?: emptyMap()

        val type = when (typeStr.lowercase()) {
            "recommend_home", "home" -> ActionType.RECOMMEND_HOME
            "recommend_away", "away" -> ActionType.RECOMMEND_AWAY
            "recommend_draw", "draw" -> ActionType.RECOMMEND_DRAW
            "recommend_over", "over" -> ActionType.RECOMMEND_OVER
            "recommend_under", "under" -> ActionType.RECOMMEND_UNDER
            "recommend_btts_yes", "btts_yes" -> ActionType.RECOMMEND_BTTS_YES
            "recommend_btts_no", "btts_no" -> ActionType.RECOMMEND_BTTS_NO
            "set_confidence", "confidence" -> ActionType.SET_CONFIDENCE
            "add_tag", "tag" -> ActionType.ADD_TAG
            "block_rule", "block" -> ActionType.BLOCK_RULE
            else -> ActionType.CUSTOM
        }

        return ActionNode.BasicAction(
            type = type,
            target = target,
            parameters = parameters
        )
    }

    /**
     * 解析组合动作
     */
    private fun parseCompositeAction(data: Map<String, Any>): ActionNode.CompositeAction {
        val actionsData = data["actions"] as? List<Map<String, Any>> ?: emptyList()
        val orderStr = data["executionOrder"] as? String ?: "sequential"

        val actions = actionsData.map { parseAction(json.encodeToString(it)) }
        val order = when (orderStr.lowercase()) {
            "parallel" -> ActionNode.CompositeAction.ExecutionOrder.PARALLEL
            else -> ActionNode.CompositeAction.ExecutionOrder.SEQUENTIAL
        }

        return ActionNode.CompositeAction(
            actions = actions,
            executionOrder = order
        )
    }

    /**
     * 解析条件动作
     */
    private fun parseConditionalAction(data: Map<String, Any>): ActionNode.ConditionalAction {
        val conditionData = data["condition"] as? Map<String, Any> ?: throw IllegalArgumentException("缺少条件")
        val trueActionData = data["trueAction"] as? Map<String, Any> ?: throw IllegalArgumentException("缺少真动作")
        val falseActionData = data["falseAction"] as? Map<String, Any>

        val condition = parseCondition(json.encodeToString(conditionData))
        val trueAction = parseAction(json.encodeToString(trueActionData))
        val falseAction = falseActionData?.let { parseAction(json.encodeToString(it)) }

        return ActionNode.ConditionalAction(
            condition = condition,
            trueAction = trueAction,
            falseAction = falseAction
        )
    }

    /**
     * 执行单个规则
     */
    private fun executeSingleRule(
        rule: CompiledRule,
        context: PredictionContext
    ): RuleExecutionResult {
        val startTime = System.currentTimeMillis()

        return try {
            // 1. 评估条件
            val matched = evaluateCondition(rule.condition, context)

            // 2. 执行动作（如果条件匹配）
            val actions = if (matched) {
                executeAction(rule.action, context)
            } else {
                emptyList()
            }

            // 3. 计算置信度
            val confidence = if (matched) {
                calculateRuleConfidence(rule, context)
            } else {
                0.0
            }

            val executionTime = System.currentTimeMillis() - startTime

            RuleExecutionResult(
                ruleId = rule.ruleId,
                ruleName = rule.ruleName,
                matched = matched,
                actions = actions,
                confidence = confidence,
                executionTime = executionTime,
                messages = if (matched) listOf("规则匹配成功") else emptyList()
            )

        } catch (e: Exception) {
            RuleExecutionResult(
                ruleId = rule.ruleId,
                ruleName = rule.ruleName,
                matched = false,
                actions = emptyList(),
                confidence = 0.0,
                executionTime = System.currentTimeMillis() - startTime,
                error = "执行规则失败: ${e.message}"
            )
        }
    }

    /**
     * 评估条件
     */
    private fun evaluateCondition(
        condition: ConditionNode,
        context: PredictionContext
    ): Boolean {
        return when (condition) {
            is ConditionNode.FieldCondition -> evaluateFieldCondition(condition, context)
            is ConditionNode.LogicalCondition -> evaluateLogicalCondition(condition, context)
            is ConditionNode.FunctionCondition -> evaluateFunctionCondition(condition, context)
        }
    }

    /**
     * 评估字段条件
     */
    private fun evaluateFieldCondition(
        condition: ConditionNode.FieldCondition,
        context: PredictionContext
    ): Boolean {
        // 获取字段值
        val fieldValue = when (condition.valueType) {
            ConditionNode.FieldCondition.ValueType.STATIC -> condition.value
            ConditionNode.FieldCondition.ValueType.FIELD -> {
                val fieldName = condition.value as? String ?: return false
                context[fieldName]
            }
            ConditionNode.FieldCondition.ValueType.FUNCTION -> {
                // 执行函数获取值
                executeFunction(condition.value as? String ?: "", emptyList(), context)
            }
        }

        // 获取目标值
        val targetValue = context[condition.field] ?: return false

        // 执行比较
        return compareValues(targetValue, fieldValue, condition.operator)
    }

    /**
     * 比较值
     */
    private fun compareValues(
        actual: Any?,
        expected: Any?,
        operator: Operator
    ): Boolean {
        return when (operator) {
            Operator.EQUALS -> actual == expected
            Operator.NOT_EQUALS -> actual != expected
            Operator.GREATER_THAN -> compareNumbers(actual, expected) { a, b -> a > b }
            Operator.LESS_THAN -> compareNumbers(actual, expected) { a, b -> a < b }
            Operator.GREATER_EQUAL -> compareNumbers(actual, expected) { a, b -> a >= b }
            Operator.LESS_EQUAL -> compareNumbers(actual, expected) { a, b -> a <= b }
            Operator.CONTAINS -> containsCheck(actual, expected, true)
            Operator.NOT_CONTAINS -> containsCheck(actual, expected, false)
            Operator.IN -> containsCheck(expected, actual, true)
            Operator.NOT_IN -> containsCheck(expected, actual, false)
            Operator.STARTS_WITH -> startsWithCheck(actual, expected)
            Operator.ENDS_WITH -> endsWithCheck(actual, expected)
            Operator.MATCHES -> matchesRegex(actual, expected)
            Operator.IS_NULL -> actual == null
            Operator.IS_NOT_NULL -> actual != null
        }
    }

    /**
     * 比较数字
     */
    private fun compareNumbers(
        actual: Any?,
        expected: Any?,
        comparator: (Double, Double) -> Boolean
    ): Boolean {
        val actualNum = when (actual) {
            is Number -> actual.toDouble()
            is String -> actual.toDoubleOrNull()
            else -> null
        }

        val expectedNum = when (expected) {
            is Number -> expected.toDouble()
            is String -> expected.toDoubleOrNull()
            else -> null
        }

        return if (actualNum != null && expectedNum != null) {
            comparator(actualNum, expectedNum)
        } else {
            false
        }
    }

    /**
     * 包含检查
     */
    private fun containsCheck(
        container: Any?,
        item: Any?,
        shouldContain: Boolean
    ): Boolean {
        return when {
            container is String && item is String -> {
                val contains = container.contains(item, ignoreCase = true)
                contains == shouldContain
            }
            container is Collection<*> -> {
                val contains = container.contains(item)
                contains == shouldContain
            }
            else -> false
        }
    }

    /**
     * 开头检查
     */
    private fun startsWithCheck(actual: Any?, expected: Any?): Boolean {
        return when {
            actual is String && expected is String ->
                actual.startsWith(expected, ignoreCase = true)
            else -> false
        }
    }

    /**
     * 结尾检查
     */
    private fun endsWithCheck(actual: Any?, expected: Any?): Boolean {
        return when {
            actual is String && expected is String ->
                actual.endsWith(expected, ignoreCase = true)
            else -> false
        }
    }

    /**
     * 正则匹配
     */
    private fun matchesRegex(actual: Any?, pattern: Any?): Boolean {
        return when {
            actual is String && pattern is String -> {
                try {
                    val regex = pattern.toRegex()
                    actual.matches(regex)
                } catch (e: Exception) {
                    false
                }
            }
            else -> false
        }
    }

    /**
     * 评估逻辑条件
     */
    private fun evaluateLogicalCondition(
        condition: ConditionNode.LogicalCondition,
        context: PredictionContext
    ): Boolean {
        val results = condition.conditions.map { evaluateCondition(it, context) }

        return when (condition.connector) {
            Connector.AND -> results.all { it }
            Connector.OR -> results.any { it }
            Connector.NOT -> results.isNotEmpty() && !results[0]
        }.let { if (condition.negated) !it else it }
    }

    /**
     * 评估函数条件
     */
    private fun evaluateFunctionCondition(
        condition: ConditionNode.FunctionCondition,
        context: PredictionContext
    ): Boolean {
        return executeFunction(condition.functionName, condition.parameters, context) as? Boolean ?: false
    }

    /**
     * 执行动作
     */
    private fun executeAction(
        action: ActionNode,
        context: PredictionContext
    ): List<RuleAction> {
        return when (action) {
            is ActionNode.BasicAction -> listOf(executeBasicAction(action, context))
            is ActionNode.CompositeAction -> executeCompositeAction(action, context)
            is ActionNode.ConditionalAction -> executeConditionalAction(action, context)
        }
    }

    /**
     * 执行基本动作
     */
    private fun executeBasicAction(
        action: ActionNode.BasicAction,
        context: PredictionContext
    ): RuleAction {
        return try {
            val (target, value) = when (action.type) {
                ActionType.RECOMMEND_HOME -> Pair("主队", "推荐主队")
                ActionType.RECOMMEND_AWAY -> Pair("客队", "推荐客队")
                ActionType.RECOMMEND_DRAW -> Pair("平局", "推荐平局")
                ActionType.RECOMMEND_OVER -> Pair("大球", "推荐大球")
                ActionType.RECOMMEND_UNDER -> Pair("小球", "推荐小球")
                ActionType.RECOMMEND_BTTS_YES -> Pair("双方都进球", "是")
                ActionType.RECOMMEND_BTTS_NO -> Pair("双方都进球", "否")
                ActionType.SET_CONFIDENCE -> {
                    val confidence = action.parameters["confidence"] as? Number ?: 0.5
                    Pair("置信度", confidence)
                }
                ActionType.ADD_TAG -> {
                    val tag = action.parameters["tag"] as? String ?: "规则标签"
                    Pair("标签", tag)
                }
                ActionType.BLOCK_RULE -> Pair("阻止规则", true)
                ActionType.CUSTOM -> Pair(action.target, action.parameters)
            }

            RuleAction(
                type = action.type,
                target = target?.toString(),
                value = value,
                parameters = action.parameters,
                success = true,
                message = "动作执行成功"
            )

        } catch (e: Exception) {
            RuleAction(
                type = action.type,
                target = action.target,
                success = false,
                message = "动作执行失败: ${e.message}"
            )
        }
    }

    /**
     * 执行组合动作
     */
    private fun executeCompositeAction(
        action: ActionNode.CompositeAction,
        context: PredictionContext
    ): List<RuleAction> {
        return action.actions.flatMap { executeAction(it, context) }
    }

    /**
     * 执行条件动作
     */
    private fun executeConditionalAction(
        action: ActionNode.ConditionalAction,
        context: PredictionContext
    ): List<RuleAction> {
        val conditionMatched = evaluateCondition(action.condition, context)

        return if (conditionMatched) {
            executeAction(action.trueAction, context)
        } else {
            action.falseAction?.let { executeAction(it, context) } ?: emptyList()
        }
    }

    /**
     * 执行函数
     */
    private fun executeFunction(
        functionName: String,
        parameters: List<Any>,
        context: PredictionContext
    ): Any? {
        return when (functionName.lowercase()) {
            // 数学函数
            "abs" -> parameters.firstOrNull()?.let { abs(it.toString().toDoubleOrNull() ?: 0.0) }
            "round" -> parameters.firstOrNull()?.let { round(it.toString().toDoubleOrNull() ?: 0.0) }
            "ceil" -> parameters.firstOrNull()?.let { ceil(it.toString().toDoubleOrNull() ?: 0.0) }
            "floor" -> parameters.firstOrNull()?.let { floor(it.toString().toDoubleOrNull() ?: 0.0) }
            "max" -> parameters.mapNotNull { it.toString().toDoubleOrNull() }.maxOrNull()
            "min" -> parameters.mapNotNull { it.toString().toDoubleOrNull() }.minOrNull()
            "sum" -> parameters.mapNotNull { it.toString().toDoubleOrNull() }.sum()
            "avg", "average" -> {
                val numbers = parameters.mapNotNull { it.toString().toDoubleOrNull() }
                if (numbers.isNotEmpty()) numbers.sum() / numbers.size else 0.0
            }

            // 字符串函数
            "concat" -> parameters.joinToString("")
            "length" -> parameters.firstOrNull()?.toString()?.length
            "uppercase" -> parameters.firstOrNull()?.toString()?.uppercase()
            "lowercase" -> parameters.firstOrNull()?.toString()?.lowercase()
            "trim" -> parameters.firstOrNull()?.toString()?.trim()
            "substring" -> {
                if (parameters.size >= 3) {
                    val str = parameters[0].toString()
                    val start = parameters[1].toString().toIntOrNull() ?: 0
                    val end = parameters[2].toString().toIntOrNull() ?: str.length
                    str.substring(start, end.coerceAtMost(str.length))
                } else null
            }

            // 逻辑函数
            "if" -> {
                if (parameters.size >= 3) {
                    val condition = parameters[0] as? Boolean ?: false
                    if (condition) parameters[1] else parameters[2]
                } else null
            }
            "and" -> parameters.all { it.toString().toBooleanStrictOrNull() ?: false }
            "or" -> parameters.any { it.toString().toBooleanStrictOrNull() ?: false }
            "not" -> parameters.firstOrNull()?.let { !(it.toString().toBooleanStrictOrNull() ?: false) }

            // 日期时间函数
            "now" -> System.currentTimeMillis()
            "timestamp" -> System.currentTimeMillis() / 1000

            // 业务函数
            "calculate_elo_difference" -> {
                if (parameters.size >= 2) {
                    val homeElo = parameters[0].toString().toDoubleOrNull() ?: 1500.0
                    val awayElo = parameters[1].toString().toDoubleOrNull() ?: 1500.0
                    homeElo - awayElo
                } else 0.0
            }
            "calculate_handicap_change" -> {
                if (parameters.size >= 2) {
                    val live = parameters[0].toString().toDoubleOrNull() ?: 0.0
                    val initial = parameters[1].toString().toDoubleOrNull() ?: 0.0
                    live - initial
                } else 0.0
            }
            "calculate_water_change" -> {
                if (parameters.size >= 4) {
                    val liveHome = parameters[0].toString().toDoubleOrNull() ?: 0.85
                    val liveAway = parameters[1].toString().toDoubleOrNull() ?: 0.95
                    val initHome = parameters[2].toString().toDoubleOrNull() ?: 0.85
                    val initAway = parameters[3].toString().toDoubleOrNull() ?: 0.95
                    mapOf(
                        "home_change" to (liveHome - initHome),
                        "away_change" to (liveAway - initAway)
                    )
                } else emptyMap<String, Double>()
            }
            "is_derby" -> {
                if (parameters.size >= 2) {
                    val homeTeam = parameters[0].toString()
                    val awayTeam = parameters[1].toString()
                    val derbyKeywords = listOf("德比", "同城", "国家德比", "经典对决")
                    derbyKeywords.any { keyword ->
                        homeTeam.contains(keyword) || awayTeam.contains(keyword)
                    }
                } else false
            }
            "is_weekend" -> {
                val calendar = Calendar.getInstance()
                val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
                dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
            }
            "calculate_importance" -> {
                if (parameters.isNotEmpty()) {
                    val region = parameters[0].toString()
                    when (region) {
                        "欧洲" -> 0.9
                        "南美洲" -> 0.8
                        "亚洲" -> 0.7
                        "中北美" -> 0.6
                        "非洲" -> 0.5
                        else -> 0.5
                    }
                } else 0.5
            }

            // 默认返回null
            else -> null
        }
    }

    /**
     * 计算规则置信度
     */
    private fun calculateRuleConfidence(
        rule: CompiledRule,
        context: PredictionContext
    ): Double {
        var confidence = rule.priority.weight

        // 规则复杂性影响（越复杂置信度越低）
        val complexity = calculateConditionComplexity(rule.condition)
        confidence *= (1.0 - complexity * 0.1)

        // 区域匹配影响
        rule.region?.let { region ->
            if (region == context.match?.region) {
                confidence *= 1.1
            } else {
                confidence *= 0.9
            }
        }

        // 数据完整性影响
        val dataCompleteness = calculateDataCompleteness(context)
        confidence *= dataCompleteness

        return confidence.coerceIn(0.0, 1.0)
    }

    /**
     * 计算条件复杂性
     */
    private fun calculateConditionComplexity(condition: ConditionNode): Double {
        return when (condition) {
            is ConditionNode.FieldCondition -> 1.0
            is ConditionNode.LogicalCondition -> {
                condition.conditions.sumOf { calculateConditionComplexity(it) }
            }
            is ConditionNode.FunctionCondition -> 2.0
        } / 10.0 // 归一化到0-1
    }

    /**
     * 计算数据完整性
     */
    private fun calculateDataCompleteness(context: PredictionContext): Double {
        val requiredFields = listOf(
            "match.homeTeam",
            "match.awayTeam",
            "match.ahInitialHandicap",
            "match.ahLiveHandicap"
        )

        val presentFields = requiredFields.count { context[it] != null }
        return presentFields.toDouble() / requiredFields.size
    }

    /**
     * 生成最终推荐
     */
    private fun generateFinalRecommendation(
        actions: List<RuleAction>,
        context: PredictionContext
    ): String {
        // 统计推荐类型
        val recommendations = mutableMapOf<String, Int>()

        actions.forEach { action ->
            when (action.type) {
                ActionType.RECOMMEND_HOME -> recommendations["主队"] = recommendations.getOrDefault("主队", 0) + 1
                ActionType.RECOMMEND_AWAY -> recommendations["客队"] = recommendations.getOrDefault("客队", 0) + 1
                ActionType.RECOMMEND_DRAW -> recommendations["平局"] = recommendations.getOrDefault("平局", 0) + 1
                ActionType.RECOMMEND_OVER -> recommendations["大球"] = recommendations.getOrDefault("大球", 0) + 1
                ActionType.RECOMMEND_UNDER -> recommendations["小球"] = recommendations.getOrDefault("小球", 0) + 1
                else -> {} // 忽略其他动作
            }
        }

        // 找出最多的推荐
        return recommendations.entries
            .maxByOrNull { it.value }
            ?.key ?: "无推荐"
    }

    /**
     * 计算总体置信度
     */
    private fun calculateConfidence(results: List<RuleExecutionResult>): Double {
        val matchedResults = results.filter { it.matched }
        if (matchedResults.isEmpty()) return 0.5

        // 加权平均置信度
        val totalWeight = matchedResults.sumOf { it.confidence }
        return totalWeight / matchedResults.size
    }

    /**
     * 计算风险等级
     */
    private fun calculateRiskLevel(confidence: Double): RiskLevel {
        return when {
            confidence > 0.7 -> RiskLevel.LOW
            confidence > 0.4 -> RiskLevel.MEDIUM
            else -> RiskLevel.HIGH
        }
    }

    /**
     * 生成解释
     */
    private fun generateExplanation(
        results: List<RuleExecutionResult>,
        finalRecommendation: String
    ): String {
        val matchedRules = results.filter { it.matched }

        return buildString {
            append("基于${matchedRules.size}条规则的分析：\n\n")

            matchedRules.forEachIndexed { index, result ->
                append("${index + 1}. ${result.ruleName} ")
                append("(置信度: ${(result.confidence * 100).toInt()}%)\n")

                result.messages.forEach { message ->
                    append("   - $message\n")
                }
            }

            if (matchedRules.isNotEmpty()) {
                append("\n最终推荐: $finalRecommendation")
            } else {
                append("没有规则匹配，使用默认推荐")
            }
        }
    }

    /**
     * 创建规则模板
     */
    fun createRuleTemplate(
        name: String,
        description: String,
        condition: ConditionNode,
        action: ActionNode,
        priority: RulePriority = RulePriority.MEDIUM,
        region: String? = null
    ): RuleTemplate {
        return RuleTemplate(
            id = UUID.randomUUID().toString(),
            region = region ?: "全局",
            name = name,
            description = description,
            conditionTree = convertToRuleTree(condition),
            actionTree = convertToActionTree(action),
            priority = priority.level
        )
    }

    /**
     * 转换条件树
     */
    private fun convertToRuleTree(condition: ConditionNode): RuleNode {
        return when (condition) {
            is ConditionNode.FieldCondition -> {
                RuleNode.Condition(
                    type = when (condition.operator) {
                        Operator.EQUALS -> ConditionType.HANDICAP_EQUAL
                        Operator.NOT_EQUALS -> ConditionType.HANDICAP_NOT_EQUAL
                        Operator.GREATER_THAN -> ConditionType.HANDICAP_RISE
                        Operator.LESS_THAN -> ConditionType.HANDICAP_DROP
                        else -> ConditionType.HANDICAP_EQUAL
                    },
                    value = condition.value as? Double
                )
            }
            is ConditionNode.LogicalCondition -> {
                val left = condition.conditions.firstOrNull()?.let { convertToRuleTree(it) }
                val right = condition.conditions.getOrNull(1)?.let { convertToRuleTree(it) }

                RuleNode.Condition(
                    type = when (condition.connector) {
                        Connector.AND -> ConditionType.AND
                        Connector.OR -> ConditionType.OR
                        Connector.NOT -> ConditionType.NOT
                    },
                    left = left,
                    right = right
                )
            }
            else -> RuleNode.Condition(ConditionType.HANDICAP_EQUAL)
        }
    }

    /**
     * 转换动作树
     */
    private fun convertToActionTree(action: ActionNode): RuleNode {
        return when (action) {
            is ActionNode.BasicAction -> {
                RuleNode.Action(
                    type = when (action.type) {
                        ActionType.RECOMMEND_HOME -> ActionType.RECOMMEND_HOME_TEAM
                        ActionType.RECOMMEND_AWAY -> ActionType.RECOMMEND_AWAY_TEAM
                        ActionType.RECOMMEND_DRAW -> ActionType.PREDICT_DRAW
                        else -> ActionType.RECOMMEND_HIGH_WATER
                    },
                    target = action.target,
                    message = action.type.name
                )
            }
            else -> RuleNode.Action(
                type = ActionType.RECOMMEND_HIGH_WATER,
                message = "默认动作"
            )
        }
    }

    /**
     * 验证规则
     */
    fun validateRule(rule: PredictionRule): ValidationResult {
        return try {
            // 编译规则
            compileRule(rule)

            ValidationResult(
                isValid = true,
                error = null,
                details = "规则语法正确"
            )
        } catch (e: Exception) {
            ValidationResult(
                isValid = false,
                error = e.message ?: "未知错误",
                details = "规则解析失败"
            )
        }
    }

    /**
     * 导出规则
     */
    fun exportRule(rule: CompiledRule): String {
        val ruleData = mapOf(
            "id" to rule.ruleId,
            "name" to rule.ruleName,
            "description" to rule.description,
            "priority" to rule.priority.level,
            "region" to rule.region,
            "enabled" to rule.enabled,
            "metadata" to rule.metadata
        )

        return json.encodeToString(ruleData)
    }

    /**
     * 导入规则
     */
    fun importRule(jsonString: String): CompiledRule? {
        return try {
            val data = json.decodeFromString<Map<String, Any>>(jsonString)

            CompiledRule(
                ruleId = (data["id"] as? Number)?.toLong() ?: 0,
                ruleName = data["name"] as? String ?: "导入规则",
                description = data["description"] as? String ?: "",
                condition = ConditionNode.FieldCondition("dummy", Operator.EQUALS, true),
                action = ActionNode.BasicAction(ActionType.CUSTOM),
                priority = when ((data["priority"] as? Number)?.toInt() ?: 3) {
                    1 -> RulePriority.HIGHEST
                    2 -> RulePriority.HIGH
                    3 -> RulePriority.MEDIUM
                    4 -> RulePriority.LOW
                    5 -> RulePriority.LOWEST
                    else -> RulePriority.MEDIUM
                },
                region = data["region"] as? String,
                enabled = data["enabled"] as? Boolean ?: true,
                metadata = data["metadata"] as? Map<String, Any> ?: emptyMap()
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 获取规则统计
     */
    fun getRuleStatistics(rules: List<CompiledRule>): RuleStatistics {
        val enabledRules = rules.filter { it.enabled }
        val disabledRules = rules.filter { !it.enabled }

        val priorityDistribution = rules.groupBy { it.priority.level }
            .mapValues { it.value.size }

        val regionDistribution = rules.filter { it.region != null }
            .groupBy { it.region }
            .mapValues { it.value.size }

        return RuleStatistics(
            totalRules = rules.size,
            enabledRules = enabledRules.size,
            disabledRules = disabledRules.size,
            priorityDistribution = priorityDistribution,
            regionDistribution = regionDistribution,
            averageComplexity = rules.map { calculateConditionComplexity(it.condition) }.average(),
            mostCommonRegion = regionDistribution.entries.maxByOrNull { it.value }?.key,
            ruleHitRate = if (rules.size > 0) enabledRules.size.toDouble() / rules.size else 0.0
        )
    }

    /**
     * 清除规则缓存
     */
    fun clearRuleCache() {
        ruleCache.clear()
    }

    /**
     * 测试规则
     */
    fun testRule(
        rule: PredictionRule,
        testCases: List<PredictionContext>
    ): TestResult {
        val compiledRule = compileRule(rule) ?: return TestResult(
            total = testCases.size,
            passed = 0,
            failed = testCases.size,
            successRate = 0.0,
            errors = listOf("规则编译失败")
        )

        val results = testCases.map { context ->
            try {
                val result = executeSingleRule(compiledRule, context)
                TestCaseResult(
                    contextId = context.hashCode(),
                    matched = result.matched,
                    executionTime = result.executionTime,
                    error = result.error
                )
            } catch (e: Exception) {
                TestCaseResult(
                    contextId = context.hashCode(),
                    matched = false,
                    executionTime = 0,
                    error = e.message
                )
            }
        }

        val passed = results.count { it.matched }
        val failed = results.count { !it.matched }
        val errors = results.filter { it.error != null }.map { it.error!! }

        return TestResult(
            total = testCases.size,
            passed = passed,
            failed = failed,
            successRate = if (testCases.isNotEmpty()) passed.toDouble() / testCases.size else 0.0,
            averageExecutionTime = results.map { it.executionTime }.average(),
            errors = errors
        )
    }
}

// === 支持类 ===

/**
 * 验证结果
 */
data class ValidationResult(
    val isValid: Boolean,
    val error: String?,
    val details: String? = null
)

/**
 * 规则统计
 */
data class RuleStatistics(
    val totalRules: Int,
    val enabledRules: Int,
    val disabledRules: Int,
    val priorityDistribution: Map<Int, Int>,
    val regionDistribution: Map<String?, Int>,
    val averageComplexity: Double,
    val mostCommonRegion: String?,
    val ruleHitRate: Double
)

/**
 * 测试结果
 */
data class TestResult(
    val total: Int,
    val passed: Int,
    val failed: Int,
    val successRate: Double,
    val averageExecutionTime: Double = 0.0,
    val errors: List<String> = emptyList()
)

/**
 * 测试用例结果
 */
data class TestCaseResult(
    val contextId: Int,
    val matched: Boolean,
    val executionTime: Long,
    val error: String? = null
)