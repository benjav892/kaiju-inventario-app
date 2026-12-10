package com.example.kaiju

import com.example.kaiju.database.Converters
import com.example.kaiju.model.Rol
import com.example.kaiju.model.TipoMovimiento
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class RolConvertersSpec : FunSpec({

    test("Rol.desdeBackend mapea todas las variantes conocidas y usa VENDEDOR por defecto") {
        Rol.desdeBackend("Administrador") shouldBe Rol.ADMINISTRADOR
        Rol.desdeBackend("  ADMIN ") shouldBe Rol.ADMINISTRADOR
        Rol.desdeBackend("Encargado de inventario") shouldBe Rol.ENCARGADO_INVENTARIO
        Rol.desdeBackend("ENCARGADO_INVENTARIO") shouldBe Rol.ENCARGADO_INVENTARIO
        Rol.desdeBackend("Vendedor") shouldBe Rol.VENDEDOR
        Rol.desdeBackend("Cliente") shouldBe Rol.VENDEDOR
        Rol.desdeBackend("") shouldBe Rol.VENDEDOR
        Rol.desdeBackend(null) shouldBe Rol.VENDEDOR
    }

    test("cada Rol aplica sus permisos y tipos de movimiento mediante polimorfismo") {
        Rol.ADMINISTRADOR.puedeGestionarUsuarios() shouldBe true
        Rol.ADMINISTRADOR.puedeCrearEditarProductos() shouldBe true
        Rol.ADMINISTRADOR.puedeVerAlertas() shouldBe true
        Rol.ADMINISTRADOR.puedeVerHistorialMovimientos() shouldBe true
        Rol.ADMINISTRADOR.tiposMovimientoPermitidos() shouldBe listOf(
            TipoMovimiento.ENTRADA,
            TipoMovimiento.AJUSTE
        )

        Rol.ENCARGADO_INVENTARIO.puedeGestionarUsuarios() shouldBe false
        Rol.ENCARGADO_INVENTARIO.puedeCrearEditarProductos() shouldBe false
        Rol.ENCARGADO_INVENTARIO.puedeVerAlertas() shouldBe true
        Rol.ENCARGADO_INVENTARIO.puedeVerHistorialMovimientos() shouldBe false
        Rol.ENCARGADO_INVENTARIO.tiposMovimientoPermitidos() shouldBe TipoMovimiento.entries

        Rol.VENDEDOR.puedeGestionarUsuarios() shouldBe false
        Rol.VENDEDOR.puedeCrearEditarProductos() shouldBe false
        Rol.VENDEDOR.puedeVerAlertas() shouldBe false
        Rol.VENDEDOR.puedeVerHistorialMovimientos() shouldBe false
        Rol.VENDEDOR.tiposMovimientoPermitidos() shouldBe listOf(TipoMovimiento.SALIDA_VENTA)
    }

    test("Converters convierte todos los TipoMovimiento a String y de vuelta") {
        val converters = Converters()

        TipoMovimiento.entries.forEach { tipo ->
            val texto = converters.fromTipoMovimiento(tipo)
            texto shouldBe tipo.name
            converters.toTipoMovimiento(texto) shouldBe tipo
        }
    }

    test("Converters preserva valores nulos en ambas direcciones") {
        val converters = Converters()

        converters.fromTipoMovimiento(null) shouldBe null
        converters.toTipoMovimiento(null) shouldBe null
    }
})