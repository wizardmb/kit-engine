# Правила: персонажи для игры The Willbearer

Ты делаешь персонажа для игры на Kotlin Multiplatform и Compose. Персонаж рисуется вектором по деталям, а движок KiT-Engine сам двигает эти детали по суставам. Готовые кадры игре не нужны. Нужны детали, суставы и числа движения. Кода игры ты не видишь, всё нужное о нём написано здесь.

## 1. Главное

1. **Только вектор.** Нарисуй персонажа кривыми сам. Не трассируй картинку и не вставляй PNG внутрь SVG. Если есть картинка-образец, перерисуй её вектором и положи рядом для сравнения.
2. **Сначала суставы, потом рисунок.** Задай суставы в трёх измерениях, посчитай их места в пяти ракурсах по формуле из раздела 3 и рисуй детали поверх этих точек.
3. **Каждая подвижная деталь отдельно и целиком,** вместе с той частью, которую закрывают соседи. Корень ноги или крыла продолжается под корпусом, корпус дорисован под головой. Иначе на ходу откроется дыра.
4. **Одни и те же числа** в генераторе, SVG, Kotlin и README. SVG и файл `<Name>View.kt` пишет один генератор из одних строк.
5. **Kotlin без PNG:** никаких `ImageBitmap`, `Res.drawable`, `painterResource`, атласов и таймеров. Атлас и темп кадров считает движок.
6. Если персонаж не укладывается в правила, не подгоняй его молча. Напиши об этом в начале README.

## 2. Поле и ракурсы

- Поле всех ракурсов одно: `viewBox="0 0 512 512"`. Точка на земле под серединой тела всегда (256, 400).
- От рисунка до края поля не меньше 16 единиц во всех фазах, вместе с тенью, поднятыми крыльями и вытянутым хвостом. Не помещается, уменьши персонажа.
- Рисуй пять ракурсов. Правые три игра получает отражением, их не присылай.

| Имя файла | В коде | Куда смотрит на экране | Угол a |
|---|---|---|---|
| `down` | `DOWN` | вниз, лицом к зрителю | 0 |
| `down_left` | `DOWN_LEFT` | вниз и влево | 0,55 |
| `left` | `LEFT` | влево, виден его левый бок | π/2 |
| `up_left` | `TOP_LEFT` | вверх и влево, видна спина | π − 0,55 |
| `up` | `TOP` | вверх, спиной к зрителю | π |

- Имя ракурса означает взгляд. Если персонаж движется не туда, куда смотрит, напиши это первой строкой README.
- «Левый» и «правый» всегда значат стороны самого персонажа. В ракурсе `down` его левая сторона на экране справа.
- Правые ракурсы отражены, поэтому меч из левой руки окажется в правой. Делай персонажа симметричным или предупреди в README.
- Свет сверху слева. Тень на рисунке не рисуй, она задаётся отдельно в `<Name>Art.kt`.

## 3. Суставы

Точка тела задаётся тремя числами в единицах поля:

- `forward`: вперёд, куда смотрит персонаж;
- `up`: вверх от земли;
- `out`: к его левой стороне, для правой число отрицательное.

Место на рисунке, где `T` это наклон камеры `tilt`:

```
x = 256 + cos(a) · out − sin(a) · forward
y = 400 + (cos(a) · forward + sin(a) · out) · T − up
```

`T` = 0,5 подходит большинству. Для низкого длинного тела возьми 0,6. У одного персонажа `T` общий для всех ракурсов.

Суставы на рисунке могут отступать от формулы не больше чем на 4 единицы. Тогда ноги во всех ракурсах одной длины и не скользят.

**Из чего состоит персонаж.** Тело это один или несколько сегментов. У каждого сегмента могут быть части пяти видов, не больше четырёх каждого вида:

| Вид | Что сюда относится | Суставы |
|---|---|---|
| `legs` | всё, чем опирается на землю, в том числе руки-костыли | бедро, колено, щиколотка |
| `arms` | руки, клешни, подвесное оружие | плечо, локоть, кисть |
| `wings` | крылья | корень, кончик |
| `tails` | хвосты, щупальца | от 3 до 6 точек от корпуса к кончику |
| `heads` | головы вместе с рогами, усами и глазами | одна точка, шея |

Шесть ног это три сегмента по паре ног или один сегмент с четырьмя ногами и второй с двумя.

