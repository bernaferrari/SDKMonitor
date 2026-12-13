package com.bernaferrari.sdkmonitor.ui.main.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun fastScrollSection(
    y: Float,
    height: Int,
    count: Int,
): Int = if (height <= 0 || count == 0) -1 else ((y / height) * count).toInt().coerceIn(0, count - 1)

/**
 * Section indexer whose labels and jump targets both come from [letterToIndexMap].
 */
@Composable
fun GenericFastScroller(
    modifier: Modifier = Modifier,
    listState: LazyListState,
    letterToIndexMap: Map<String, Int>,
    scrollOffsetPx: Int = 0,
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current
    val letters =
        remember(letterToIndexMap) {
            letterToIndexMap.entries.sortedBy { it.value }.map { it.key }
        }

    var isInteracting by remember { mutableStateOf(false) }
    var currentDragPosition by remember { mutableFloatStateOf(0f) }
    var scrollerSize by remember { mutableStateOf(IntSize.Zero) }
    var previousSelectedLetter by remember { mutableStateOf("") }

    LaunchedEffect(letterToIndexMap) {
        isInteracting = false
        currentDragPosition = 0f
    }

    fun scrollToLetter(letter: String) {
        letterToIndexMap[letter]?.let { index ->
            coroutineScope.launch {
                if (scrollOffsetPx > 0) {
                    listState.scrollToItem(index = index, scrollOffset = -scrollOffsetPx)
                } else {
                    listState.scrollToItem(index)
                }
            }
        }
    }

    fun handlePositionAndSelectLetter(yPosition: Float) {
        val letterIndex = fastScrollSection(yPosition, scrollerSize.height, letters.size)
        if (letterIndex < 0) return
        val selectedLetter = letters[letterIndex]
        if (selectedLetter != previousSelectedLetter) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            previousSelectedLetter = selectedLetter
        }
        scrollToLetter(selectedLetter)
    }

    val width = 40.dp
    val verticalInset = 16.dp
    val labelSlotHeight = 22.dp
    val minimumTrackHeight = 72.dp
    val preferredTrackHeight =
        maxOf(
            minimumTrackHeight,
            labelSlotHeight * letters.size + verticalInset * 2,
        )

    Box(
        modifier =
            modifier
                .height(preferredTrackHeight)
                .width(width)
                .background(color = Color.Transparent, shape = RoundedCornerShape(20.dp)),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .width(width)
                    .padding(vertical = verticalInset)
                    .onGloballyPositioned { scrollerSize = it.size }
                    .pointerInput(letterToIndexMap, listState, scrollOffsetPx) {
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown()
                                isInteracting = true
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                                currentDragPosition = down.position.y
                                handlePositionAndSelectLetter(down.position.y)

                                val change =
                                    awaitTouchSlopOrCancellation(down.id) { change, _ ->
                                        change.consume()
                                    }

                                if (change != null) {
                                    drag(change.id) { dragChange ->
                                        currentDragPosition =
                                            dragChange.position.y.coerceIn(0f, scrollerSize.height.toFloat())
                                        handlePositionAndSelectLetter(currentDragPosition)
                                    }
                                }
                                isInteracting = false
                                previousSelectedLetter = ""
                            }
                        }
                    },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val progress =
                if (scrollerSize.height > 0) {
                    (currentDragPosition / scrollerSize.height).coerceIn(0f, 1f)
                } else {
                    0f
                }

            letters.forEachIndexed { index, letter ->
                val letterPosition = (index + 0.5f) / letters.size
                val distance = abs(letterPosition - progress)

                val scale by animateFloatAsState(
                    targetValue =
                        if (isInteracting) {
                            when {
                                distance < 0.05f -> 1.6f
                                distance < 0.1f -> 1.3f
                                distance < 0.15f -> 1.1f
                                else -> 0.9f
                            }
                        } else {
                            1.0f
                        },
                    animationSpec = spring(dampingRatio = 0.8f),
                    label = "letter_scale_$index",
                )

                val alpha by animateFloatAsState(
                    targetValue =
                        if (isInteracting) {
                            when {
                                distance < 0.05f -> 1.0f
                                distance < 0.1f -> 0.9f
                                distance < 0.15f -> 0.7f
                                else -> 0.5f
                            }
                        } else {
                            0.9f
                        },
                    animationSpec = spring(),
                    label = "letter_alpha_$index",
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = letter,
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = if (letter.length > 2) 10.sp else 12.sp,
                            ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.graphicsLayer(scaleX = scale, scaleY = scale, alpha = alpha),
                    )
                }
            }
        }

        // The letter under the finger, large, beside the strip, so the jump reads at a glance.
        if (isInteracting && previousSelectedLetter.isNotEmpty()) {
            val bubbleSize = 72.dp
            val bubblePx = with(density) { bubbleSize.toPx() }
            val insetPx = with(density) { verticalInset.toPx() }
            val trackPx = scrollerSize.height.toFloat() + insetPx * 2
            val bubbleY =
                (currentDragPosition + insetPx - bubblePx / 2f)
                    .coerceIn(0f, (trackPx - bubblePx).coerceAtLeast(0f))
            Surface(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(x = (-68).dp.roundToPx(), y = bubbleY.roundToInt()) }
                        .requiredSize(bubbleSize),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 6.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(previousSelectedLetter, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private data class SampleItem(
    val name: String,
    val category: String,
)

@Composable
fun GenericFastScrollerPreview() {
    MaterialTheme {
        val mockItems =
            remember {
                listOf(
                    SampleItem("Apple", "Fruit"),
                    SampleItem("Banana", "Fruit"),
                    SampleItem("Carrot", "Vegetable"),
                    SampleItem("Dog", "Animal"),
                    SampleItem("Elephant", "Animal"),
                    SampleItem("Fish", "Animal"),
                    SampleItem("Grape", "Fruit"),
                    SampleItem("Horse", "Animal"),
                    SampleItem("Ice", "Other"),
                    SampleItem("Juice", "Drink"),
                    SampleItem("Kiwi", "Fruit"),
                    SampleItem("Lemon", "Fruit"),
                    SampleItem("Mouse", "Animal"),
                    SampleItem("Notebook", "Object"),
                    SampleItem("Orange", "Fruit"),
                    SampleItem("Pen", "Object"),
                    SampleItem("Queen", "Person"),
                    SampleItem("Rabbit", "Animal"),
                    SampleItem("Sun", "Nature"),
                    SampleItem("Tree", "Nature"),
                    SampleItem("Umbrella", "Object"),
                    SampleItem("Violin", "Music"),
                    SampleItem("Water", "Drink"),
                    SampleItem("Xylophone", "Music"),
                    SampleItem("Yoga", "Activity"),
                    SampleItem("Zebra", "Animal"),
                )
            }
        val letterToIndexMap =
            remember(mockItems) {
                val mapping = mutableMapOf<String, Int>()
                val groupedItems =
                    mockItems.groupBy {
                        val firstChar = it.name.firstOrNull()?.uppercaseChar()
                        if (firstChar?.isLetter() == true) firstChar.toString() else "#"
                    }
                var currentIndex = 0
                for (letter in groupedItems.keys.sorted()) {
                    val itemsInSection = groupedItems.getValue(letter)
                    mapping[letter] = currentIndex
                    currentIndex += 1 + itemsInSection.size
                }
                mapping
            }

        Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            GenericFastScroller(
                listState = rememberLazyListState(),
                letterToIndexMap = letterToIndexMap,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
fun SimpleGenericFastScrollerPreview() {
    MaterialTheme {
        val simpleItems =
            remember {
                listOf(
                    "Apple",
                    "Banana",
                    "Cherry",
                    "Date",
                    "Elderberry",
                    "Fig",
                    "Grape",
                    "Honeydew",
                    "Ice cream",
                    "Jackfruit",
                    "Kiwi",
                    "Lemon",
                    "Mango",
                    "Nectarine",
                    "Orange",
                    "Papaya",
                    "Quince",
                    "Raspberry",
                    "Strawberry",
                    "Tangerine",
                    "Ugli fruit",
                    "Vanilla",
                    "Watermelon",
                    "Ximenia",
                    "Yam",
                    "Zucchini",
                )
            }
        val letterToIndexMap =
            remember(simpleItems) {
                val mapping = mutableMapOf<String, Int>()
                val groupedItems = simpleItems.groupBy { it.firstOrNull()?.uppercaseChar()?.toString() ?: "#" }
                var currentIndex = 0
                for (letter in groupedItems.keys.sorted()) {
                    val itemsInSection = groupedItems.getValue(letter)
                    mapping[letter] = currentIndex
                    currentIndex += itemsInSection.size
                }
                mapping
            }

        Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            GenericFastScroller(
                listState = rememberLazyListState(),
                letterToIndexMap = letterToIndexMap,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}
