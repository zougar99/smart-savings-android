package com.smartsavings.app.util

import org.json.JSONArray
import org.json.JSONObject

/**
 * Validates a backup/sync JSON envelope before any Room table is touched.
 * Pure JVM code so the rules can be unit-tested without an Android runtime.
 */
object BackupValidator {
    const val CURRENT_SCHEMA_VERSION = 3
    private const val MAX_ROWS = 100_000
    private const val MAX_AMOUNT = 1_000_000_000_000.0
    private const val MAX_TIMESTAMP = 4_102_444_800_000L // 2100-01-01
    private val ALLOWED_APPEARANCE = setOf("system", "light", "dark", "ocean")
    private val ALLOWED_CURRENCY = setOf("MAD", "EUR", "USD", "GBP", "CHF", "CAD", "AED")

    fun validate(root: JSONObject): List<String> {
        val errors = mutableListOf<String>()
        val schema = root.optInt("schemaVersion", 1)
        if (schema < 1 || schema > CURRENT_SCHEMA_VERSION) {
            errors += "Version de sauvegarde non prise en charge: $schema"
        }
        if (root.optLong("revision", -1) < 0) errors += "Révision invalide"
        if (root.optLong("updatedAt", -1) < 0) errors += "Date de mise à jour invalide"

        root.optJSONObject("settings")?.let { s ->
            checkFinite(s, "savingsGoal", errors, "settings", min = 0.0)
            checkFinite(s, "savingsCurrent", errors, "settings", min = 0.0)
            checkText(s, "currency", errors, "settings", max = 8, allowed = ALLOWED_CURRENCY)
            checkText(s, "appearance", errors, "settings", max = 16, allowed = ALLOWED_APPEARANCE)
            checkTimestamp(s, "lastExpenseDate", errors, "settings", allowNull = false)
            val hour = s.optInt("reminderHour", -1)
            val minute = s.optInt("reminderMinute", -1)
            if (hour !in 0..23 || minute !in 0..59) errors += "Heure de rappel invalide"
            if (s.optInt("streak", -1) < 0 || s.optInt("totalPoints", -1) < 0) {
                errors += "Compteurs de gamification invalides"
            }
        }

        val expenses = root.optJSONArray("expenses")
        if (expenses == null) {
            errors += "Liste des dépenses manquante"
        } else {
            checkArray(expenses, "expenses", errors) { o, ctx ->
                checkFinite(o, "amount", errors, ctx, min = 0.0001)
                checkTimestamp(o, "date", errors, ctx, allowNull = false)
                checkText(o, "category", errors, ctx, max = 80, allowBlank = false)
                checkText(o, "note", errors, ctx, max = 500)
                checkText(o, "source", errors, ctx, max = 40)
            }
        }

        checkArrayOrNull(root, "income", errors) { o, ctx ->
            checkText(o, "name", errors, ctx, max = 120)
            checkFinite(o, "amount", errors, ctx, min = 0.0)
            checkText(o, "frequency", errors, ctx, max = 40)
            checkTimestamp(o, "startDate", errors, ctx, allowNull = false)
            checkFinite(o, "hoursPerDay", errors, ctx, min = 0.0, max = 24.0)
            checkFinite(o, "standardHours", errors, ctx, min = 0.0, max = 24.0)
            checkFinite(o, "overtimeMultiplier", errors, ctx, min = 0.0, max = 10.0)
        }
        checkArrayOrNull(root, "budgets", errors) { o, ctx ->
            checkText(o, "category", errors, ctx, max = 80, allowBlank = false)
            checkFinite(o, "monthlyLimit", errors, ctx, min = 0.0)
        }
        checkArrayOrNull(root, "recurring", errors) { o, ctx ->
            checkText(o, "name", errors, ctx, max = 120)
            checkFinite(o, "amount", errors, ctx, min = 0.0)
            checkText(o, "category", errors, ctx, max = 80, allowBlank = false)
            checkText(o, "frequency", errors, ctx, max = 40)
            checkTimestamp(o, "startDate", errors, ctx, allowNull = false)
            checkTimestamp(o, "lastGeneratedDate", errors, ctx, allowNull = true)
        }
        checkArrayOrNull(root, "debts", errors) { o, ctx ->
            checkText(o, "person", errors, ctx, max = 120)
            checkFinite(o, "amount", errors, ctx, min = 0.0)
            checkText(o, "type", errors, ctx, max = 40)
            checkFinite(o, "paidAmount", errors, ctx, min = 0.0)
            checkFinite(o, "interestRate", errors, ctx, min = 0.0, max = 1000.0)
            checkText(o, "note", errors, ctx, max = 500)
            checkTimestamp(o, "dueDate", errors, ctx, allowNull = true)
            checkTimestamp(o, "createdAt", errors, ctx, allowNull = false)
            checkTimestamp(o, "updatedAt", errors, ctx, allowNull = false)
        }
        checkArrayOrNull(root, "savingsGoals", errors) { o, ctx ->
            checkText(o, "name", errors, ctx, max = 120, allowBlank = false)
            checkFinite(o, "targetAmount", errors, ctx, min = 0.0)
            checkFinite(o, "currentAmount", errors, ctx, min = 0.0)
            checkTimestamp(o, "deadline", errors, ctx, allowNull = true)
            checkText(o, "color", errors, ctx, max = 16)
        }
        checkArrayOrNull(root, "roundUps", errors) { o, ctx ->
            if (o.optLong("expenseId", -1) < 0) errors += "$ctx: expenseId invalide"
            checkFinite(o, "amount", errors, ctx, min = 0.0)
            checkTimestamp(o, "date", errors, ctx, allowNull = false)
        }
        return errors
    }

