package com.witerius.kit.engine.narrative

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal class CardNode(val id: String, var data: NarrativeCardData, var position: Offset, languages: List<String>, showsRelations: Boolean) {
    /** In the current language only. */
    lateinit var card: NarrativeCard
        private set
    /** The same card, but texts without a translation are in another language. */
    lateinit var shown: NarrativeCard
        private set

    /** A card with a higher order is drawn over the others. */
    var order = 0
    val outgoing = mutableListOf<LinkNode>()
    val incoming = mutableListOf<LinkNode>()
    lateinit var layout: CardLayout
    /** Texts measured for drawing. They are dropped when the content of the card changes. */
    val texts = HashMap<String, TextLayoutResult>()

    val bounds get() = Rect(position, Size(CardLayout.WIDTH, layout.height))
    init {
        translate(languages, showsRelations)
    }

    /** The first of [languages] is the current one. */
    fun translate(languages: List<String>, showsRelations: Boolean) {
        card = data.inLanguage(languages.first())
        shown = (if (showsRelations) data else data.copy(effects = emptyMap(), requirements = emptyList(), isFallback = false)).inLanguage(languages.first(), languages)
            .let { if (data.meetings.isEmpty()) it else it.copy(outcomes = data.exits.map(::NarrativeOutcome)) }
    }

    fun relayout(relations: NarrativeRelations) {
        val answers = data.exits.ifEmpty { listOf(null) }
        val stops = if (!relations.isEnabled) emptySet() else answers.filter { answer ->
            mayStop(outgoing.filter { it.link.outcome == null || it.link.outcome == answer }.map { it.to.data }, relations.parameters, data.speakerId, data.effects[answer].orEmpty())
        }.toSet()
        layout = CardLayout(shown, outgoing.map { it.link }, incoming.size, stops)
    }
}

internal class LinkNode(val link: NarrativeLink, val from: CardNode, val to: CardNode) {
    var start = Offset.Zero
        private set
    var end = Offset.Zero
        private set
    var path = Path()
        private set

    /** Attaches the ends to the minuses of this link and returns the new bounds. */
    fun relayout(): Rect {
        val siblings = from.outgoing.filter { it.link.outcome == link.outcome }
        start = from.position + from.layout.output(link.outcome).minuses[siblings.indexOf(this)]
        end = to.position + to.layout.inputMinus(to.incoming.indexOf(this))
        val bend = bend(start, end)
        path = linkPath(start, end)
        return Rect(
            min(start.x, end.x - bend), min(start.y, end.y),
            max(start.x + bend, end.x), max(start.y, end.y)
        )
    }

    companion object {
        private fun bend(start: Offset, end: Offset) = max(60f, min(abs(end.x - start.x) / 2, 300f))

        fun linkPath(start: Offset, end: Offset) = Path().apply {
            val bend = bend(start, end)
            moveTo(start.x, start.y)
            cubicTo(start.x + bend, start.y, end.x - bend, end.y, end.x, end.y)
        }
    }
}

/** What is under the mouse. */
internal sealed interface BoardHit {
    val node: CardNode

    data class Plus(override val node: CardNode, val outcome: String?) : BoardHit
    data class Input(override val node: CardNode) : BoardHit
    data class Minus(override val node: CardNode, val link: LinkNode) : BoardHit
    data class Body(override val node: CardNode) : BoardHit
}

