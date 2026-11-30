package com.smartsavings.app.util

/** Parses a pasted bank/telecom SMS into an expense suggestion. */
object SmsParser {
    data class Result(
        val amount: Double?,
        val merchant: String?,
        val category: String,
        val date: Long?
    )

    private val amountRegex = Regex(
        """(?i)(?:montant|amount|total|paid|payé|paye|débit|debit|achat|purchase)?\s*[:=]?\s*(\d+(?:[.,]\d{1,2})?)\s*(?:dh|mad|dirham|€|eur|\$)""",
        RegexOption.IGNORE_CASE
    )
    private val fallbackAmountRegex = Regex("""(?<!\d)(\d{1,6}(?:[.,]\d{1,2})?)\s*(?:dh|mad|dirham)(?!\d)""", RegexOption.IGNORE_CASE)

    fun parse(text: String): Result {
        val amount = amountRegex.find(text)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
            ?: fallbackAmountRegex.find(text)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
        val merchant = listOf(
            Regex("""(?i)(?:chez|merchant|commerçant|beneficiaire|bénéficiaire)\s*:?\s*([A-Za-z0-9'\- ]{3,40})"""),
            Regex("""(?i)(marjane|carrefour|label vie|acima|netflix|spotify|orange|inwi|taxi|uber)""")
        ).firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1)?.trim() }

        return Result(
            amount = amount,
            merchant = merchant?.takeIf { it.isNotBlank() },
            category = ExpenseCategorizer.suggest(text),
            date = System.currentTimeMillis()
        )
    }
}
