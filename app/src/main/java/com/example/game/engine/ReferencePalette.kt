package com.example.game.engine

internal fun closestPreset(rgb: Int, choices: List<Triple<Float, Float, Float>>): Int =
    choices.indices.minBy { i ->
        val (r, g, b) = choices[i]
        val dr = ((rgb ushr 16) and 255) - 255f * r
        val dg = ((rgb ushr 8) and 255) - 255f * g
        val db = (rgb and 255) - 255f * b
        3f * dr * dr + 4f * dg * dg + 2f * db * db
    }
