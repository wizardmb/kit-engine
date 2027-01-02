package com.witerius.kit.engine.narrative

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.witerius.kit.engine.items.ItemCategory
import com.witerius.kit.engine.items.ItemGroup
import com.witerius.kit.engine.items.ItemProperty
import com.witerius.kit.engine.items.ItemText

private sealed interface ItemPage {
    data object All : ItemPage
    data class Category(val id: String) : ItemPage
    data object NoCategory : ItemPage
    data object Properties : ItemPage
    data object Groups : ItemPage
}

/** A window over the panel. */
private sealed interface ItemPopup {
    class EditItem(val entry: NarrativeEntryData?) : ItemPopup
    class DeleteItem(val entry: NarrativeEntry) : ItemPopup
    /** Creates a variant of [parent] if [category] is null. */
    class EditCategory(val category: ItemCategory?, val parent: String?) : ItemPopup
    class DeleteCategory(val category: ItemCategory) : ItemPopup
    class EditProperty(val property: ItemProperty?) : ItemPopup
    class DeleteProperty(val property: ItemProperty) : ItemPopup
    class EditGroup(val group: ItemGroup?) : ItemPopup
    class DeleteGroup(val group: ItemGroup) : ItemPopup
}

/** Everything about items: a tree of categories on the left, what is in the selected one on the right. Forms save at once. */
@Composable
internal fun ItemsPanel(state: NarrativeEditorState, strings: NarrativeStrings, pickPicture: suspend () -> String?, onClose: () -> Unit) {
    val texts = ItemStrings.of(strings.code)
    var page by remember { mutableStateOf<ItemPage>(ItemPage.All) }
    var popup by remember { mutableStateOf<ItemPopup?>(null) }
    val codes = state.codes()
    val settings = state.items
    val shape = RoundedCornerShape(14.dp)

    Modal(onClose, refocus = popup == null) {
        Row(
            Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 1120.dp).fillMaxWidth().heightIn(max = 860.dp).fillMaxHeight()
                .clip(shape).background(EditorColors.panel).border(1.dp, EditorColors.line, shape)
        ) {
            Column(Modifier.width(290.dp).fillMaxHeight().background(EditorColors.board).padding(12.dp), Arrangement.spacedBy(4.dp)) {
                Label(strings.items, Modifier.padding(start = 8.dp, bottom = 8.dp), size = 17, bold = true)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) {
                    fun count(test: (String) -> Boolean) = state.catalog.items.count { test(it.id) }
                    PageRow(texts.allItems, state.catalog.items.size, page == ItemPage.All) { page = ItemPage.All }
                    for ([category, depth] in settings.tree()) key(category.id) {
                        val own = ItemPage.Category(category.id)
                        PageRow(category.name(codes), count { settings.isIn(it, category.id) }, page == own, Modifier.padding(start = indent(depth))) { page = own }
                    }
                    val lost = count { settings.details(it).category == null }
                    if (lost > 0) PageRow(texts.noCategory, lost, page == ItemPage.NoCategory) { page = ItemPage.NoCategory }
                    TextButton(texts.newCategory, { popup = ItemPopup.EditCategory(null, null) }, Modifier.padding(top = 8.dp))
                    // With their parents, which may be missing too.
                    val missing = state.itemTools.standard.categories.filter { settings.category(it.id) == null }
                    if (missing.isNotEmpty()) TextButton(
                        texts.standardCategories, { state.saveItems(settings.copy(categories = settings.categories + missing)) }, Modifier.padding(top = 4.dp)
                    )
                }
                PageRow(texts.properties, settings.properties.size, page == ItemPage.Properties) { page = ItemPage.Properties }
                PageRow(texts.groups, settings.groups.size, page == ItemPage.Groups) { page = ItemPage.Groups }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.weight(1f).padding(20.dp), Arrangement.spacedBy(12.dp)) {
                    when (val current = page) {
                        ItemPage.Properties -> PropertiesPage(state, strings, texts) { popup = it }
                        ItemPage.Groups -> GroupsPage(state, texts) { popup = it }
                        ItemPage.All -> {
                            Label(texts.allItems, size = 17, bold = true)
                            ItemList(state, strings, texts, { true }) { popup = it }
                        }
                        ItemPage.NoCategory -> {
                            Label(texts.noCategory, size = 17, bold = true)
                            ItemList(state, strings, texts, { settings.details(it).category == null }) { popup = it }
                        }
                        is ItemPage.Category -> settings.category(current.id)?.let { category ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Label(settings.pathName(category.id, codes, texts), Modifier.weight(1f), size = 17, bold = true)
                                TextButton(texts.newVariant, { popup = ItemPopup.EditCategory(null, category.id) })
                                GlyphButton(Glyph.PENCIL, { popup = ItemPopup.EditCategory(category, category.parent) })
                                GlyphButton(Glyph.CLOSE, { popup = ItemPopup.DeleteCategory(category) })
                            }
                            category.description(codes).takeIf { it.isNotEmpty() }?.let { Label(it, color = EditorColors.muted, size = 13) }
                            key(category.id) { ItemList(state, strings, texts, { settings.isIn(it, category.id) }) { popup = it } }
                        }
                    }
                }
                state.errorText(strings)?.let { Label(it, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), EditorColors.danger) }
                Row(Modifier.fillMaxWidth().background(EditorColors.board).padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
                    TextButton(strings.close, onClose, primary = true)
                }
            }
        }
        val close = { popup = null }
        when (val open = popup) {
            null -> Unit
            is ItemPopup.EditItem ->
                EntryForm(state, NarrativeKind.ITEM, open.entry, state.language.code, strings, pickPicture, (page as? ItemPage.Category)?.id, close)
            is ItemPopup.DeleteItem ->
                ConfirmDialog(strings.deleteEntry(open.entry.name.ifBlank { open.entry.id }, state.cardsWith(NarrativeKind.ITEM, open.entry.id)), strings, close) {
                    state.deleteEntry(NarrativeKind.ITEM, open.entry)
                }
            is ItemPopup.EditCategory -> CategoryForm(state, open.category, open.parent, strings, texts, close) { page = ItemPage.Category(it) }
            is ItemPopup.DeleteCategory -> {
                val id = open.category.id
                val variants = settings.categories.count { other -> other.id != id && settings.pathOf(other.id).any { it.id == id } }
                val items = state.catalog.items.count { settings.isIn(it.id, id) }
                ConfirmDialog(texts.deleteCategory(open.category.name(codes), variants, items), strings, close) {
                    if (state.saveItems(settings.withoutCategory(id))) page = open.category.parent?.let(ItemPage::Category) ?: ItemPage.All
                }
            }
            is ItemPopup.EditProperty -> {
                val property = open.property
                val names = property?.names.orEmpty().mapValues { ItemText(it.value) }
                TextsForm(
                    state, if (property == null) texts.newProperty else property.name(codes), property?.id, settings.properties.map { it.id }, names, strings,
                    hasDescription = false, onClose = close
                ) { id, changed -> state.saveItems(settings.with(ItemProperty(id, changed.mapValues { it.value.name }))) }
            }
            is ItemPopup.DeleteProperty -> {
                val id = open.property.id
                ConfirmDialog(texts.deleteProperty(open.property.name(codes), settings.items.values.count { id in it.properties }), strings, close) {
                    state.saveItems(settings.withoutProperty(id))
                }
            }
            is ItemPopup.EditGroup -> GroupForm(state, open.group, strings, texts, close)
            is ItemPopup.DeleteGroup -> {
                val id = open.group.id
                ConfirmDialog(texts.deleteGroup(open.group.name(codes), settings.items.values.count { id in it.allowed.groups || id in it.denied.groups }), strings, close) {
                    state.saveItems(settings.withoutGroup(id))
                }
            }
        }
    }
}