У суставов части `forward` и `out` считаются от середины её сегмента, а `up` всегда от земли. Перед формулой прибавь `forward` и `out` сегмента.

## 4. Как рисовать детали

- **Кость** это прямая деталь между двумя соседними суставами, например бедро или голень. На ходу она поворачивается и немного растягивается вдоль себя, толщина не меняется. Поэтому круглые болты, узоры и надписи на кости не ставь, они сплющатся.
- **Кончик** (стопа, кисть, коготь) не растягивается и держится за последний сустав.
- **Шарнир** это круг поверх стыка двух костей. Он закрывает излом, поэтому радиус не меньше половины толщины кости.
- Колено не должно лежать на прямой между бедром и щиколоткой в `down`, `down_left`, `up_left` и `up`.
- В `left` дальние ноги видны из-под корпуса, а не спрятаны за ним. Подними корпус или поставь ноги шире.
- **Порядок деталей (`layer`)** у каждого ракурса свой, но не меняется во время движения. Большее число ближе к зрителю. Голова в `down` поверх корпуса, в `up` под ним.

**Что умеет рисовать движок:** контуры SVG (`path`), овалы и круги с заливкой и обводкой. Концы и стыки линий всегда круглые.

- Заливка: один цвет, линейный или круговой перелив. Концы перелива задавай в координатах поля (`gradientUnits="userSpaceOnUse"`), а не в процентах.
- Прозрачность только у цвета.
- Нельзя: фильтры, размытие, маски, `clipPath`, `pattern`, `<text>`, `<image>`, `<use>`, пунктир, режимы наложения, `opacity` у группы, `fill-rule="evenodd"`. Дырку рисуй обратным направлением контура.
- `transform` раскрой в координаты. Числа округляй до 0,1.
- В игре персонаж маленький. Обводка 3–4 единицы, самая тонкая линия 2, детали мельче 4 единиц не нужны.
- До 150 фигур на ракурс и до 80 КБ на `<Name>View.kt`. Повторы делай функцией, а не копией контуров.

**Палитра, если не задана другая:** контур `20182f`, золото `ffd482`, блик `fff3c5`, голубое свечение `72ffff`, медь `a46740`. Радужная броня переливом: `35203f 764783 bc79a2 63c5c3 467993 513464 21172c`.

## 5. Движение

Покой (IDLE) отдельно не анимируй. Рисунок ракурса и есть покой, лёгкое дыхание добавит движок. Ноги в покое стоят на месте.

Для движения выбери один способ и подбери числа:

| Способ | Когда | Числа |
|---|---|---|
| `Locomotion.Walk` | шагает на любом числе ног | `stride` путь стопы по земле, `contact` доля цикла на земле, `stepHeight`, `bounce`, `rowDelay` запаздывание следующей пары, `armSwing` мах рук в градусах |
| `Locomotion.Fly` | летает или парит | `altitude` высота в полёте, `restAltitude` в покое, `bob` покачивание, `flaps` целое число взмахов за цикл, `trail` насколько ноги отстают |
| `Locomotion.Crawl` | змея, гусеница, от 4 сегментов | `waveLength`, `sway` изгиб вбок, `hump` изгиб вверх |
| `Locomotion.Jump` | прыгает всем телом вперёд | `distance`, `height`, `contact`, `squash` |
| `Locomotion.Vault` | опирается на длинные руки или костыли и перебрасывает через них тело | `distance`, `height`, `crouch` доля цикла до прыжка, `flight` доля в воздухе, `stepHeight` подъём опор при переносе, `reach` насколько опоры выносятся перед прыжком, `backward = true` для прыжка спиной вперёд |
| `Locomotion.Roll` | катится шаром | `radius`. Файл `Art` не пиши, только рисунок и числа |

Обычные значения: `contact` 0,5 у лёгких и 0,7 у тяжёлых; `rowDelay` 0,5 даёт рысь на четырёх ногах и шаг тройками на шести, 0,25 даёт тяжёлый шаг по одной ноге.

**Если ни один способ не подходит** (например, несколько разных рывков за цикл), не пиши `Art`. Сделай `View` и дай в README таблицу на 8 фаз: доля пройденного пути, подъём тела, сдвиг каждой опоры и какие опоры стоят на земле. Ещё укажи длину цикла в единицах поля и в секундах.

