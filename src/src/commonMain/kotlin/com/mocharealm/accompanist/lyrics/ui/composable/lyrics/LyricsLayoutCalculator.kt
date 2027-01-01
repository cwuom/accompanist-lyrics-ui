package com.mocharealm.accompanist.lyrics.ui.composable.lyrics

import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.ui.utils.easing.DipAndRise
import com.mocharealm.accompanist.lyrics.ui.utils.easing.Swell
import com.mocharealm.accompanist.lyrics.ui.utils.isArabic
import com.mocharealm.accompanist.lyrics.ui.utils.isCjk
import com.mocharealm.accompanist.lyrics.ui.utils.isDevanagari
import com.mocharealm.accompanist.lyrics.ui.utils.isPunctuation
import com.mocharealm.accompanist.lyrics.ui.utils.isPureCjk
import kotlin.math.pow

/** Words sung faster than this per character move as a whole instead of character by character. */
private const val FastCharAnimationThresholdMs = 200f

/** How long a syllable takes to rise once it is sung. */
internal const val SyllableRiseDurationMs = 700

@Stable
data class SyllableLayout(
    val syllable: KaraokeSyllable,
    val textLayoutResult: TextLayoutResult,
    val wordId: Int,
    val useAwesomeAnimation: Boolean,
    val width: Float = textLayoutResult.size.width.toFloat(),
    val position: Offset = Offset.Zero,
    val wordPivot: Offset = Offset.Zero,
    val wordAnimInfo: WordAnimationInfo? = null,
    val charOffsetInWord: Int = 0,
    val charLayouts: List<TextLayoutResult>? = null,
    val charOriginalBounds: List<Rect>? = null,
    val firstBaseline: Float = 0f,
    val phonetic: String? = null,
    val phoneticLayoutResult: TextLayoutResult? = null,
    /** Syllables that swell and glow together. Lines only break between words, which can be longer. */
    val animationId: Int = wordId,
    /** Share of the swell that is left so that the ends of a wide word stay inside the line. */
    val swellFactor: Float = 1f,
)

@Stable
data class WordAnimationInfo(
    val wordStartTime: Long,
    val wordEndTime: Long,
    val wordContent: String,
    val wordDuration: Long = wordEndTime - wordStartTime
) {
    private val intensity =
        (wordDuration - FastCharAnimationThresholdMs * wordContent.length) / 1000

    /** These depend on the word alone, so drawing reuses them instead of solving them every frame. */
    internal val dipAndRise = DipAndRise(dip = (0.5 * intensity).coerceIn(0.0, 0.5))
    internal val swellPeak = (0.1 * intensity).coerceIn(0.0, 0.1)
    internal val swell = Swell(swellPeak)
}

@Stable
data class WrappedLine(
    val syllables: List<SyllableLayout>, val totalWidth: Float
)

@Stable
data class RowRenderData(
    val rowLayouts: List<SyllableLayout>,
    val totalMinX: Float,
    val totalMaxX: Float,
    val totalWidth: Float,
    val firstSyllableStart: Int,
    val lastSyllableEnd: Int,
    val layerBounds: Rect
) {
    /** When each syllable starts to rise; punctuation rises together with the word before it. */
    internal val riseStarts = rowLayouts.riseStarts()
}

private fun List<SyllableLayout>.riseStarts(): IntArray {
    val starts = IntArray(size)
    var previousWordStart: Int? = null
    forEachIndexed { index, layout ->
        val ownStart = layout.syllable.start
        if (layout.syllable.content.trim().isPunctuation()) {
            starts[index] = previousWordStart ?: ownStart
        } else {
            starts[index] = ownStart
            previousWordStart = ownStart
        }
    }
    return starts
}

/**
 * The times between which the picture of a line changes. Before and after it stays the same, so a
 * line that waits for its turn or is already over need not be drawn again.
 */
internal fun List<RowRenderData>.changingTimes(): IntRange {
    // An unknown end is Int.MAX_VALUE, so the sums need more room than an Int has
    var first = Long.MAX_VALUE
    var last = Long.MIN_VALUE
    forEach { row ->
        row.rowLayouts.forEachIndexed { index, layout ->
            first = minOf(first, layout.syllable.start.toLong())
            last = maxOf(last, layout.syllable.end.toLong(), row.riseStarts[index].toLong() + SyllableRiseDurationMs)
        }
    }
    if (first > last) return IntRange.EMPTY
    // One step of room on both sides keeps rounding inside the range
    val ints = Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()
    return (first - 1).coerceIn(ints).toInt()..(last + 1).coerceIn(ints).toInt()
}

