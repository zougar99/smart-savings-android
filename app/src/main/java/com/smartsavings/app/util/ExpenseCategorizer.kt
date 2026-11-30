package com.smartsavings.app.util

/** Offline keyword categorizer for expense notes, merchant names and SMS text. */
object ExpenseCategorizer {
    val categories = listOf("Food", "Transport", "Rent", "Bills", "Other")

    private val rules: List<Pair<String, List<String>>> = listOf(
        "Bills" to listOf(
            "electricity", "electricité", "electricite", "water", "internet", "wifi", "phone",
            "telephone", "téléphone", "cable", "câble", "netflix", "spotify", "subscription",
            "abonnement", "facture", "bill", "فاتورة", "كهرباء", "ماء", "انترنت", "أنترنت",
            "هاتف", "اشتراك", "الضوء", "sonel", "lte", "adsl", "orange", "inwi", "maroc telecom"
        ),
        "Transport" to listOf(
            "taxi", "uber", "careem", "bus", "train", "metro", "gas", "gasoline", "petrol",
            "fuel", "essence", "carburant", "parking", "voiture", "car", "transport", "نقل",
            "تاكسي", "وقود", "محطة", "باص", "قطار"
        ),
        "Rent" to listOf(
            "rent", "loyer", "house", "home", "apartment", "appartement", "crédit immobilier",
            "credit immobilier", "إيجار", "شقة", "دار", "سكن"
        ),
        "Food" to listOf(
            "marjan", "marjane", "carrefour", "label vie", "label'vie", "acima", "supermarche",
            "supermarché", "marchand", "boucherie", "restaurant", "cafe", "café", "pizza",
            "burger", "food", "groceries", "courses", "boulangerie", "bakery", "ماكل", "مطعم",
            "سوبرماركت", "مرجان", "كارفور", "خبز", "قهوة", "أكل"
        )
    )

    fun suggest(text: String): String {
        val lower = text.lowercase()
        return rules.firstOrNull { (_, keywords) -> keywords.any { lower.contains(it) } }?.first ?: "Other"
    }
}
