package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.witerius.kit.engine.entities.Flags
import com.witerius.kit.engine.items.ItemCategory
import com.witerius.kit.engine.items.ItemDetails
import com.witerius.kit.engine.items.ItemProperty
import com.witerius.kit.engine.items.ItemSettings
import com.witerius.kit.engine.items.ItemUsers
import com.witerius.kit.engine.items.MapItem

/** What is being chosen for an item. */
internal enum class ItemPicker { CATEGORY, ALLOWED, DENIED }

/** Everything about an item that is not in the catalog. */
@Composable
internal fun ItemFields(
    state: NarrativeEditorState, id: String, details: ItemDetails, language: String, strings: NarrativeStrings,
    onPick: (ItemPicker) -> Unit, onChange: (ItemDetails) -> Unit
) {
    val texts = ItemStrings.of(strings.code)
    val settings = state.items
    val codes = state.codes(language)

    CategoryField(settings, details.category, codes, texts) { onPick(ItemPicker.CATEGORY) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(texts.use, color = EditorColors.muted, size = 12)
        SegmentSwitch(
            listOf(false, true), details.isReusable, { if (it) texts.reusable else texts.singleUse }, { EditorColors.of(NarrativeKind.ITEM) },
            { onChange(details.copy(isReusable = it)) }, Modifier.fillMaxWidth()
        )
    }
    PropertyFields(state, details, language, strings, texts, onChange)
    UsersField(state, texts.allowed, texts.allowedHint, details.allowed, language, texts, { onPick(ItemPicker.ALLOWED) }) { onChange(details.copy(allowed = it)) }
    UsersField(state, texts.denied, texts.deniedHint, details.denied, language, texts, { onPick(ItemPicker.DENIED) }) { onChange(details.copy(denied = it)) }
    val targets = state.itemTargets(language).filter { it.entityId != id }
    val rules = settings.with(id, details)
    val users = targets.filter { rules.canUse(id, it) }
    val shown = when {
        details.allowed == ItemUsers() && details.denied == ItemUsers() -> texts.usedBy(texts.everybody)
        // The catalog alone has no flags of characters, so it cannot tell who is in a group.
        state.itemTools.targets.isEmpty() -> texts.unknownUsers
        users.size == targets.size -> texts.usedBy(texts.everybody)
        else -> texts.usedBy(users.names().ifEmpty { texts.nobody })
    }
    Label(shown, color = EditorColors.start, size = 12)
    FlagsField(state, details.flags, texts.itemFlagsHint, strings, texts) { onChange(details.copy(flags = it)) }
}

/** A place of an item while it is being typed. */
internal data class PlaceDraft(val id: String, val x: String = "0", val y: String = "0", val amount: String = "1", val isHidden: Boolean = false) {
    constructor(item: MapItem) : this(item.id, item.x.shown(), item.y.shown(), item.amount.toString(), item.isHidden)

    /** Null if something is not a number. */
    fun of(itemId: String): MapItem? {
        fun number(text: String) = text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() }
        return MapItem(id, itemId, number(x) ?: return null, number(y) ?: return null, amount.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null, isHidden)
    }

    private companion object {
        fun Float.shown() = toString().removeSuffix(".0")
    }
}

/** Places of the item on the map. The plus adds one more. */
@Composable
internal fun PlaceFields(itemId: String, places: List<PlaceDraft>, strings: NarrativeStrings, onChange: (List<PlaceDraft>) -> Unit) {
    val texts = ItemStrings.of(strings.code)
    fun change(place: PlaceDraft) = onChange(places.map { if (it.id == place.id) place else it })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlusTitle(texts.places, false) { onChange(places + PlaceDraft(NarrativeStore.newId { id -> places.any { it.id == id } })) }
        for (place in places) key(place.id) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("X", color = EditorColors.muted, size = 12)
                InputField("", place.x, { change(place.copy(x = it)) }, Modifier.weight(1f))
                Label("Y", color = EditorColors.muted, size = 12)
                InputField("", place.y, { change(place.copy(y = it)) }, Modifier.weight(1f))
                Label("×", color = EditorColors.muted)
                InputField("", place.amount, { change(place.copy(amount = it)) }, Modifier.width(48.dp))
                Checkbox(texts.hidden, place.isHidden) { change(place.copy(isHidden = it)) }
                GlyphButton(Glyph.MINUS, { onChange(places - place) })
            }
        }
        if (places.isNotEmpty()) {
            Label(texts.placesHint, color = EditorColors.muted, size = 12)
            SelectionContainer { Label(NarrativeEventId.found(itemId), size = 12) }
        }
    }
}

