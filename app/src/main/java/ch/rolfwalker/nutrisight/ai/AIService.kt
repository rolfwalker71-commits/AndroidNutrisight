package ch.rolfwalker.nutrisight.ai

import ch.rolfwalker.nutrisight.capture.MemoryService
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.UsageRecord
import java.time.LocalDate
import java.time.ZoneId

/** Builds the OpenAI client and the analysis context (AIService.swift). */
object AIService {
    fun client(): OpenAIClient {
        val key = OpenAIKey.load()
        if (key.isNullOrEmpty()) throw AIError.NoKey()
        val model = Settings.data.model.trim()
        return OpenAIClient(key, model.ifEmpty { "gpt-4o" })
    }

    /** Extra knowledge for the analysis: plate, hint and known portions from memory. */
    fun context(hint: String?): AIContext =
        AIContext(hint = hint, plateDiameterCm = Settings.data.plateDiameterCm, knownFoods = MemoryService.knownFoods())
}

/** Records AI calls and sums up the costs (UsageService in MemoryService.swift). Main thread. */
object UsageService {
    data class ModelSum(val model: String, val count: Int, val costUSD: Double)
    data class Summary(val count: Int, val tokens: Int, val costUSD: Double, val byModel: List<ModelSum>)

    fun record(usage: AIUsage?, kind: String) {
        usage ?: return
        Store.addUsage(
            UsageRecord(model = usage.model, kind = kind, promptTokens = usage.promptTokens, completionTokens = usage.completionTokens, costUSD = usage.costUSD)
        )
    }

    fun records(sinceMs: Long): List<UsageRecord> = Store.data.usage.filter { it.date >= sinceMs }.sortedByDescending { it.date }

    fun summary(sinceMs: Long): Summary {
        val r = records(sinceMs)
        val byModel = r.groupBy { it.model }.map { (m, list) -> ModelSum(m, list.size, list.sumOf { it.costUSD }) }.sortedByDescending { it.costUSD }
        return Summary(r.size, r.sumOf { it.promptTokens + it.completionTokens }, r.sumOf { it.costUSD }, byModel)
    }

    fun startOfMonthMs(): Long = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
