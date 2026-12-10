package com.example.kaiju.repository

import com.example.kaiju.model.Movimiento
import com.example.kaiju.model.Producto
import kotlinx.coroutines.flow.Flow

interface RepositorioInventario {
    val productos: Flow<List<Producto>>
    val movimientos: Flow<List<Movimiento>>

    fun obtenerMovimientosPorProducto(codigo: String): Flow<List<Movimiento>>
    suspend fun obtenerProductoPorCodigo(codigo: String): Producto?
    suspend fun insertarProducto(producto: Producto)
    suspend fun actualizarProducto(producto: Producto)
    suspend fun precargarDatosSiEstaVacia()
    suspend fun registrarMovimiento(movimiento: Movimiento): Result<Unit>
}