/** The first few names and how many more there are. */
internal fun List<ItemTarget>.names(): String =
    take(SHOWN_NAMES).joinToString { it.name } + if (size > SHOWN_NAMES) " +${size - SHOWN_NAMES}" else ""

private const val SHOWN_NAMES = 8

internal fun ItemSettings.pathName(id: String?, codes: List<String>, texts: ItemStrings): String =
    pathOf(id).joinToString(" / ") { it.name(codes) }.ifEmpty { texts.noCategory }

@Composable
internal fun CategoryField(settings: ItemSettings, category: String?, codes: List<String>, texts: ItemStrings, onPick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(texts.category, color = EditorColors.muted, size = 12)
        Label(
            settings.pathName(category, codes, texts),
            Modifier.fillMaxWidth().clip(shape).background(EditorColors.field).border(1.dp, EditorColors.line, shape)
                .clickable(onClick = onPick).padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

/** Values of properties. The plus adds one of the known properties or a new one. */
@Composable
private fun PropertyFields(
    state: NarrativeEditorState, details: ItemDetails, language: String, strings: NarrativeStrings, texts: ItemStrings, onChange: (ItemDetails) -> Unit
) {
    var isAdding by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<String?>(null) }
    val codes = state.codes(language)
    fun add(id: String) {
        isAdding = false
        added = id
        onChange(details.copy(properties = details.properties + (id to "")))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlusTitle(texts.properties, isAdding) { isAdding = !isAdding }
        for ([id, value] in details.properties) key(id) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(state.items.property(id)?.name(codes) ?: id, Modifier.width(150.dp), maxLines = 2)
                InputField("", value, { onChange(details.copy(properties = details.properties + (id to it))) }, Modifier.weight(1f), focused = id == added)
                GlyphButton(Glyph.MINUS, { onChange(details.copy(properties = details.properties - id)) })
            }
        }
        if (details.properties.isNotEmpty()) Label(texts.valueHint, color = EditorColors.muted, size = 12)
        if (isAdding) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (property in state.items.properties) if (property.id !in details.properties) Chip(property.name(codes)) { add(property.id) }
            }
            state.languages.find { it.code == language }?.let { current ->
                NewEntry(texts.newProperty, null, state.items.properties.map { it.id }, current, strings) { id, names ->
                    if (state.saveItems(state.items.with(ItemProperty(id, names)))) add(id)
                }
            }
        }
    }
}

@Composable
internal fun PlusTitle(title: String, isOpen: Boolean, onClick: () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(title, color = EditorColors.muted, size = 12)
        GlyphButton(if (isOpen) Glyph.CLOSE else Glyph.PLUS, onClick, size = 24.dp)
    }

@Composable
private fun UsersField(
    state: NarrativeEditorState, title: String, hint: String, users: ItemUsers, language: String, texts: ItemStrings,
    onPick: () -> Unit, onChange: (ItemUsers) -> Unit
) {
    val codes = state.codes(language)
    val names = state.itemTargets(language).associate { it.entityId to it.name }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PlusTitle(title, false, onPick)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (id in users.groups) Chip("${texts.group}: ${state.items.group(id)?.name(codes) ?: id}  ×", EditorColors.accent) {
                onChange(users.copy(groups = users.groups - id))
            }
            for (id in users.ids) Chip("${names[id] ?: id}  ×") { onChange(users.copy(ids = users.ids - id)) }
        }
        Label(hint, color = EditorColors.muted, size = 12)
    }
}

/** Flags of an item or of a group. The plus offers those that are already in use and takes new ones. */
@Composable
internal fun FlagsField(
    state: NarrativeEditorState, flags: Set<String>, hint: String, strings: NarrativeStrings, texts: ItemStrings, onChange: (Set<String>) -> Unit
) {
    var isAdding by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PlusTitle(texts.flags, isAdding) { isAdding = !isAdding }
        if (flags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (flag in flags) Chip("$flag  ×") { onChange(flags - flag) }
        }
        Label(hint, color = EditorColors.muted, size = 12)
        if (isAdding) {
            val settings = state.items
            val known = STANDARD_FLAGS + state.itemTools.targets.flatMap { it.flags } + settings.groups.flatMap { it.flags } + settings.items.values.flatMap { it.flags }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (flag in known.distinct() - flags) Chip(flag, EditorColors.accent) { onChange(flags + flag) }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InputField(texts.newFlag, text, { text = it.trim() }, Modifier.weight(1f))
                TextButton(strings.add, {
                    onChange(flags + text)
                    text = ""
                }, enabled = NarrativeStore.isValidId(text) && text !in flags)
            }
        }
    }
}