**Проверки, из-за которых раньше приходилось переделывать:**

1. Шаг `stride` один на все ракурсы, и на экране он одинаков во всех направлениях.
2. Соседние стопы одной стороны стоят друг от друга вдоль движения дальше, чем `stride` плюс 5. Проверь `down` и `up` по вертикали и `left` по горизонтали. Не выходит, укороти шаг или раздвинь ноги.
3. Стопа не заходит под корпус и не пересекает бедро, колено не выгибается в другую сторону.
4. Стопа на земле движется назад равномерно и без подъёма.
5. Крылья не задевают винты, голову и друг друга во всём размахе. Для каждого ракурса дай два крайних угла вокруг корня. Если рядом винт, крыло качается только от него. Размах от 20°, иначе взмаха не видно.
6. В `left` ничто не закрывает корни крыльев.
7. Последняя фаза плавно переходит в первую.

Этими функциями строй фазы ходьбы, они повторяют движок. Проверяй и рисуй по ним, свою походку не придумывай:

```js
// Числа персонажа. Те же значения стоят в Kotlin.
const CX = 256, GY = 400, TILT = .5
const STRIDE = 44, CONTACT = .6, STEP_HEIGHT = 20, BOUNCE = 4, ROW_DELAY = .5
const ANGLE = { down: 0, down_left: .55, left: Math.PI / 2, up_left: Math.PI - .55, up: Math.PI }
const TRAVEL = { down: [0, 1], down_left: [-.7071, .7071], left: [-1, 0], up_left: [-.7071, -.7071], up: [0, -1] }

// Точка тела [forward, up, out] на рисунке ракурса.
const project = (view, [forward, up, out]) => {
  const c = Math.cos(ANGLE[view]), s = Math.sin(ANGLE[view])
  return [CX + c * out - s * forward, GY + (c * forward + s * out) * TILT - up]
}

// Сдвиги суставов ноги в фазе t от 0 до 1. row: 0 у передней пары, side: 1 левая, -1 правая, count: число суставов.
const legMoves = (view, t, row, side, count) => {
  const p = (((t - row * ROW_DELAY + (side < 0 ? .5 : 0)) % 1) + 1) % 1
  const air = Math.max(0, (p - CONTACT) / (1 - CONTACT))
  const swing = p < CONTACT ? 1 - 2 * p / CONTACT : -Math.cos(air * Math.PI)
  const lift = Math.sin(air * Math.PI) * STEP_HEIGHT
  const [dx, dy] = TRAVEL[view]
  const foot = [dx * swing * STRIDE / 2, dy * swing * STRIDE / 2 - lift]
  const body = -bodyRise(t)
  return Array.from({ length: count }, (_, i) => {
    const k = i / (count - 1), kick = lift * 2 * k * (1 - k)
    return [foot[0] * k + dx * kick, body * (1 - k) + foot[1] * k + dy * kick]
  })
}

// Подъём тела на ходу. Тело и голова сдвигаются на него целиком.
const bodyRise = t => BOUNCE * (1 - Math.cos((t - CONTACT / 2) * 4 * Math.PI)) / 2
```

Для `Locomotion.Vault` опоры это `legs`, даже если нарисованы руки. На земле персонаж движется рывками, поэтому `<Name>Character.kt` для него не пиши: дай длину прыжка в клетках и его время в секундах. Фазы строй так:

```js
// Прыжок с опорой. SIGN: 1 вперёд, -1 спиной вперёд. REACH: насколько ноги выносятся перед прыжком.
const DISTANCE = 112, HEIGHT = 80, CROUCH = .25, FLIGHT = .45, VAULT_STEP = 36, REACH = 48, SIGN = -1

// Сдвиг тела вверх и сдвиг стопы относительно тела в фазе t. Само тело едет по земле вместе с персонажем.
const vaultMoves = (view, t) => {
  const s = Math.min(1, Math.max(0, (t - CROUCH) / FLIGHT)), way = s * s * (2 - s)
  const a = REACH ? Math.min(1, t / CROUCH) * Math.PI : 0
  const b = Math.max(0, (t - CROUCH - FLIGHT) / (1 - CROUCH - FLIGHT)) * Math.PI
  const step = REACH * (1 - Math.cos(a)) / 2 + (DISTANCE - REACH) * (1 - Math.cos(b)) / 2
  const along = (step - way * DISTANCE) * SIGN
  const [dx, dy] = TRAVEL[view]
  return { bodyUp: 4 * HEIGHT * way * (1 - way), foot: [dx * along, dy * along - (Math.sin(a) + Math.sin(b)) * VAULT_STEP] }
}
```

