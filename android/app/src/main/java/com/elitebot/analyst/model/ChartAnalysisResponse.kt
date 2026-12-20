package com.elitebot.analyst.model

import com.google.gson.annotations.SerializedName

data class ChartAnalysisResponse(
    val pair: String,
    val mode: String,
    val signal: String,
    val entry: String,
    val sl: String,
    val tp1: String,
    val tp2: String,
    val tp3: String,
    val confidence: Int,
    @SerializedName("alasan_teknikal")
    val alasanTeknikal: String,
    @SerializedName("syarat_konfirmasi")
    val syaratKonfirmasi: String,
    val disclaimer: String
)