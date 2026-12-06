package com.hengji.app

import ai.onnxruntime.genai.Generator
import ai.onnxruntime.genai.GeneratorParams
import ai.onnxruntime.genai.GenAI
import ai.onnxruntime.genai.Model
import ai.onnxruntime.genai.Tokenizer
import ai.onnxruntime.OrtEnvironment
import com.hengji.insights.PersonalInsightModelAnswer
import com.hengji.insights.PersonalInsightModelCandidate
import com.hengji.insights.PersonalInsightModelContext
import com.hengji.insights.PersonalInsightModelProvider
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Real on-device inference backed by the model shipped with the application. */
class BuiltInPersonalInsightModelProvider(
    private val modelDirectoryResolver: suspend () -> String,
) : PersonalInsightModelProvider, AutoCloseable {
    override val providerId: String = "恒迹内置 Qwen2.5-0.5B"
    override val privacyReviewed: Boolean = true

    private val inferenceLock = Mutex()
    private val runtimeGuard = Any()
    @Volatile
    private var closed = false
    private var activeGenerations = 0
    private var runtime: Runtime? = null

    override suspend fun generate(context: PersonalInsightModelContext): PersonalInsightModelAnswer =
        inferenceLock.withLock {
            val activeRuntime = synchronized(runtimeGuard) {
                check(!closed) { "Built-in model provider has been closed" }
                activeGenerations += 1
                runtime
            }
            try {
                val resolvedRuntime = if (activeRuntime != null) {
                    activeRuntime
                } else {
                    val path = modelDirectoryResolver()
                    withContext(Dispatchers.Default) {
                        coroutineContext.ensureActive()
                        synchronized(runtimeGuard) {
                            check(!closed) { "Built-in model provider has been closed" }
                            runtime ?: openRuntime(path).also { runtime = it }
                        }
                    }
                }
                withContext(Dispatchers.Default) {
                    resolvedRuntime.generate(context, coroutineContext) { closed }
                }
            } finally {
                synchronized(runtimeGuard) {
                    activeGenerations -= 1
                    if (closed && activeGenerations == 0) {
                        runtime?.close()
                        runtime = null
                    }
                }
            }
        }

    override fun close() {
        synchronized(runtimeGuard) {
            closed = true
            if (activeGenerations == 0) {
                runtime?.close()
                runtime = null
            }
        }
    }

    private fun openRuntime(path: String): Runtime {
        val directory = File(path).canonicalFile
        BuiltInAiModelManifest.verify(directory)
        // The standard ORT loader also installs provider support libraries. GenAI then reuses the
        // already-loaded ORT binary instead of extracting a lone DLL without its dependencies.
        OrtEnvironment.getEnvironment()
        System.setProperty("onnxruntime-genai.native.onnxruntime.skip", "true")
        GenAI.setTelemetry(false)
        return Runtime(Model(directory.absolutePath))
    }

    private class Runtime(
        private val model: Model,
    ) : AutoCloseable {
        private val tokenizer = Tokenizer(model)

        fun generate(
            context: PersonalInsightModelContext,
            coroutineContext: CoroutineContext,
            isClosed: () -> Boolean,
        ): PersonalInsightModelAnswer {
            val firstPassRaw = generateRaw(
                prompt = BuiltInInsightPrompt.render(context, strictRetry = false),
                maxNewTokens = MAX_NEW_TOKENS,
                coroutineContext = coroutineContext,
                isClosed = isClosed,
            )
            val firstAttempt = try {
                Result.success(BuiltInInsightAnswerParser.parse(firstPassRaw, context))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Result.failure(error)
            }
            if (firstAttempt.isSuccess) return firstAttempt.getOrThrow()

            val retryRaw = generateRaw(
                prompt = BuiltInInsightPrompt.render(context, strictRetry = true),
                maxNewTokens = RETRY_MAX_NEW_TOKENS,
                coroutineContext = coroutineContext,
                isClosed = isClosed,
            )
            return BuiltInInsightAnswerParser.parse(retryRaw, context)
        }

        private fun generateRaw(
            prompt: String,
            maxNewTokens: Int,
            coroutineContext: CoroutineContext,
            isClosed: () -> Boolean,
        ): String {
            coroutineContext.ensureActive()
            if (isClosed()) throw CancellationException("Built-in model provider was closed")
            val inputTokens = tokenizer.encode(prompt).use { it.getSequence(0) }
            val startedAtMillis = System.currentTimeMillis()
            return buildString {
                tokenizer.createStream().use { stream ->
                    GeneratorParams(model).use { parameters ->
                        parameters.setSearchOption("max_length", (inputTokens.size + maxNewTokens).toDouble())
                        parameters.setSearchOption("do_sample", false)
                        Generator(model, parameters).use { generator ->
                            generator.appendTokens(inputTokens)
                            while (!generator.isDone) {
                                coroutineContext.ensureActive()
                                if (isClosed()) throw CancellationException("Built-in model provider was closed")
                                if (System.currentTimeMillis() - startedAtMillis > MAX_GENERATION_MILLIS) {
                                    error("Built-in model generation exceeded timeout")
                                }
                                generator.generateNextToken()
                                if (!generator.isDone) {
                                    append(stream.decode(generator.getLastTokenInSequence(0)))
                                }
                            }
                        }
                    }
                }
            }
        }

        override fun close() {
            tokenizer.close()
            model.close()
        }
    }

    private companion object {
        const val MAX_NEW_TOKENS = 180
        const val RETRY_MAX_NEW_TOKENS = 140
        const val MAX_GENERATION_MILLIS = 30_000L
    }
}