fun calculateRowRenderData(
    lineLayouts: List<List<SyllableLayout>>,
    showPhonetic: Boolean,
    density: Float,
    edgePaddingDp: Float = 8f
): List<RowRenderData> {
    return lineLayouts.mapNotNull { rowLayouts ->
        if (rowLayouts.isEmpty()) return@mapNotNull null

        val totalMinX = rowLayouts.minOf { it.position.x }
        val totalMaxX = rowLayouts.maxOf { it.position.x + it.width }
        val totalWidth = totalMaxX - totalMinX
        val minY = rowLayouts.minOf { it.position.y }
        val totalHeight = rowLayouts.maxOf { it.textLayoutResult.size.height }.toFloat()
        val maxPhoneticHeight = if (showPhonetic) {
            rowLayouts.maxOfOrNull { it.phoneticLayoutResult?.size?.height ?: 0 }?.toFloat() ?: 0f
        } else {
            0f
        }

        val verticalPadding = (totalHeight * 0.1f) * density
        val edgePaddingPx = edgePaddingDp * density
        // The share of the width alone would cut off the glow of a short word
        val horizontalPadding = ((totalMaxX - totalMinX) * 0.2f) * density + edgePaddingPx

        RowRenderData(
            rowLayouts = rowLayouts,
            totalMinX = totalMinX,
            totalMaxX = totalMaxX,
            totalWidth = totalWidth,
            firstSyllableStart = rowLayouts.first().syllable.start,
            lastSyllableEnd = rowLayouts.last().syllable.end,
            layerBounds = Rect(
                left = totalMinX - horizontalPadding,
                top = minY - verticalPadding - maxPhoneticHeight - edgePaddingPx,
                right = totalMaxX + horizontalPadding,
                bottom = minY + totalHeight + verticalPadding + edgePaddingPx
            )
        )
    }
}

fun String.shouldUseSimpleAnimation(): Boolean {
    val cleanedStr = this.filter { !it.isWhitespace() && !it.toString().isPunctuation() }
    if (cleanedStr.isEmpty()) return false
    return cleanedStr.isPureCjk() || cleanedStr.any { it.isArabic() || it.isDevanagari() }
}

fun groupIntoWords(syllables: List<KaraokeSyllable>): List<List<KaraokeSyllable>> {
    if (syllables.isEmpty()) return emptyList()
    val words = mutableListOf<List<KaraokeSyllable>>()
    var currentWord = mutableListOf<KaraokeSyllable>()
    syllables.forEach { syllable ->
        currentWord.add(syllable)
        if (syllable.content.trimEnd().length < syllable.content.length) {
            words.add(currentWord.toList())
            currentWord = mutableListOf()
        }
    }
    if (currentWord.isNotEmpty()) {
        words.add(currentWord.toList())
    }
    return words
}

/**
 * Splits a word into the parts that swell and glow together.
 *
 * Text without spaces counts as one word, so a word that is followed by Chinese or Japanese reaches to
 * the end of the line. It would swell around the middle of all of it, which pushes its ends out of the
 * line, and glow all at once. Each of those characters is a part of its own; punctuation stays with
 * what it follows.
 */
internal fun splitIntoAnimatedParts(word: List<KaraokeSyllable>): List<List<KaraokeSyllable>> {
    val parts = mutableListOf<MutableList<KaraokeSyllable>>()
    var isAfterCjk = false
    word.forEach { syllable ->
        val isPunctuation = syllable.content.isPunctuation()
        val isCjk = !isPunctuation && syllable.content.any { it.isCjk() }
        if (parts.isEmpty() || (!isPunctuation && (isCjk || isAfterCjk))) {
            parts.add(mutableListOf(syllable))
        } else {
            parts.last().add(syllable)
        }
        if (!isPunctuation) isAfterCjk = isCjk
    }
    return parts
}

private fun List<KaraokeSyllable>.isHeldLongEnoughToGlow(): Boolean {
    val length = sumOf { it.content.length }
    val duration = if (isNotEmpty()) last().end - first().start else 0
    return length > 0 && duration >= 1000 && duration.toFloat() / length > FastCharAnimationThresholdMs
}