    fun requireValid(root: JSONObject) {
        val errors = validate(root)
        if (errors.isNotEmpty()) {
            throw IllegalArgumentException(
                "Fichier de sauvegarde Smart Savings invalide (${errors.size} erreur(s)) : ${errors.take(3).joinToString(" ; ")}"
            )
        }
    }

    private fun checkArrayOrNull(
        root: JSONObject,
        key: String,
        errors: MutableList<String>,
        rowCheck: (JSONObject, String) -> Unit
    ) {
        val array = root.optJSONArray(key) ?: return
        checkArray(array, key, errors, rowCheck)
    }

    private fun checkArray(
        array: JSONArray,
        key: String,
        errors: MutableList<String>,
        rowCheck: (JSONObject, String) -> Unit
    ) {
        if (array.length() > MAX_ROWS) {
            errors += "$key: trop d'entrées (${array.length()} > $MAX_ROWS)"
            return
        }
        for (i in 0 until array.length()) {
            val ctx = "$key[$i]"
            val row = array.optJSONObject(i)
            if (row == null) {
                errors += "$ctx: objet attendu"
                continue
            }
            rowCheck(row, ctx)
        }
    }

    private fun checkFinite(
        o: JSONObject,
        key: String,
        errors: MutableList<String>,
        ctx: String,
        min: Double = Double.NEGATIVE_INFINITY,
        max: Double = MAX_AMOUNT
    ) {
        if (!o.has(key)) return
        val value = o.optDouble(key, Double.NaN)
        if (!value.isFinite() || value < min || value > max) {
            errors += "$ctx.$key invalide"
        }
    }

    private fun checkText(
        o: JSONObject,
        key: String,
        errors: MutableList<String>,
        ctx: String,
        max: Int,
        allowBlank: Boolean = true,
        allowed: Set<String>? = null
    ) {
        if (!o.has(key)) return
        val value = o.optString(key, "")
        if (value.length > max || (!allowBlank && value.isBlank()) || (allowed != null && value !in allowed)) {
            errors += "$ctx.$key invalide"
        }
    }

    private fun checkTimestamp(
        o: JSONObject,
        key: String,
        errors: MutableList<String>,
        ctx: String,
        allowNull: Boolean
    ) {
        if (!o.has(key)) return
        if (o.isNull(key)) {
            if (!allowNull) errors += "$ctx.$key manquant"
            return
        }
        val value = o.optLong(key, -1L)
        if (value < 0L || value > MAX_TIMESTAMP) errors += "$ctx.$key invalide"
    }
}
