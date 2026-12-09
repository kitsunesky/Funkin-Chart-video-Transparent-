package com.example.data

import com.example.model.FnfChart
import com.example.model.FnfEngineFormat
import com.example.model.ModchartEvent

/**
 * Facade delegating to MultiEngineChartCodec while preserving Psych-specific entry points.
 */
object PsychJsonCodec {

  fun parseChart(rawJson: String): Result<FnfChart> =
    MultiEngineChartCodec.parseChart(rawJson)

  fun psychNoteDataToUnifiedLane(rawNoteData: Int, mustHitSection: Boolean): Int =
    MultiEngineChartCodec.psychNoteDataToUnifiedLane(rawNoteData, mustHitSection)

  fun unifiedLaneToPsychNoteData(unifiedLane: Int, mustHitSection: Boolean): Int =
    MultiEngineChartCodec.unifiedLaneToPsychNoteData(unifiedLane, mustHitSection)

  fun exportChartJson(chart: FnfChart): String =
    MultiEngineChartCodec.exportChart(chart, FnfEngineFormat.PSYCH)

  fun exportPsychLuaModchart(chart: FnfChart, events: List<ModchartEvent>): String =
    MultiEngineChartCodec.exportPsychLuaModchart(chart, events)
}