fun measureSyllablesAndDetermineAnimation(
    syllables: List<KaraokeSyllable>,
    textMeasurer: TextMeasurer,
    style: TextStyle,
    phoneticStyle: TextStyle,
    isAccompanimentLine: Boolean,
    spaceWidth: Float
): List<SyllableLayout> {
    val words = groupIntoWords(syllables)

    val parts = words.flatMapIndexed { wordIndex, word ->
        val mayGlow = !isAccompanimentLine && !word.joinToString("") { it.content }.shouldUseSimpleAnimation()
        splitIntoAnimatedParts(word).map { AnimatedPart(wordIndex, it, mayGlow && it.isHeldLongEnoughToGlow()) }
    }

    return parts.flatMapIndexed { partIndex, (wordIndex, part, useAwesomeAnimation) ->
        part.map { syllable ->
            val layoutResult = textMeasurer.measure(syllable.content, style)
            val phoneticLayout = if (!syllable.phonetic.isNullOrBlank()) {
                textMeasurer.measure(syllable.phonetic!!, phoneticStyle)
            } else null

            // --- Fix: 修正尾部空格宽度丢失 ---
            var layoutWidth = layoutResult.size.width.toFloat()
            if (syllable.content.endsWith(" ")) {
                val trimmedWidth = textMeasurer.measure(syllable.content.trimEnd(), style).size.width.toFloat()
                if (layoutWidth <= trimmedWidth) {
                    val spaceCount = syllable.content.length - syllable.content.trimEnd().length
                    layoutWidth = trimmedWidth + (spaceWidth * spaceCount)
                }
            }
            // -----------------------------

            // Ensure width is at least phonetic width
            val finalWidth = maxOf(layoutWidth, phoneticLayout?.size?.width?.toFloat() ?: 0f)

            // 新增：如果需要高级动画，预先测量每个字符
            val (charLayouts, charBounds) = if (useAwesomeAnimation) {
                val layouts = syllable.content.map { char ->
                    textMeasurer.measure(char.toString(), style)
                }
                val bounds = syllable.content.indices.map { index ->
                    layoutResult.getBoundingBox(index)
                }
                layouts to bounds
            } else {
                null to null
            }

            SyllableLayout(
                syllable = syllable,
                textLayoutResult = layoutResult,
                wordId = wordIndex,
                useAwesomeAnimation = useAwesomeAnimation,
                width = finalWidth, 
                charLayouts = charLayouts,      // 存入缓存
                charOriginalBounds = charBounds,
                firstBaseline = layoutResult.firstBaseline,
                phonetic = syllable.phonetic,
                phoneticLayoutResult = phoneticLayout,
                animationId = partIndex
            )
        }
    }
}

private data class AnimatedPart(
    val wordIndex: Int,
    val syllables: List<KaraokeSyllable>,
    val useAwesomeAnimation: Boolean
)

fun calculateGreedyWrappedLines(
    syllableLayouts: List<SyllableLayout>,
    availableWidthPx: Float,
    textMeasurer: TextMeasurer,
    style: TextStyle
): List<WrappedLine> {
    val lines = mutableListOf<WrappedLine>()
    val currentLine = mutableListOf<SyllableLayout>()
    var currentLineWidth = 0f

    val wordGroups = mutableListOf<List<SyllableLayout>>()
    if (syllableLayouts.isNotEmpty()) {
        var currentWordGroup = mutableListOf<SyllableLayout>()
        var currentWordId = syllableLayouts.first().wordId

        syllableLayouts.forEach { layout ->
            if (layout.wordId != currentWordId) {
                wordGroups.add(currentWordGroup)
                currentWordGroup = mutableListOf()
                currentWordId = layout.wordId
            }
            currentWordGroup.add(layout)
        }
        wordGroups.add(currentWordGroup)
    }

    // 按单词进行排版
    wordGroups.forEach { wordSyllables ->
        val wordWidth = wordSyllables.sumOf { it.width.toDouble() }.toFloat()

        // 如果当前行能放下整个单词
        if (currentLineWidth + wordWidth <= availableWidthPx) {
            currentLine.addAll(wordSyllables)
            currentLineWidth += wordWidth
        } else {
            // 放不下，先换行（如果当前行不是空的）
            if (currentLine.isNotEmpty()) {
                val trimmedDisplayLine = trimDisplayLineTrailingSpaces(currentLine, textMeasurer, style)
                if (trimmedDisplayLine.syllables.isNotEmpty()) {
                    lines.add(trimmedDisplayLine)
                }
                currentLine.clear()
                currentLineWidth = 0f
            }

            // 换行后，检查新行能不能放下这个单词
            if (wordWidth <= availableWidthPx) {
                // 能放下，直接加入
                currentLine.addAll(wordSyllables)
                currentLineWidth += wordWidth
            } else {
                // 特殊情况: 单词超级长（比如德语符合词），比一整行还宽
                // 此时必须破坏单词完整性，退化回按音节换行
                wordSyllables.forEach { syllable ->
                    if (currentLineWidth + syllable.width > availableWidthPx && currentLine.isNotEmpty()) {
                        val trimmedLine = trimDisplayLineTrailingSpaces(currentLine, textMeasurer, style)
                        if (trimmedLine.syllables.isNotEmpty()) lines.add(trimmedLine)
                        currentLine.clear()
                        currentLineWidth = 0f
                    }
                    currentLine.add(syllable)
                    currentLineWidth += syllable.width
                }
            }
        }
    }

    // 处理最后一行
    if (currentLine.isNotEmpty()) {
        val trimmedDisplayLine = trimDisplayLineTrailingSpaces(currentLine, textMeasurer, style)
        if (trimmedDisplayLine.syllables.isNotEmpty()) {
            lines.add(trimmedDisplayLine)
        }
    }
    return lines
}