Крыло или голова с углами `from..to` повёрнуты вокруг корня на `from + (to − from) · (1 − cos(2π · t · flaps)) / 2` градусов, плюс по часовой стрелке. У головы и у ходячих `flaps` равно 1.

## 6. Что положить в архив

```
<Name>-vector-v1.zip
  README.md
  source/build.mjs                 генератор без внешних пакетов: пишет svg/ и <Name>View.kt
  svg/<name>_<ракурс>.svg          5 файлов, покой
  svg/<name>_walk_<ракурс>_<1-8>.svg   40 файлов, фазы t = 0, 1/8, … 7/8
  preview.png                      сетка: 5 строк ракурсов, столбцы покой и 8 фаз
  kotlin/<Name>View.kt             рисунок
  kotlin/<Name>Art.kt              скелет и движение
  kotlin/<Name>Character.kt        размер и скорость
```

В SVG у каждой детали своя группа с понятным `id`: `body`, `head`, `leg_front_left_thigh`, `leg_front_left_shin`, `leg_front_left_foot`, `wing_left`.

PNG-кадры, атласы, размеры `small`, `game`, `hd`, примеры экранов и патчи не нужны.

**README, до 60 строк:**

- кто это и что в нём необычного;
- движется туда, куда смотрит, или нет;
- таблица суставов `forward, up, out` и их мест в пяти ракурсах;
- способ движения и его числа;
- порядок деталей от дальней к ближней в каждом ракурсе;
- крайние углы крыльев и других качающихся деталей;
- размер в клетках и скорость в клетках в секунду. Для сравнения: носорог 3,9 и 1, муравей-воин 3,8 и 1, стрекоза 6 и 3. Размер это сторона всего поля 512, а не тела;
- что не получилось или вызывает сомнения.

## 7. Kotlin

- Kotlin 2.5, общий код для всех платформ: без `android.*`, `java.*` и ресурсов.
- Позиционная деструктуризация в квадратных скобках: `val [x, y] = pair`, `for ([i, item] in list.withIndex())`.
- Комментарии на русском, короткие, только о неочевидном.
- `VectorDrawing` создаётся один раз вместе с ракурсом. Не создавай его при каждой отрисовке и не меняй состояние во время рисования.
- Используй только классы и функции, которые видишь в этих примерах. Чего-то не хватает, напиши в README, не выдумывай.
- Существующие файлы игры не присылай. Регистрацию опиши строками в README.

**Рисовать можно так:**

```kotlin
VectorDrawing {
    path("M10 20L30 40Z", fill = brush, line = brush, width = 3f)
    oval(x, y, radiusX, radiusY, fill = brush, line = brush, width = 3f)
    circle(x, y, radius, fill = brush, line = brush, width = 3f)
}
```

`fill` и `line` это `Brush` или ничего: `SolidColor(Color(0xffRRGGBB))`, `Brush.linearGradient(colors, Offset, Offset)`, `Brush.radialGradient(colors, center, radius)`.

### Что уже есть в движке

Класс `DrawnBodyArt` берёт твои рисунки, прибавляет к суставам сдвиги скелета и отражает правые ракурсы. В архив его не клади и заново не пиши. Тебе нужны только эти классы из `com.witerius.kit.engine.rendering.skeleton`:

```kotlin
// Один ракурс: сегменты в том же порядке, что в скелете.
class DrawnView(vararg segments: DrawnSegment)

// Рисунок сегмента и его частей. null у части, которой в этом ракурсе не видно.
class DrawnSegment(
    body: DrawnPart?,
    legs: List<DrawnPart?> = emptyList(), arms: List<DrawnPart?> = emptyList(), wings: List<DrawnPart?> = emptyList(),
    tails: List<DrawnPart?> = emptyList(), heads: List<DrawnPart?> = emptyList()
)

class DrawnPart(
    layer: Int,                                // порядок отрисовки, большее ближе к зрителю
    joints: List<Offset>,                      // суставы от тела к кончику, у сегмента один, его середина
    bones: List<VectorDrawing> = emptyList(),  // кости между соседними суставами
    tip: VectorDrawing? = null,                // стопа, кисть, вся голова или весь сегмент
    covers: List<VectorDrawing?> = emptyList(),// шарниры поверх костей, по одному на сустав
    swing: ClosedFloatingPointRange<Float>? = null // углы качания вокруг первого сустава
)
```

