package com.witerius.kit.engine.rendering.skeleton

import kotlin.math.PI

/**
 * How a character of [BodySkeleton] moves. It is chosen separately because the parts do not tell it:
 * a winged beetle may walk or fly, and a ball may roll or jump. Distances are in the units of the drawing.
 *
 * Arms, tails, heads and wings also move a little by themselves, in every kind of locomotion.
 */
sealed class Locomotion {
    /** How far the character goes in one cycle of the animation without sliding on the ground. */
    abstract val cycleLength: Float

    /**
     * Steps with any number of legs.
     *
     * Legs are counted in rows from the front. The left and the right leg of a row are half a cycle apart.
     *
     * @param stride how far a foot moves relative to the body while it is on the ground
     * @param contact share of the cycle a foot spends on the ground. Below 0.5 the character runs
     * @param rowDelay how much later the next row steps, as a share of the cycle. 0.5 is a trot on four legs and
     * steps by three on six. About 0.1 is the wave of a centipede
     * @param armSwing in degrees
     */
    class Walk(
        val stride: Float = 80f,
        val contact: Float = .5f,
        val stepHeight: Float = 28f,
        val bounce: Float = 6f,
        val rowDelay: Float = .5f,
        val armSwing: Float = 28f
    ) : Locomotion() {
        init {
            require(stride > 0f) { "Stride must be positive, not $stride" }
            checkContact(contact)
        }

        override val cycleLength get() = stride / contact
    }

    /**
     * A wave runs along the body from the head to the tail. Every segment passes through the same places, so the body
     * does not slide. Legs, if there are any, are only carried along: use [Walk] for a lizard.
     *
     * @param waveLength distance between two bends to the same side
     * @param sway how far the body bends to the sides, like a snake
     * @param hump how high it bends up, like a caterpillar
     */
    class Crawl(val waveLength: Float = 220f, val sway: Float = 26f, val hump: Float = 0f) : Locomotion() {
        init {
            require(waveLength > 0f) { "Wave length must be positive, not $waveLength" }
        }

        override val cycleLength get() = waveLength
    }

    /**
     * Wings flap and legs hang back. Without wings the character simply hovers, like a ghost.
     *
     * @param altitude height above the ground on the way
     * @param restAltitude height at rest. With 0 the character lands and folds its wings
     * @param flap how far the wings go up and down, in degrees
     * @param bob how far the body sways up and down, once per cycle
     * @param cycleLength distance per cycle. Nothing touches the ground, so any value will do
     * @param flaps how many times the wings go up and down in one cycle. More than one keeps the body calm while
     * the wings are fast
     * @param trail how far the legs hang back on the way. 0 leaves them in their place under the body
     * @param restTrail the same while hovering in place
     */
    class Fly(
        val altitude: Float = 90f,
        val restAltitude: Float = altitude,
        val flap: Float = 40f,
        val bob: Float = 10f,
        override val cycleLength: Float = 180f,
        val flaps: Int = 1,
        val trail: Float = 1f,
        val restTrail: Float = trail
    ) : Locomotion() {
        init {
            require(altitude >= 0f && restAltitude >= 0f) { "Altitude must not be negative" }
            require(cycleLength > 0f) { "Cycle length must be positive, not $cycleLength" }
            require(flaps > 0) { "Wings must flap at least once per cycle, not $flaps times" }
        }
    }

    /**
     * Leaps, with or without legs. The character stands still on the ground while it crouches.
     *
     * @param distance length of a leap
     * @param contact share of the cycle spent on the ground
     * @param squash how much the body is pressed down before a leap, from 0 to 1
     */
    class Jump(
        val distance: Float = 200f,
        val height: Float = 90f,
        val contact: Float = .35f,
        val squash: Float = .25f
    ) : Locomotion() {
        init {
            require(distance > 0f) { "Distance must be positive, not $distance" }
            require(squash in 0f..<1f) { "Squash must be at least 0 and below 1, not $squash" }
            checkContact(contact)
        }

        override val cycleLength get() = distance
    }

    /** The whole body turns over like a wheel of this [radius], together with everything attached to it. */
    class Roll(val radius: Float) : Locomotion() {
        init {
            require(radius > 0f) { "Radius must be positive, not $radius" }
        }

        override val cycleLength get() = 2f * PI.toFloat() * radius
    }

    protected fun checkContact(contact: Float) =
        require(contact > 0f && contact < 1f) { "Contact must be between 0 and 1, not $contact" }
}
