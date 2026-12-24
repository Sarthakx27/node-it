package com.nodeit.app.drawing

import org.json.JSONArray
import org.json.JSONObject

private const val VERSION = 1

fun NoteDocument.toJson(): String = JSONObject()
    .put("version", VERSION)
    .put("background", background.toJson())
    .put("strokes", JSONArray(strokes.map { it.toJson() }))
    .toString()

fun noteFromJson(text: String): NoteDocument {
    val json = JSONObject(text)
    require(json.getInt("version") == VERSION) { "Unsupported draft version" }
    val strokes = json.getJSONArray("strokes")
    return NoteDocument(
        background = backgroundFromJson(json.getJSONObject("background")),
        strokes = List(strokes.length()) { strokeFromJson(strokes.getJSONObject(it)) },
    )
}

private fun Background.toJson() = JSONObject()
    .put("color", color)
    .put("photo", photoFile)
    .put("video", videoFile)
    .put("zoom", placement.zoom.toDouble())
    .put("offsetX", placement.offsetX.toDouble())
    .put("offsetY", placement.offsetY.toDouble())

private fun backgroundFromJson(json: JSONObject) = Background(
    color = json.getInt("color"),
    photoFile = if (json.has("photo")) json.getString("photo") else null,
    videoFile = if (json.has("video")) json.getString("video") else null,
    placement = PhotoPlacement(json.float("zoom"), json.float("offsetX"), json.float("offsetY")),
)

private fun Stroke.toJson() = JSONObject()
    .put("tool", tool.name)
    .put("color", color)
    .put("width", width.toDouble())
    .put("opacity", opacity.toDouble())
    .put("points", JSONArray(points.flatMap { listOf(it.x.rounded(), it.y.rounded(), it.widthFactor.rounded()) }))
    .also {
        if (tool == Tool.TEXT) it.put("text", text).put("font", font.name).put("rotation", rotation.rounded())
    }

private fun strokeFromJson(json: JSONObject): Stroke {
    val values = json.getJSONArray("points")
    return Stroke(
        tool = Tool.valueOf(json.getString("tool")),
        color = json.getInt("color"),
        width = json.float("width"),
        opacity = json.float("opacity"),
        points = List(values.length() / 3) {
            StrokePoint(
                values.getDouble(it * 3).toFloat(),
                values.getDouble(it * 3 + 1).toFloat(),
                values.getDouble(it * 3 + 2).toFloat(),
            )
        },
        text = json.optString("text"),
        font = if (json.has("font")) TextFont.valueOf(json.getString("font")) else TextFont.HANDWRITTEN,
        rotation = if (json.has("rotation")) json.float("rotation") else 0f,
    )
}

// Finer steps than this can't be seen and make the files much larger.
private fun Float.rounded() = Math.round(this * 100) / 100.0

private fun JSONObject.float(name: String) = getDouble(name).toFloat()