object BuiltInAiModelManifest {
    const val DIRECTORY_NAME: String = "hengji-qwen2.5-0.5b-int4-v1"
    const val MODEL_ID: String = "Qwen/Qwen2.5-0.5B-Instruct"
    const val MODEL_REVISION: String = "7ae557604adf67be50417f59c2c2f167def9a775"
    const val RUNTIME_VERSION: String = "0.15.0"

    val sha256ByFile: Map<String, String> = linkedMapOf(
        "added_tokens.json" to "58B54BBE36FC752F79A24A271EF66A0A0830054B4DFAD94BDE757D851968060B",
        "chat_template.jinja" to "CD8E9439F0570856FD70470BF8889EBD8B5D1107207F67A5EFB46E342330527F",
        "genai_config.json" to "55AE7A538A99E6A42892E3C317AF99469B78CAB4B9F6C0AF697025972DD42931",
        "merges.txt" to "8831E4F1A044471340F7C0A83D7BD71306A5B867E95FD870F74D0C5308A904D5",
        "model.onnx" to "E6EF0307ECF64217AB71214B17676CB05D54237B9957A186BE8134F48E8D44BB",
        "model.onnx.data" to "AE69953EE6DDFDA221F27A6ABBDD8AEE24B184B351F3B40070D53F033E5A9885",
        "special_tokens_map.json" to "76862E765266B85AA9459767E33CBAF13970F327A0E88D1C65846C2DDD3A1ECD",
        "tokenizer.json" to "9C5AE00E602B8860CBD784BA82A8AA14E8FEECEC692E7076590D014D7B7FDAFA",
        "tokenizer_config.json" to "60BF17D6543B028DBD97AC7F4847418C96502006B80B4B1C57427C241C818224",
        "vocab.json" to "CA10D7E9FB3ED18575DD1E277A2579C16D108E32F27439684AFA0E10B1440910",
    )

    fun verify(directory: File) {
        require(directory.isDirectory) { "Built-in model directory is missing" }
        sha256ByFile.forEach { (name, expected) ->
            val file = File(directory, name)
            require(file.isFile) { "Built-in model file is missing: $name" }
            require(file.sha256() == expected) { "Built-in model integrity check failed: $name" }
        }
    }

    private fun File.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02X".format(byte) }
    }
}

