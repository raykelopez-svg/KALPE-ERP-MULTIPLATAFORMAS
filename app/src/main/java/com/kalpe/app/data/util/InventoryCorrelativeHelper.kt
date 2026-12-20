package com.kalpe.app.data.util

import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.SpecialServiceInventoryItem
import java.util.Locale

/**
 * Helper for sequential SKU / Machinery / Returnable correlatives and user-customizable
 * inventory & machinery categories stored in WorkspaceSettings ("PREFIX|Name").
 */
object InventoryCorrelativeHelper {

    data class CategoryDef(
        val prefix: String,
        val name: String,
        val isCustom: Boolean = false
    ) {
        fun encoded(): String = "${prefix.uppercase(Locale.ROOT)}|${name.trim()}"
    }

    val BASE_STOCK_CATEGORIES: List<CategoryDef> = listOf(
        CategoryDef("MAT", "Productos y Materiales"),
        CategoryDef("UNIFN", "Uniformes Nuevos"),
        CategoryDef("UNIFU", "Uniformes Usados"),
        CategoryDef("EPP", "EPP"),
        CategoryDef("OFI", "Materiales de Oficina")
    )

    val BASE_MACHINERY_CATEGORIES: List<CategoryDef> = listOf(
        CategoryDef("ASP", "ASPIRADORA"),
        CategoryDef("PUL", "PULIDORA"),
        CategoryDef("HID", "HIDROLAVADORA"),
        CategoryDef("ESC", "ESCALERA"),
        CategoryDef("FRE", "FREGADORA"),
        CategoryDef("DES", "DESMALEZADORA"),
        CategoryDef("SOP", "SOPLADORA"),
        CategoryDef("AM", "OTROS")
    )

    fun parseCustomEntry(raw: String): CategoryDef? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val parts = trimmed.split("|", limit = 2)
        return if (parts.size == 2) {
            val prefix = sanitizePrefix(parts[0], parts[1])
            val name = parts[1].trim().take(60)
            if (name.isBlank()) null else CategoryDef(prefix, name, isCustom = true)
        } else {
            val name = trimmed.take(60)
            CategoryDef(sanitizePrefix("", name), name, isCustom = true)
        }
    }

    fun sanitizePrefix(rawPrefix: String, fallbackName: String): String {
        val clean = rawPrefix.trim().filter { it.isLetterOrDigit() }.uppercase(Locale.ROOT).take(6)
        if (clean.length >= 2) return clean
        val fromName = fallbackName.trim().filter { it.isLetterOrDigit() }.uppercase(Locale.ROOT).take(3)
        return fromName.ifBlank { "GEN" }
    }

    fun allStockCategories(customRaw: List<String>): List<CategoryDef> {
        val customs = customRaw.mapNotNull(::parseCustomEntry)
        val existingNames = BASE_STOCK_CATEGORIES.map { it.name.lowercase(Locale.ROOT) }.toSet()
        return BASE_STOCK_CATEGORIES + customs.filter { it.name.lowercase(Locale.ROOT) !in existingNames }
    }

    fun allMachineryCategories(
        catalogCategories: List<String>,
        customRaw: List<String>
    ): List<CategoryDef> {
        val map = LinkedHashMap<String, CategoryDef>()
        BASE_MACHINERY_CATEGORIES.forEach { map[it.name.uppercase(Locale.ROOT)] = it }
        catalogCategories.forEach { raw ->
            val name = raw.trim().uppercase(Locale.ROOT)
            if (name.isNotBlank() && name !in map) {
                map[name] = CategoryDef(sanitizePrefix("", name), name, isCustom = false)
            }
        }
        customRaw.mapNotNull(::parseCustomEntry).forEach { def ->
            val key = def.name.uppercase(Locale.ROOT)
            map[key] = def.copy(name = key, isCustom = true)
        }
        return map.values.toList()
    }

    fun resolveStockPrefix(category: String, customRaw: List<String>): String {
        val clean = category.trim()
        val lower = clean.lowercase(Locale.ROOT)
        customRaw.mapNotNull(::parseCustomEntry).firstOrNull {
            it.name.equals(clean, ignoreCase = true) || it.prefix.equals(clean, ignoreCase = true)
        }?.let { return it.prefix }

        return when {
            lower.contains("unifn") || lower.contains("un24") || (lower.contains("uniforme") && lower.contains("nuev")) -> "UNIFN"
            lower.contains("unifu") || lower.contains("um24") || (lower.contains("uniforme") && lower.contains("usad")) -> "UNIFU"
            lower.contains("epp") || lower.contains("seguridad") || lower.contains("dotac") -> "EPP"
            lower.contains("oficina") || lower.contains("papeler") -> "OFI"
            lower.contains("quim") || lower.contains("limpie") -> "QUI"
            lower.contains("herram") -> "HER"
            lower.contains("material") || lower.contains("producto") || lower.isBlank() -> "MAT"
            else -> sanitizePrefix("", clean)
        }
    }

    fun resolveMachineryPrefix(category: String, customRaw: List<String>): String {
        val clean = category.trim()
        val upper = clean.uppercase(Locale.ROOT)
        customRaw.mapNotNull(::parseCustomEntry).firstOrNull {
            it.name.equals(clean, ignoreCase = true) || it.prefix.equals(clean, ignoreCase = true)
        }?.let { return it.prefix }

        BASE_MACHINERY_CATEGORIES.firstOrNull {
            it.name.equals(upper, ignoreCase = true) || upper.contains(it.name)
        }?.let { return it.prefix }

        return sanitizePrefix("", upper)
    }

    fun suggestNextSku(
        category: String,
        existingProducts: List<Product>,
        customCategories: List<String> = emptyList()
    ): String {
        val prefix = resolveStockPrefix(category, customCategories)
        return nextCodeWithPrefix(prefix, existingProducts.map { it.sku })
    }

    fun suggestNextMachineryCode(
        category: String,
        existingAssets: List<MachineryAsset>,
        customCategories: List<String> = emptyList()
    ): String {
        val prefix = resolveMachineryPrefix(category, customCategories)
        return nextCodeWithPrefix(prefix, existingAssets.map { it.code })
    }

    fun suggestNextReturnableCode(
        existingItems: List<SpecialServiceInventoryItem>
    ): String {
        return nextCodeWithPrefix("RET", existingItems.map { it.code })
    }

    private fun nextCodeWithPrefix(prefix: String, existingCodes: List<String>): String {
        val upperPrefix = prefix.uppercase(Locale.ROOT)
        val regex = Regex("^${Regex.escape(upperPrefix)}[-_\\s]?(\\d+)$", RegexOption.IGNORE_CASE)
        val maxNum = existingCodes.mapNotNull { code ->
            regex.find(code.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
        }.maxOrNull() ?: 0
        return String.format(Locale.US, "%s-%03d", upperPrefix, maxNum + 1)
    }
}