Всё рисуется в координатах поля, а не от сустава.

### Пример рисунка: BeetleView.kt

Жучок нарочно простой. Повторяй устройство, а не вид.

```kotlin
package kz.witerius.thewillbearer.game.rendering.characters.beetle

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.witerius.kit.engine.rendering.skeleton.DrawnPart
import com.witerius.kit.engine.rendering.skeleton.DrawnSegment
import com.witerius.kit.engine.rendering.skeleton.DrawnView
import com.witerius.kit.engine.rendering.skeleton.VectorDrawing

// Рисунок жучка по деталям. Поле 512 × 512, точка на земле (256, 400).

private val INK = SolidColor(Color(0xff20182f))
private val GOLD = SolidColor(Color(0xffffd482))
private val CYAN = SolidColor(Color(0xff72ffff))
private val COPPER = SolidColor(Color(0xffa46740))
private val OPAL = listOf(Color(0xff35203f), Color(0xffbc79a2), Color(0xff63c5c3), Color(0xff513464))

/** Перелив задаётся двумя точками в координатах поля. */
private fun opal(x1: Float, y1: Float, x2: Float, y2: Float) =
    Brush.linearGradient(OPAL, Offset(x1, y1), Offset(x2, y2))

internal val downView = DrawnView(
    DrawnSegment(
        body = body(layer = 50, radiusX = 78f),
        // Порядок как в скелете: передняя левая, передняя правая, задняя левая, задняя правая.
        legs = listOf(
            leg(60, Offset(296f, 310f), Offset(338f, 343f), Offset(356f, 419f)),
            leg(60, Offset(216f, 310f), Offset(174f, 343f), Offset(156f, 419f)),
            leg(40, Offset(296f, 250f), Offset(338f, 277f), Offset(356f, 353f)),
            leg(40, Offset(216f, 250f), Offset(174f, 277f), Offset(156f, 353f))
        ),
        heads = listOf(head(layer = 70, x = 256f, y = 302f, eyes = listOf(-17f, 17f)))
    )
)

internal val downLeftView = DrawnView(
    DrawnSegment(
        body = body(layer = 50, radiusX = 92f),
        legs = listOf(
            leg(60, Offset(258.7f, 316f), Offset(291.4f, 359.6f), Offset(306.8f, 440.3f)),
            leg(41, Offset(190.5f, 295.1f), Offset(151.6f, 316.7f), Offset(136.3f, 388f)),
            leg(59, Offset(321.5f, 264.9f), Offset(360.4f, 303.3f), Offset(375.7f, 384f)),
            leg(40, Offset(253.3f, 244f), Offset(220.6f, 260.4f), Offset(205.2f, 331.7f))
        ),
        heads = listOf(head(layer = 70, x = 205.8f, y = 294.9f, eyes = listOf(-26f, 4f)))
    )
)

internal val leftView = DrawnView(
    DrawnSegment(
        body = body(layer = 50, radiusX = 108f),
        legs = listOf(
            leg(61, Offset(196f, 300f), Offset(190f, 351f), Offset(190f, 436f)),
            leg(41, Offset(196f, 260f), Offset(190f, 269f), Offset(190f, 336f)),
            leg(60, Offset(316f, 300f), Offset(322f, 351f), Offset(322f, 436f)),
            leg(40, Offset(316f, 260f), Offset(322f, 269f), Offset(322f, 336f))
        ),
        heads = listOf(head(layer = 55, x = 160f, y = 254f, eyes = listOf(-20f)))
    )
)

internal val upLeftView = DrawnView(
    DrawnSegment(
        body = body(layer = 50, radiusX = 92f),
        legs = listOf(
            leg(59, Offset(190.5f, 264.9f), Offset(151.6f, 303.3f), Offset(136.3f, 384f)),
            leg(40, Offset(258.7f, 244f), Offset(291.4f, 260.4f), Offset(306.8f, 331.7f)),
            leg(60, Offset(253.3f, 316f), Offset(220.6f, 359.6f), Offset(205.2f, 440.3f)),
            leg(41, Offset(321.5f, 295.1f), Offset(360.4f, 316.7f), Offset(375.7f, 388f))
        ),
        heads = listOf(head(layer = 30, x = 205.8f, y = 213.1f, eyes = emptyList()))
    )
)

internal val upView = DrawnView(
    DrawnSegment(
        body = body(layer = 50, radiusX = 78f),
        legs = listOf(
            leg(40, Offset(216f, 250f), Offset(174f, 277f), Offset(156f, 353f)),
            leg(40, Offset(296f, 250f), Offset(338f, 277f), Offset(356f, 353f)),
            leg(60, Offset(216f, 310f), Offset(174f, 343f), Offset(156f, 419f)),
            leg(60, Offset(296f, 310f), Offset(338f, 343f), Offset(356f, 419f))
        ),
        heads = listOf(head(layer = 30, x = 256f, y = 206f, eyes = emptyList()))
    )
)

/** Тело нарисовано целиком, вместе с тем, что закрыто головой и ногами. */
private fun body(layer: Int, radiusX: Float) = DrawnPart(
    layer, joints = listOf(Offset(256f, 260f)),
    tip = VectorDrawing {
        oval(256f, 260f, radiusX, 55f, opal(256f - radiusX, 205f, 256f + radiusX, 315f), INK, 4f)
        path("M${256f - radiusX * .7f} 242Q256 196 ${256f + radiusX * .7f} 242", line = GOLD, width = 3f)
    }
)

/** Бедро и голень отдельно, стопа держится за щиколотку, шарниры закрывают стыки. */
private fun leg(layer: Int, hip: Offset, knee: Offset, foot: Offset) = DrawnPart(
    layer, joints = listOf(hip, knee, foot),
    bones = listOf(bone(hip, knee, 20f), bone(knee, foot, 16f)),
    tip = VectorDrawing { oval(foot.x, foot.y + 8f, 17f, 8f, COPPER, INK, 3f) },
    covers = listOf(null, hinge(knee, 11f), hinge(foot, 9f))
)

private fun bone(from: Offset, to: Offset, width: Float) = VectorDrawing {
    val line = "M${from.x} ${from.y}L${to.x} ${to.y}"
    path(line, line = INK, width = width)
    path(line, line = COPPER, width = width - 6f)
    path(line, line = GOLD, width = 3f)
}

private fun hinge(at: Offset, radius: Float) = VectorDrawing { circle(at.x, at.y, radius, GOLD, INK, 3f) }

private fun head(layer: Int, x: Float, y: Float, eyes: List<Float>) = DrawnPart(
    layer, joints = listOf(Offset(x, y)),
    tip = VectorDrawing {
        circle(x, y, 38f, opal(x - 38f, y - 38f, x + 38f, y + 38f), INK, 4f)
        for (eye in eyes) circle(x + eye, y + 4f, 8f, CYAN, INK, 3f)
    }
)
```