private val STANDARD_FLAGS = listOf(Flags.PLAYER, Flags.NPC, Flags.CREATURE, Flags.DEVICE, Flags.BUILDING, Flags.OBJECT, Flags.ITEM)

@Composable
internal fun ItemPickerDialog(
    state: NarrativeEditorState, picker: ItemPicker, id: String, details: ItemDetails, language: String, strings: NarrativeStrings,
    onClose: () -> Unit, onChange: (ItemDetails) -> Unit
) {
    val texts = ItemStrings.of(strings.code)
    when (picker) {
        ItemPicker.CATEGORY -> CategoryDialog(state.items, details.category, state.codes(language), strings, texts, onClose = onClose) {
            onChange(details.copy(category = it))
            onClose()
        }
        // Nobody is in both lists: the last choice takes them out of the other one.
        ItemPicker.ALLOWED -> UsersDialog(state, texts.allowed, details.allowed, id, language, strings, texts, onClose) {
            onChange(details.copy(allowed = it, denied = ItemUsers(details.denied.ids - it.ids, details.denied.groups - it.groups)))
        }
        ItemPicker.DENIED -> UsersDialog(state, texts.denied, details.denied, id, language, strings, texts, onClose) {
            onChange(details.copy(denied = it, allowed = ItemUsers(details.allowed.ids - it.ids, details.allowed.groups - it.groups)))
        }
    }
}

/** A category with its depth in the tree, 0 for the top ones. */
internal fun ItemSettings.tree(parent: String? = null, depth: Int = 0): List<Pair<ItemCategory, Int>> =
    variantsOf(parent).flatMap { listOf(it to depth) + tree(it.id, depth + 1) }

/** Deeper variants stay at the same place, otherwise their names would not fit. */
internal fun indent(depth: Int) = (depth.coerceAtMost(8) * 14).dp

/** @param hidden this category and its variants cannot be picked */
@Composable
internal fun CategoryDialog(
    settings: ItemSettings, selected: String?, codes: List<String>, strings: NarrativeStrings, texts: ItemStrings, hidden: String? = null,
    onClose: () -> Unit, onPick: (String?) -> Unit
) = Modal(onClose) {
    Window {
        Label(texts.category, size = 17, bold = true)
        val options = listOf<Pair<ItemCategory?, Int>>(null to 0) + settings.tree().filter { [category, _] -> settings.pathOf(category.id).none { it.id == hidden } }
        LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(options, key = { it.first?.id.orEmpty() }) { [category, depth] ->
                PickRow(category?.name(codes) ?: texts.noCategory, null, category?.id == selected, Modifier.padding(start = indent(depth))) { onPick(category?.id) }
            }
        }
        TextButton(strings.cancel, onClose)
    }
}

@Composable
private fun UsersDialog(
    state: NarrativeEditorState, title: String, users: ItemUsers, itemId: String, language: String, strings: NarrativeStrings, texts: ItemStrings,
    onClose: () -> Unit, onChange: (ItemUsers) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val codes = state.codes(language)
    fun fits(vararg names: String) = names.any { it.contains(query.trim(), ignoreCase = true) }
    Modal(onClose) {
        Window(width = 560.dp) {
            Label(title, size = 17, bold = true)
            Label(texts.pickUsers, color = EditorColors.muted, size = 12)
            InputField("", query, { query = it }, focused = true, placeholder = strings.search)
            val groups = state.items.groups.filter { fits(it.id, it.name(codes)) }
            val targets = state.itemTargets(language).filter { it.entityId != itemId && fits(it.entityId, it.name) }
            if (groups.isEmpty() && targets.isEmpty()) Label(strings.nothingFound, color = EditorColors.muted)
            LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(groups, key = { "group:${it.id}" }) { group ->
                    PickRow("${texts.group}: ${group.name(codes)}", texts.needsFlags(group.flags.joinToString()), group.id in users.groups) {
                        onChange(users.copy(groups = users.groups.toggled(group.id)))
                    }
                }
                items(targets, key = { it.entityId }) { target ->
                    PickRow(target.name, target.entityId, target.entityId in users.ids) { onChange(users.copy(ids = users.ids.toggled(target.entityId))) }
                }
            }
            TextButton(strings.done, onClose, primary = true)
        }
    }
}

private fun Set<String>.toggled(id: String) = if (id in this) this - id else this + id

@Composable
private fun PickRow(name: String, note: String?, isSelected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(EditorColors.field).border(1.dp, if (isSelected) EditorColors.accent else Color.Transparent, shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Label(name, Modifier.weight(1f), if (isSelected) EditorColors.accent else EditorColors.text, maxLines = 1)
        if (note != null) Label(note, color = EditorColors.muted, size = 12, maxLines = 1)
    }
}
