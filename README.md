**English** | [Русский](#ru)

# KiT Engine

A library for tile-based 2D games built with Kotlin Multiplatform and Compose Canvas.
The engine code lives in `src/commonMain`. Desktop/JVM is currently the only configured target.
The Kotlin package is `com.witerius.kit.engine`, and the Gradle coordinates are `com.witerius:kit-engine:0.1.0-SNAPSHOT`.

## Getting started

Open KiT-Engine as a Gradle project. Use JDK 21 and the included Gradle Wrapper.
The first build needs access to the dependency repositories.

| Task | Windows PowerShell | Linux and macOS |
| --- | --- | --- |
| Build the library | `.\gradlew.bat desktopJar` | `./gradlew desktopJar` |
| Run the meadow demo | `.\gradlew.bat :sample:run` | `./gradlew :sample:run` |

The entry point is [Main.kt](sample/src/desktopMain/kotlin/Main.kt).
Control KiT the robot cat on a meadow with sandy shores and water.

- **WASD** — move. Diagonal movement keeps the same speed.
- **Q** — switch between the cat and the free camera. Press again to return the camera to KiT.
- **Left click** — walk to that point.
- **Mouse wheel** — zoom from 0.5× to 2×. **Esc** — exit.
- **Right click on a cat** — walk up and talk. **On an item** — walk up and take it. Whatever you can click lights up under the pointer.
- **The button in the bottom-right corner** — switch between KiT's bodies: the classic one and the humanoid one.
- **Narrative editor** — opens the [editor](#narrative-editor). The demo keeps its cards in `sample/narrative`, which is not in Git. **Back** returns to the meadow.
  **Settings → World** changes its [biomes](#ready-biomes), and the meadow shows the changes right after **Back**.
- At the first start the demo makes an example story in `sample/narrative`: Kolobok the round cat has lost his ball of yarn, and KiT has to bring it.
  It is ordinary data of the editor, so open the tab, change the cards or delete them. A deleted story does not come back.
  The progress is not saved: every start of the demo begins the story anew.
- If `sample/narrative` already has cards, they stay as they are and there is no example. To see it, run the demo with an empty folder, relative to the root of the repository: `.\gradlew.bat :sample:run -Pnarrative=build/example`
- The demo runs full screen. The top-left corner shows the control mode, keys and FPS.

[KitArt.kt](src/commonMain/kotlin/com/witerius/kit/engine/mascot/KitArt.kt) draws the cat with curves and gradients.
At rest the cat sits and the engine caches the frame. To walk, it stands up on four paws, see [below](#four-legged-characters).
All tiles are walkable, including water, until you close a biome in the editor. To add your own character, implement CharacterArt,
create a subclass of BaseCharacter and return the art from artOf.

### Sprite sheet characters

BaseCharacter faces one of eight directions. [AtlasArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/characters/AtlasArt.kt)
draws them from sprite sheets with a row of square cells per view and a column per frame.
A missing right view is the mirrored left one, so five rows cover all eight directions.

```kotlin
val views = listOf(DOWN, TOP, LEFT, DOWN_LEFT, TOP_LEFT)
val hero = AtlasArt(
    mapOf(
        CharacterAnimation.IDLE to AtlasClip(idleImage, views, frameCount = 8, framesPerSecond = 6f),
        CharacterAnimation.WALK to AtlasClip(walkImage, views, frameCount = 8, framesPerSecond = 12f)
    )
)

// In the game field
override fun animationProgressOf(character: CharacterInt) = hero.progressAt(animationOf(character), seconds)
```

Leave at least one transparent pixel around the cells. Clips made from an image keep that image in memory.
For many characters pass a loader instead. The engine calls it in the background when the character is on screen.

```kotlin
AtlasClip(cellSize = 256, views, frameCount = 8, framesPerSecond = 12f) { decodeFile("walk.png") }
vectorArt.toAtlasClip(CharacterAnimation.WALK, views, frameCount = 8, framesPerSecond = 12f)
```

### Characters with a skeleton

A character does not need a picture for every frame. [HumanoidArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/HumanoidArt.kt)
takes separate vector parts and moves them itself: breathing, walking, eight directions, the order of the parts.
Draw one arm and one leg, the left ones in the front view. The right ones are mirrored.

```kotlin
class RobotArt : HumanoidArt(HumanoidSkeleton(shoulder = Offset(180f, 170f), hand = Offset(150f, 300f))) {
    private val foot = VectorDrawing { path("M184 424L218 427L222 469L158 469Z", fill = brass, line = ink, width = 3f) }

    override fun KitDrawScope.drawLeg(pose: HumanoidPose, side: HumanoidPose.Side) {
        stretched(from = drawnHip, to = drawnKnee, side.hip, side.knee) { draw(thigh) }
        stretched(from = drawnKnee, to = drawnAnkle, side.knee, side.ankle) { draw(shin) }
        pinned(from = drawnAnkle, to = side.ankle, side.footRotation, side.footFlip) { draw(foot) }
    }
    // drawArm, drawTorso, drawHead and, if needed, drawBack and drawGround for a shadow
}

val robot = RobotArt().toAtlasArt()
```

- `stretched` attaches a part to a bone, `pinned` to a single joint. The first points are where the joints are in the drawing.
- HumanoidSkeleton sets the proportions, HumanoidMotion the strength of the stride, arm swing and breathing.
  The movement scales with the length of the arms and legs.
- `pose.isBack`, `pose.isProfile` and `pose.turn` tell which side of the body and head to draw.
- `toAtlasArt` prepares the frames in the background, so a crowd costs as much as one made of files.
- `preload` on the finished art loads it before the character appears. Otherwise it is missing for the first few frames.

[HumanoidKitArt.kt](sample/src/desktopMain/kotlin/HumanoidKitArt.kt) is a complete example: KiT with a two-legged body.
The bodies in the demo are listed in `KIT_CATS` in [KitCat.kt](sample/src/desktopMain/kotlin/KitCat.kt). A new entry there appears
under the button by itself. It takes any CharacterArt, so it does not need this skeleton.

### Four-legged characters

[QuadrupedArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/QuadrupedArt.kt) does the same for four legs.
KitArt is a complete example. Draw the body, the head, a leg and, if needed, a tail and a shadow.

- QuadrupedSkeleton gives every joint as a place on the body: `forward`, `up` and `out`. All eight views are computed from it.
- QuadrupedMotion sets the stride, the time a paw stays on the ground and the height of the step.
- `cyclesPerSecond(speed, scale)` is the pace at which the paws do not slide. Use it to count the phase of the walk.
- `pose.walk` goes from 0 at rest to 1 in a walk. KitArt uses it to move from the sitting pose to the four paws.
- For a heavy animal set `hindDelay = 0.25` and `contact` above 0.6: the paws land one by one instead of in pairs.
- If the stance is drawn separately for every view, move the drawn joints by `leg.pawMove`, `leg.kneeMove` and `pose.shift`.
  `headLayer` puts the head behind the body or under the near legs.

A smooth start and stop needs the weight of the animation. AnimationController counts it together with the phase:

```kotlin
private val animation = AnimationController()

// In update
animation.update(art, player.isMoving, deltaTime) { animation, seconds -> /* phase from 0 to 1 */ }

override fun animationOf(character: CharacterInt) = animation.animation
override fun animationProgressOf(character: CharacterInt) = animation.progress
override fun animationWeightOf(character: CharacterInt) = animation.weight
```

The character moves at once and stands up on the way. Any CharacterArt can have such a change: set `transitionSeconds`
and implement `drawTransition`. Art prepared by `toAtlasArt` switches at once.

### Characters of any shape

[BodyArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/BodyArt.kt) is for everyone else: snakes, insects, birds, a ball.
The body is a list of segments, as many as needed. Each may have up to four legs, arms, wings, tails and heads, or none.

```kotlin
class BeetleArt : BodyArt(
    BodySkeleton(
        List(3) { i ->
            BodySegment(
                BodyPoint(forward = 78f - 78f * i, up = 92f),
                legs = BodyPart(BodyPoint(0f, 86f, 30f), BodyPoint(6f, 84f, 74f), BodyPoint(0f, 0f, 88f)).pair(),
                heads = if (i == 0) listOf(BodyPart(BodyPoint(48f, 142f))) else emptyList()
            )
        }
    ),
    Locomotion.Walk(stride = 84f)
) {
    override fun KitDrawScope.drawSegment(pose: BodyPose, segment: BodyPose.Segment) = drawCircle(brown, 54f, segment.center)
    override fun KitDrawScope.drawHead(pose: BodyPose, head: BodyPose.Part) = drawCircle(brown, 58f, head.tip)
    override fun KitDrawScope.drawLeg(pose: BodyPose, leg: BodyPose.Part) =
        leg.points.zipWithNext().forEach { (from, to) -> stretched(drawnTop, drawnEnd, from, to) { draw(shin) } }
}

val beetle = BeetleArt().toAtlas(speed = 2f, scale = 2.2f)
```

- Joints are places on the body: `forward` and `out` from the middle of the segment, `up` from the ground. `pair()` adds the other side.
- The parts do not tell how a character moves, so choose a [Locomotion](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/Locomotion.kt): `Walk`, `Crawl`, `Fly`, `Jump`, `Vault` or `Roll`.
- `Vault` is a leap over planted legs, like on crutches, also backward. The body stands and flies in turns, so the character moves
  itself by `wayAt` and reports `isBusy` until the leap is over.
- The engine computes the eight views, draws the pieces from the farthest to the nearest one and swings the parts.
- `toAtlas` picks the pace at which the character does not slide. A fifth leg on a segment or a walk without legs is an error.
- `pose.offset` and `pose.nearness` place eyes and spots on a round body and tell whether they are visible.
- For a long low body set `tilt = 0.6f`, otherwise it looks squeezed from the front.
- If every view has its own drawn stance, add `part.moves` and `segment.move` to the drawn joints instead of using `points`.
- `layerOf` changes the drawing order, for example to keep wings under the body.

One art has one way to move. A bird that walks and flies needs two arts with the same skeleton.
[SegmentedKitArt.kt](sample/src/desktopMain/kotlin/SegmentedKitArt.kt) has five examples for the demo.

### Characters drawn by hand

[DrawnBodyArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/DrawnBodyArt.kt) is a ready BodyArt for a character with its own
vector picture in each of five views. Without it every such character repeats the same code that attaches pieces to joints,
keeps their order and mirrors the right views. With it a character is only data: `DrawnView` lists the pieces with their joints
and layers, and the skeleton moves them. At rest the picture stays as drawn. It does not support `Roll`.

[character-rules-for-gpt.md](docs/character-rules-for-gpt.md) (in Russian) is a prompt for ChatGPT that asks for characters in
this form: vector pieces, joints, motion numbers and Kotlin instead of PNG frames. Attach it to the chat as a file and describe
the character. Packages, palette and registration in it belong to The Willbearer, so change them for another game.
Update it when the skeleton or Locomotion changes.

### Graphics memory

[SpriteCache](src/commonMain/kotlin/com/witerius/kit/engine/rendering/SpriteCache.kt) holds character graphics
within a limit, 256 MB by default. Change it before the field opens: `SpriteCache.shared.limitBytes = 512L * 1024 * 1024`.

- Frames are prepared at the scale needed now: an 80-pixel sprite uses 128-pixel cells, a 160-pixel one uses 256.
- Vector art loads view by view, so a lone character takes the space of one view, not of all five.
- Clips unseen for the longest time are dropped first. Visible ones are never dropped.
- If everything visible does not fit, the largest cells are halved until it does. These sprites look softer.
  Pass `keepSharp = true` to AtlasArt for the player. `monitor.spritesReduced` shows when this happens.
- All characters share a few textures, so a crowd of different characters takes a few draw calls.
  This holds up to a limit of about 1.1 GB. Be careful with such limits though: at 1 GB the driver of a GTX 1060
  sometimes failed while sprites were loading, at 512 MB it did not.
- New frames take a moment to prepare. Override `preparedArts` in your field to keep a small still picture of each
  listed character in memory, 320 KB each, and show it meanwhile. Otherwise a new character is invisible at first.
- On desktop drawn frames can stay on disk between launches: `SpriteCache.shared.store = FileSheetStore(folder)`.
  Then they are ready several times sooner. Give every art a unique name with `named("wasp")`, others are not saved.
  The folder takes up to 512 MB. After any change of the code all frames are drawn again.
- The limit covers RAM. The GPU keeps its own copy of what is drawn, up to about the same size.
- With a limit above 256 MB also give the GPU more room before the window opens, or the frame rate will collapse:
  `System.setProperty("skiko.gpu.resourceCacheLimit", "1G")`. Set it to about twice the limit.

### Narrative editor

[NarrativeEditor](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeEditor.kt) is a board of linked cards for the story, construction, upgrades and anything else.
It is a tool for debug builds. The data stays in the game project:

```kotlin
NarrativeEditor(File("src/commonMain/composeResources/files/narrative"), onBack = ::returnToMenu)
```

- Any number of tabs. If there are more than six, they are in a list under the button **Tabs**. Each one has its own start card, and any other card can be a separate starting point.
- Every card has a condition, which tells the developer in words what starts it, and an event id for the code, such as `action:npc-unical:find:artifact:need-react`.
  The id is built from buttons and from ids of characters, items and locations. The parts are joined with colons, so a part cannot contain one.
  The set of buttons is yours to change. Ids that are already on cards do not change with it. Several cards may have the same id, and the editor shows them.
- A card is a dialogue, an action or an event. It holds a narration and a line of a character, both optional, answers, characters, items and locations. An action also has the text of the task for the player.
- A link starts from the plus of a card or of one of its answers, so every answer can lead to its own cards.
- Every tab and every card has a folder of its own:

```
graph.json                          names of the tabs
catalog.json                        characters, items and locations
languages.json                      languages of the game
events.json                         buttons for event ids
relations.json                      what characters may feel for the main character
items.json                          categories, properties, groups of users and rules of items
map-items.json                      items that lie on the map
tabs/<tab name>/tab.json            places of the cards and links
tabs/<tab name>/cards/<title>_<id>/
    card.json                       everything common to all languages
    <title>_<id>_en.json            texts in English
    <title>_<id>_ru.json            texts in Russian
```

- Names of tabs are unique and become folders, so the characters that Windows forbids in names are not allowed.
  A card has one title for all languages. Renaming a tab or a card renames its folder and files.
- If a file is missing, the editor creates it anew. A lost card comes back without texts but with the same id, so its links stay.
- `languages.json` keeps the languages the game is translated to. The list is in the top-right corner, and the plus under it adds one: search by name, then choose a code.
  The form of a card has the same list on the left: pick a language, fill in its texts, pick the next one. The title, ids, links and pictures are common.
  A text that is not translated yet is shown faded in another language.
  Deleting a language hides its texts and keeps them in the files, so they return with the language. At least one language stays.
  In the game, `inLanguage(code)` gives a card in one language.
- Data in older formats is moved to these folders when the editor opens. Texts without a language get Russian if they have Cyrillic letters, and English otherwise.
- Every change is saved at once. Damaged files are reported and never overwritten.
- **Copy a chain** in the bottom-left corner turns on a frame: draw it around the cards. Paste them with a right click on the board or with Ctrl+V, in any tab.
  Copies get new ids and keep texts in all languages and the links between them. Links to other cards are not copied.
  Starts lose their event ids, because otherwise one event would open both chains. Give them new ones.
- Only visible chunks of the board are drawn. `NarrativeStore` reads the same data in the game.
- A character, an item or a location has a sprite, and a location may have a screenshot instead. Type the path or pick the file, and the preview shows it.
  Without "Use for all localizations" the current language gets a picture of its own.
  Paths start from the folder `pictures`. A picture from elsewhere is copied when you save: `characters/<name>_<id>/character_<name>_<id>.png`, and the same for `items` and `locations`.
  The copy is deleted when you replace the picture or delete the entry. Originals and other files of the game are never touched.
- Lists of characters, items and locations have a search by name in any language and by id.
- A character can be marked as a **unique NPC**, the only one in the world. The mark is `isUnique` in `catalog.json`, and what follows from it is up to the game. It does not change the id.
- A card has one character, who says the line. When somebody else answers, that is the next card.
- **Settings** hold the attitude of characters to the main character: a list of parameters such as trust or fear, with limits and a value to start from. The example can be changed, deleted or turned off.
  The languages are on the left, as in the form of a card: every parameter has a name in each of them.
- An answer whose next cards may all fail their conditions is marked on the board. Add a card with "Open if the others did not fit" there, or the dialogue stops.
  Every character has values of its own. An answer has effects on the character of the card, such as "respect -10", and a card may open only if a value is within limits.
- A card and every answer may give items to the player or take them: "-1" takes one. The runner reports it as [NarrativeItemChange](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeRunner.kt) right before the step of the card,
  and the game changes the inventory. Resetting a card takes these items back.
- The labels of the editor are in the language of the system. If your game has a language setting, pass the selected code, and the editor follows it.
  There are labels in English and Russian, all other languages get English.

```kotlin
NarrativeEditor(
    folder = File("src/commonMain/composeResources/files/narrative"),
    onBack = ::returnToMenu,
    language = settings.languageCode,
    pictures = File("src/commonMain/composeResources")
)
```

What the game draws with code can be a picture too, without any file. Pass the list of [NarrativeArt](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeArt.kt),
and the button **From the game** appears next to the path. The narrative keeps `art:RHINO`, and `NarrativeArt.idOf(picture)` gives the id back in the game.

```kotlin
NarrativeEditor(
    folder = File("src/commonMain/composeResources/files/narrative"),
    onBack = ::returnToMenu,
    arts = listOf(
        NarrativeArt("RHINO", "Rhinoceros beetle", RhinoArt()),
        NarrativeArt("KEY", "Key") { drawCircle(Color.Yellow) }
    )
)
```

Events that the code sends about its characters can be picked too, so nobody has to build their ids. Pass the list of
[NarrativeGameEvent](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeEvents.kt), and the form of a card gets the button **Pick an event**:

```kotlin
NarrativeEditor(folder, onBack, events = listOf(NarrativeGameEvent("event:player:meet:rhino", characterId = "rhino", name = "The player came up")))
```

The button **Items** opens the editor of items. An item has a category, a description, any properties, and rules who can use it:

- Categories are a tree of any depth. Consumables, parts and quest items are there from the start, and they can be renamed or deleted.
  Deleting a category deletes its variants, and its items move one level up.
- Properties are added with the plus: first what it is, such as weight, then the value of the item. An item is single-use or reusable.
- Rules take certain characters, objects and buildings, or groups of them. If nobody is allowed by name or group, everybody is.
  A ban is stronger than a permission, and a rule about a certain character is stronger than a rule about a group.
- A group is everybody and everything with all of its flags. The flags come from the code, from the interface
  [Flagged](src/commonMain/kotlin/com/witerius/kit/engine/entities/Flagged.kt). Characters, items, buildings, devices and objects can all implement it.

Pass everybody in the game to the editor, and it shows who is in a group and who can use an item. Without them it says that the users are unknown:

```kotlin
class Bee : BaseCharacter(...), Flagged {
    override val entityId = "npc-bee"
    override val flags = setOf(Flags.NPC, Flags.CREATURE, "flying")
}

NarrativeEditor(folder, onBack, items = ItemTools(targets = listOf(ItemTarget("npc-bee", "Bee", setOf(Flags.NPC, Flags.CREATURE, "flying")))))

val items = NarrativeStore(files).loadItems() ?: ItemSettings.Standard
items.canUse("tea", bee)
items.details("tea").number("weight")
items.isIn("tea", "consumable")         // in this category or in any of its variants
```

[NarrativeRunner](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeRunner.kt) plays the cards in the game:

```kotlin
val project = NarrativeStore(files).load()!!
val runner = NarrativeRunner(project, savedRecords) { record -> save(record) }

runner.emit("event:player:meet:npc-unical_sharokid")
runner.current?.data?.inLanguage("en")  // show it, then runner.choose(outcomeId)
runner.tasks                            // what the player has to do
```

- An event opens starts with its id that are not passed yet, and cards with its id that a passed card leads to. A linked card without an event id opens at once. So starts, tasks and cards that have to wait need an id, the others do not.
- A card with an event id can be marked as repeatable ("Can open again"). Its event opens it every time once the story has come to it, but only if the event opens no ordinary card. Of several ones, the one the story came to last opens.
- A start can tell meetings apart ("Tell meetings apart"). The editor adds a card for the first time its event happens and another one for all the next times, and a certain number may have a card of its own. A numbered card opens along with other cards of the same event, and the usual next one gives way to them.
- `runner.count(eventId)` is how many times the event has happened. Counts come as records too, and only the last one of every event has to be saved.
- A linked card of the type "action" is a task until its event happens.
- The saved steps are enough to restore everything. In BaseGameField, override `isPaused` to stop the world behind a dialogue and `onKey` for its keys.
- `runner.relation("npc-unical_sharokid", "trust")` reads the attitude of a character, `runner.changeRelation(...)` changes it from the code. Changes are saved as records, in one order with the steps.

[MapItems](src/commonMain/kotlin/com/witerius/kit/engine/items/MapItems.kt) are items that lie on the map until the player takes them.
With `hasMap` the form of an item in the editor gets its places: coordinates, an amount and whether it is hidden, for example in a heap.

```kotlin
NarrativeEditor(folder, onBack, items = ItemTools(hasMap = true))

val lying = MapItems(NarrativeStore(files).loadMapItems(), runner)
lying.takeNear(player.position)                                         // call it every frame
lying.near(player.position, 1.5f, isHidden = true).forEach(lying::take) // the player searches a heap
lying.sceneryIn(viewport) { id -> sprites[id] }            // make them once with itemSprite(picture)
```

- Every item is taken once. The runner reports it as an ordinary `NarrativeItemChange`, so the game saves it along with the rest, and then sends `event:player:find:<item id>`.
- A card that waits for this event opens at once if the player has found the item before and still has it.
- A reset of such a card in the editor puts the item back on the map.

`NarrativeStore.startWith { NarrativeExample(...) }` gives a new author a ready story. It writes only to a folder without a narrative, so call it at every start. See [StoryExample.kt](sample/src/desktopMain/kotlin/StoryExample.kt).

### Ready biomes

The package [world.meadow](src/commonMain/kotlin/com/witerius/kit/engine/world/meadow) has the land where KiT walks: a meadow, a lake, a sandy shore and lush grass.
Any game can take it as it is, and its author can change the biomes and the map of the planet in the editor:

```kotlin
NarrativeEditor(folder, onBack, world = meadowWorldTools("en"))

val settings = NarrativeStore(NarrativeFolder(folder)).openWorld(MeadowWorld.standard)
val land = MeadowLand(settings)
```

- In the field, `drawGround` calls `drawMeadow(land, viewport)`, and `sceneryIn` returns `land.thingsIn(viewport)`.
- In the world, `groundFor` returns `land.groundFor(...)`, and `land.keepOut(...)` after every step keeps a character out of closed biomes and stones.
- The camera takes `settings.view.projection`.
- Biomes consist of water, sand, two kinds of grass, flowers, tall grass, bushes and stones. The last three are only in the editor until the author adds them.
- At the first start `openWorld` makes a seed from the current time and saves it to `seed.json` next to the narrative. What grows where and how borders wind depends on it, so later the world is the same. A button in **Settings → World** makes a new one. Put `seed.json` into the built game along with the narrative: a game that cannot write the file and does not have it uses 0.
- To use pictures of your own, pass your own `WorldTools` to the editor.
- `meadowArts("en")` gives the things of the meadow as pictures for items and locations.

### Interface of the game

The package [hud](src/commonMain/kotlin/com/witerius/kit/engine/hud) has a minimap, a map of the planet, an inventory, a journal of tasks and events, and a list of tasks that stays on the screen.
They work in any game and look plain until a theme changes them.

```kotlin
class MyField(world: MyWorld, hud: HudSettings) : BaseGameField<MyWorld>(world) {
    private val parts = HudState(world, hud, mySkins::themeOf, isMapAllowed = { !controls.modes.isCameraFree })

    override val isPaused get() = parts.window != null

    override fun onKey(event: KeyEvent): Boolean {
        if (event.key != Key.I) return false
        if (event.type == KeyEventType.KeyUp) parts.toggle(HudWindow.INVENTORY)
        return true
    }

    @Composable
    override fun BoxScope.Hud() = Hud(parts)
}
```

- The maps need a world that implements `MapSource`, and the map of the planet needs its extension `PlanetSource` with `side`. Both hide what is in the fog of war. `forEachCharacterIn` says who is unique: such characters get a color of their own on both maps and stay visible inside a group. The color comes from `HudColors.unique`, and the author can choose another one in the editor, it is `uniqueColor` in `hud.json`.
- The game puts items into `parts.inventory.items` and its tabs into `parts.inventory.sections`. `ItemSettings.inventoryItem(...)` and `inventorySections(codes)` make them from the editor of items.
- `parts.journal` has `tasks`, `done` and `events`. The tasks are also the ones on the screen.
- `parts.notices.show(HudNotice("Lumberjack", changes = listOf(HudChange("Trust", 10))))` shows a message for a few seconds. Several ones stand one under another.
- Texts are in `parts.strings`. `HudStrings.of(code)` knows English and Russian, and for other languages a game makes its own `HudStrings`.

#### How to change the look

Extend [HudTheme](src/commonMain/kotlin/com/witerius/kit/engine/hud/HudTheme.kt) and override only what has to look different. Everything else stays plain, in your colors.

```kotlin
object WoodenTheme : HudTheme() {
    // Colors alone are often enough.
    override val colors = HudColors(background = Color(0xFF3B2716), cell = Color(0xFF54391F), accent = Color(0xFFE8B04A))

    // A frame of your own around every window.
    override val windowPadding = 28.dp

    @Composable
    override fun Window(title: String, strings: HudStrings, onClose: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) =
        Column(modifier.woodenFrame().padding(windowPadding), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                BasicText(title, Modifier.weight(1f), titleStyle.copy(colors.title))
                CloseButton(strings, onClose)
            }
            content()
        }
}
```

| Override | What changes |
| --- | --- |
| `colors`, `titleStyle`, `textStyle` | colors and fonts everywhere |
| `Window`, `windowPadding`, `CloseButton` | the frame of the map, the inventory and the journal |
| `Tabs`, `Tab` | tabs of the inventory and the journal, buttons of an item |
| `Cell`, `ItemDetails` | a cell of the inventory and what is written about the selected item |
| `Entry`, `TaskList` | a record of the journal and the tasks on the screen |
| `Notice` | a message that appears for a few seconds. `NoticeContent` is a ready piece for it |
| `Minimap`, `WorldMap`, `Inventory`, `Journal` | the whole part. `MinimapView`, `WorldMapView` and `InventoryGrid` are ready pieces for it |

`Window` gets its full size in `modifier`. For the inventory the size comes from the cells and `windowPadding`, so put exactly this padding inside. Buttons of your own need `Modifier.focusProperties { canFocus = false }`, otherwise the field stops getting keys after a click.

[CatTheme.kt](sample/src/desktopMain/kotlin/CatTheme.kt) is a complete example: round frames with cat ears for the demo. Choose it in **Narrative editor → Settings**.

#### Skins and the editor

A skin is a theme with an id and a name. Pass all skins to the narrative editor, and its settings get pages for every part of the interface: the skin, the place, the sizes, the number of cells, the sections of the inventory and the pages of the journal.

```kotlin
val mySkins = listOf(HudSkin("wood", "Wooden", WoodenTheme), HudSkin(HudSkin.PLAIN, "Plain", HudTheme()))

NarrativeEditor(folder, onBack, hud = HudTools(standard = HudSettings(), skins = mySkins, map = previewWorld))

val hud = NarrativeStore(files).loadHud() ?: HudSettings()
```

- The choice is saved to `hud.json` by the id of the skin, so do not change ids. If there is no such skin any more, the first one of the list is used.
- Every part has a skin of its own, so a wooden inventory can go with a plain minimap.

### Your own game field

[BaseGameField](src/commonMain/kotlin/com/witerius/kit/engine/core/BaseGameField.kt) owns the game loop, input, camera
and drawing order. Subclass it, create it with `remember` and show it with `field.Content(onBack)`.

- Required: the world, `cellSize`, `drawGround`, `charactersIn`, `artOf`, `update`.
- Optional: `groundOffsetOf`, `drawUnderCharacters`, `simplifyBelow`, `cacheTerrain`, `animationOf`, `animationProgressOf`, `spriteCache`, `onPrimaryClick`, `actionsFor`, `onSecondaryClick`, `Hud`.
- A right click on a character or a thing from `sceneryIn` leads the player to it and does the first of its `actionsFor`, for example a talk. By default there are none.
- Whatever has actions gets an outline under the pointer. `highlightColor` changes its color, and `highlightedAt` may choose something else, for example the owner of an open menu.
- `Scenery.subject` tells `actionsFor` what the picture shows. `MapItems` puts the `MapItem` there.
- Give panels of `Hud` the modifier `blocksField()`, otherwise clicks on them go to the field.
- A left click sends the player to that point. To make it walk around something, override `groundFor` in your world:
  it returns the cost of every tile, and `PathGround.IMPASSABLE` closes one. Only paths follow it, the WASD keys do not.
  `PathWalker` leads any other character the same way.
- `field.keyBindings = KeyBindings(up = Key.DirectionUp)` changes the movement keys and the key of the free camera, also during the game.
  After a menu over the field closes, call `field.requestFocus()` so that it gets the keys again.
- `field.controls.modes = ControlModes.CHARACTER` leaves only the character, and `STRATEGY` only the free camera. The key that switches them is then free for the game.
- For a fog of war return `FogOfWar(side, sight)` from `fog` of your world, where `side` is the length of the closed world in tiles.
  The field lifts it around the player and hides characters out of sight. `toBytes()` and `restore()` are for saves.
- Allied units and buildings lift the fog too if they implement `FogRevealer` and the world returns them from `revealers`:

  ```kotlin
  class Watchtower(override val position: WorldPosition) : FogRevealer {
      override val revealsAs = FogRevealer.Kind.BUILDING // ALLY for a unit, HERO for one who always does it, null for nobody at the moment
  }

  class MyWorld : GameWorld {
      private val towers = mutableListOf<Watchtower>()
      override val revealers: List<FogRevealer> get() = towers
      override val fog = FogOfWar(side, settings) // FogSettings from the editor turn allies and buildings on and off
  }
  ```

- `fog.isVisible(position)` and `fog.isExplored(position)` answer questions, and `FogPainter` draws the same fog over your own maps.
- The author sets up both in the editor: pass `play = PlaySettings()` to `NarrativeEditor` and read them with `NarrativeStore.loadPlay()`.
- Levels of difficulty are set up on the page of the world: pass `difficulty = DifficultySettings()` along with `world` and read them with `NarrativeStore.loadDifficulty()`. The engine only keeps the list. `level(chosen)` turns the choice of the player into a level, and what the level does is up to the game.

The look of the ground is a setting of the camera. The world itself stays a square grid, so the logic does not change:

```kotlin
GameCamera()                          // squares seen straight from above
GameCamera(Projection(squash = .6f))  // squares lowered into rectangles
GameCamera(Projection.ISOMETRIC)      // diamonds 2:1, the same as Projection(turn = 1, squash = .5f)
```

- `turn` counts eighths of a full turn, `squash` is the height of the ground on the screen. Both can be changed during the game.
- Clicks, WASD, visible views of characters and steps of vector art follow the projection. `drawGround` still draws plain squares.
- Order characters with `sortedByDepth { viewport.projection.depthOf(x, y) }` and find them with `SpatialGrid.forEachIn(viewport)`.
- Override `groundOffsetOf` so that characters stand on their positions with their feet.
- Isometric tiles are half as high, so twice as many characters fit on the screen. For huge crowds set `simplifyBelow`:
  characters smaller than that are drawn as soft still pictures.
- Move a crowd with `SpatialGrid.updateAll` and pick the visible ones with `SpatialGrid.mapIn`: with thousands of characters
  they use several processor cores, and so do `CollisionSystem` and `sortedByDepth`. Small crowds stay on one thread.
  A character moved this way must change only itself.

The engine updates `world.camera` itself, so do not call `camera.update` in your `update`.
[MeadowField.kt](sample/src/desktopMain/kotlin/MeadowField.kt) is a complete example.

## Using the engine through a Composite Build

Place the KiT-Engine and the-willbearer directories side by side. Each has its own .git.
In the game's root settings.gradle.kts, keep the other modules and replace the :engine include.

```kotlin
include(":shared")
includeBuild("../KiT-Engine")
```

In shared/build.gradle.kts, replace the project(":engine") dependency inside commonMain.dependencies.

```kotlin
implementation("com.witerius:kit-engine:0.1.0-SNAPSHOT")
```

Replace the import prefix `kz.witerius.thewillbearer.engine` with `com.witerius.kit.engine`.
Sync Gradle. Because group and rootProject.name match, Gradle can use the local sources.
Publishing to Maven is not required. For reproducible builds, pin the engine commit
in the game project or CI. The version in the dependency string does not switch the Git branch.

### The Willbearer migration of December 27, 2026

The bundle includes willbearer.patch next to the engine folder. It makes the replacements described above.
Save your changes in Git first. From the game's root, run in PowerShell

```powershell
git apply --check ../willbearer.patch
git apply ../willbearer.patch
.\gradlew.bat :shared:compileKotlinDesktop
```

If the patch check fails, make the replacements manually. The patch keeps the old engine directory.
Compare it with the library and carry over any newer changes before deleting the directory.

## Roadmap

### 0.1 · Implemented

- [x] Game loop with a time step limit and an FPS counter.
- [x] Camera with smoothing, free movement and zoom.
- [x] Viewport, coordinate conversion, visible tile traversal and the ValueNoise generator.
- [x] Keyboard input, control mode switching, basic character movement.
- [x] Vector rendering, idle frame cache, structures for sprite sets.
- [x] Descriptions of mass, height, walkability and movement types.
- [x] Eight facing directions and sprite sheets with mirrored views.
- [x] Sprite cache with a memory limit.
- [x] Skeleton with idle and walk for two-legged vector characters.
- [x] Skeleton for four-legged vector characters with a smooth start and stop.
- [x] Skeleton of segments for characters of any shape: walking, crawling, flying, jumping, rolling.
- [x] Collisions: characters softly push each other apart, flyers pass over walkers.
- [x] Tile pathfinding: the player walks to a left click around obstacles and other characters.
- [x] Closed land: every biome and every thing on the map tells who can walk, swim, fly or dig through it.
- [x] Ready biomes of the demo, which the editor can change.
- [x] Narrative editor with tabs, linked cards and JSON files.
- [x] Standalone Gradle build and a Desktop sample.

### Next tasks

- [ ] A shared idle/walk animation controller.
- [ ] Object selection and a command queue.

### Further development

- [ ] Chunks and a spatial index for large maps.
- [ ] Rendering profiling with 1, 10, 100 and 1000 characters.
- [ ] Public API stabilization and versioned library releases.

The roadmap is tentative. The empty CommandManager class
is kept from the original project as a stub.

## Terms of use and splash screen

**KiT Engine is not open source.** The source code is available to view, but the terms of its use are restricted.

The engine is provided under the [KiT Engine License 1.0](LICENSE). It applies to versions that contain its text without a draft mark. The main terms are as follows.

| Allowed free of charge | Not allowed without written permission |
| --- | --- |
| Create and sell games and applications, including closed-source ones | Remove or shorten the "Powered by KiT Engine" splash screen in public builds |
| Modify the engine for your own products without disclosing the changes | Publish, sell or transfer the engine itself or its modified versions |
| Publish your own game code without the engine's source code | Use KiT the cat as your own logo or commercial character |

The table is a short summary. The binding terms and exceptions are set out in [LICENSE](LICENSE).

Short code examples from the author's blog posts may be freely copied and used without the splash screen, except for the KiT artwork and the code that draws it. Other code fragments from the blog, articles and videos are governed by the same license unless other terms are stated next to them.

GitHub's terms allow users to view a public repository and fork it within GitHub. A fork does not give the right to publish modified versions or distribute the engine elsewhere. Pull requests with third-party code are not accepted for now because the terms for transferring rights in such code have not been defined. Please use Issues for bug reports and suggestions.

The vector cat is available through com.witerius.kit.engine.mascot.KitArt. The demo uses [KitStartup](src/commonMain/kotlin/com/witerius/kit/engine/branding/KitSplashScreen.kt). See the [branding rules](BRANDING.md). The game patch changes only the dependency and imports. Add KitStartup to the root of the game window separately.

---

<a id="ru"></a>

[English](#kit-engine) | **Русский**

# KiT Engine

Библиотека для клеточных 2D-игр на Kotlin Multiplatform и Compose Canvas.
Код движка живёт в `src/commonMain`. Сейчас настроена одна цель — Desktop/JVM.
Пакет Kotlin — `com.witerius.kit.engine`, координаты Gradle — `com.witerius:kit-engine:0.1.0-SNAPSHOT`.

## Запуск

Откройте KiT-Engine как проект Gradle. Используйте JDK 21 и встроенный Gradle Wrapper.
При первой сборке нужен доступ к репозиториям зависимостей.

| Задача | Windows PowerShell | Linux и macOS |
| --- | --- | --- |
| Собрать библиотеку | `.\gradlew.bat desktopJar` | `./gradlew desktopJar` |
| Запустить поле | `.\gradlew.bat :sample:run` | `./gradlew :sample:run` |

Точка входа — [Main.kt](sample/src/desktopMain/kotlin/Main.kt).
На лугу с песчаными берегами и водой управляйте робокотом KiT.

- **WASD** — движение. Диагональ сохраняет скорость.
- **Левая кнопка мыши** — идти в эту точку.
- **Q** — переключение между котом и свободной камерой. Повторное нажатие возвращает камеру к KiT.
- **Колесо** — масштаб от 0,5× до 2×. **Esc** — выход.
- **Правая кнопка мыши по коту** — подойти и поговорить. **По предмету** — подойти и поднять. Всё, по чему можно щёлкнуть, подсвечивается под курсором.
- **Кнопка в правом нижнем углу** — смена тела KiT: обычное или гуманоидное.
- **Narrative editor** — открывает [редактор нарратива](#редактор-нарратива). Карточки демо лежат в `sample/narrative` и не попадают в Git. Кнопка «Назад» возвращает на луг.
  В **Настройки → Мир** меняются [биомы](#готовые-биомы), и луг показывает изменения сразу после «Назад».
- При первом запуске демо создаёт в `sample/narrative` пример истории: круглый кот Колобок потерял клубок, и KiT должен его принести.
  Это обычные данные редактора: откройте вкладку, меняйте карточки или удаляйте их. Удалённая история не возвращается.
  Прохождение не сохраняется: с каждым запуском демо история начинается заново.
- Если в `sample/narrative` уже есть карточки, они остаются как были, а пример не создаётся. Чтобы его увидеть, запустите демо с пустой папкой, путь считается от корня репозитория: `.\gradlew.bat :sample:run -Pnarrative=build/example`
- Демо открывается на весь экран. В левом верхнем углу видны режим управления, клавиши и FPS.

[KitArt.kt](src/commonMain/kotlin/com/witerius/kit/engine/mascot/KitArt.kt) рисует кота кривыми и градиентами.
В покое кот сидит, и движок кэширует кадр. Для ходьбы он встаёт на четыре лапы, см. [ниже](#четвероногие-персонажи).
Все клетки проходимы, включая воду, пока вы не закроете биом в редакторе. Для своего персонажа реализуйте CharacterArt,
создайте наследника BaseCharacter и верните рисунок из artOf.

### Персонажи из атласов

BaseCharacter смотрит в одну из восьми сторон. [AtlasArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/characters/AtlasArt.kt)
рисует их из листов спрайтов: строка квадратных ячеек на каждый вид, столбец на каждый кадр.
Если правого вида нет, берётся отражённый левый, поэтому пяти строк хватает на все восемь направлений.

```kotlin
val views = listOf(DOWN, TOP, LEFT, DOWN_LEFT, TOP_LEFT)
val hero = AtlasArt(
    mapOf(
        CharacterAnimation.IDLE to AtlasClip(idleImage, views, frameCount = 8, framesPerSecond = 6f),
        CharacterAnimation.WALK to AtlasClip(walkImage, views, frameCount = 8, framesPerSecond = 12f)
    )
)

// В игровом поле
override fun animationProgressOf(character: CharacterInt) = hero.progressAt(animationOf(character), seconds)
```

Оставляйте вокруг ячеек хотя бы один прозрачный пиксель. Клип из готовой картинки держит её в памяти.
Если персонажей много, передайте вместо неё загрузчик. Движок вызовет его в фоне, когда персонаж появится на экране.

```kotlin
AtlasClip(cellSize = 256, views, frameCount = 8, framesPerSecond = 12f) { decodeFile("walk.png") }
vectorArt.toAtlasClip(CharacterAnimation.WALK, views, frameCount = 8, framesPerSecond = 12f)
```

### Персонажи со скелетом

Рисовать каждый кадр не нужно. [HumanoidArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/HumanoidArt.kt)
берёт отдельные векторные детали и сам двигает их: дыхание, ходьба, восемь направлений, порядок деталей.
Нарисуйте одну руку и одну ногу, левые на виде спереди. Правые получаются отражением.

```kotlin
class RobotArt : HumanoidArt(HumanoidSkeleton(shoulder = Offset(180f, 170f), hand = Offset(150f, 300f))) {
    private val foot = VectorDrawing { path("M184 424L218 427L222 469L158 469Z", fill = brass, line = ink, width = 3f) }

    override fun KitDrawScope.drawLeg(pose: HumanoidPose, side: HumanoidPose.Side) {
        stretched(from = drawnHip, to = drawnKnee, side.hip, side.knee) { draw(thigh) }
        stretched(from = drawnKnee, to = drawnAnkle, side.knee, side.ankle) { draw(shin) }
        pinned(from = drawnAnkle, to = side.ankle, side.footRotation, side.footFlip) { draw(foot) }
    }
    // drawArm, drawTorso, drawHead и, если нужно, drawBack и drawGround для тени
}

val robot = RobotArt().toAtlasArt()
```

- `stretched` крепит деталь к кости, `pinned` к одному суставу. Первые точки показывают, где суставы на рисунке.
- HumanoidSkeleton задаёт пропорции, HumanoidMotion силу шага, взмаха рук и дыхания.
  Размах движений сам подстраивается под длину рук и ног.
- `pose.isBack`, `pose.isProfile` и `pose.turn` подсказывают, с какой стороны рисовать тело и голову.
- `toAtlasArt` готовит кадры в фоне, поэтому толпа стоит столько же, сколько из файлов.
- `preload` у готового рисунка загружает его до появления персонажа. Иначе первые несколько кадров его не видно.

Полный пример — [HumanoidKitArt.kt](sample/src/desktopMain/kotlin/HumanoidKitArt.kt), KiT с двуногим телом.
Тела для демо перечислены в `KIT_CATS` в файле [KitCat.kt](sample/src/desktopMain/kotlin/KitCat.kt). Новая запись сама появляется
под кнопкой. Подойдёт любой CharacterArt, этот скелет не обязателен.

### Четвероногие персонажи

[QuadrupedArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/QuadrupedArt.kt) делает то же самое для четырёх ног.
Полный пример — KitArt. Нарисуйте тело, голову, ногу и, если нужно, хвост и тень.

- QuadrupedSkeleton задаёт каждый сустав местом на теле: `forward` вперёд, `up` вверх, `out` вбок. Все восемь видов считаются из него.
- QuadrupedMotion задаёт длину шага, время лапы на земле и высоту шага.
- `cyclesPerSecond(speed, scale)` даёт темп, при котором лапы не скользят. Считайте по нему фазу ходьбы.
- `pose.walk` меняется от 0 в покое до 1 при ходьбе. KitArt по нему переходит из сидячей позы на четыре лапы.
- Для тяжёлого зверя задайте `hindDelay = 0.25` и `contact` больше 0.6: лапы опускаются по одной, а не парами.
- Если стойка нарисована отдельно для каждого вида, двигайте нарисованные суставы на `leg.pawMove`, `leg.kneeMove` и `pose.shift`.
  `headLayer` ставит голову за тело или под ближние лапы.

Для плавного начала и остановки нужен вес анимации. Его вместе с фазой считает AnimationController:

```kotlin
private val animation = AnimationController()

// В update
animation.update(art, player.isMoving, deltaTime) { animation, seconds -> /* фаза от 0 до 1 */ }

override fun animationOf(character: CharacterInt) = animation.animation
override fun animationProgressOf(character: CharacterInt) = animation.progress
override fun animationWeightOf(character: CharacterInt) = animation.weight
```

Персонаж трогается сразу и встаёт на ходу. Такой переход может быть у любого CharacterArt: задайте `transitionSeconds`
и реализуйте `drawTransition`. Рисунок после `toAtlasArt` переключается мгновенно.

### Персонажи любой формы

[BodyArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/BodyArt.kt) нужен для всех остальных: змей, насекомых, птиц, колобка.
Туловище состоит из любого числа сегментов. У каждого может быть до четырёх ног, рук, крыльев, хвостов и голов, а может не быть ничего.

```kotlin
class BeetleArt : BodyArt(
    BodySkeleton(
        List(3) { i ->
            BodySegment(
                BodyPoint(forward = 78f - 78f * i, up = 92f),
                legs = BodyPart(BodyPoint(0f, 86f, 30f), BodyPoint(6f, 84f, 74f), BodyPoint(0f, 0f, 88f)).pair(),
                heads = if (i == 0) listOf(BodyPart(BodyPoint(48f, 142f))) else emptyList()
            )
        }
    ),
    Locomotion.Walk(stride = 84f)
) {
    override fun KitDrawScope.drawSegment(pose: BodyPose, segment: BodyPose.Segment) = drawCircle(brown, 54f, segment.center)
    override fun KitDrawScope.drawHead(pose: BodyPose, head: BodyPose.Part) = drawCircle(brown, 58f, head.tip)
    override fun KitDrawScope.drawLeg(pose: BodyPose, leg: BodyPose.Part) =
        leg.points.zipWithNext().forEach { (from, to) -> stretched(drawnTop, drawnEnd, from, to) { draw(shin) } }
}

val beetle = BeetleArt().toAtlas(speed = 2f, scale = 2.2f)
```

- Суставы задаются местом на теле: `forward` и `out` от середины сегмента, `up` от земли. `pair()` добавляет вторую сторону.
- По набору частей нельзя понять, как персонаж движется, поэтому выберите [Locomotion](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/Locomotion.kt): `Walk`, `Crawl`, `Fly`, `Jump`, `Vault` или `Roll`.
- `Vault` это прыжок с опорой на стоящие ноги, как на костылях, можно и спиной вперёд. Тело то стоит, то летит, поэтому персонаж
  сам движется по `wayAt` и сообщает `isBusy`, пока прыжок не закончен.
- Движок сам считает восемь видов, рисует детали от дальних к ближним и двигает их.
- `toAtlas` подбирает темп, при котором персонаж не скользит. Пятая нога на сегменте или ходьба без ног вызывают ошибку.
- `pose.offset` и `pose.nearness` размещают глаза и пятна на круглом теле и говорят, видны ли они.
- Для длинного низкого тела задайте `tilt = 0.6f`, иначе спереди оно выглядит сплющенным.
- Если стойка нарисована отдельно для каждого ракурса, прибавляйте `part.moves` и `segment.move` к нарисованным суставам вместо `points`.
- `layerOf` меняет порядок отрисовки, например чтобы крылья всегда были под телом.

У одного рисунка один способ движения. Птице, которая ходит и летает, нужны два рисунка с общим скелетом.
Пять примеров для демо: [SegmentedKitArt.kt](sample/src/desktopMain/kotlin/SegmentedKitArt.kt).

### Персонажи, нарисованные вручную

[DrawnBodyArt](src/commonMain/kotlin/com/witerius/kit/engine/rendering/skeleton/DrawnBodyArt.kt) это готовый BodyArt для персонажа, у которого есть
свой векторный рисунок в каждом из пяти ракурсов. Без него каждый такой персонаж повторяет один и тот же код: крепит детали
к суставам, держит их порядок и отражает правые ракурсы. С ним персонаж состоит только из данных: `DrawnView` перечисляет детали
с суставами и слоями, а двигает их скелет. В покое рисунок остаётся таким, как нарисован. `Roll` не поддерживается.

[character-rules-for-gpt.md](docs/character-rules-for-gpt.md) это правила для ChatGPT, по которым он готовит персонажей в таком
виде: векторные детали, суставы, числа движения и Kotlin вместо PNG-кадров. Прикрепите файл к чату и опишите персонажа.
Пакеты, палитра и регистрация в нём от игры The Willbearer, для другой игры их нужно заменить.
Обновляйте правила, когда меняется скелет или Locomotion.

### Память графики

[SpriteCache](src/commonMain/kotlin/com/witerius/kit/engine/rendering/SpriteCache.kt) держит графику персонажей
в пределах лимита, по умолчанию 256 МБ. Меняйте его до открытия поля: `SpriteCache.shared.limitBytes = 512L * 1024 * 1024`.

- Кадры готовятся в том масштабе, который нужен сейчас: для спрайта в 80 пикселей ячейки 128, для 160 пикселей 256.
- Векторный персонаж загружается по ракурсам: одиночка занимает место одного ракурса, а не всех пяти.
- Первыми выбрасываются клипы, которых дольше всего не было на экране. Видимые не выбрасываются никогда.
- Если всё видимое не помещается, самые крупные ячейки уменьшаются вдвое, пока не хватит места. Такие спрайты мягче.
  Для игрока передайте в AtlasArt `keepSharp = true`. Когда это происходит, показывает `monitor.spritesReduced`.
- Все персонажи лежат в нескольких общих текстурах, поэтому толпа из разных персонажей рисуется за несколько вызовов.
  Это верно до лимита около 1,1 ГБ. Но с такими лимитами осторожнее: при 1 ГБ драйвер GTX 1060 иногда сбоил
  во время загрузки рисунков, при 512 МБ нет.
- Новые кадры готовятся не сразу. Переопределите в своём поле `preparedArts`: маленький неподвижный рисунок каждого
  персонажа из списка останется в памяти, по 320 КБ, и будет виден в это время. Иначе новый персонаж сначала невидим.
- На десктопе нарисованные кадры могут оставаться на диске между запусками:
  `SpriteCache.shared.store = FileSheetStore(folder)`. Тогда они готовы в несколько раз быстрее. Дайте каждому рисунку
  своё имя через `named("wasp")`, остальные не сохраняются. Папка занимает до 512 МБ.
  После любого изменения кода все кадры рисуются заново.
- Лимит считает оперативную память. Видеокарта держит свою копию нарисованного, примерно до того же объёма.
- При лимите больше 256 МБ дайте место и видеокарте до открытия окна, иначе частота кадров рухнет:
  `System.setProperty("skiko.gpu.resourceCacheLimit", "1G")`. Ставьте примерно вдвое больше лимита.

### Редактор нарратива

[NarrativeEditor](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeEditor.kt) — схема со связанными карточками для сюжета, строительства, развития и всего остального.
Это инструмент для debug-сборки. Данные лежат в проекте игры:

```kotlin
NarrativeEditor(File("src/commonMain/composeResources/files/narrative"), onBack = ::returnToMenu)
```

- Вкладок сколько угодно. Если их больше шести, они в списке под кнопкой **Вкладки**. У каждой своя стартовая карточка, а любую другую можно сделать обособленной точкой старта.
- У каждой карточки есть условие, то есть описание для разработчика, что её запускает, и id события для кода, например `action:npc-unical:find:artifact:need-react`.
  Id собирается из кнопок и из id персонажей, предметов и локаций. Части соединяет двоеточие, поэтому внутри части его быть не может.
  Набор кнопок можно менять, уже собранные id от этого не меняются. Один id может стоять у нескольких карточек, редактор их покажет.
- Карточка — это диалог, действие или событие. В ней есть рассказ и реплика персонажа (оба необязательны), ответы, персонажи, предметы и локации. У действия есть ещё текст задания для игрока.
- Связь начинается от плюса карточки или её ответа, поэтому каждый ответ может вести к своим карточкам.
- У каждой вкладки и каждой карточки свой каталог:

```
graph.json                              названия вкладок
catalog.json                            персонажи, предметы и локации
languages.json                          языки локализации игры
events.json                             кнопки для id событий
relations.json                          отношение персонажей к главному герою
items.json                              категории, свойства, группы и ограничения предметов
map-items.json                          предметы, которые лежат на карте
tabs/<название вкладки>/tab.json        места карточек и связи
tabs/<название вкладки>/cards/<название>_<id>/
    card.json                           всё общее для всех языков
    <название>_<id>_en.json             тексты на английском
    <название>_<id>_ru.json             тексты на русском
```

- Названия вкладок уникальны и становятся каталогами, поэтому знаки, которые Windows запрещает в именах, вводить нельзя.
  Название карточки одно на все языки. Переименование вкладки или карточки переименовывает её каталог и файлы.
- Если файла нет, редактор создаёт его заново. Пропавшая карточка вернётся без текстов, но с тем же id, поэтому связи сохраняются.
- В `languages.json` языки локализации игры. Список справа вверху, плюс под ним добавляет язык: поиск по названию, затем выбор кода.
  В окне карточки такой же список слева: выбрали язык, заполнили тексты, выбрали следующий. Название, id, связи и картинки общие.
  Непереведённый текст виден бледным на другом языке.
  Удаление языка скрывает его тексты, но оставляет их в файлах, и они возвращаются вместе с языком. Один язык остаётся всегда.
  В игре карточку на одном языке даёт `inLanguage(code)`.
- Данные в старых форматах переносятся в эти каталоги при открытии редактора. Тексты без языка считаются русскими, если в них есть кириллица, иначе английскими.
- Каждое изменение сохраняется сразу. О повреждённых файлах редактор сообщает и никогда их не перезаписывает.
- **Скопировать цепочку** слева внизу включает рамку: обведите ею карточки. Вставить их можно правой кнопкой на схеме или Ctrl+V, на любой вкладке.
  Копии получают новые id, тексты на всех языках и связи между собой сохраняются. Связи с остальными карточками не копируются.
  Старты теряют id события, иначе одно событие открыло бы обе цепочки. Впишите им новые.
- Рисуются только видимые чанки схемы. В игре те же данные читает `NarrativeStore`.
- У персонажа, предмета или локации есть спрайт, у локации вместо него может быть принтскрин. Путь можно вписать или выбрать файл, картинка сразу видна в превью.
  Без галочки «Использовать для всех локализаций» у текущего языка будет своя картинка.
  Пути считаются от папки `pictures`. Картинка из другого места при сохранении копируется: `characters/<имя>_<id>/character_<имя>_<id>.png`, так же для `items` и `locations`.
  Копия удаляется, когда вы меняете картинку или удаляете запись. Исходники и остальные файлы игры редактор не трогает.
- В списках персонажей, предметов и локаций есть поиск по имени на любом языке и по id.
- Персонажа можно отметить как **уникального NPC**, то есть единственного в мире. Отметка хранится в `catalog.json` как `isUnique`, а что из неё следует, решает игра. На id она не влияет.
- В карточке один персонаж, он и говорит реплику. Если отвечает другой, это следующая карточка.
- В **Настройках** задаётся отношение персонажей к главному герою: список параметров, например доверие и страх, с пределами и начальным значением. Набор для примера можно изменить, удалить или отключить.
  Слева список языков, как в окне карточки: у каждого параметра своё название на каждом языке.
- Если после ответа могут не подойти условия всех карточек, на схеме у него появляется предупреждение. Добавьте туда карточку с галочкой «Открыть, если остальные не подошли», иначе диалог оборвётся.
  У каждого персонажа свои значения. У ответа есть последствия для персонажа карточки, например «Уважение -10», а карточка может открываться, только если значение в заданных пределах.
- Карточка и каждый ответ могут дать герою предметы или забрать их: «-1» забирает один. Движок сообщает об этом записью [NarrativeItemChange](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeRunner.kt) прямо перед шагом карточки,
  а игра меняет инвентарь. Сброс карточки возвращает всё как было.
- Подписи редактора на языке системы. Если в игре есть настройка языка, передайте выбранный код, и редактор будет следовать за ней.
  Подписи есть на русском и английском, для остальных языков английские.

```kotlin
NarrativeEditor(
    folder = File("src/commonMain/composeResources/files/narrative"),
    onBack = ::returnToMenu,
    language = settings.languageCode,
    pictures = File("src/commonMain/composeResources")
)
```

Картинкой может быть и то, что игра рисует кодом, отдельный файл не нужен. Передайте список [NarrativeArt](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeArt.kt),
и рядом с путём появится кнопка **Из игры**. В нарративе хранится `art:RHINO`, а в игре id возвращает `NarrativeArt.idOf(picture)`.

```kotlin
NarrativeEditor(
    folder = File("src/commonMain/composeResources/files/narrative"),
    onBack = ::returnToMenu,
    arts = listOf(
        NarrativeArt("RHINO", "Жук-носорог", RhinoArt()),
        NarrativeArt("KEY", "Ключ") { drawCircle(Color.Yellow) }
    )
)
```

События, которые код шлёт о персонажах, тоже можно выбрать готовыми, тогда id не нужно собирать. Передайте список
[NarrativeGameEvent](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeEvents.kt), и в форме карточки появится кнопка **Выбрать событие**:

```kotlin
NarrativeEditor(folder, onBack, events = listOf(NarrativeGameEvent("event:player:meet:rhino", characterId = "rhino", name = "Герой подошёл")))
```

Кнопка **Предметы** открывает редактор предметов. У предмета есть категория, описание, любые свойства и ограничения, кто может его использовать:

- Категории образуют дерево любой глубины. Расходники, детали и квестовые есть сразу, их можно переименовать или удалить.
  Вместе с категорией удаляются её варианты, а предметы переходят на уровень выше.
- Свойства добавляются плюсом: сначала само свойство, например вес, потом значение у предмета. Предмет одноразовый или многоразовый.
- В ограничениях выбирают конкретных персонажей, объекты и строения или их группы. Если никто не разрешён ни сам, ни через группу, использовать могут все.
  Запрет сильнее разрешения, а правило про конкретного персонажа важнее правила про группу.
- Группа это все, у кого есть каждый из её флагов. Флаги приходят из кода, из интерфейса
  [Flagged](src/commonMain/kotlin/com/witerius/kit/engine/entities/Flagged.kt). Его могут реализовать и персонажи, и предметы, и строения, и устройства, и объекты.

Передайте редактору всех, кто есть в игре, и он покажет, кто попал в группу и кто может использовать предмет. Без них он напишет, что это неизвестно:

```kotlin
class Bee : BaseCharacter(...), Flagged {
    override val entityId = "npc-bee"
    override val flags = setOf(Flags.NPC, Flags.CREATURE, "flying")
}

NarrativeEditor(folder, onBack, items = ItemTools(targets = listOf(ItemTarget("npc-bee", "Пчела", setOf(Flags.NPC, Flags.CREATURE, "flying")))))

val items = NarrativeStore(files).loadItems() ?: ItemSettings.Standard
items.canUse("tea", bee)
items.details("tea").number("weight")
items.isIn("tea", "consumable")         // in this category or in any of its variants
```

[NarrativeRunner](src/commonMain/kotlin/com/witerius/kit/engine/narrative/NarrativeRunner.kt) проходит карточки в игре:

```kotlin
val project = NarrativeStore(files).load()!!
val runner = NarrativeRunner(project, savedRecords) { record -> save(record) }

runner.emit("event:player:meet:npc-unical_sharokid")
runner.current?.data?.inLanguage("en")  // show it, then runner.choose(outcomeId)
runner.tasks                            // what the player has to do
```

- Событие открывает ещё не пройденные старты с таким id и карточки с таким id, к которым ведёт пройденная. Карточка по связи без id события открывается сразу. Поэтому id нужен стартам, заданиям и карточкам, которые должны чего-то дождаться, а остальным нет.
- Карточке с id события можно включить «Можно открывать снова». Когда история до неё дошла, событие открывает её каждый раз, но только если не открыло ни одной обычной карточки. Из нескольких таких открывается та, до которой история дошла последней.
- Стартовой карточке можно включить «Различать встречи». Редактор добавит карточку для первого раза, когда случится событие, и другую для всех следующих, а нужному номеру можно дать свою. Карточка с номером открывается вместе с другими карточками этого события, а обычная повторная им уступает.
- `runner.count(eventId)` показывает, сколько раз событие случилось. Счётчики тоже приходят записями, сохранять нужно только последнюю для каждого события.
- Карточка типа «Действие», к которой пришли по связи, считается заданием, пока не случится её событие.
- Чтобы всё восстановить, достаточно сохранённых шагов. В BaseGameField `isPaused` останавливает мир на время диалога, а `onKey` получает клавиши для него.
- `runner.relation("npc-unical_sharokid", "trust")` читает отношение персонажа, `runner.changeRelation(...)` меняет его из кода. Изменения сохраняются записями, в одном порядке с шагами.

[MapItems](src/commonMain/kotlin/com/witerius/kit/engine/items/MapItems.kt) — предметы, которые лежат на карте, пока герой их не поднимет.
С `hasMap` в форме предмета появляются его места: координаты, количество и отметка, что он спрятан, например в куче.

```kotlin
NarrativeEditor(folder, onBack, items = ItemTools(hasMap = true))

val lying = MapItems(NarrativeStore(files).loadMapItems(), runner)
lying.takeNear(player.position)                                         // call it every frame
lying.near(player.position, 1.5f, isHidden = true).forEach(lying::take) // the player searches a heap
lying.sceneryIn(viewport) { id -> sprites[id] }            // make them once with itemSprite(picture)
```

- Каждый предмет поднимают один раз. Движок сообщает об этом обычной записью `NarrativeItemChange`, поэтому игра сохраняет её вместе с остальными, а затем отправляет `event:player:find:<id предмета>`.
- Карточка, которая ждёт этого события, открывается сразу, если герой нашёл предмет раньше и он ещё при нём.
- Сброс такой карточки в редакторе возвращает предмет на карту.

`NarrativeStore.startWith { NarrativeExample(...) }` даёт новому автору готовую историю. Он пишет только в папку без нарратива, поэтому вызывайте его при каждом запуске. Пример — [StoryExample.kt](sample/src/desktopMain/kotlin/StoryExample.kt).

### Готовые биомы

В пакете [world.meadow](src/commonMain/kotlin/com/witerius/kit/engine/world/meadow) лежит земля, по которой ходит KiT: луг, озеро, песчаный берег и густая трава.
Её можно взять в любую игру, а биомы и карту планеты автор меняет в редакторе:

```kotlin
NarrativeEditor(folder, onBack, world = meadowWorldTools("ru"))

val settings = NarrativeStore(NarrativeFolder(folder)).openWorld(MeadowWorld.standard)
val land = MeadowLand(settings)
```

- В поле `drawGround` вызывает `drawMeadow(land, viewport)`, а `sceneryIn` возвращает `land.thingsIn(viewport)`.
- В мире `groundFor` возвращает `land.groundFor(...)`, а `land.keepOut(...)` после каждого шага не пускает персонажа в закрытые биомы и сквозь камни.
- Камера получает `settings.view.projection`.
- Биомы состоят из воды, песка, двух видов травы, цветов, высокой травы, кустов и камней. Последние три есть только в редакторе, пока автор их не добавит.
- При первом запуске `openWorld` создаёт сид из текущего времени и сохраняет его в `seed.json` рядом с нарративом. От него зависят предметы и края биомов, поэтому потом мир остаётся тем же. Кнопка в **Настройки → Мир** создаёт новый. Кладите `seed.json` в собранную игру вместе с нарративом: если файла нет и записать его нельзя, сид равен 0.
- Чтобы использовать свои рисунки, передайте редактору свой `WorldTools`.
- `meadowArts("ru")` даёт предметы луга как картинки для предметов и локаций.

### Интерфейс игры

В пакете [hud](src/commonMain/kotlin/com/witerius/kit/engine/hud) есть миникарта, карта планеты, инвентарь, журнал заданий и событий и список заданий, который всегда на экране.
Они работают в любой игре и выглядят просто, пока их не изменит тема.

```kotlin
class MyField(world: MyWorld, hud: HudSettings) : BaseGameField<MyWorld>(world) {
    private val parts = HudState(world, hud, mySkins::themeOf, isMapAllowed = { !controls.modes.isCameraFree })

    override val isPaused get() = parts.window != null

    override fun onKey(event: KeyEvent): Boolean {
        if (event.key != Key.I) return false
        if (event.type == KeyEventType.KeyUp) parts.toggle(HudWindow.INVENTORY)
        return true
    }

    @Composable
    override fun BoxScope.Hud() = Hud(parts)
}
```

- Картам нужен мир с интерфейсом `MapSource`, а карте планеты его расширение `PlanetSource` со стороной планеты `side`. Обе скрывают то, что в тумане войны. `forEachCharacterIn` сообщает, кто из персонажей уникальный: у таких на обеих картах свой цвет, и внутри группы они не теряются. Цвет берётся из `HudColors.unique`, а автор может выбрать другой в редакторе, в `hud.json` это `uniqueColor`.
- Предметы игра кладёт в `parts.inventory.items`, вкладки в `parts.inventory.sections`. Из редактора предметов их делают `ItemSettings.inventoryItem(...)` и `inventorySections(codes)`.
- В `parts.journal` есть `tasks`, `done` и `events`. Задания на экране берутся из тех же `tasks`.
- `parts.notices.show(HudNotice("Лесоруб", changes = listOf(HudChange("Доверие", 10))))` показывает уведомление на несколько секунд. Несколько уведомлений встают друг под другом.
- Тексты лежат в `parts.strings`. `HudStrings.of(code)` знает английский и русский, для других языков игра создаёт свой `HudStrings`.

#### Как изменить внешний вид

Унаследуйте [HudTheme](src/commonMain/kotlin/com/witerius/kit/engine/hud/HudTheme.kt) и переопределите только то, что должно выглядеть иначе. Остальное останется простым, но в ваших цветах.

```kotlin
object WoodenTheme : HudTheme() {
    // Часто хватает одних цветов.
    override val colors = HudColors(background = Color(0xFF3B2716), cell = Color(0xFF54391F), accent = Color(0xFFE8B04A))

    // Своя рамка вокруг всех окон.
    override val windowPadding = 28.dp

    @Composable
    override fun Window(title: String, strings: HudStrings, onClose: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) =
        Column(modifier.woodenFrame().padding(windowPadding), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                BasicText(title, Modifier.weight(1f), titleStyle.copy(colors.title))
                CloseButton(strings, onClose)
            }
            content()
        }
}
```

| Что переопределить | Что изменится |
| --- | --- |
| `colors`, `titleStyle`, `textStyle` | цвета и шрифты везде |
| `Window`, `windowPadding`, `CloseButton` | рамка карты, инвентаря и журнала |
| `Tabs`, `Tab` | вкладки инвентаря и журнала, кнопки предмета |
| `Cell`, `ItemDetails` | ячейка инвентаря и рассказ о выбранном предмете |
| `Entry`, `TaskList` | запись журнала и задания на экране |
| `Notice` | уведомление, которое появляется на несколько секунд. Для него есть готовый `NoticeContent` |
| `Minimap`, `WorldMap`, `Inventory`, `Journal` | вся часть целиком. Для неё есть готовые `MinimapView`, `WorldMapView` и `InventoryGrid` |

`Window` получает полный размер в `modifier`. Размер инвентаря складывается из ячеек и `windowPadding`, поэтому отступ внутри должен быть ровно таким. Своим кнопкам нужен `Modifier.focusProperties { canFocus = false }`, иначе после щелчка поле перестанет получать клавиши.

[CatTheme.kt](sample/src/desktopMain/kotlin/CatTheme.kt) это готовый пример: круглые рамки с кошачьими ушками для демо. Выбрать их можно в **Редакторе нарратива → Настройки**.

#### Скины и редактор

Скин это тема с id и названием. Передайте все скины в редактор нарратива, и в его настройках появятся страницы для каждой части интерфейса: скин, место, размеры, количество ячеек, разделы инвентаря и страницы журнала.

```kotlin
val mySkins = listOf(HudSkin("wood", "Дерево", WoodenTheme), HudSkin(HudSkin.PLAIN, "Без оформления", HudTheme()))

NarrativeEditor(folder, onBack, hud = HudTools(standard = HudSettings(), skins = mySkins, map = previewWorld))

val hud = NarrativeStore(files).loadHud() ?: HudSettings()
```

- Выбор хранится в `hud.json` по id скина, поэтому id не меняйте. Если такого скина больше нет, берётся первый из списка.
- У каждой части свой скин: деревянный инвентарь может быть рядом с простой миникартой.

### Своё игровое поле

[BaseGameField](src/commonMain/kotlin/com/witerius/kit/engine/core/BaseGameField.kt) отвечает за игровой цикл, ввод, камеру
и порядок отрисовки. Создайте наследника через `remember` и покажите его вызовом `field.Content(onBack)`.

- Обязательно: мир, `cellSize`, `drawGround`, `charactersIn`, `artOf`, `update`.
- По желанию: `groundOffsetOf`, `drawUnderCharacters`, `simplifyBelow`, `cacheTerrain`, `animationOf`, `animationProgressOf`, `spriteCache`, `onPrimaryClick`, `actionsFor`, `onSecondaryClick`, `Hud`.
- Правая кнопка мыши по персонажу или предмету из `sceneryIn` подводит к нему героя и выполняет первое из его действий `actionsFor`, например разговор. По умолчанию действий нет.
- Всё, у чего есть действия, под курсором обводится. Цвет задаёт `highlightColor`, а `highlightedAt` может выбрать другое, например того, чьё меню открыто.
- `Scenery.subject` говорит методу `actionsFor`, что на рисунке. `MapItems` кладёт туда `MapItem`.
- Панелям в `Hud` добавьте модификатор `blocksField()`, иначе щелчки по ним попадут на поле.
- Левая кнопка мыши отправляет героя в эту точку. Чтобы он что-то обходил, переопределите в своём мире `groundFor`:
  функция возвращает цену каждой клетки, а `PathGround.IMPASSABLE` закрывает клетку. Это действует только на путь, но не на WASD.
  Любого другого персонажа так же ведёт `PathWalker`.
- `field.keyBindings = KeyBindings(up = Key.DirectionUp)` меняет клавиши движения и свободной камеры, в том числе во время игры.
  Когда меню поверх поля закрылось, вызовите `field.requestFocus()`, чтобы клавиши снова доставались полю.
- `field.controls.modes = ControlModes.CHARACTER` оставляет только героя, а `STRATEGY` только свободную камеру. Клавиша переключения тогда свободна для игры.
- Для тумана войны верните `FogOfWar(side, sight)` из `fog` своего мира, где `side` это длина замкнутого мира в клетках.
  Поле открывает туман вокруг героя и прячет персонажей, которых не видно. Для сохранений есть `toBytes()` и `restore()`.
- Союзные юниты и постройки тоже открывают туман, если реализуют `FogRevealer`, а мир возвращает их из `revealers`:

  ```kotlin
  class Watchtower(override val position: WorldPosition) : FogRevealer {
      override val revealsAs = FogRevealer.Kind.BUILDING // ALLY для юнита, HERO для того, кто открывает всегда, null, если сейчас не открывает
  }

  class MyWorld : GameWorld {
      private val towers = mutableListOf<Watchtower>()
      override val revealers: List<FogRevealer> get() = towers
      override val fog = FogOfWar(side, settings) // FogSettings из редактора включает и выключает союзников и постройки
  }
  ```

- На вопросы отвечают `fog.isVisible(position)` и `fog.isExplored(position)`, а `FogPainter` рисует тот же туман на ваших картах.
- И то и другое автор настраивает в редакторе: передайте в `NarrativeEditor` параметр `play = PlaySettings()` и читайте настройки через `NarrativeStore.loadPlay()`.
- Уровни сложности настраиваются на странице мира: передайте `difficulty = DifficultySettings()` вместе с `world` и читайте их через `NarrativeStore.loadDifficulty()`. Движок только хранит список. `level(chosen)` находит уровень по выбору игрока, а что он меняет, решает игра.

Вид земли настраивается в камере. Сам мир остаётся сеткой квадратов, поэтому логика не меняется:

```kotlin
GameCamera()                          // квадраты, вид строго сверху
GameCamera(Projection(squash = .6f))  // квадраты, сплюснутые в прямоугольники
GameCamera(Projection.ISOMETRIC)      // ромбы 2:1, то же, что Projection(turn = 1, squash = .5f)
```

- `turn` задаёт поворот в восьмых долях круга, `squash` — высоту земли на экране. Оба можно менять во время игры.
- Щелчки, WASD, ракурсы персонажей и шаги векторных рисунков учитывают проекцию. `drawGround` по-прежнему рисует обычные квадраты.
- Порядок персонажей задаёт `sortedByDepth { viewport.projection.depthOf(x, y) }`, а ищет видимых `SpatialGrid.forEachIn(viewport)`.
- Переопределите `groundOffsetOf`, чтобы персонажи стояли ногами в своём положении.
- Ромбы вдвое ниже квадратов, поэтому на экран помещается вдвое больше персонажей. Для огромной толпы задайте `simplifyBelow`:
  кто мельче этого размера, рисуется размытым и неподвижным.
- Двигайте толпу через `SpatialGrid.updateAll`, а видимых выбирайте через `SpatialGrid.mapIn`: на тысячах персонажей
  они занимают несколько ядер процессора, как и `CollisionSystem` с `sortedByDepth`. Маленькая толпа остаётся в одном потоке.
  Персонаж, которого двигают так, должен менять только себя.

Движок сам обновляет `world.camera`, поэтому не вызывайте `camera.update` в своём `update`.
Полный пример — [MeadowField.kt](sample/src/desktopMain/kotlin/MeadowField.kt).

## Подключение через Composite Build

Разместите каталоги KiT-Engine и the-willbearer рядом. Каждый имеет свой .git.
В корневом settings.gradle.kts игры оставьте остальные модули и замените подключение :engine.

```kotlin
include(":shared")
includeBuild("../KiT-Engine")
```

В shared/build.gradle.kts замените зависимость от project(":engine") внутри commonMain.dependencies.

```kotlin
implementation("com.witerius:kit-engine:0.1.0-SNAPSHOT")
```

Замените префикс импортов `kz.witerius.thewillbearer.engine` на `com.witerius.kit.engine`.
Синхронизируйте Gradle. Совпадение group и rootProject.name позволяет Gradle использовать
локальные исходники. Публикация в Maven не требуется. Для воспроизводимых сборок фиксируйте
коммит движка в проекте игры или CI. Версия в строке зависимости не переключает Git-ветку.

### Миграция The Willbearer от 27 декабря 2026 года

В комплекте рядом с папкой движка лежит willbearer.patch. Он выполняет описанные выше замены.
Сначала сохраните свои изменения в Git. Из корня игры в PowerShell выполните

```powershell
git apply --check ../willbearer.patch
git apply ../willbearer.patch
.\gradlew.bat :shared:compileKotlinDesktop
```

Если проверка патча не прошла, выполните замены вручную. Патч сохраняет прежний каталог engine.
Сравните его с библиотекой и перенесите более свежие изменения перед удалением каталога.

## Дорожная карта

### 0.1 · Реализовано

- [x] Игровой цикл с ограничением шага времени и счётчиком FPS.
- [x] Камера со сглаживанием, свободным движением и масштабированием.
- [x] Viewport, преобразование координат, обход видимых клеток и генератор ValueNoise.
- [x] Ввод с клавиатуры, смена режима управления, базовое движение персонажа.
- [x] Векторный рендеринг, кэш кадров покоя, структуры для наборов спрайтов.
- [x] Описание массы, высоты, проходимости и типов перемещения.
- [x] Восемь направлений взгляда и листы спрайтов с отражением видов.
- [x] Кэш спрайтов с лимитом памяти.
- [x] Скелет с покоем и ходьбой для двуногих векторных персонажей.
- [x] Скелет для четвероногих векторных персонажей с плавным началом и остановкой.
- [x] Скелет из сегментов для персонажей любой формы: шаг, ползание, полёт, прыжок, качение.
- [x] Столкновения: персонажи мягко расталкивают друг друга, летающие проходят над наземными.
- [x] Поиск пути по клеткам: герой идёт к точке по левой кнопке мыши, обходя препятствия и персонажей.
- [x] Закрытые места: у каждого биома и предмета на карте настраивается, кто может пройти, проплыть, пролететь или прокопать.
- [x] Готовые биомы из демо, которые можно менять в редакторе.
- [x] Редактор нарратива с вкладками, связанными карточками и файлами JSON.
- [x] Самостоятельная сборка Gradle и пример Desktop.

### Ближайшие задачи

- [ ] Общий контроллер анимаций idle/walk.
- [ ] Выделение объектов и очередь команд.

### Дальнейшее развитие

- [ ] Чанки и пространственный индекс для больших карт.
- [ ] Профилирование отрисовки при 1, 10, 100 и 1000 персонажах.
- [ ] Стабилизация публичного API и версионная публикация библиотеки.

Пункты плана предварительные. Пустой класс CommandManager
оставлен из исходного проекта как заготовка.

## Условия использования и заставка

**KiT Engine не является open source.** Исходный код открыт для просмотра, но условия его использования ограничены.

Движок предоставляется по [KiT Engine License 1.0](LICENSE). Она действует для версий, в которых лежит её текст без пометки «проект». Основные условия такие.

| Можно бесплатно | Нельзя без письменного разрешения |
| --- | --- |
| Создавать и продавать игры и приложения, в том числе с закрытым кодом | Убирать или сокращать заставку «Powered by KiT Engine» в публичных сборках |
| Изменять движок для своих продуктов и не раскрывать изменения | Публиковать, продавать или передавать сам движок и его изменённые версии |
| Публиковать собственный код игры без исходников движка | Использовать кота KiT как свой логотип или коммерческого персонажа |

Таблица — краткий пересказ, обязательные условия и исключения изложены в [LICENSE](LICENSE).

Короткие примеры кода из постов в блоге автора можно свободно копировать и использовать без заставки, кроме графики KiT и кода, который её рисует. Остальные фрагменты из блога, статей и видео подчиняются той же лицензии, если рядом не указаны другие условия.

Условия GitHub позволяют пользователям просматривать публичный репозиторий и делать его форк внутри GitHub. Форк не даёт права публиковать изменённые версии или распространять движок в других местах. Pull request со сторонним кодом пока не принимаются: условия передачи прав на такой код не определены. Сообщения об ошибках и предложения оставляйте в Issues.

Векторный кот доступен через com.witerius.kit.engine.mascot.KitArt. Демонстрация использует [KitStartup](src/commonMain/kotlin/com/witerius/kit/engine/branding/KitSplashScreen.kt). См. [правила брендинга](BRANDING.md). Патч для игры меняет только зависимость и импорты. Добавьте KitStartup в корень окна игры отдельно.