internal object BuiltInInsightPrompt {
    fun render(
        context: PersonalInsightModelContext,
        strictRetry: Boolean = false,
    ): String = buildString {
        append("<|im_start|>system\n")
        append("你是恒迹内置的本机消费分析助手。数据不会离开设备。")
        append("只分析给出的事实，不猜测身份、收入或动机，不提供投资、借贷、税务建议。")
        append("从候选中选最值得用户现在关注的一项。标题、解释、下一步只能使用纯中文，绝对不要出现任何阿拉伯数字或符号列表，数值由界面展示。")
        if (strictRetry) {
            append("上次输出含有阿拉伯数字或缺少字段。这次必须严格只输出四行（候选、标题、解释、下一步），除第一行 candidate 编号外，标题、解释、下一步中严禁出现任何阿拉伯数字（请用“多笔”“近期”“两笔”等中文词代替），不要Markdown加粗或列表。")
        } else {
            append("严格只输出四行：候选、标题、解释、下一步。")
        }
        append("<|im_end|>\n")
        append("<|im_start|>user\n")
        append("记录概况：")
        append(historyDepthLabel(context))
        append("；学习阶段=")
        append(stageLabel(context.learningStage))
        append("。\n")
        if (context.preferredInsightTypes.isNotEmpty()) {
            append("用户反馈更关注：")
            append(context.preferredInsightTypes.joinToString("、") { typeLabel(it) })
            append("。\n")
        }
        if (context.priorAnalysisSummaries.isNotEmpty()) {
            append("过去分析（避免机械重复）：")
            append(context.priorAnalysisSummaries.joinToString("；"))
            append("\n")
        }
        context.candidates.forEach { candidate -> appendCandidate(candidate) }
        append("请严格按下面四行格式回答，标题、解释、下一步均不得包含任何阿拉伯数字：\n")
        append("候选:candidate-1\n")
        append("标题:简短纯中文重点标题\n")
        append("解释:一句纯中文说明原因，用中文词代替数字\n")
        append("下一步:一个容易执行的纯中文动作")
        append("<|im_end|>\n<|im_start|>assistant\n")
    }

    private fun StringBuilder.appendCandidate(candidate: PersonalInsightModelCandidate) {
        append(candidate.candidateKey)
        append(" 类型=")
        append(typeLabel(candidate.insightType))
        append(" 可信度=")
        append(confidenceLevel(candidate.confidenceBasisPoints))
        append(" 影响=")
        append(impactLabel(candidate.impactBand))
        append(" 事实要点=")
        append(candidate.evidenceCodes.map(::evidenceSemanticLabel).distinct().joinToString("；"))
        append("\n")
    }

    private fun historyDepthLabel(context: PersonalInsightModelContext): String = when {
        context.exactHistoryDays >= 90 -> "已累积三个月以上消费记录"
        context.exactHistoryDays > 0 -> "正在累积近期消费记录"
        else -> "少量起步记录"
    }

    private fun stageLabel(stage: String): String = when (stage.lowercase()) {
        "established" -> "长期稳定"
        "personalized" -> "逐步个性"
        "learning" -> "开始了解"
        else -> "刚起步"
    }

    private fun confidenceLevel(basisPoints: Int): String = when {
        basisPoints >= 8_000 -> "高"
        basisPoints >= 6_000 -> "较高"
        else -> "一般"
    }

    private fun impactLabel(impactBand: String): String = when (impactBand.lowercase()) {
        "very-high" -> "显著"
        "high" -> "高"
        "medium" -> "中"
        "low" -> "低"
        else -> "供参考"
    }

    private fun evidenceSemanticLabel(code: String): String = when (code) {
        "category.share", "category_share_basis_points" -> "某一类消费占总支出的比重较突出"
        "category.net_spend" -> "该分类净支出累计较高"
        "budget.pace" -> "本月花销速度明显快于时间进度"
        "budget.projected" -> "按目前节奏看本月可能超出预算上限"
        "budget.limit" -> "已设定月预算参考上限"
        "spending.change", "spending.delta", "spending.previous" -> "近期净支出较上期有所上涨"
        "merchant.share", "merchant.net_spend", "merchant.transactions" -> "多笔支出集中在同一常见商家"
        "expense.multiple", "expense.amount", "expense.median" -> "出现显著高于日常水平的单笔消费"
        "duplicate.count", "duplicate.amount" -> "短时间内记录了金额与商家相同的相邻扣款"
        "subscription.payment_count", "subscription.interval", "subscription.typical_amount" -> "发现周期与金额都较稳定的连续扣款"
        "asset.owned_days", "asset.uses_per_30_days", "asset.usage" -> "物品持有期间的使用频率偏低"
        "asset.net_cost", "asset.net_daily_cost" -> "分摊到每次使用的持有成本值得留意"
        "asset.residual_value", "asset.market_median", "asset.sale_target" -> "闲置物品仍保留可参考的二手残值"
        else -> "存在经账本核验的消费变化"
    }

