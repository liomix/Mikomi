package com.liomix.mikomi.core.database

import androidx.room.TypeConverter

/**
 * 简单列表用分隔符存储即可：题材标签不含分隔符，比起引入 JSON 列更省事也更好调试。
 */
class Converters {

    @TypeConverter
    fun fromStringList(value: List<String>): String = value.joinToString(separator = GENRE_SEPARATOR)

    @TypeConverter
    fun toStringList(value: String): List<String> =
        if (value.isEmpty()) emptyList() else value.split(GENRE_SEPARATOR)

    private companion object {
        const val GENRE_SEPARATOR = "\u001F"
    }
}
