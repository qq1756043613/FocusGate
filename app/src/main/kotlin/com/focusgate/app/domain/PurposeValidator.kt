package com.focusgate.app.domain

sealed interface PurposeValidationResult {
    data class Valid(val normalizedText: String) : PurposeValidationResult
    data class Invalid(val reason: String) : PurposeValidationResult
}

object PurposeValidator {
    const val MIN_EFFECTIVE_CHARS = 4
    const val MAX_LENGTH = 80

    private val trivialTokens = setOf(
        "1234", "12345", "123456", "1234567", "12345678",
        "4321", "54321", "654321", "0123", "01234",
        "abcd", "abcde", "abcdef", "asdf", "asdfg", "asdfgh",
        "qwer", "qwert", "qwerty", "zxcv", "zxcvb", "hjkl",
        "test", "aaaa", "1111", "0000", "null", "none", "随便看看", "不知道啊"
    )

    fun validate(rawInput: String): PurposeValidationResult {
        val normalized = rawInput.trim().replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) {
            return PurposeValidationResult.Invalid("请先写下本次打开的具体目的")
        }
        if (normalized.length > MAX_LENGTH) {
            return PurposeValidationResult.Invalid("目的描述请控制在 $MAX_LENGTH 字以内")
        }

        val effectiveChars = normalized.filter { ch ->
            Character.isLetterOrDigit(ch) || isCjk(ch)
        }

        if (effectiveChars.length < MIN_EFFECTIVE_CHARS) {
            return PurposeValidationResult.Invalid(
                "至少输入 $MIN_EFFECTIVE_CHARS 个有效字/字符，例如「搜索番茄炒蛋做法」"
            )
        }

        val lowerEffective = effectiveChars.lowercase()
        val distinctChars = lowerEffective.toSet()

        if (distinctChars.size < 2) {
            return PurposeValidationResult.Invalid("请勿输入重复字符，认真写下本次打开的目的")
        }

        val maxSingleCharRatio = lowerEffective
            .groupingBy { it }
            .eachCount()
            .values
            .maxOrNull() ?: 0
        if (maxSingleCharRatio * 100 / lowerEffective.length >= 70) {
            return PurposeValidationResult.Invalid("重复字符过多，请填写具体的打开目的")
        }

        val allAsciiDigitsOrLetters = lowerEffective.all { it in 'a'..'z' || it in '0'..'9' }
        if (allAsciiDigitsOrLetters) {
            if (distinctChars.size < 3) {
                return PurposeValidationResult.Invalid("请勿用简单字母/数字敷衍，写明具体要查或做什么")
            }
            if (isSequentialRun(lowerEffective)) {
                return PurposeValidationResult.Invalid("请勿输入连续按键或数字串，诚实写下本次目的")
            }
        }

        if (lowerEffective in trivialTokens || normalized in trivialTokens) {
            return PurposeValidationResult.Invalid("请写一个更具体的目的，而不是敷衍占位词")
        }

        return PurposeValidationResult.Valid(normalized)
    }

    private fun isCjk(ch: Char): Boolean {
        val block = Character.UnicodeBlock.of(ch)
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B ||
            block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
    }

    private fun isSequentialRun(text: String): Boolean {
        if (text.length < 4) return false
        var asc = true
        var desc = true
        for (i in 1 until text.length) {
            val diff = text[i].code - text[i - 1].code
            if (diff != 1) asc = false
            if (diff != -1) desc = false
        }
        return asc || desc
    }
}
