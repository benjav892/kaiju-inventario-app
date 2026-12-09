package com.example.kaiju.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.kaiju.model.Movimiento
import com.example.kaiju.model.Producto

// Versión 2 con migración explícita para preservar los datos locales entre actualizaciones
@Database(entities = [Producto::class, Movimiento::class], version = 2, exportSchema = false)
@TypeConverters(Converters::class)
abstract class KaijuDatabase : RoomDatabase() {

    abstract fun productoDao(): ProductoDao
    abstract fun movimientoDao(): MovimientoDao

    companion object {
        @Volatile
        private var instancia: KaijuDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columnas = mutableSetOf<String>()
                db.query("PRAGMA table_info(productos)").use { cursor ->
                    val nameIndex = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIndex != -1) {
                            columnas.add(cursor.getString(nameIndex))
                        }
                    }
                }
                if ("detalle" !in columnas) {
                    db.execSQL("ALTER TABLE productos ADD COLUMN detalle TEXT NOT NULL DEFAULT ''")
                }
                if ("imagenUri" !in columnas) {
                    db.execSQL("ALTER TABLE productos ADD COLUMN imagenUri TEXT")
                }
            }
        }

        fun obtenerInstancia(context: Context): KaijuDatabase =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    context.applicationContext,
                    KaijuDatabase::class.java,
                    "kaiju_database"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build().also { instancia = it }
            }
    }
}