    private fun typeLabel(type: String): String = when (type) {
        "category_concentration" -> "某类消费占比突出"
        "budget_pace" -> "预算使用过快"
        "spending_trend" -> "近期支出变化"
        "merchant_concentration" -> "消费集中于同一商家"
        "large_expense" -> "大额消费"
        "possible_duplicate" -> "可能重复记账"
        "possible_subscription" -> "可能是固定扣款"
        "low_usage_asset" -> "物品使用较少"
        "sell_candidate" -> "闲置物品处理"
        "price_target_reached" -> "出售目标已达到"
        else -> "消费变化"
    }
}

internal object BuiltInInsightAnswerParser {
    private val CANDIDATE_KEY_PATTERN = Regex("""candidate-\d+""")
    private val CANDIDATE_NUMBER_PATTERN = Regex("""^(\d+)(?:\D|$)""")
    private val LINE_CANDIDATE_PATTERN = Regex("""^(?:候选|候选项|选择|推荐)\s*[-:：#第]?\s*(\d+)(?:\D|$)""")
    private val LEADING_BULLET_PATTERN = Regex("""^(?:[-*•]+|\d+[.)、])\s*""")

    fun parse(raw: String, context: PersonalInsightModelContext): PersonalInsightModelAnswer {
        val cleanedLines = raw.lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map(::cleanFormatting)
            .toList()
        val fields = linkedMapOf<String, String>()
        cleanedLines.forEach { cleanedLine ->
            val separator = listOf(cleanedLine.indexOf(':'), cleanedLine.indexOf('：'))
                .filter { it >= 0 }
                .minOrNull()
                ?: return@forEach
            val key = cleanedLine.substring(0, separator).trim()
            val value = cleanedLine.substring(separator + 1).trim()
            if (key.isNotEmpty() && value.isNotEmpty()) {
                fields.putIfAbsent(key, value)
            }
        }
        val candidateKey = fields.firstValue("候选", "候选项", "选择", "推荐")
            ?.let(::extractCandidateKeyFromValue)
            ?: cleanedLines.firstNotNullOfOrNull(::extractCandidateKeyFromLine)
            ?: error("Built-in model omitted candidate")
        val candidate = context.candidates.firstOrNull { it.candidateKey == candidateKey }
            ?: error("Built-in model selected an unknown candidate")
        val headline = (fields.firstValue("标题")
            ?: error("Built-in model omitted headline"))
            .requireNaturalLanguage("标题", 80)
        val summary = (fields.firstValue("解释", "说明", "摘要", "分析")
            ?: error("Built-in model omitted summary"))
            .requireNaturalLanguage("解释", 500)
        val action = (fields.firstValue("下一步", "建议", "行动", "操作")
            ?: error("Built-in model omitted action"))
            .requireNaturalLanguage("下一步", 80)
        // Evidence is application-owned. Once the model selects a verified candidate, use that
        // candidate's complete whitelist rather than interpreting free-form model punctuation.
        val evidenceCodes = candidate.evidenceCodes
        return PersonalInsightModelAnswer(candidateKey, headline, summary, evidenceCodes, action)
    }

    private fun cleanFormatting(rawLine: String): String = rawLine
        .replace(LEADING_BULLET_PATTERN, "")
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")
        .trim()

    private fun extractCandidateKeyFromValue(rawValue: String): String? =
        CANDIDATE_KEY_PATTERN.find(rawValue)?.value
            ?: CANDIDATE_NUMBER_PATTERN.find(rawValue.trim())?.groupValues?.get(1)?.let { "candidate-$it" }

    private fun extractCandidateKeyFromLine(line: String): String? =
        CANDIDATE_KEY_PATTERN.find(line)?.value
            ?: LINE_CANDIDATE_PATTERN.find(line)?.groupValues?.get(1)?.let { "candidate-$it" }

    private fun Map<String, String>.firstValue(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key -> this[key] }

    private fun String.requireNaturalLanguage(label: String, limit: Int): String =
        trim(' ', '"', '\'', '“', '”', '「', '」').also { value ->
            require(value.length in 1..limit) { "$label length is invalid" }
            require(value.none(Char::isDigit)) { "$label must leave numeric claims to verified UI evidence" }
            require(value.any { it.code in 0x4E00..0x9FFF }) { "$label must contain Chinese explanation" }
        }
}
