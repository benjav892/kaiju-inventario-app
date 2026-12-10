package com.example.kaiju.model

enum class Rol {
    ADMINISTRADOR {
        override fun puedeGestionarUsuarios(): Boolean = true
        override fun puedeCrearEditarProductos(): Boolean = true
        override fun puedeVerAlertas(): Boolean = true
        override fun puedeVerHistorialMovimientos(): Boolean = true
        override fun tiposMovimientoPermitidos(): List<TipoMovimiento> =
            listOf(TipoMovimiento.ENTRADA, TipoMovimiento.AJUSTE)
    },
    VENDEDOR {
        override fun tiposMovimientoPermitidos(): List<TipoMovimiento> =
            listOf(TipoMovimiento.SALIDA_VENTA)
    },
    ENCARGADO_INVENTARIO {
        override fun puedeVerAlertas(): Boolean = true
        override fun tiposMovimientoPermitidos(): List<TipoMovimiento> =
            TipoMovimiento.entries
    };

    open fun puedeGestionarUsuarios(): Boolean = false
    open fun puedeCrearEditarProductos(): Boolean = false
    open fun puedeVerAlertas(): Boolean = false
    open fun puedeVerHistorialMovimientos(): Boolean = false
    abstract fun tiposMovimientoPermitidos(): List<TipoMovimiento>

    companion object {
        fun desdeBackend(rolTexto: String?): Rol {
            return when (rolTexto?.trim()?.lowercase()) {
                "administrador", "admin" -> ADMINISTRADOR
                "encargado de inventario", "encargado_inventario" -> ENCARGADO_INVENTARIO
                else -> VENDEDOR
            }
        }
    }
}