@Composable
private fun PageRow(name: String, count: Int, isSelected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (isSelected) EditorColors.accent else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
    val color = if (isSelected) EditorColors.field else EditorColors.muted
    Label(name, Modifier.weight(1f), color, maxLines = 1)
    Label("$count", color = color, size = 12)
}

/** Items of the catalog that pass [test], with a search. */
@Composable
private fun ColumnScope.ItemList(
    state: NarrativeEditorState, strings: NarrativeStrings, texts: ItemStrings, test: (String) -> Boolean, onPopup: (ItemPopup) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val settings = state.items
    val codes = state.codes()
    val all = state.search(NarrativeKind.ITEM, "", state.language.code).filter { test(it.id) }
    val found = if (query.isBlank()) all else state.search(NarrativeKind.ITEM, query, state.language.code).filter { test(it.id) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InputField("", query, { query = it }, Modifier.weight(1f), placeholder = strings.search)
        TextButton(texts.newItem, { onPopup(ItemPopup.EditItem(null)) }, primary = true)
    }
    if (found.isEmpty()) Label(if (all.isEmpty()) strings.emptyList else strings.nothingFound, color = EditorColors.muted)
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(found, key = { it.id }) { entry ->
            val details = settings.details(entry.id)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(EditorColors.field)
                    .clickable { onPopup(ItemPopup.EditItem(state.entry(NarrativeKind.ITEM, entry.id))) }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EntryText(NarrativeKind.ITEM, entry, state, Modifier.weight(1f))
                Column(Modifier.width(220.dp)) {
                    Label(settings.pathName(details.category, codes, texts), color = EditorColors.muted, size = 12, maxLines = 1)
                    Label(if (details.isReusable) texts.reusable else texts.singleUse, color = EditorColors.accent, size = 12)
                }
                GlyphButton(Glyph.CLOSE, { onPopup(ItemPopup.DeleteItem(entry)) })
            }
        }
    }
}