fun calculateBalancedLines(
    syllableLayouts: List<SyllableLayout>,
    availableWidthPx: Float,
    textMeasurer: TextMeasurer,
    style: TextStyle
): List<WrappedLine> {
    if (syllableLayouts.isEmpty()) return emptyList()

    val n = syllableLayouts.size
    val costs = DoubleArray(n + 1) { Double.POSITIVE_INFINITY }
    val breaks = IntArray(n + 1)
    costs[0] = 0.0

    for (i in 1..n) {
        var currentLineWidth = 0f
        for (j in i downTo 1) {
            if (j > 1 && syllableLayouts[j - 2].wordId == syllableLayouts[j - 1].wordId) {
                currentLineWidth += syllableLayouts[j - 1].width
                if (currentLineWidth > availableWidthPx) break
                continue
            }

            currentLineWidth += syllableLayouts[j - 1].width

            if (currentLineWidth > availableWidthPx) break

            val badness = (availableWidthPx - currentLineWidth).pow(2).toDouble()

            if (costs[j - 1] != Double.POSITIVE_INFINITY && costs[j - 1] + badness < costs[i]) {
                costs[i] = costs[j - 1] + badness
                breaks[i] = j - 1
            }
        }
    }

    if (costs[n] == Double.POSITIVE_INFINITY) {
        return calculateGreedyWrappedLines(syllableLayouts, availableWidthPx, textMeasurer, style)
    }

    val lines = mutableListOf<WrappedLine>()
    var currentIndex = n
    while (currentIndex > 0) {
        val startIndex = breaks[currentIndex]
        val lineSyllables = syllableLayouts.subList(startIndex, currentIndex)
        val trimmedLine = trimDisplayLineTrailingSpaces(lineSyllables, textMeasurer, style)
        lines.add(0, trimmedLine)
        currentIndex = startIndex
    }

    return lines
}

/**
 * 折行后行与行之间增减的像素。只缩放行高超出字号的部分，文字本身不会互相压住。
 */
internal fun resolveWrappedRowSpacingPx(
    lineHeightPx: Float,
    fontSizePx: Float,
    lineSpacingScale: Float
): Float = (lineHeightPx - fontSizePx).coerceAtLeast(0f) * (lineSpacingScale - 1f)

/**
 * 修复版：移除 Alignment 依赖，使用布尔值控制布局起始点，解决 RTL 居中问题
 */