/** Cards and links of one tab. Knows nothing about files and the screen. */
internal class NarrativeBoard(
    tab: NarrativeTab,
    details: Map<String, NarrativeCardData>,
    /** Codes, the current one first. The others stand in for missing translations. */
    private var languages: List<String>,
    /** If they are off, effects and requirements take no place on the cards. */
    private var relations: NarrativeRelations = NarrativeRelations()
) {
    var name = tab.name
    val startId = tab.start

    /** World point in the middle of the screen. */
    var camera = Offset.Zero
    var zoom = 1f

    /** World point under the mouse, or null if the mouse is elsewhere. */
    var pointer: Offset? = null

    private val nodes = LinkedHashMap<String, CardNode>()
    private val links = LinkedHashMap<NarrativeLink, LinkNode>()
    private val cardIndex = ChunkIndex<CardNode>(CHUNK)
    private val linkIndex = ChunkIndex<LinkNode>(CHUNK)
    private var nextOrder = 0

    val cards: Collection<CardNode> get() = nodes.values
    val start: CardNode get() = nodes.getValue(startId)

    init {
        for (place in tab.cards) {
            val node = CardNode(place.id, details.getValue(place.id), Offset(place.x.toFloat(), place.y.toFloat()), languages, relations.isEnabled)
            node.order = nextOrder++
            nodes[place.id] = node
        }
        for (link in tab.links) attach(link)
        layoutAll()
        lookAtStart()
    }

    fun translate(languages: List<String>, relations: NarrativeRelations = this.relations) {
        this.languages = languages
        this.relations = relations
        for (node in nodes.values) node.translate(languages, relations.isEnabled)
        layoutAll()
    }

    private fun layoutAll() {
        for (node in nodes.values) {
            node.texts.clear()
            node.relayout(relations)
            cardIndex.put(node, node.bounds)
        }
        for (link in links.values) linkIndex.put(link, link.relayout())
    }

    fun toTab(without: Set<NarrativeLink> = emptySet()) = NarrativeTab(
        name, startId,
        nodes.values.map { NarrativePlacement(it.id, it.position.x.roundToInt(), it.position.y.roundToInt(), NarrativeStore.nameOf(it.id, it.data.title)) },
        links.keys.filter { it !in without }
    )

    operator fun get(id: String): CardNode? = nodes[id]

    fun lookAtStart() {
        camera = start.bounds.center
    }

    fun add(id: String, card: NarrativeCardData, position: Offset): CardNode {
        require(id !in nodes)
        val node = CardNode(id, card, position.rounded(), languages, relations.isEnabled)
        node.order = nextOrder++
        nodes[id] = node
        refresh(node)
        return node
    }

    /** Removes the card with all its links. The start card stays. */
    fun remove(id: String) {
        require(id != startId)
        val node = nodes[id] ?: return
        for (link in node.outgoing + node.incoming) disconnect(link.link)
        nodes.remove(id)
        cardIndex.remove(node)
    }

    /** Replaces the details. Links of removed outcomes disappear. */
    fun update(id: String, card: NarrativeCardData) {
        val node = nodes.getValue(id)
        val outcomes = card.exits.toSet()
        for (link in node.outgoing.toList()) {
            if (link.link.outcome != null && link.link.outcome !in outcomes) disconnect(link.link)
        }
        node.data = card
        node.translate(languages, relations.isEnabled)
        refresh(node)
        // The conditions of this card decide if the dialogue may stop at the cards before it.
        for (before in node.incoming.map { it.from }.distinct()) refresh(before)
    }

    fun move(node: CardNode, position: Offset) {
        node.position = position.rounded()
        refresh(node, contentChanged = false)
    }

    fun raise(node: CardNode) {
        node.order = nextOrder++
    }

    /** Moves the card down until it covers no other one. */
    fun moveToFreePlace(node: CardNode) {
        while (true) {
            val area = node.bounds.inflate(GAP)
            val other = nodes.values.find { it !== node && it.bounds.overlaps(area) } ?: return
            move(node, Offset(node.position.x, other.bounds.bottom + GAP * 1.5f))
        }
    }

    /** Returns false if there is such a link already or it leads to the same card. */
    fun connect(link: NarrativeLink): Boolean {
        if (link.from == link.to || link in links) return false
        val node = attach(link)
        node.from.relayout(relations)
        node.to.relayout(relations)
        refresh(node.from)
        refresh(node.to)
        return true
    }

    fun disconnect(link: NarrativeLink) {
        val node = links.remove(link) ?: return
        node.from.outgoing.remove(node)
        node.to.incoming.remove(node)
        linkIndex.remove(node)
        refresh(node.from)
        refresh(node.to)
    }

    fun cardsIn(area: Rect): List<CardNode> = cardIndex.query(area).sortedBy { it.order }

    fun linksIn(area: Rect): List<LinkNode> = linkIndex.query(area)

    /** [withPorts] is false when the ports are too small to be drawn. */
    fun hit(point: Offset, withPorts: Boolean = true): BoardHit? {
        for (node in cardsIn(Rect(point, REACH)).asReversed()) {
            val local = point - node.position
            if (withPorts) portAt(node, local)?.let { return it }
            if (node.bounds.contains(point)) return BoardHit.Body(node)
        }
        return null
    }

    private fun portAt(node: CardNode, local: Offset): BoardHit? {
        fun near(place: Offset, radius: Float) = (local - place).getDistance() <= radius
        if (near(node.layout.input, CardLayout.PORT_RADIUS + 1f)) return BoardHit.Input(node)
        node.incoming.forEachIndexed { i, link ->
            if (near(node.layout.inputMinus(i), CardLayout.MINUS_RADIUS + 1f)) return BoardHit.Minus(node, link)
        }
        for (output in node.layout.outputs) {
            if (near(output.plus, CardLayout.PORT_RADIUS + 1f)) return BoardHit.Plus(node, output.outcome)
            output.minuses.forEachIndexed { i, place ->
                if (near(place, CardLayout.MINUS_RADIUS + 1f)) {
                    return BoardHit.Minus(node, node.outgoing.filter { it.link.outcome == output.outcome }[i])
                }
            }
        }
        return null
    }

    private fun attach(link: NarrativeLink): LinkNode {
        links[link]?.let { return it }
        val node = LinkNode(link, nodes.getValue(link.from), nodes.getValue(link.to))
        links[link] = node
        node.from.outgoing.add(node)
        node.to.incoming.add(node)
        return node
    }

    private fun refresh(node: CardNode, contentChanged: Boolean = true) {
        if (contentChanged) {
            node.texts.clear()
            node.relayout(relations)
        }
        cardIndex.put(node, node.bounds)
        for (link in node.outgoing) linkIndex.put(link, link.relayout())
        for (link in node.incoming) linkIndex.put(link, link.relayout())
    }

    private fun Offset.rounded() = Offset(x.roundToInt().toFloat(), y.roundToInt().toFloat())

    private companion object {
        const val CHUNK = 1024f
        const val GAP = 20f
        const val REACH = CardLayout.PORT_RADIUS + 2f
    }
}
