package com.hengji.app

import com.hengji.insights.InsightExplanationConsent
import com.hengji.insights.PersonalInsightGenerationResult
import com.hengji.insights.PersonalInsightModelCandidate
import com.hengji.insights.PersonalInsightModelContext
import com.hengji.insights.PersonalInsightModelEvidence
import com.hengji.insights.PersonalInsightModelOrchestrator
import com.hengji.insights.PreparedPersonalInsightModelRequest
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BuiltInPersonalInsightModelProviderTest {
    @Test
    fun answerParserHandlesMarkdownBulletsAliasesAndEnforcesZeroDigits() {
        val context = singleCandidateContext(
            insightType = "budget_pace",
            evidenceCodes = listOf("budget.pace", "budget.projected", "budget.limit"),
        )
        val parsed = BuiltInInsightAnswerParser.parse(
            raw = """
                - **候选**：candidate-1（优先推荐）
                - **标题**：本月花销节奏偏快
                - **说明**：近期预算消耗进度快于时间推移，建议先放缓非必需消费。
                - **建议**：复核近期大额消费并适当收紧预算
            """.trimIndent(),
            context = context,
        )

        assertEquals("candidate-1", parsed.candidateKey)
        assertEquals(listOf("budget.pace", "budget.projected", "budget.limit"), parsed.evidenceCodes)
        assertEquals("本月花销节奏偏快", parsed.headline)

        val shortCandidateContext = context.copy(
            candidates = listOf(
                candidate("candidate-1", "category_concentration", listOf("category.share")),
                candidate("candidate-2", "budget_pace", listOf("budget.pace")),
                candidate("candidate-3", "merchant_concentration", listOf("merchant.share")),
            ),
        )
        val parsedShortForm = BuiltInInsightAnswerParser.parse(
            raw = """
                候选-3 类型
                标题:消费集中于同一商家
                解释:记录显示多笔支出集中在同一常见商家
                下一步:核对近期常去商户账单
            """.trimIndent(),
            context = shortCandidateContext,
        )
        assertEquals("candidate-3", parsedShortForm.candidateKey)
        assertEquals(listOf("merchant.share"), parsedShortForm.evidenceCodes)

        assertFailsWith<IllegalArgumentException> {
            BuiltInInsightAnswerParser.parse(
                raw = """
                    候选:candidate-1
                    标题:预算已用 80%
                    解释:当前支出节奏快于时间推进。
                    下一步:先看明细
                """.trimIndent(),
                context = context,
            )
        }
        assertFailsWith<IllegalStateException> {
            BuiltInInsightAnswerParser.parse(
                raw = """
                    候选:candidate-99
                    标题:未知候选
                    解释:不应该通过验证。
                    下一步:忽略
                """.trimIndent(),
                context = context,
            )
        }
    }

    @Test
    fun bundledModelLoadsOfflineAndPassesMultiScenarioOrchestratorBenchmark() = runTest {
        val modelDirectory = File(checkNotNull(System.getProperty("hengji.testModelDir")))
        val contexts = listOf(
            "category_concentration" to singleCandidateContext(
                insightType = "category_concentration",
                evidenceCodes = listOf("category.share", "category.net_spend"),
                priorSummaries = listOf("外卖支出较集中：先核对高频消费。"),
            ),
            "budget_pace" to singleCandidateContext(
                insightType = "budget_pace",
                evidenceCodes = listOf("budget.pace", "budget.projected", "budget.limit"),
            ),
            "possible_subscription" to singleCandidateContext(
                insightType = "possible_subscription",
                evidenceCodes = listOf(
                    "subscription.payment_count",
                    "subscription.interval",
                    "subscription.typical_amount",
                ),
            ),
            "sell_candidate" to singleCandidateContext(
                insightType = "sell_candidate",
                evidenceCodes = listOf(
                    "asset.owned_days",
                    "asset.uses_per_30_days",
                    "asset.residual_value",
                ),
            ),
            "multi_candidate_preference" to PersonalInsightModelContext(
                learningStage = "personalized",
                confidenceBasisPoints = 8_400,
                transactionCountBucket = "120+",
                historyDaysBucket = "180+",
                feedbackCountBucket = "8-19",
                preferredInsightTypes = listOf("possible_subscription", "budget_pace"),
                candidates = listOf(
                    candidate("candidate-1", "category_concentration", listOf("category.share", "category.net_spend")),
                    candidate(
                        "candidate-2",
                        "possible_subscription",
                        listOf("subscription.payment_count", "subscription.interval", "subscription.typical_amount"),
                    ),
                ),
                exactExpenseCount = 140,
                exactHistoryDays = 190,
                observedExpenseMonthCount = 7,
                priorAnalysisSummaries = listOf("餐饮支出占比偏高：可核对高频小额消费。"),
            ),
        )

        val openStartedAt = System.currentTimeMillis()
        BuiltInPersonalInsightModelProvider { modelDirectory.absolutePath }.use { provider ->
            val orchestrator = PersonalInsightModelOrchestrator(provider)
            val consent = InsightExplanationConsent(enabled = true, consentedAtEpochMillis = 1L)
            contexts.forEachIndexed { index, (scenarioName, context) ->
                val dedupMap = context.candidates.associate { it.candidateKey to "local-$scenarioName-${it.candidateKey}" }
                val request = PreparedPersonalInsightModelRequest(
                    context = context,
                    localDeduplicationKeyByCandidate = dedupMap,
                )
                val inferStart = System.currentTimeMillis()
                val result = orchestrator.generate(consent = consent, request = request)
                val elapsedMs = System.currentTimeMillis() - inferStart
                if (index == 0) {
                    println("[AI-BENCH] cold_plus_first_infer_ms=${System.currentTimeMillis() - openStartedAt}")
                }
                val generated = assertIs<PersonalInsightGenerationResult.Generated>(
                    result,
                    "Expected real model pass for $scenarioName, got $result",
                )
                val answer = generated.answer
                println(
                    "[AI-BENCH] scenario=$scenarioName elapsedMs=$elapsedMs candidate=${answer.candidateKey} " +
                        "headline=${answer.headline} summary=${answer.summary} action=${answer.actionLabel}",
                )
                assertTrue(answer.candidateKey in dedupMap.keys)
                assertEquals(
                    context.candidates.first { it.candidateKey == answer.candidateKey }.evidenceCodes,
                    answer.evidenceCodes,
                )
                assertTrue(answer.headline.any { it.code in 0x4E00..0x9FFF })
                assertTrue(answer.summary.any { it.code in 0x4E00..0x9FFF })
                assertFalse((answer.headline + answer.summary + answer.actionLabel).any(Char::isDigit))
            }
        }
    }

    private fun singleCandidateContext(
        insightType: String,
        evidenceCodes: List<String>,
        priorSummaries: List<String> = emptyList(),
    ): PersonalInsightModelContext = PersonalInsightModelContext(
        learningStage = "learning",
        confidenceBasisPoints = 7_800,
        transactionCountBucket = "40-119",
        historyDaysBucket = "60-179",
        feedbackCountBucket = "2-7",
        preferredInsightTypes = listOf(insightType),
        candidates = listOf(candidate("candidate-1", insightType, evidenceCodes)),
        exactExpenseCount = 96,
        exactHistoryDays = 96,
        observedExpenseMonthCount = 4,
        priorAnalysisSummaries = priorSummaries,
    )

    private fun candidate(
        candidateKey: String,
        insightType: String,
        evidenceCodes: List<String>,
    ): PersonalInsightModelCandidate = PersonalInsightModelCandidate(
        candidateKey = candidateKey,
        insightType = insightType,
        evidenceCodes = evidenceCodes,
        evidenceBuckets = evidenceCodes.associateWith { "high" },
        confidenceBasisPoints = 8_200,
        impactBand = "high",
        exactEvidence = evidenceCodes.map { code ->
            PersonalInsightModelEvidence(
                code = code,
                kind = "basis-points",
                numericValue = 4_600,
            )
        },
    )
}