Крыло отличается только углами. Первое число это поворот в начале цикла, второе в середине. В `down` левое крыло на экране справа, вверх его поднимает минус:

```kotlin
DrawnPart(
    layer = 45, joints = listOf(root, tip),
    bones = listOf(VectorDrawing { /* крыло от root до tip */ }),
    swing = -6f..-26f
)
```

У правого крыла те же углы с обратным знаком, `6f..26f`, иначе крылья машут вразнобой.

### Пример скелета: BeetleArt.kt

Порядок частей в `DrawnSegment` совпадает с порядком в `BodySegment`, а `pair()` даёт сначала левую часть, потом правую. Невидимая в ракурсе часть остаётся в списке как `null`.

```kotlin
package kz.witerius.thewillbearer.game.rendering.characters.beetle

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.rendering.skeleton.BodyPart
import com.witerius.kit.engine.rendering.skeleton.BodyPoint
import com.witerius.kit.engine.rendering.skeleton.BodySegment
import com.witerius.kit.engine.rendering.skeleton.BodySkeleton
import com.witerius.kit.engine.rendering.skeleton.DrawnBodyArt
import com.witerius.kit.engine.rendering.skeleton.Locomotion
import com.witerius.kit.engine.rendering.skeleton.VectorDrawing

/** Жучок на четырёх ногах, рысью. */
internal class BeetleArt : DrawnBodyArt(SKELETON, WALK) {
    override val shadow = VectorDrawing {
        oval(0f, 0f, 128f, 40f, SolidColor(Color(0x35241329)))
        oval(0f, 0f, 96f, 28f, SolidColor(Color(0x501d122c)))
    }

    override fun viewOf(direction: DirectionWay) = when (direction) {
        DirectionWay.DOWN -> downView
        DirectionWay.DOWN_LEFT -> downLeftView
        DirectionWay.LEFT -> leftView
        DirectionWay.TOP_LEFT -> upLeftView
        DirectionWay.TOP -> upView
        else -> error("$direction: правые ракурсы отражает движок")
    }

    internal companion object {
        val WALK = Locomotion.Walk(stride = 44f, contact = .6f, stepHeight = 20f, bounce = 4f, rowDelay = .5f)

        val SKELETON = BodySkeleton(
            segments = listOf(
                BodySegment(
                    middle = BodyPoint(up = 140f),
                    legs = leg(forward = 60f) + leg(forward = -60f),
                    heads = listOf(BodyPart(BodyPoint(forward = 96f, up = 146f)))
                )
            ),
            side = 512f, groundY = 400f, tilt = .5f, wingFold = 0f
        )

        /** Левая и правая нога одной пары: бедро, колено, щиколотка. */
        private fun leg(forward: Float) = BodyPart(
            BodyPoint(forward, 120f, 40f), BodyPoint(forward * 1.1f, 90f, 82f), BodyPoint(forward * 1.1f, 14f, 100f)
        ).pair()
    }
}
```

