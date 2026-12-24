package io.github.idarkdeveloper.mizan

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performScrollTo as scrollIntoView

/** Compose's performScrollTo stops with the row at the very edge of the page, which is behind the floating menu. Go on until it is clear of it, as a person would. */
fun SemanticsNodeInteraction.performScrollTo(): SemanticsNodeInteraction {
    scrollIntoView()
    val node = fetchSemanticsNode()
    val up = generateSequence(node) { it.parent }.toList()
    fun find(n: SemanticsNode): SemanticsNode? = if (n.config.getOrNull(SemanticsProperties.TestTag) == "menu") n else n.children.firstNotNullOfOrNull(::find)
    val menu = find(up.last()) ?: return this
    val under = node.positionInRoot.y + node.size.height - menu.positionInRoot.y
    if (under <= 0) return this
    up.firstOrNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }?.config?.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, under + 8)
    fetchSemanticsNode()
    return this
}