@Composable
private fun ColumnScope.PropertiesPage(state: NarrativeEditorState, strings: NarrativeStrings, texts: ItemStrings, onPopup: (ItemPopup) -> Unit) {
    Label(texts.properties, size = 17, bold = true)
    Label(texts.propertiesHint, color = EditorColors.muted, size = 13)
    TextButton(texts.newProperty, { onPopup(ItemPopup.EditProperty(null)) }, primary = true)
    val properties = state.items.properties
    if (properties.isEmpty()) Label(strings.emptyList, color = EditorColors.muted)
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(properties, key = { it.id }) { property ->
            ListRow(property.name(state.codes()), property.id, { onPopup(ItemPopup.EditProperty(property)) }, { onPopup(ItemPopup.DeleteProperty(property)) })
        }
    }
}

@Composable
private fun ColumnScope.GroupsPage(state: NarrativeEditorState, texts: ItemStrings, onPopup: (ItemPopup) -> Unit) {
    Label(texts.groups, size = 17, bold = true)
    Label(texts.groupsHint, color = EditorColors.muted, size = 13)
    TextButton(texts.newGroup, { onPopup(ItemPopup.EditGroup(null)) }, primary = true)
    val targets = state.itemTargets(state.language.code)
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(state.items.groups, key = { it.id }) { group ->
            ListRow(group.name(state.codes()), group.id, { onPopup(ItemPopup.EditGroup(group)) }, { onPopup(ItemPopup.DeleteGroup(group)) }) {
                group.description(state.codes()).takeIf { it.isNotEmpty() }?.let { Label(it, size = 13) }
                Members(group, state, targets, texts)
            }
        }
    }
}

@Composable
private fun Members(group: ItemGroup, state: NarrativeEditorState, targets: List<ItemTarget>, texts: ItemStrings) {
    Label(texts.needsFlags(group.flags.joinToString()), color = EditorColors.start, size = 12)
    val members = targets.filter { it in group }
    val shown = when {
        members.isNotEmpty() -> texts.members(members.names())
        state.itemTools.targets.isEmpty() -> texts.unknownUsers
        else -> texts.noMembers
    }
    Label(shown, color = EditorColors.muted, size = 12)
}

@Composable
private fun ListRow(name: String, id: String, onEdit: () -> Unit, onDelete: () -> Unit, more: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(EditorColors.field).clickable(onClick = onEdit).padding(10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Label(name, bold = true, maxLines = 1)
            if (name != id) Label(id, color = EditorColors.muted, size = 12, maxLines = 1)
        }
        more()
    }
    GlyphButton(Glyph.PENCIL, onEdit)
    GlyphButton(Glyph.CLOSE, onDelete)
}