У летающих вместо `WALK` стоит, например, `Locomotion.Fly(altitude = 110f, flap = 0f, bob = 7f, flaps = 2)`. Там `flap = 0f`, потому что взмах задан углами `swing`. Рисунок остаётся стоящим на земле, на высоту его поднимет движок. Оставь для этого место: сверху от рисунка до края поля должно быть не меньше `altitude + bob + 16`.

### Пример персонажа: BeetleCharacter.kt

```kotlin
package kz.witerius.thewillbearer.game.characters.civilians.beetle

import com.witerius.kit.engine.math.DirectionWay
import com.witerius.kit.engine.math.WorldPosition
import kz.witerius.thewillbearer.game.characters.CharacterSkin
import kz.witerius.thewillbearer.game.characters.CharacterType
import kz.witerius.thewillbearer.game.characters.NpcCharacter

/** Жучок на четырёх ногах. */
class BeetleCharacter(
    override val level: Int = 1,
    override val scale: Float = SCALE,
    override val type: CharacterType = CharacterType.BEETLE,
    override val skin: CharacterSkin = CharacterSkin.BEETLE_DEFAULT,
    initPosition: WorldPosition
) : NpcCharacter(
    initialPosition = initPosition,
    initialDirection = DirectionWay.DOWN,
    moveSpeed = SPEED
) {
    companion object {
        /** Размер поля в клетках и скорость в клетках в секунду. По ним считается темп ходьбы. */
        const val SCALE = 3f
        const val SPEED = 1f
    }
}
```

И строки для README:

```
CharacterSkin:        BEETLE_DEFAULT
CharacterType:        BEETLE(BeetleDefinition)
BeetleDefinition:     object BeetleDefinition : CharacterDefinition()
CharacterArtRegistry: CharacterSkin.BEETLE_DEFAULT to BeetleArt().toAtlas(BeetleCharacter.SPEED, BeetleCharacter.SCALE)
```

## 8. Перед отправкой проверь

- [ ] В архиве нет растра, кроме `preview.png` и образца.
- [ ] Все 5 ракурсов на одном поле, земля в точке (256, 400).
- [ ] Суставы в SVG, Kotlin и README совпадают и лежат по формуле с точностью до 4 единиц.
- [ ] Число и порядок частей в `View` те же, что в скелете.
- [ ] Просмотрены все 40 фаз: нет дыр у корней, соседние стопы не заходят друг за друга, крылья ничего не задевают, ничего не обрезано краем.
- [ ] В Kotlin нет PNG и выдуманных функций.
- [ ] В README честно написано, что проверено, а что нет. Если код не компилировался, так и скажи.