fun calculateStaticLineLayout(
    wrappedLines: List<WrappedLine>,
    isLineRightAligned: Boolean,
    canvasWidth: Float,
    lineHeight: Float,
    phoneticHeight: Float,
    isRtl: Boolean,
    rowSpacingPx: Float = 0f
): List<List<SyllableLayout>> {
    val layoutsByPart = mutableMapOf<Int, MutableList<SyllableLayout>>()

    val hasPhoneticInBlock = wrappedLines.any { wl -> wl.syllables.any { it.phoneticLayoutResult != null } }

    val positionedLines = wrappedLines.mapIndexed { lineIndex, wrappedLine ->
        val maxBaselineInLine = wrappedLine.syllables.maxOfOrNull { it.firstBaseline } ?: 0f
        
        val rowHeight = lineHeight + if (hasPhoneticInBlock) (phoneticHeight * 0.7f) else 0f
        val rowTopY = lineIndex * (rowHeight + rowSpacingPx) + if (hasPhoneticInBlock) (phoneticHeight * 0.7f) else 0f

        // 如果是右对齐，起始点 = 画布宽 - 行宽。否则为 0
        val startX = if (isLineRightAligned) {
            canvasWidth - wrappedLine.totalWidth
        } else {
            0f
        }

        // 下面的逻辑处理 RTL 单词内的排列，保持不变
        var currentX = if (isRtl) startX + wrappedLine.totalWidth else startX

        wrappedLine.syllables.map { initialLayout ->
            val positionX = if (isRtl) {
                currentX - initialLayout.width
            } else {
                currentX
            }
            val verticalOffset = maxBaselineInLine - initialLayout.firstBaseline
            val positionY = rowTopY + verticalOffset
            val positionedLayout = initialLayout.copy(position = Offset(positionX, positionY))
            layoutsByPart.getOrPut(positionedLayout.animationId) { mutableListOf() }
                .add(positionedLayout)

            if (isRtl) {
                currentX -= positionedLayout.width
            } else {
                currentX += positionedLayout.width
            }

            positionedLayout
        }
    }

    val animInfoByPart = mutableMapOf<Int, WordAnimationInfo>()
    val charOffsetsBySyllable = mutableMapOf<SyllableLayout, Int>()

    layoutsByPart.forEach { (part, layouts) ->
        if (layouts.first().useAwesomeAnimation) {
            animInfoByPart[part] = WordAnimationInfo(
                wordStartTime = layouts.minOf { it.syllable.start }.toLong(),
                wordEndTime = layouts.maxOf { it.syllable.end }.toLong(),
                wordContent = layouts.joinToString("") { it.syllable.content })
            var runningCharOffset = 0
            layouts.forEach { layout ->
                charOffsetsBySyllable[layout] = runningCharOffset
                runningCharOffset += layout.syllable.content.length
            }
        }
    }

    return positionedLines.map { line ->
        // A word that is broken over two rows swells in each of them; around one common point the rows would drift apart
        val spanByPart = line.groupBy { it.animationId }.mapValues { (_, layouts) ->
            Rect(
                left = layouts.minOf { it.position.x },
                top = layouts.minOf { it.position.y },
                right = layouts.maxOf { it.position.x + it.width },
                bottom = layouts.maxOf { it.position.y + it.textLayoutResult.size.height }
            )
        }
        line.map { positionedLayout ->
            val span = spanByPart.getValue(positionedLayout.animationId)
            val animInfo = animInfoByPart[positionedLayout.animationId]
            positionedLayout.copy(
                wordPivot = span.bottomCenter,
                wordAnimInfo = animInfo,
                charOffsetInWord = charOffsetsBySyllable[positionedLayout] ?: 0,
                swellFactor = resolveSwellFactor(span.width, animInfo?.swellPeak ?: 0.0, lineHeight * MaxSwellOverhang)
            )
        }
    }
}

/** How far the ends of a word may move out while it swells, as a share of the line height. */
private const val MaxSwellOverhang = 0.2f

/** The share of a swell of [peak] with which a word of [width] moves out by at most [maxOverhang] on each side. */
internal fun resolveSwellFactor(width: Float, peak: Double, maxOverhang: Float): Float {
    val overhang = width / 2f * peak.toFloat()
    return if (overhang > maxOverhang) maxOverhang / overhang else 1f
}

fun trimDisplayLineTrailingSpaces(
    displayLineSyllables: List<SyllableLayout>, textMeasurer: TextMeasurer, style: TextStyle
): WrappedLine {
    if (displayLineSyllables.isEmpty()) {
        return WrappedLine(emptyList(), 0f)
    }

    val processedSyllables = displayLineSyllables.toMutableList()
    var lastIndex = processedSyllables.lastIndex

    while (lastIndex >= 0 && processedSyllables[lastIndex].syllable.content.isBlank()) {
        processedSyllables.removeAt(lastIndex)
        lastIndex--
    }

    if (processedSyllables.isEmpty()) {
        return WrappedLine(emptyList(), 0f)
    }

    val lastLayout = processedSyllables.last()
    val originalContent = lastLayout.syllable.content
    val trimmedContent = originalContent.trimEnd()

    if (trimmedContent.length < originalContent.length) {
        if (trimmedContent.isNotEmpty()) {
            val trimmedLayoutResult = textMeasurer.measure(trimmedContent, style)
            val trimmedLayout = lastLayout.copy(
                syllable = lastLayout.syllable.copy(content = trimmedContent),
                textLayoutResult = trimmedLayoutResult,
                width = trimmedLayoutResult.size.width.toFloat()
            )
            processedSyllables[processedSyllables.lastIndex] = trimmedLayout
        } else {
            processedSyllables.removeAt(processedSyllables.lastIndex)
        }
    }

    val totalWidth = processedSyllables.sumOf { it.width.toDouble() }.toFloat()
    return WrappedLine(processedSyllables, totalWidth)
}