@Composable
private fun CategoryForm(
    state: NarrativeEditorState, category: ItemCategory?, initialParent: String?, strings: NarrativeStrings, texts: ItemStrings,
    onClose: () -> Unit, onSaved: (String) -> Unit
) {
    var parent by remember { mutableStateOf(initialParent) }
    var isPicking by remember { mutableStateOf(false) }
    val settings = state.items
    val codes = state.codes()
    TextsForm(
        state, category?.name(codes) ?: if (initialParent == null) texts.newCategory else texts.newVariant, category?.id, settings.categories.map { it.id },
        category?.texts.orEmpty(), strings, isSame = parent == initialParent, refocus = isPicking, onClose = onClose,
        more = { CategoryField(settings, parent, codes, texts) { isPicking = true } }
    ) { id, changed -> state.saveItems(settings.with(ItemCategory(id, changed, parent))).also { if (it) onSaved(id) } }
    if (isPicking) CategoryDialog(settings, parent, codes, strings, texts, hidden = category?.id, onClose = { isPicking = false }) {
        parent = it
        isPicking = false
    }
}

@Composable
private fun GroupForm(state: NarrativeEditorState, group: ItemGroup?, strings: NarrativeStrings, texts: ItemStrings, onClose: () -> Unit) {
    var flags by remember { mutableStateOf(group?.flags.orEmpty()) }
    val settings = state.items
    TextsForm(
        state, group?.name(state.codes()) ?: texts.newGroup, group?.id, settings.groups.map { it.id }, group?.texts.orEmpty(), strings,
        isSame = flags == group?.flags.orEmpty(), isReady = flags.isNotEmpty(), onClose = onClose,
        more = { language ->
            FlagsField(state, flags, texts.groupFlagsHint, strings, texts) { flags = it }
            if (flags.isNotEmpty()) Members(ItemGroup("", flags = flags), state, state.itemTargets(language), texts)
        }
    ) { id, changed -> state.saveItems(settings.with(ItemGroup(id, changed, flags))) }
}

/**
 * Names and descriptions in all languages, and an id if the thing is new.
 *
 * @param id null for a new one
 * @param isSame nothing in [more] has changed, so Esc may close the form
 * @param isReady [more] allows to save
 */
@Composable
private fun TextsForm(
    state: NarrativeEditorState, title: String, id: String?, taken: List<String>, initial: Map<String, ItemText>, strings: NarrativeStrings,
    hasDescription: Boolean = true, isSame: Boolean = true, isReady: Boolean = true, refocus: Any? = null, onClose: () -> Unit,
    more: @Composable (language: String) -> Unit = {}, onSave: (id: String, texts: Map<String, ItemText>) -> Boolean
) {
    var draft by remember { mutableStateOf(initial) }
    var newId by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(state.language.code) }
    val text = draft[language] ?: ItemText()
    val hint = state.codes(language).mapNotNull { draft[it] }
    fun change(changed: ItemText) {
        draft = if (changed == ItemText()) draft - language else draft + (language to changed)
    }
    val isFree = id != null || NarrativeStore.isValidId(newId) && taken.none { it.equals(newId, ignoreCase = true) }
    Modal({ if (isSame && draft == initial && newId.isEmpty()) onClose() }, refocus) {
        Window(width = 680.dp) {
            Label(title, size = 17, bold = true)
            Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LanguageList(state.languages, language, { language = it.code }, Modifier.width(170.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
                    // A field of another language must not take over the cursor and the undo history.
                    key(language) {
                        InputField(
                            strings.parameterName, text.name, { change(text.copy(name = it)) }, focused = true,
                            placeholder = hint.firstOrNull { it.name.isNotBlank() }?.name.orEmpty()
                        )
                    }
                    InputField(strings.id, id ?: newId, { newId = it.trim() }, enabled = id == null)
                    if (id == null) Label(strings.idRule, color = if (newId.isEmpty() || isFree) EditorColors.muted else EditorColors.danger, size = 12)
                    if (hasDescription) key(language) {
                        InputField(
                            strings.description, text.description, { change(text.copy(description = it)) }, lines = 3,
                            placeholder = hint.firstOrNull { it.description.isNotBlank() }?.description.orEmpty()
                        )
                    }
                    more(language)
                }
            }
            state.errorText(strings)?.let { Label(it, color = EditorColors.danger) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(strings.save, { if (onSave(id ?: newId, draft)) onClose() }, primary = true, enabled = isFree && isReady)
                TextButton(strings.cancel, onClose)
            }
        }
    }
}
