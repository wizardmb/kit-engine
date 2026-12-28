package kz.witerius.thewillbearer.engine.rendering.characters

object CharacterSpriteCache {
    private val sprites = mutableMapOf<BaseCharacterSkin, CharacterSprites>()

    fun get(type: BaseCharacterSkin): CharacterSprites {
        return sprites.getValue(type)
    }

    fun put(
        type: BaseCharacterSkin,
        value: CharacterSprites
    ) {
        sprites[type] = value
    }
}